package com.fitora.tracking.core

/** Rolling window of (moving time, cumulative distance) for current pace. */
class PaceWindow(private val config: EngineConfig) {
  private val points = ArrayDeque<Pair<Long, Double>>()

  fun add(movingMs: Long, distanceM: Double) {
    points.addLast(movingMs to distanceM)
    while (points.size > 1 && movingMs - points.first().first > config.paceWindowMs) points.removeFirst()
  }

  fun clear() = points.clear()

  /**
   * Seconds per km over the window, or null when evidence is insufficient. Points are only added
   * for distance-adding fixes, so a runner standing still (fixes rejected as jitter) or lost GPS
   * would otherwise freeze the last running pace: if the newest point is older than
   * [EngineConfig.paceStaleAfterMs] at [nowMovingMs], the pace is withheld.
   */
  fun currentPaceSecPerKm(nowMovingMs: Long): Double? {
    if (points.size < config.paceMinSamples) return null
    val (t0, d0) = points.first()
    val (t1, d1) = points.last()
    if (nowMovingMs - t1 > config.paceStaleAfterMs) return null
    val dd = d1 - d0
    val dt = t1 - t0
    if (dd < config.paceMinDistanceM || dt <= 0) return null
    return (dt / 1000.0) / (dd / 1000.0)
  }
}
