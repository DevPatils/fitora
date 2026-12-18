package com.fitora.tracking.core

/** One location fix. `elapsedMs` is SystemClock.elapsedRealtime-based (monotonic since boot). */
data class LocationSample(
  val elapsedMs: Long,
  val wallTimeMs: Long,
  val lat: Double,
  val lng: Double,
  val accuracyM: Double?,
  val altitudeM: Double? = null,
  val speedMps: Double? = null,
)

enum class RejectionReason(val wire: String) {
  INVALID("invalid"),
  LOW_ACCURACY("low_accuracy"),
  STALE("stale"),
  IMPLAUSIBLE_SPEED("implausible_speed"),
  JITTER("jitter"),
  PAUSED("paused"),
}

enum class GpsQuality(val wire: String) {
  UNKNOWN("unknown"),
  SEARCHING("searching"),
  GOOD("good"),
  FAIR("fair"),
  POOR("poor"),
  UNAVAILABLE("unavailable");

  val reliable: Boolean get() = this == GOOD || this == FAIR
}

enum class SplitQuality(val wire: String) { VALID("valid"), PARTIAL("partial"), LOW_CONFIDENCE("low_confidence") }

data class SplitResult(
  val index: Int,
  val distanceM: Double,
  val durationMs: Long,
  val paceSecPerKm: Double?,
  val quality: SplitQuality,
)

/**
 * Initial algorithm parameters (PRD "Initial algorithm parameters"; calibrate in field tests).
 * Bump [ALGORITHM_VERSION] whenever a value or rule changes, so stored runs stay explainable.
 */
data class EngineConfig(
  val maxAccuracyM: Double = 30.0,
  val maxSampleAgeMs: Long = 10_000,
  val maxSpeedMps: Double = 12.0,
  val minJitterM: Double = 3.0,
  val jitterAccuracyFactor: Double = 0.5,
  val goodAccuracyM: Double = 10.0,
  val fairAccuracyM: Double = 20.0,
  val poorAfterNoFixMs: Long = 10_000,
  val unavailableAfterNoFixMs: Long = 30_000,
  val degradeAfterMs: Long = 15_000,
  val recoverAfterMs: Long = 10_000,
  val paceWindowMs: Long = 30_000,
  val paceMinSamples: Int = 4,
  val paceMinDistanceM: Double = 25.0,
  /** Current pace is withheld when no distance-adding fix arrived for this long (runner stopped, or GPS quiet). */
  val paceStaleAfterMs: Long = 8_000,
  /**
   * After this many consecutive fixes that are implausible from the anchor but plausible from each
   * other, the anchor is the outlier (e.g. a stale first fix): re-anchor without crediting the jump.
   */
  val reanchorAfterConsistentFixes: Int = 5,
  val minPartialSplitM: Double = 50.0,
) {
  companion object {
    /**
     * 1 = initial M3 engine. 2 (2026-12-18) = re-anchoring after consistent implausible fixes and
     * stale current-pace suppression.
     */
    const val ALGORITHM_VERSION = 2
  }
}
