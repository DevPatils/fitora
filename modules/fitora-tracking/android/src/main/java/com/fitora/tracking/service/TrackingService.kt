package com.fitora.tracking.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.fitora.tracking.contract.ErrorCode
import com.fitora.tracking.core.EngineSnapshot
import com.fitora.tracking.core.LocationSample
import com.fitora.tracking.runtime.TrackingHost
import com.fitora.tracking.runtime.TrackingRuntime
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Foreground service of type `location` (ADR-003). Started only from a visible activity on a
 * user action (Start/Resume) — or restarted by the system after process death, in which case it
 * resumes only if Android allows it and the runtime decides it is safe. It owns the location
 * client, wake lock and notification; all tracking logic lives in [TrackingRuntime].
 */
class TrackingService : Service(), TrackingHost {
  private lateinit var runtime: TrackingRuntime
  private lateinit var notifications: TrackingNotifications
  private var client: FusedLocationProviderClient? = null
  private var wakeLock: PowerManager.WakeLock? = null
  @Volatile private var isForeground = false
  @Volatile private var updatesActive = false

  private val callback = object : LocationCallback() {
    override fun onLocationResult(result: LocationResult) {
      for (loc in result.locations) {
        val elapsedMs = if (Build.VERSION.SDK_INT >= 17) loc.elapsedRealtimeNanos / 1_000_000 else SystemClock.elapsedRealtime()
        runtime.onLocation(
          LocationSample(
            elapsedMs = elapsedMs,
            wallTimeMs = loc.time,
            lat = loc.latitude,
            lng = loc.longitude,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
            altitudeM = if (loc.hasAltitude()) loc.altitude else null,
            speedMps = if (loc.hasSpeed()) loc.speed.toDouble() else null,
          ),
        )
      }
    }

    override fun onLocationAvailability(availability: LocationAvailability) {
      // Quality degradation is derived from fix age/accuracy in the engine; nothing to do here.
      if (!availability.isLocationAvailable) Log.i(TAG, "location temporarily unavailable")
    }
  }

  override fun onCreate() {
    super.onCreate()
    runtime = TrackingRuntime.get(this)
    notifications = TrackingNotifications(this)
    runtime.attachHost(this)
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START, ACTION_RESUME -> {
        if (!goForeground()) {
          runtime.onServiceFailed(ErrorCode.FGS_START_FAILED, "Android did not allow the tracking service to start.")
          stopSelf()
        } else if (!startLocationUpdates()) {
          runtime.onServiceFailed(ErrorCode.PERMISSION_DENIED, "Location permission is needed to record a run.")
        } else {
          runtime.onServiceReady()
        }
      }
      ACTION_PAUSE -> runtime.pauseFromNotification()
      ACTION_RESUME_FROM_NOTIFICATION -> runtime.resumeFromNotification()
      else -> {
        // null intent = START_STICKY restart after process death.
        if (goForeground()) runtime.onServiceRestarted()
        else {
          notifications.showInterrupted()
          stopSelf()
        }
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    removeUpdates()
    releaseWakeLock()
    runtime.detachHost(this)
    super.onDestroy()
  }

  // ---- TrackingHost -----------------------------------------------------------------------

  @SuppressLint("MissingPermission") // checked by the runtime; SecurityException handled below
  override fun startLocationUpdates(): Boolean {
    if (updatesActive) return true
    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS)
      .setMinUpdateIntervalMillis(INTERVAL_MS / 2)
      .setWaitForAccurateLocation(true)
      .build()
    return try {
      val c = client ?: LocationServices.getFusedLocationProviderClient(this).also { client = it }
      c.requestLocationUpdates(request, callback, Looper.getMainLooper())
      updatesActive = true
      acquireWakeLock()
      true
    } catch (e: SecurityException) {
      Log.w(TAG, "location permission missing", e)
      false
    }
  }

  override fun updateNotification(snapshot: EngineSnapshot) {
    if (isForeground) notifications.update(snapshot)
  }

  override fun stopTracking(showInterruptedNotice: Boolean) {
    removeUpdates()
    releaseWakeLock()
    if (isForeground) {
      if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
      isForeground = false
    }
    if (showInterruptedNotice) notifications.showInterrupted()
    stopSelf()
  }

  // ---- internals --------------------------------------------------------------------------

  private fun goForeground(): Boolean = try {
    val n = notifications.initial()
    if (Build.VERSION.SDK_INT >= 29) {
      startForeground(TrackingNotifications.ONGOING_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    } else {
      startForeground(TrackingNotifications.ONGOING_ID, n)
    }
    notifications.cancelInterrupted()
    isForeground = true
    true
  } catch (e: Exception) {
    // SecurityException (no while-in-use location access, API 34+) or
    // ForegroundServiceStartNotAllowedException (background start, API 31+).
    Log.w(TAG, "startForeground failed", e)
    false
  }

  private fun removeUpdates() {
    if (!updatesActive) return
    runCatching { client?.removeLocationUpdates(callback) }
    updatesActive = false
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(POWER_SERVICE) as PowerManager
    // Keeps the 1 s engine tick and TTS running with the screen off. Released on pause-stop/finish.
    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fitora:tracking").apply {
      setReferenceCounted(false)
      acquire(WAKE_LOCK_TIMEOUT_MS)
    }
  }

  private fun releaseWakeLock() {
    wakeLock?.let { if (it.isHeld) it.release() }
    wakeLock = null
  }

  companion object {
    private const val TAG = "FitoraTrackingService"
    const val ACTION_START = "com.fitora.tracking.START"
    const val ACTION_RESUME = "com.fitora.tracking.RESUME"
    const val ACTION_PAUSE = "com.fitora.tracking.PAUSE"
    const val ACTION_RESUME_FROM_NOTIFICATION = "com.fitora.tracking.RESUME_FROM_NOTIFICATION"
    private const val INTERVAL_MS = 1_000L
    private const val WAKE_LOCK_TIMEOUT_MS = 8 * 60 * 60 * 1000L
  }
}
