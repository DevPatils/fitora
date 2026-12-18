package com.fitora.tracking.runtime

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.fitora.tracking.coaching.CoachingMessages
import com.fitora.tracking.contract.Contract
import com.fitora.tracking.contract.ErrorCode
import com.fitora.tracking.contract.TrackingException
import com.fitora.tracking.core.Checkpoint
import com.fitora.tracking.core.EngineEffect
import com.fitora.tracking.core.EngineSnapshot
import com.fitora.tracking.core.InvalidTransitionException
import com.fitora.tracking.core.LocationSample
import com.fitora.tracking.core.RecoveryNotice
import com.fitora.tracking.core.RunSettings
import com.fitora.tracking.core.SessionState
import com.fitora.tracking.core.TrackingEngine
import com.fitora.tracking.core.Units
import com.fitora.tracking.data.CoachingEventEntity
import com.fitora.tracking.data.FitoraDatabase
import com.fitora.tracking.data.LocationSampleEntity
import com.fitora.tracking.data.PendingWrite
import com.fitora.tracking.data.RunRepository
import com.fitora.tracking.data.RunRepository.Companion.toCheckpoint
import com.fitora.tracking.data.SplitEntity
import com.fitora.tracking.service.TrackingService
import com.fitora.tracking.voice.VoiceAnnouncer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/** Implemented by the foreground service while it is alive. Called from any thread. */
interface TrackingHost {
  /** Returns false if location updates could not be requested (permission revoked). */
  fun startLocationUpdates(): Boolean
  fun updateNotification(snapshot: EngineSnapshot)
  /** Stops location + foreground; optionally leaves a "run paused" notification behind. */
  fun stopTracking(showInterruptedNotice: Boolean)
}

interface TrackingListener {
  fun onSnapshot(body: Map<String, Any?>)
  fun onSplit(body: Map<String, Any?>)
  fun onCoaching(body: Map<String, Any?>)
  fun onTrackingError(body: Map<String, Any?>)
}

/**
 * Process-wide owner of the tracking engine. All engine access is confined to one thread
 * ([dispatcher]); the Expo module and the service only post work here. Persistence is
 * serialized by [writeMutex] so transactions land in the order effects were produced.
 * No network I/O happens anywhere in this class.
 */
class TrackingRuntime private constructor(context: Context) {
  private val appContext = context.applicationContext
  private val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "fitora-engine").apply { isDaemon = true } }
    .asCoroutineDispatcher()
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)
  val repository = RunRepository(FitoraDatabase.get(appContext))
  private val engine = TrackingEngine()
  private val writeMutex = Mutex()
  private val listeners = CopyOnWriteArraySet<TrackingListener>()

  // Engine-thread state.
  private var loaded = false
  private var runPersisted = false
  private var recoveryCheckpoint: Checkpoint? = null
  private val pendingSamples = mutableListOf<LocationSampleEntity>()
  private val pendingSplits = mutableListOf<SplitEntity>()
  private val pendingEvents = mutableListOf<CoachingEventEntity>()
  private var flushNow = false
  private var lastFlushElapsed = 0L
  private var lastSnapshotEmit = 0L
  private var lastNotificationUpdate = 0L
  private var lastPersistErrorEmit = 0L
  private var serviceOutcome: CompletableDeferred<Unit>? = null
  private var pendingUserResume = false
  private var voice: VoiceAnnouncer? = null
  private var tickJob: Job? = null
  @Volatile private var host: TrackingHost? = null

  fun addListener(l: TrackingListener) = listeners.add(l)
  fun removeListener(l: TrackingListener) = listeners.remove(l)

  // ---- service attachment ---------------------------------------------------------------

  fun attachHost(h: TrackingHost) { host = h }
  fun detachHost(h: TrackingHost) { if (host === h) host = null }

  /** Service is foreground and receiving locations (user start/resume). */
  fun onServiceReady() = scope.launch {
    try {
      ensureLoaded()
      when (engine.state) {
        SessionState.STARTING -> {
          apply(engine.onStarted(elapsed()))
          val cp = engine.checkpoint(elapsed(), wall())!!
          try {
            writeMutex.withLock { repository.createRun(cp, bootCount(), wall()) }
            runPersisted = true
          } catch (e: Exception) {
            Log.e(TAG, "createRun failed", e)
            apply(engine.discard())
            host?.stopTracking(false)
            serviceOutcome?.completeExceptionally(TrackingException(ErrorCode.PERSISTENCE_FAILED, "Could not save the new run.", e))
            return@launch
          }
        }
        SessionState.RECOVERING, SessionState.PAUSED -> if (pendingUserResume) apply(engine.resume(elapsed()))
        else -> Unit
      }
      pendingUserResume = false
      onTrackingLive()
      flush(force = true)
      serviceOutcome?.complete(Unit)
    } catch (e: Exception) {
      serviceOutcome?.completeExceptionally(e)
    }
  }

  /** Service could not go foreground or could not get location. */
  fun onServiceFailed(code: ErrorCode, message: String) = scope.launch {
    ensureLoaded()
    pendingUserResume = false
    if (engine.state == SessionState.STARTING) apply(engine.onStartFailed())
    else if (engine.state.isMoving) {
      apply(engine.interrupt(elapsed(), RecoveryNotice.PERMISSION_LOST))
      flush(force = true)
    }
    stopLive()
    emitError(code, message)
    serviceOutcome?.completeExceptionally(TrackingException(code, message))
  }

  /**
   * The system restarted the (sticky) service after process death. Resume automatically only
   * within the same boot, with permission, if the run was moving; otherwise leave it in
   * RECOVERING for the runner to resume or finish from the app.
   */
  fun onServiceRestarted() = scope.launch {
    ensureLoaded()
    val cp = recoveryCheckpoint
    val canAuto = engine.state == SessionState.RECOVERING && engine.recoveryNotice == RecoveryNotice.RECOVERED &&
      cp != null && cp.state.isMoving && hasFineLocation() && locationEnabled()
    if (canAuto && host?.startLocationUpdates() == true) {
      apply(engine.resumeAfterRecovery(cp!!, elapsed()))
      onTrackingLive()
      flush(force = true)
    } else {
      if (engine.state.isActive) {
        host?.stopTracking(showInterruptedNotice = true)
      } else {
        host?.stopTracking(false)
      }
    }
  }

  fun onLocation(sample: LocationSample) {
    scope.launch {
      apply(engine.onLocation(sample, elapsed()))
      maybeFlush()
      emitSnapshot(throttle = true)
    }
  }

  fun pauseFromNotification() { scope.launch { runCatching { pause() } } }
  fun resumeFromNotification() { scope.launch { runCatching { resume() } } }

  // ---- commands (called by the Expo module) -----------------------------------------------

  suspend fun snapshot(): Map<String, Any?> = onEngine {
    ensureLoaded()
    snapshotBody()
  }

  suspend fun start(settings: RunSettings): Map<String, Any?> = onEngine {
    ensureLoaded()
    if (engine.state.isActive) return@onEngine snapshotBody() // idempotent
    if (!hasFineLocation()) throw TrackingException(ErrorCode.PERMISSION_DENIED, "Precise location permission is needed to measure distance.")
    if (!locationEnabled()) throw TrackingException(ErrorCode.LOCATION_DISABLED, "Location services are turned off.")
    clearPending()
    runPersisted = false
    recoveryCheckpoint = null
    apply(engine.start(UUID.randomUUID().toString(), settings, elapsed(), wall()))
    startVoice(settings)
    try {
      awaitService(TrackingService.ACTION_START)
    } catch (e: Exception) {
      if (engine.state == SessionState.STARTING) apply(engine.onStartFailed())
      stopLive()
      throw e
    }
    snapshotBody()
  }

  suspend fun pause(): Map<String, Any?> = onEngine {
    ensureLoaded()
    guarded { apply(engine.pause(elapsed())) }
    flush(force = true)
    snapshotBody()
  }

  suspend fun resume(): Map<String, Any?> = onEngine {
    ensureLoaded()
    val needsService = host == null && (engine.state == SessionState.RECOVERING || engine.state == SessionState.PAUSED)
    if (needsService) {
      if (!hasFineLocation()) throw TrackingException(ErrorCode.PERMISSION_DENIED, "Location permission is needed to keep recording.")
      if (!locationEnabled()) throw TrackingException(ErrorCode.LOCATION_DISABLED, "Location services are turned off.")
      startVoice(engine.settings)
      pendingUserResume = true
      awaitService(TrackingService.ACTION_RESUME)
    } else {
      guarded { apply(engine.resume(elapsed())) }
      flush(force = true)
    }
    snapshotBody()
  }

  suspend fun finish(): String = onEngine {
    ensureLoaded()
    if (engine.state == SessionState.COMPLETED) return@onEngine engine.runId!!
    val runId = engine.runId ?: throw TrackingException(ErrorCode.INVALID_TRANSITION, "There is no run to finish.")
    guarded { apply(engine.beginFinish(elapsed(), wall())) }
    val write = drainPending(runId)
    try {
      writeMutex.withLock { repository.finishRun(write, engine.endedAtWallMs ?: wall(), wall()) }
    } catch (e: Exception) {
      Log.e(TAG, "finishRun failed", e)
      restorePending(write)
      apply(engine.finishFailed())
      flush(force = true)
      throw TrackingException(ErrorCode.PERSISTENCE_FAILED, "Could not save the finished run.", e)
    }
    apply(engine.completeFinish())
    recoveryCheckpoint = null
    stopLive()
    runId
  }

  suspend fun discardActive(): Map<String, Any?> = onEngine {
    ensureLoaded()
    val runId = engine.runId
    val wasPersisted = runPersisted
    guarded { apply(engine.discard()) }
    clearPending()
    runPersisted = false
    recoveryCheckpoint = null
    if (runId != null && wasPersisted) {
      try {
        writeMutex.withLock { repository.discardRun(runId) }
      } catch (e: Exception) {
        throw TrackingException(ErrorCode.PERSISTENCE_FAILED, "Could not discard the run.", e)
      }
    }
    stopLive()
    snapshotBody()
  }

  /** Preference changes apply to the active run's coaching toggles immediately. */
  suspend fun applyPreferenceToActiveRun(voiceEnabled: Boolean, milestones: Boolean, adaptive: Boolean) = onEngine {
    if (!engine.state.isActive) return@onEngine
    engine.updateSettings(engine.settings.copy(voiceEnabled = voiceEnabled, milestonesEnabled = milestones, adaptiveCoachingEnabled = adaptive))
    if (voiceEnabled && voice == null && host != null) voice = VoiceAnnouncer(appContext)
    flush(force = true)
  }

  // ---- environment ------------------------------------------------------------------------

  fun hasFineLocation(): Boolean =
    appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

  fun hasAnyLocation(): Boolean = hasFineLocation() ||
    appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

  fun notificationsAllowed(): Boolean {
    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 33 &&
      appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    return nm.areNotificationsEnabled()
  }

  fun locationEnabled(): Boolean {
    val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
    else runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
  }

  // ---- internals --------------------------------------------------------------------------

  private suspend fun <T> onEngine(block: suspend () -> T): T = withContext(dispatcher) {
    try {
      block()
    } catch (e: InvalidTransitionException) {
      throw TrackingException(ErrorCode.INVALID_TRANSITION, e.message ?: "Invalid transition", e)
    }
  }

  private inline fun guarded(block: () -> Unit) {
    try {
      block()
    } catch (e: InvalidTransitionException) {
      throw TrackingException(ErrorCode.INVALID_TRANSITION, e.message ?: "Invalid transition", e)
    }
  }

  private suspend fun awaitService(action: String) {
    val outcome = CompletableDeferred<Unit>()
    serviceOutcome = outcome
    try {
      val intent = Intent(appContext, TrackingService::class.java).setAction(action)
      if (Build.VERSION.SDK_INT >= 26) appContext.startForegroundService(intent) else appContext.startService(intent)
    } catch (e: Exception) {
      // ForegroundServiceStartNotAllowedException (API 31+) or SecurityException (API 34+).
      serviceOutcome = null
      throw TrackingException(ErrorCode.FGS_START_FAILED, "Android did not allow tracking to start. Open Fitora and try again.", e)
    }
    try {
      withTimeout(SERVICE_START_TIMEOUT_MS) { outcome.await() }
    } catch (e: TimeoutCancellationException) {
      throw TrackingException(ErrorCode.FGS_START_FAILED, "Tracking did not start in time.", e)
    } finally {
      if (serviceOutcome === outcome) serviceOutcome = null
    }
  }

  /** Loads the recovery record once per process. */
  private suspend fun ensureLoaded() {
    if (loaded) return
    loaded = true
    val row = try { repository.loadSession() } catch (e: Exception) {
      Log.e(TAG, "loadSession failed", e); null
    } ?: return
    val cp = row.toCheckpoint()
    if (cp == null || !repository.runExists(row.runId)) {
      repository.clearSession()
      return
    }
    val nowBoot = bootCount()
    val sameBoot = if (nowBoot != null && row.bootCount != null) nowBoot == row.bootCount else elapsed() >= row.checkpointElapsedMs
    val notice = when {
      !sameBoot -> RecoveryNotice.REBOOT_GAP
      !hasFineLocation() -> RecoveryNotice.PERMISSION_LOST
      else -> RecoveryNotice.RECOVERED
    }
    val restored = if (sameBoot) cp else cp.copy(anchor = null, anchorMovingMs = null, lastFixElapsedMs = null)
    apply(engine.restore(restored, notice, repository.lastSplit(cp.runId)))
    runPersisted = true
    recoveryCheckpoint = restored
    flush(force = true)
    Log.i(TAG, "Recovered run in state ${engine.state.wire} (${notice.wire})")
  }

  private fun apply(effects: List<EngineEffect>) {
    val runId = engine.runId
    for (effect in effects) when (effect) {
      is EngineEffect.StateChanged -> {
        flushNow = true
        emitSnapshot(throttle = false)
        notifyHost(force = true)
      }
      is EngineEffect.SampleProcessed -> if (runId != null) {
        val s = effect.sample
        pendingSamples += LocationSampleEntity(
          runId = runId, tsMs = s.wallTimeMs, elapsedRealtimeMs = s.elapsedMs, lat = s.lat, lng = s.lng,
          accuracyM = s.accuracyM, altitudeM = s.altitudeM, speedMps = s.speedMps,
          accepted = effect.accepted, rejectionReason = effect.rejection?.wire,
        )
      }
      is EngineEffect.SplitCompleted -> if (runId != null) {
        val sp = effect.split
        pendingSplits += SplitEntity(runId, sp.index, sp.distanceM, sp.durationMs, sp.paceSecPerKm, sp.quality.wire)
        flushNow = true
        emit { it.onSplit(mapOf("runId" to runId, "atMs" to wall(), "index" to sp.index, "durationMs" to sp.durationMs, "paceSecPerKm" to sp.paceSecPerKm)) }
      }
      is EngineEffect.Coaching -> if (runId != null) {
        val d = effect.decision
        var delivered = false
        var suppression = d.suppressionReason
        if (d.speak) {
          val text = CoachingMessages.render(d, engine.settings.units == Units.IMPERIAL)
          when (val r = voice?.speak(text) ?: VoiceAnnouncer.Result.Skipped(com.fitora.tracking.coaching.SuppressionReason.TTS_UNAVAILABLE)) {
            VoiceAnnouncer.Result.Spoken -> delivered = true
            is VoiceAnnouncer.Result.Skipped -> suppression = r.reason
          }
        }
        val now = wall()
        pendingEvents += CoachingEventEntity(
          id = UUID.randomUUID().toString(), runId = runId, tsMs = now, atMovingMs = d.atMovingMs, type = d.type.wire,
          reasonCode = d.reasonCode, confidence = d.confidence, messageKey = d.messageKey, delivered = delivered,
          suppressionReason = suppression,
        )
        flushNow = true
        emit {
          it.onCoaching(mapOf(
            "runId" to runId, "atMs" to now, "type" to d.type.wire, "reasonCode" to d.reasonCode,
            "messageKey" to d.messageKey, "delivered" to delivered, "suppressionReason" to suppression,
          ))
        }
      }
    }
  }

  private suspend fun maybeFlush() {
    if (flushNow || pendingSamples.size >= FLUSH_SAMPLES || elapsed() - lastFlushElapsed >= FLUSH_INTERVAL_MS) flush(force = false)
  }

  private suspend fun flush(force: Boolean) {
    val runId = engine.runId
    if (!runPersisted || runId == null || !engine.state.isActive || engine.state == SessionState.FINISHING) {
      if (!engine.state.isActive) clearPending()
      return
    }
    if (!force && !flushNow && pendingSamples.isEmpty()) return
    val write = drainPending(runId)
    try {
      writeMutex.withLock { repository.write(write, wall()) }
    } catch (e: Exception) {
      Log.e(TAG, "write failed", e)
      restorePending(write)
      if (elapsed() - lastPersistErrorEmit > 30_000) {
        lastPersistErrorEmit = elapsed()
        emitError(ErrorCode.PERSISTENCE_FAILED, "Fitora could not save recent run data. It will keep trying.")
      }
    }
  }

  private fun drainPending(runId: String): PendingWrite {
    val w = PendingWrite(
      runId = runId,
      samples = pendingSamples.toList(),
      splits = pendingSplits.toList(),
      coachingEvents = pendingEvents.toList(),
      checkpoint = engine.checkpoint(elapsed(), wall())!!,
      bootCount = bootCount(),
      lowQuality = engine.lowQuality(elapsed()),
      recoveryNotice = engine.recoveryNotice?.wire,
    )
    clearPending()
    lastFlushElapsed = elapsed()
    return w
  }

  private fun restorePending(w: PendingWrite) {
    if (engine.runId != w.runId) return
    pendingSamples.addAll(0, w.samples.takeLast(MAX_BUFFERED_SAMPLES))
    pendingSplits.addAll(0, w.splits)
    pendingEvents.addAll(0, w.coachingEvents)
  }

  private fun clearPending() {
    pendingSamples.clear()
    pendingSplits.clear()
    pendingEvents.clear()
    flushNow = false
  }

  private fun onTrackingLive() {
    if (voice == null && engine.settings.voiceEnabled) voice = VoiceAnnouncer(appContext)
    tickJob?.cancel()
    tickJob = scope.launch {
      while (isActive && engine.state.isActive && engine.state != SessionState.FINISHING) {
        delay(TICK_MS)
        apply(engine.tick(elapsed()))
        maybeFlush()
        emitSnapshot(throttle = true)
        notifyHost(force = false)
      }
    }
    notifyHost(force = true)
  }

  private fun stopLive() {
    tickJob?.cancel()
    tickJob = null
    voice?.shutdown()
    voice = null
    host?.stopTracking(false)
  }

  private fun startVoice(settings: RunSettings) {
    // Initialise early: TextToSpeech binds asynchronously and the first milestone may come soon.
    if (settings.voiceEnabled && voice == null) voice = VoiceAnnouncer(appContext)
  }

  private fun snapshotBody(): Map<String, Any?> = Contract.snapshot(engine.snapshot(elapsed(), wall()), wall())

  private fun emitSnapshot(throttle: Boolean) {
    val now = elapsed()
    if (throttle && now - lastSnapshotEmit < SNAPSHOT_MIN_INTERVAL_MS) return
    lastSnapshotEmit = now
    if (listeners.isEmpty()) return
    val body = snapshotBody()
    emit { it.onSnapshot(body) }
  }

  private fun notifyHost(force: Boolean) {
    val h = host ?: return
    val now = elapsed()
    if (!force && now - lastNotificationUpdate < NOTIFICATION_INTERVAL_MS) return
    lastNotificationUpdate = now
    h.updateNotification(engine.snapshot(now, wall()))
  }

  private fun emitError(code: ErrorCode, message: String) {
    val body = mapOf("runId" to engine.runId, "atMs" to wall(), "code" to code.name, "message" to message)
    emit { it.onTrackingError(body) }
  }

  private inline fun emit(block: (TrackingListener) -> Unit) {
    for (l in listeners) runCatching { block(l) }.onFailure { Log.w(TAG, "listener failed", it) }
  }

  private fun bootCount(): Int? =
    runCatching { Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1) }
      .getOrDefault(-1).takeIf { it >= 0 }

  private fun elapsed() = SystemClock.elapsedRealtime()
  private fun wall() = System.currentTimeMillis()

  companion object {
    private const val TAG = "FitoraTracking"
    private const val SERVICE_START_TIMEOUT_MS = 10_000L
    private const val TICK_MS = 1_000L
    private const val FLUSH_SAMPLES = 10
    private const val FLUSH_INTERVAL_MS = 5_000L
    private const val SNAPSHOT_MIN_INTERVAL_MS = 900L
    private const val NOTIFICATION_INTERVAL_MS = 5_000L
    private const val MAX_BUFFERED_SAMPLES = 20_000

    @Volatile private var instance: TrackingRuntime? = null

    fun get(context: Context): TrackingRuntime =
      instance ?: synchronized(this) { instance ?: TrackingRuntime(context).also { instance = it } }
  }
}
