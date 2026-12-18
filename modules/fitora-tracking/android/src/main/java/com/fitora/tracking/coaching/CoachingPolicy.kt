package com.fitora.tracking.coaching

import com.fitora.tracking.core.SplitQuality
import com.fitora.tracking.core.SplitResult
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.round

enum class CoachingType(val wire: String) {
  MILESTONE("milestone"),
  PACE_DRIFT("pace_drift"),
  GPS_DEGRADED("gps_degraded"),
  GPS_RECOVERED("gps_recovered"),
}

data class CoachingSettings(
  val voiceEnabled: Boolean,
  val milestonesEnabled: Boolean,
  val adaptiveCoachingEnabled: Boolean,
)

/**
 * A coaching decision. [speak] = the policy wants this announced; the service may still fail to
 * deliver (TTS unavailable, audio focus denied) and records that as the suppression reason.
 * Messages describe GPS-derived pace and distance only — never effort, fatigue or physiology.
 */
data class CoachingDecision(
  val type: CoachingType,
  val reasonCode: String,
  val confidence: Double,
  val messageKey: String,
  val atMovingMs: Long,
  val speak: Boolean,
  val suppressionReason: String?,
  val splitIndex: Int? = null,
  val paceSecPerKm: Double? = null,
)

/** Initial parameters from docs/PRD.md; calibrate with field data (bump ALGORITHM_VERSION). */
data class CoachingConfig(
  val driftWarmupMs: Long = 8 * 60_000L,
  val driftRecentMs: Long = 60_000L,
  val driftBaselineMs: Long = 4 * 60_000L,
  val driftThreshold: Double = 0.10,
  val driftSustainMs: Long = 60_000L,
  val driftCooldownMs: Long = 6 * 60_000L,
  val driftMaxPerRun: Int = 4,
  /** No drift message within this much moving time after a milestone announcement. */
  val milestoneQuietMs: Long = 30_000L,
  val minRecentSamples: Int = 10,
  val minBaselineSamples: Int = 40,
  /** Recent window must cover at least this distance; otherwise the runner is likely stopped/walking. */
  val minRecentDistanceM: Double = 100.0,
  val gpsAnnounceCooldownMs: Long = 5 * 60_000L,
)

/** Persisted in active_session so cooldowns and caps survive process death. */
data class CoachingState(
  val lastMilestoneMovingMs: Long? = null,
  val lastDriftMovingMs: Long? = null,
  val driftCount: Int = 0,
  val lastGpsAnnounceMovingMs: Long? = null,
)

object SuppressionReason {
  const val VOICE_DISABLED = "voice_disabled"
  const val MAX_PER_RUN = "max_per_run"
  const val COOLDOWN = "cooldown"
  const val NOT_ANNOUNCED = "degraded_not_announced"
  const val TTS_UNAVAILABLE = "tts_unavailable"
  const val AUDIO_FOCUS_DENIED = "audio_focus_denied"
}

/**
 * Deterministic, local coaching policy (ADR-007, .claude/rules/ai-engineering.md).
 * Every decision has a reason code and confidence; silence is the default.
 */
class CoachingPolicy(private val config: CoachingConfig = CoachingConfig()) {
  private data class Point(val movingMs: Long, val distanceM: Double)

  private val points = ArrayDeque<Point>()
  private var lastUnreliableMovingMs: Long? = null
  private var driftSinceMovingMs: Long? = null
  private var driftDirection = 0
  private var episodeReported = false
  private var degradedAnnounced = false

  var state = CoachingState()
    private set

  fun restore(state: CoachingState) {
    this.state = state
    points.clear()
    driftSinceMovingMs = null
    episodeReported = false
  }

  /** Called after a pause/resume or recovery: pace history across a gap is not comparable. */
  fun resetWindow() {
    points.clear()
    driftSinceMovingMs = null
    driftDirection = 0
    episodeReported = false
  }

  fun onAcceptedPoint(movingMs: Long, distanceM: Double, gpsReliable: Boolean) {
    points.addLast(Point(movingMs, distanceM))
    val horizon = config.driftRecentMs + config.driftBaselineMs + 10_000
    while (points.size > 1 && movingMs - points.first().movingMs > horizon) points.removeFirst()
    if (!gpsReliable) lastUnreliableMovingMs = movingMs
  }

  fun onGpsUnreliable(movingMs: Long) {
    lastUnreliableMovingMs = movingMs
  }

  fun onSplit(split: SplitResult, atMovingMs: Long, settings: CoachingSettings): CoachingDecision? {
    if (!settings.milestonesEnabled) return null
    val trusted = split.quality == SplitQuality.VALID
    state = state.copy(lastMilestoneMovingMs = atMovingMs)
    return CoachingDecision(
      type = CoachingType.MILESTONE,
      reasonCode = if (trusted) "SPLIT_COMPLETED" else "SPLIT_COMPLETED_LOW_GPS_CONFIDENCE",
      confidence = if (trusted) 1.0 else 0.5,
      // Do not read out a split pace we do not trust.
      messageKey = if (trusted) "milestone.split_pace" else "milestone.distance_only",
      atMovingMs = atMovingMs,
      speak = settings.voiceEnabled,
      suppressionReason = if (settings.voiceEnabled) null else SuppressionReason.VOICE_DISABLED,
      splitIndex = split.index,
      paceSecPerKm = if (trusted) split.paceSecPerKm else null,
    )
  }

  fun onGpsDegraded(atMovingMs: Long, settings: CoachingSettings): CoachingDecision {
    lastUnreliableMovingMs = atMovingMs
    val last = state.lastGpsAnnounceMovingMs
    val suppression = when {
      !settings.voiceEnabled -> SuppressionReason.VOICE_DISABLED
      last != null && atMovingMs - last < config.gpsAnnounceCooldownMs -> SuppressionReason.COOLDOWN
      else -> null
    }
    degradedAnnounced = suppression == null
    if (degradedAnnounced) state = state.copy(lastGpsAnnounceMovingMs = atMovingMs)
    return CoachingDecision(
      CoachingType.GPS_DEGRADED, "GPS_POOR_SUSTAINED", 1.0, "gps.degraded", atMovingMs,
      speak = suppression == null, suppressionReason = suppression,
    )
  }

  fun onGpsRecovered(atMovingMs: Long, settings: CoachingSettings): CoachingDecision {
    val suppression = when {
      !settings.voiceEnabled -> SuppressionReason.VOICE_DISABLED
      !degradedAnnounced -> SuppressionReason.NOT_ANNOUNCED
      else -> null
    }
    degradedAnnounced = false
    return CoachingDecision(
      CoachingType.GPS_RECOVERED, "GPS_RELIABLE_SUSTAINED", 1.0, "gps.recovered", atMovingMs,
      speak = suppression == null, suppressionReason = suppression,
    )
  }

  /**
   * Pace-drift check, called on a periodic tick while moving. Returns at most one decision per
   * drift episode. Cooldown and milestone proximity defer (no record); the per-run cap and
   * disabled voice are recorded once per episode so suppression can be evaluated.
   */
  fun evaluateDrift(nowMovingMs: Long, settings: CoachingSettings): CoachingDecision? {
    if (!settings.adaptiveCoachingEnabled) return null
    val m = measureDrift(nowMovingMs)
    if (m == null) {
      driftSinceMovingMs = null
      driftDirection = 0
      episodeReported = false
      return null
    }
    if (m.direction != driftDirection) {
      driftDirection = m.direction
      driftSinceMovingMs = nowMovingMs
      episodeReported = false
    }
    val since = driftSinceMovingMs ?: nowMovingMs.also { driftSinceMovingMs = it }
    if (episodeReported || nowMovingMs - since < config.driftSustainMs) return null

    val lastMilestone = state.lastMilestoneMovingMs
    if (lastMilestone != null && nowMovingMs - lastMilestone < config.milestoneQuietMs) return null
    val lastDrift = state.lastDriftMovingMs
    if (lastDrift != null && nowMovingMs - lastDrift < config.driftCooldownMs) return null

    episodeReported = true
    val slower = m.direction > 0
    val suppression = when {
      state.driftCount >= config.driftMaxPerRun -> SuppressionReason.MAX_PER_RUN
      !settings.voiceEnabled -> SuppressionReason.VOICE_DISABLED
      else -> null
    }
    if (suppression != SuppressionReason.MAX_PER_RUN) {
      state = state.copy(lastDriftMovingMs = nowMovingMs, driftCount = state.driftCount + 1)
    }
    return CoachingDecision(
      type = CoachingType.PACE_DRIFT,
      reasonCode = if (slower) "PACE_SLOWER_THAN_RECENT" else "PACE_FASTER_THAN_RECENT",
      confidence = m.confidence,
      messageKey = if (slower) "pace_drift.slower" else "pace_drift.faster",
      atMovingMs = nowMovingMs,
      speak = suppression == null,
      suppressionReason = suppression,
      paceSecPerKm = m.recentPaceSecPerKm,
    )
  }

  internal data class DriftMeasure(val direction: Int, val recentPaceSecPerKm: Double, val change: Double, val confidence: Double)

  /** Null when there is no qualifying drift (or not enough trustworthy evidence). */
  internal fun measureDrift(nowMovingMs: Long): DriftMeasure? {
    if (nowMovingMs < config.driftWarmupMs) return null
    val windowStart = nowMovingMs - config.driftRecentMs - config.driftBaselineMs
    val unreliable = lastUnreliableMovingMs
    if (unreliable != null && unreliable >= windowStart) return null
    val first = points.firstOrNull() ?: return null
    if (first.movingMs > windowStart + 5_000) return null // window not covered (e.g. after a pause)

    val recentStart = nowMovingMs - config.driftRecentMs
    val recentCount = points.count { it.movingMs > recentStart }
    val baselineCount = points.count { it.movingMs in (windowStart + 1)..recentStart }
    if (recentCount < config.minRecentSamples || baselineCount < config.minBaselineSamples) return null

    val dNow = distanceAt(nowMovingMs)
    val dRecent = distanceAt(recentStart)
    val dStart = distanceAt(windowStart)
    val recentDist = dNow - dRecent
    val baselineDist = dRecent - dStart
    if (recentDist < config.minRecentDistanceM || baselineDist <= 0) return null

    val recentPace = (config.driftRecentMs / 1000.0) / (recentDist / 1000.0)
    val baselinePace = (config.driftBaselineMs / 1000.0) / (baselineDist / 1000.0)
    val change = recentPace / baselinePace - 1.0
    if (abs(change) < config.driftThreshold) return null
    val confidence = round(
      min(1.0, recentCount / 30.0) * min(1.0, baselineCount / 120.0) * 100,
    ) / 100
    return DriftMeasure(if (change > 0) 1 else -1, recentPace, change, confidence)
  }

  /** Cumulative distance at moving time [t] (step function over accepted points). */
  private fun distanceAt(t: Long): Double {
    var d = points.first().distanceM
    for (p in points) {
      if (p.movingMs > t) break
      d = p.distanceM
    }
    return d
  }
}
