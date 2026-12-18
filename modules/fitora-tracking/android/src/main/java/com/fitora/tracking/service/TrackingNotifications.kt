package com.fitora.tracking.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.fitora.tracking.R
import com.fitora.tracking.core.EngineSnapshot
import com.fitora.tracking.core.SessionState
import com.fitora.tracking.core.Units
import java.util.Locale

/**
 * The ongoing notification states plainly that location is being recorded (ADR-003 / Play FGS
 * disclosure). It offers Pause/Resume only — finishing a run needs the deliberate hold-to-finish
 * control in the app, so a pocket tap can never end a run.
 */
class TrackingNotifications(private val context: Context) {
  private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  init {
    if (Build.VERSION.SDK_INT >= 26) {
      nm.createNotificationChannel(
        NotificationChannel(CHANNEL_TRACKING, context.getString(R.string.fitora_channel_tracking), NotificationManager.IMPORTANCE_LOW).apply {
          description = context.getString(R.string.fitora_channel_tracking_description)
          setShowBadge(false)
        },
      )
      nm.createNotificationChannel(
        NotificationChannel(CHANNEL_ALERTS, context.getString(R.string.fitora_channel_alerts), NotificationManager.IMPORTANCE_DEFAULT).apply {
          description = context.getString(R.string.fitora_channel_alerts_description)
        },
      )
    }
  }

  fun initial(): Notification = build(context.getString(R.string.fitora_notification_starting), null, showPause = false, showResume = false)

  fun update(s: EngineSnapshot) {
    val units = if (s.splitUnitM > 1500) Units.IMPERIAL else Units.METRIC
    val body = "${formatDistance(s.distanceM, units)} · ${formatDuration(s.movingMs)}"
    val (title, pause, resume) = when (s.state) {
      SessionState.PAUSED -> Triple(context.getString(R.string.fitora_notification_paused), false, true)
      SessionState.TRACKING_DEGRADED -> Triple(context.getString(R.string.fitora_notification_weak_gps), true, false)
      SessionState.RUNNING -> Triple(context.getString(R.string.fitora_notification_recording), true, false)
      else -> Triple(context.getString(R.string.fitora_notification_starting), false, false)
    }
    runCatching { nm.notify(ONGOING_ID, build(title, body, pause, resume)) }
  }

  /** Shown when Android stopped tracking and it could not restart on its own. */
  fun showInterrupted() {
    val n = baseBuilder(CHANNEL_ALERTS)
      .setContentTitle(context.getString(R.string.fitora_notification_interrupted_title))
      .setContentText(context.getString(R.string.fitora_notification_interrupted_body))
      .setAutoCancel(true)
      .build()
    runCatching { nm.notify(INTERRUPTED_ID, n) }
  }

  fun cancelInterrupted() = runCatching { nm.cancel(INTERRUPTED_ID) }

  private fun build(title: String, body: String?, showPause: Boolean, showResume: Boolean): Notification {
    val b = baseBuilder(CHANNEL_TRACKING)
      .setContentTitle(title)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_WORKOUT)
    if (body != null) b.setContentText(body)
    if (showPause) b.addAction(action(TrackingService.ACTION_PAUSE, R.string.fitora_action_pause, 1))
    if (showResume) b.addAction(action(TrackingService.ACTION_RESUME_FROM_NOTIFICATION, R.string.fitora_action_resume, 2))
    if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    return b.build()
  }

  @Suppress("DEPRECATION")
  private fun baseBuilder(channel: String): Notification.Builder {
    val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channel) else Notification.Builder(context)
    return b.setSmallIcon(R.drawable.fitora_ic_notification)
      .setShowWhen(false)
      .setContentIntent(openApp())
      .setVisibility(Notification.VISIBILITY_PUBLIC)
  }

  private fun action(action: String, label: Int, requestCode: Int): Notification.Action {
    val intent = Intent(context, TrackingService::class.java).setAction(action)
    val pi = PendingIntent.getService(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    @Suppress("DEPRECATION")
    return Notification.Action.Builder(null, context.getString(label), pi).build()
  }

  private fun openApp(): PendingIntent? {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    } ?: return null
    return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  }

  companion object {
    const val ONGOING_ID = 4101
    const val INTERRUPTED_ID = 4102
    private const val CHANNEL_TRACKING = "fitora_tracking"
    private const val CHANNEL_ALERTS = "fitora_tracking_alerts"

    fun formatDistance(m: Double, units: Units): String {
      val v = if (units == Units.IMPERIAL) m / 1609.344 else m / 1000.0
      return String.format(Locale.US, "%.2f %s", v, if (units == Units.IMPERIAL) "mi" else "km")
    }

    fun formatDuration(ms: Long): String {
      val total = ms / 1000
      val h = total / 3600
      val m = (total % 3600) / 60
      val s = total % 60
      return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }
  }
}
