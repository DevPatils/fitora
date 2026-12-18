package com.fitora.tracking.core

/**
 * Classifies GPS quality from the latest fix and its age, and applies hysteresis for the
 * `tracking_degraded` state so brief dropouts do not flap the UI or the coaching policy.
 */
class GpsQualityMonitor(private val config: EngineConfig) {
  var lastFixElapsedMs: Long? = null
    private set
  var lastAccuracyM: Double? = null
    private set
  var degraded = false
    private set
  private var badSinceMs: Long? = null
  private var goodSinceMs: Long? = null

  data class Change(val degraded: Boolean)

  fun onFix(elapsedMs: Long, accuracyM: Double?) {
    lastFixElapsedMs = elapsedMs
    lastAccuracyM = accuracyM
  }

  fun quality(nowElapsedMs: Long): GpsQuality {
    val fix = lastFixElapsedMs ?: return GpsQuality.SEARCHING
    val age = nowElapsedMs - fix
    if (age > config.unavailableAfterNoFixMs) return GpsQuality.UNAVAILABLE
    if (age > config.poorAfterNoFixMs) return GpsQuality.POOR
    val acc = lastAccuracyM ?: return GpsQuality.POOR
    return when {
      acc <= config.goodAccuracyM -> GpsQuality.GOOD
      acc <= config.fairAccuracyM -> GpsQuality.FAIR
      else -> GpsQuality.POOR
    }
  }

  /** Call on every fix and on a periodic tick. Returns a change when `degraded` flips. */
  fun evaluate(nowElapsedMs: Long): Change? {
    if (lastFixElapsedMs == null) return null // still searching: not "degraded"
    val reliable = quality(nowElapsedMs).reliable
    if (reliable) {
      badSinceMs = null
      if (goodSinceMs == null) goodSinceMs = nowElapsedMs
      if (degraded && nowElapsedMs - goodSinceMs!! >= config.recoverAfterMs) {
        degraded = false
        return Change(false)
      }
    } else {
      goodSinceMs = null
      if (badSinceMs == null) badSinceMs = nowElapsedMs
      if (!degraded && nowElapsedMs - badSinceMs!! >= config.degradeAfterMs) {
        degraded = true
        return Change(true)
      }
    }
    return null
  }

  /** After pause/resume the hysteresis restarts; the last fix is kept for display. */
  fun resetHysteresis() {
    badSinceMs = null
    goodSinceMs = null
    degraded = false
  }

  fun restore(lastFixElapsedMs: Long?, lastAccuracyM: Double?) {
    this.lastFixElapsedMs = lastFixElapsedMs
    this.lastAccuracyM = lastAccuracyM
  }
}
