package com.fitora.tracking.core

import com.fitora.tracking.coaching.CoachingDecision
import com.fitora.tracking.coaching.CoachingPolicy
import com.fitora.tracking.coaching.CoachingSettings
import com.fitora.tracking.coaching.CoachingState

enum class Units(val wire: String, val splitUnitM: Double) {
  METRIC("metric", 1000.0),
  IMPERIAL("imperial", 1609.344);

  companion object {
    fun fromWire(wire: String?): Units = if (wire == IMPERIAL.wire) IMPERIAL else METRIC
  }
}

enum class RecoveryNotice(val wire: String) {
  RECOVERED("recovered"),
  REBOOT_GAP("reboot_gap"),
  PERMISSION_LOST("permission_lost"),
}

data class RunSettings(
  val units: Units,
  val voiceEnabled: Boolean,
  val milestonesEnabled: Boolean,
  val adaptiveCoachingEnabled: Boolean,
) {
  val coaching: CoachingSettings get() = CoachingSettings(voiceEnabled, milestonesEnabled, adaptiveCoachingEnabled)
}

sealed interface EngineEffect {
  data class StateChanged(val from: SessionState, val to: SessionState) : EngineEffect
  data class SampleProcessed(val sample: LocationSample, val accepted: Boolean, val rejection: RejectionReason?) : EngineEffect
  data class SplitCompleted(val split: SplitResult) : EngineEffect
  data class Coaching(val decision: CoachingDecision) : EngineEffect
}

class InvalidTransitionException(val from: SessionState, val command: SessionCommand) :
  IllegalStateException("Cannot ${command.name.lowercase()} while ${from.wire}")

/** Everything needed to rebuild the engine after process death (mirrors active_session). */
data class Checkpoint(
  val runId: String,
  val state: SessionState,
  val startedAtWallMs: Long,
  val settings: RunSettings,
  val movingMs: Long,
  val checkpointElapsedMs: Long,
  val checkpointWallMs: Long,
  val distanceM: Double,
  val anchor: LocationSample?,
  val anchorMovingMs: Long?,
  val lastSplitIndex: Int,
  val lastSplitBoundaryMovingMs: Long,
  val splitDegraded: Boolean,
  val degradedMs: Long,
  val lastFixElapsedMs: Long?,
  val lastAccuracyM: Double?,
  val coaching: CoachingState,
)

data class EngineSnapshot(
  val state: SessionState,
  val runId: String?,
  val startedAtWallMs: Long?,
  val movingMs: Long,
  val elapsedMs: Long,
  val distanceM: Double,
  val currentPaceSecPerKm: Double?,
  val averagePaceSecPerKm: Double?,
  val gpsQuality: GpsQuality,
  val lastAccuracyM: Double?,
  val lastFixAgeMs: Long?,
  val splitsCompleted: Int,
  val lastSplit: SplitResult?,
  val splitUnitM: Double,
  val recoveryNotice: RecoveryNotice?,
)

/**
 * Pure, single-threaded tracking core. No Android types, no I/O, no wall-clock reads: every
 * input carries its own monotonic (`elapsedMs`) and wall (`wallMs`) time so the engine is fully
 * replayable in JVM tests. The service owns one instance and persists the returned effects.
 */
class TrackingEngine(
  private val config: EngineConfig = EngineConfig(),
  private val coaching: CoachingPolicy = CoachingPolicy(),
) {
  var state: SessionState = SessionState.IDLE
    private set
  var runId: String? = null
    private set
  var startedAtWallMs: Long? = null
    private set
  var endedAtWallMs: Long? = null
    private set
  var settings: RunSettings = RunSettings(Units.METRIC, voiceEnabled = true, milestonesEnabled = true, adaptiveCoachingEnabled = true)
    private set
  var distanceM: Double = 0.0
    private set
  var recoveryNotice: RecoveryNotice? = null
    private set
  var lastSplit: SplitResult? = null
    private set

  private var movingMsBase = 0L
  private var segmentStartElapsedMs: Long? = null
  private var anchor: LocationSample? = null
  private var anchorMovingMs: Long? = null
  private var degradedMs = 0L
  private var degradedSinceMovingMs: Long? = null
  /** Consecutive implausible-from-anchor fixes that are plausible from each other (not persisted). */
  private var outlierCandidate: LocationSample? = null
  private var outlierStreak = 0
  private val filter = SampleFilter(config)
  private val quality = GpsQualityMonitor(config)
  private val pace = PaceWindow(config)
  private var splits = SplitTracker(Units.METRIC.splitUnitM, config)

  val coachingState: CoachingState get() = coaching.state

  fun movingMs(nowElapsedMs: Long): Long =
    movingMsBase + (segmentStartElapsedMs?.let { (nowElapsedMs - it).coerceAtLeast(0) } ?: 0)

  fun degradedMs(nowElapsedMs: Long): Long =
    degradedMs + (degradedSinceMovingMs?.let { (movingMs(nowElapsedMs) - it).coerceAtLeast(0) } ?: 0)

  /** True when more than 25 % of moving time was spent with degraded GPS. */
  fun lowQuality(nowElapsedMs: Long): Boolean {
    val moving = movingMs(nowElapsedMs)
    return moving > 0 && degradedMs(nowElapsedMs) * 4 > moving
  }

  // ---- commands -------------------------------------------------------------------------

  fun start(runId: String, settings: RunSettings, nowElapsedMs: Long, nowWallMs: Long): List<EngineEffect> {
    val to = require(SessionCommand.START) ?: return emptyList()
    clearRun()
    this.runId = runId
    this.settings = settings
    this.startedAtWallMs = nowWallMs
    this.splits = SplitTracker(settings.units.splitUnitM, config)
    coaching.restore(CoachingState())
    quality.restore(null, null)
    return listOf(move(to))
  }

  /** The foreground service is up and location updates are requested. */
  fun onStarted(nowElapsedMs: Long): List<EngineEffect> {
    val to = require(SessionCommand.STARTED) ?: return emptyList()
    segmentStartElapsedMs = nowElapsedMs
    return listOf(move(to))
  }

  fun onStartFailed(): List<EngineEffect> {
    val to = require(SessionCommand.START_FAILED) ?: return emptyList()
    val effect = move(to)
    clearRun()
    return listOf(effect)
  }

  fun pause(nowElapsedMs: Long): List<EngineEffect> {
    val to = require(SessionCommand.PAUSE) ?: return emptyList()
    stopMoving(nowElapsedMs)
    return listOf(move(to))
  }

  fun resume(nowElapsedMs: Long): List<EngineEffect> {
    val from = state
    val to = require(SessionCommand.RESUME) ?: return emptyList()
    if (from == SessionState.RECOVERING) {
      recoveryNotice = null
      splits.degradedInCurrent = true // a gap inside this split: its pace is not trustworthy
    }
    segmentStartElapsedMs = nowElapsedMs
    anchor = null
    anchorMovingMs = null
    resetOutlierStreak()
    pace.clear()
    coaching.resetWindow()
    quality.resetHysteresis()
    return listOf(move(to))
  }

  /** Tracking stopped unexpectedly (permission revoked, FGS killed). Moving time freezes. */
  fun interrupt(nowElapsedMs: Long, notice: RecoveryNotice): List<EngineEffect> {
    val to = require(SessionCommand.INTERRUPT) ?: return emptyList()
    stopMoving(nowElapsedMs)
    recoveryNotice = notice
    return listOf(move(to))
  }

  /** Stops moving time and emits the final partial split. Persist, then call [completeFinish]. */
  fun beginFinish(nowElapsedMs: Long, nowWallMs: Long): List<EngineEffect> {
    val to = require(SessionCommand.FINISH) ?: return emptyList()
    stopMoving(nowElapsedMs)
    endedAtWallMs = nowWallMs
    val out = mutableListOf<EngineEffect>(move(to))
    splits.finalPartial(distanceM, movingMsBase)?.let {
      lastSplit = it
      out += EngineEffect.SplitCompleted(it)
    }
    return out
  }

  fun completeFinish(): List<EngineEffect> {
    val to = require(SessionCommand.FINISHED) ?: return emptyList()
    recoveryNotice = null
    return listOf(move(to))
  }

  fun finishFailed(): List<EngineEffect> {
    val to = require(SessionCommand.FINISH_FAILED) ?: return emptyList()
    endedAtWallMs = null
    return listOf(move(to))
  }

  fun discard(): List<EngineEffect> {
    val to = require(SessionCommand.DISCARD) ?: return emptyList()
    val effect = move(to)
    clearRun()
    return listOf(effect)
  }

  /** COMPLETED → IDLE once the UI has acknowledged the finished run. */
  fun reset(): List<EngineEffect> {
    val to = require(SessionCommand.RESET) ?: return emptyList()
    val effect = move(to)
    clearRun()
    return listOf(effect)
  }

  // ---- inputs ---------------------------------------------------------------------------

  fun onLocation(sample: LocationSample, nowElapsedMs: Long): List<EngineEffect> {
    val out = mutableListOf<EngineEffect>()
    if (!state.isActive || state == SessionState.FINISHING) return out
    if (Geo.isValidCoordinate(sample.lat, sample.lng) && sample.accuracyM != null) {
      quality.onFix(sample.elapsedMs, sample.accuracyM)
    }
    val segStart = segmentStartElapsedMs
    if (!state.isMoving || segStart == null) return out // paused/recovering: quality only, not recorded
    if (sample.elapsedMs < segStart) {
      out += EngineEffect.SampleProcessed(sample, false, RejectionReason.PAUSED)
      return out
    }

    when (val d = filter.evaluate(sample, anchor, nowElapsedMs)) {
      is SampleFilter.Decision.Reject ->
        if (d.reason == RejectionReason.IMPLAUSIBLE_SPEED && outlierStreakConfirmsReanchor(sample)) {
          // The stream agrees with itself, so the anchor was the outlier: restart the segment
          // here. The jump is not credited as distance.
          out += EngineEffect.SampleProcessed(sample, true, null)
          anchor = sample
          anchorMovingMs = movingMs(sample.elapsedMs)
          pace.clear()
          coaching.resetWindow()
        } else {
          out += EngineEffect.SampleProcessed(sample, false, d.reason)
        }
      is SampleFilter.Decision.Accept -> {
        resetOutlierStreak()
        val sampleMovingMs = movingMs(sample.elapsedMs)
        val prevDistance = distanceM
        val prevMoving = anchorMovingMs
        out += EngineEffect.SampleProcessed(sample, true, null)
        if (!d.newAnchor && prevMoving != null) {
          distanceM += d.segmentM
          if (state == SessionState.TRACKING_DEGRADED) splits.degradedInCurrent = true
          for (split in splits.onSegment(prevDistance, prevMoving, distanceM, sampleMovingMs)) {
            lastSplit = split
            out += EngineEffect.SplitCompleted(split)
            coaching.onSplit(split, sampleMovingMs, settings.coaching)?.let { out += EngineEffect.Coaching(it) }
          }
        }
        anchor = sample
        anchorMovingMs = sampleMovingMs
        pace.add(sampleMovingMs, distanceM)
        coaching.onAcceptedPoint(sampleMovingMs, distanceM, quality.quality(nowElapsedMs).reliable)
      }
    }
    out += evaluateQuality(nowElapsedMs)
    return out
  }

  /** Periodic tick (≈1 s) for no-fix timeouts and coaching evaluation. */
  fun tick(nowElapsedMs: Long): List<EngineEffect> {
    if (!state.isMoving) return emptyList()
    val out = evaluateQuality(nowElapsedMs).toMutableList()
    if (state == SessionState.RUNNING) {
      coaching.evaluateDrift(movingMs(nowElapsedMs), settings.coaching)?.let { out += EngineEffect.Coaching(it) }
    }
    return out
  }

  fun updateSettings(newSettings: RunSettings) {
    // Units and split length are fixed for the life of a run; only coaching toggles change.
    settings = newSettings.copy(units = settings.units)
  }

  // ---- read models ----------------------------------------------------------------------

  fun snapshot(nowElapsedMs: Long, nowWallMs: Long): EngineSnapshot {
    val moving = movingMs(nowElapsedMs)
    val started = startedAtWallMs
    val elapsed = when {
      started == null -> 0L
      endedAtWallMs != null -> endedAtWallMs!! - started
      else -> (nowWallMs - started).coerceAtLeast(0)
    }
    val lastFix = quality.lastFixElapsedMs
    return EngineSnapshot(
      state = state,
      runId = runId,
      startedAtWallMs = started,
      movingMs = moving,
      elapsedMs = elapsed,
      distanceM = distanceM,
      currentPaceSecPerKm = if (state.isMoving) pace.currentPaceSecPerKm(moving) else null,
      averagePaceSecPerKm = averagePace(moving, distanceM),
      gpsQuality = when (state) {
        SessionState.IDLE, SessionState.COMPLETED -> GpsQuality.UNKNOWN
        else -> quality.quality(nowElapsedMs)
      },
      lastAccuracyM = quality.lastAccuracyM,
      lastFixAgeMs = lastFix?.let { (nowElapsedMs - it).coerceAtLeast(0) },
      splitsCompleted = splits.lastIndex,
      lastSplit = lastSplit,
      splitUnitM = splits.splitUnitM,
      recoveryNotice = recoveryNotice,
    )
  }

  fun checkpoint(nowElapsedMs: Long, nowWallMs: Long): Checkpoint? {
    val id = runId ?: return null
    return Checkpoint(
      runId = id,
      state = state,
      startedAtWallMs = startedAtWallMs ?: nowWallMs,
      settings = settings,
      movingMs = movingMs(nowElapsedMs),
      checkpointElapsedMs = nowElapsedMs,
      checkpointWallMs = nowWallMs,
      distanceM = distanceM,
      anchor = anchor,
      anchorMovingMs = anchorMovingMs,
      lastSplitIndex = splits.lastIndex,
      lastSplitBoundaryMovingMs = splits.lastBoundaryMovingMs,
      splitDegraded = splits.degradedInCurrent,
      degradedMs = degradedMs(nowElapsedMs),
      lastFixElapsedMs = quality.lastFixElapsedMs,
      lastAccuracyM = quality.lastAccuracyM,
      coaching = coaching.state,
    )
  }

  /**
   * Rebuild after process death. The engine always lands in RECOVERING (moving time frozen at
   * the checkpoint) unless the checkpoint was PAUSED, which restores to PAUSED. The service then
   * decides whether it may resume automatically (see [resumeAfterRecovery]).
   */
  fun restore(cp: Checkpoint, notice: RecoveryNotice, lastSplit: SplitResult?): List<EngineEffect> {
    clearRun()
    runId = cp.runId
    startedAtWallMs = cp.startedAtWallMs
    settings = cp.settings
    movingMsBase = cp.movingMs
    distanceM = cp.distanceM
    anchor = cp.anchor
    anchorMovingMs = cp.anchorMovingMs
    splits = SplitTracker(cp.settings.units.splitUnitM, config, cp.lastSplitIndex, cp.lastSplitBoundaryMovingMs, cp.splitDegraded)
    this.lastSplit = lastSplit
    degradedMs = cp.degradedMs
    coaching.restore(cp.coaching)
    // Elapsed-realtime values from a previous boot are meaningless; drop the fix.
    quality.restore(if (notice == RecoveryNotice.REBOOT_GAP) null else cp.lastFixElapsedMs, cp.lastAccuracyM)
    state = SessionState.IDLE
    val out = mutableListOf<EngineEffect>()
    out += move(SessionState.RECOVERING)
    recoveryNotice = notice
    if (cp.state == SessionState.PAUSED) {
      out += move(SessionState.PAUSED)
      recoveryNotice = if (notice == RecoveryNotice.RECOVERED) null else notice
    }
    return out
  }

  /**
   * Same-boot automatic resume after the service was restarted and could start location again.
   * A short gap ([maxGapAsMovingMs]) is assumed to be running (time counted, distance bridged
   * by the straight line from the persisted anchor, split marked low confidence). Longer gaps
   * are treated like a pause.
   */
  fun resumeAfterRecovery(cp: Checkpoint, nowElapsedMs: Long, maxGapAsMovingMs: Long = 180_000): List<EngineEffect> {
    if (state != SessionState.RECOVERING || !cp.state.isMoving) return emptyList()
    val gap = nowElapsedMs - cp.checkpointElapsedMs
    val keepAnchor = anchor
    val keepAnchorMoving = anchorMovingMs
    val out = resume(nowElapsedMs)
    recoveryNotice = RecoveryNotice.RECOVERED
    if (gap in 0..maxGapAsMovingMs) {
      segmentStartElapsedMs = cp.checkpointElapsedMs
      anchor = keepAnchor
      anchorMovingMs = keepAnchorMoving
    }
    return out
  }

  // ---- internals ------------------------------------------------------------------------

  private fun evaluateQuality(nowElapsedMs: Long): List<EngineEffect> {
    val change = quality.evaluate(nowElapsedMs) ?: return emptyList()
    val moving = movingMs(nowElapsedMs)
    return if (change.degraded) {
      val to = SessionStateMachine.transition(state, SessionCommand.DEGRADE)
      if (to !is SessionStateMachine.Transition.To) return emptyList()
      degradedSinceMovingMs = moving
      splits.degradedInCurrent = true
      coaching.onGpsUnreliable(moving)
      listOf(move(to.state), EngineEffect.Coaching(coaching.onGpsDegraded(moving, settings.coaching)))
    } else {
      val to = SessionStateMachine.transition(state, SessionCommand.GPS_RECOVERED)
      if (to !is SessionStateMachine.Transition.To) return emptyList()
      closeDegraded(moving)
      listOf(move(to.state), EngineEffect.Coaching(coaching.onGpsRecovered(moving, settings.coaching)))
    }
  }

  private fun stopMoving(nowElapsedMs: Long) {
    val moving = movingMs(nowElapsedMs)
    closeDegraded(moving)
    movingMsBase = moving
    segmentStartElapsedMs = null
    anchor = null
    anchorMovingMs = null
    resetOutlierStreak()
    pace.clear()
    coaching.resetWindow()
  }

  /** Counts [sample] into the outlier streak; true once the streak is long enough to re-anchor. */
  private fun outlierStreakConfirmsReanchor(sample: LocationSample): Boolean {
    val previous = outlierCandidate
    outlierStreak = if (previous != null && filter.plausibleStep(previous, sample)) outlierStreak + 1 else 1
    outlierCandidate = sample
    if (outlierStreak < config.reanchorAfterConsistentFixes) return false
    resetOutlierStreak()
    return true
  }

  private fun resetOutlierStreak() {
    outlierCandidate = null
    outlierStreak = 0
  }

  private fun closeDegraded(movingNow: Long) {
    degradedSinceMovingMs?.let { degradedMs += (movingNow - it).coerceAtLeast(0) }
    degradedSinceMovingMs = null
  }

  /** Returns the target state, null for an idempotent no-op, or throws for an invalid command. */
  private fun require(command: SessionCommand): SessionState? =
    when (val t = SessionStateMachine.transition(state, command)) {
      is SessionStateMachine.Transition.To -> t.state
      SessionStateMachine.Transition.NoOp -> null
      SessionStateMachine.Transition.Invalid -> throw InvalidTransitionException(state, command)
    }

  private fun move(to: SessionState): EngineEffect.StateChanged {
    val from = state
    state = to
    return EngineEffect.StateChanged(from, to)
  }

  private fun clearRun() {
    runId = null
    startedAtWallMs = null
    endedAtWallMs = null
    distanceM = 0.0
    recoveryNotice = null
    lastSplit = null
    movingMsBase = 0
    segmentStartElapsedMs = null
    anchor = null
    anchorMovingMs = null
    resetOutlierStreak()
    degradedMs = 0
    degradedSinceMovingMs = null
    pace.clear()
    quality.resetHysteresis()
    splits = SplitTracker(settings.units.splitUnitM, config)
  }

  companion object {
    /** Average pace is suppressed below 100 m (docs/DATABASE_SCHEMA.md runs.avg_pace_s_per_km). */
    fun averagePace(movingMs: Long, distanceM: Double): Double? =
      if (distanceM < 100.0 || movingMs <= 0) null else (movingMs / 1000.0) / (distanceM / 1000.0)
  }
}
