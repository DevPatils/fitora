package com.fitora.tracking.core

/**
 * Emits each split exactly once. The crossing moment is linearly interpolated inside the
 * segment that crosses the boundary. [lastIndex] and [lastBoundaryMovingMs] are persisted so
 * recovery after process death never re-emits a split (the DB primary key is a second guard).
 */
class SplitTracker(
  val splitUnitM: Double,
  private val config: EngineConfig,
  var lastIndex: Int = 0,
  var lastBoundaryMovingMs: Long = 0,
  var degradedInCurrent: Boolean = false,
) {
  fun onSegment(prevDistanceM: Double, prevMovingMs: Long, newDistanceM: Double, newMovingMs: Long): List<SplitResult> {
    val out = mutableListOf<SplitResult>()
    while (newDistanceM >= (lastIndex + 1) * splitUnitM) {
      val boundary = (lastIndex + 1) * splitUnitM
      val span = newDistanceM - prevDistanceM
      val frac = if (span > 0) ((boundary - prevDistanceM) / span).coerceIn(0.0, 1.0) else 1.0
      val crossingMs = prevMovingMs + ((newMovingMs - prevMovingMs) * frac).toLong()
      val duration = (crossingMs - lastBoundaryMovingMs).coerceAtLeast(0)
      lastIndex += 1
      out += SplitResult(
        index = lastIndex,
        distanceM = splitUnitM,
        durationMs = duration,
        paceSecPerKm = paceSecPerKm(duration, splitUnitM),
        quality = if (degradedInCurrent) SplitQuality.LOW_CONFIDENCE else SplitQuality.VALID,
      )
      lastBoundaryMovingMs = crossingMs
      degradedInCurrent = false
    }
    return out
  }

  /** Final partial split at finish, or null if the remainder is too short to be meaningful. */
  fun finalPartial(totalDistanceM: Double, totalMovingMs: Long): SplitResult? {
    val remainder = totalDistanceM - lastIndex * splitUnitM
    if (remainder < config.minPartialSplitM) return null
    val duration = (totalMovingMs - lastBoundaryMovingMs).coerceAtLeast(0)
    return SplitResult(lastIndex + 1, remainder, duration, paceSecPerKm(duration, remainder), SplitQuality.PARTIAL)
  }

  companion object {
    fun paceSecPerKm(durationMs: Long, distanceM: Double): Double? =
      if (distanceM <= 0 || durationMs <= 0) null else (durationMs / 1000.0) / (distanceM / 1000.0)
  }
}
