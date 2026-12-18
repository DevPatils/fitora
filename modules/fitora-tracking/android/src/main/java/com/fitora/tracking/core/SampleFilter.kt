package com.fitora.tracking.core

/**
 * Decides whether a fix contributes distance. Stateless apart from the anchor (last accepted
 * point), which the engine owns and persists.
 */
class SampleFilter(private val config: EngineConfig) {
  sealed interface Decision {
    /** Accepted; [segmentM] is the distance from the anchor (0 for a new anchor). */
    data class Accept(val segmentM: Double, val newAnchor: Boolean) : Decision
    data class Reject(val reason: RejectionReason) : Decision
  }

  fun evaluate(sample: LocationSample, anchor: LocationSample?, nowElapsedMs: Long): Decision {
    if (!Geo.isValidCoordinate(sample.lat, sample.lng)) return Decision.Reject(RejectionReason.INVALID)
    val acc = sample.accuracyM
    if (acc == null || !acc.isFinite() || acc <= 0 || acc > config.maxAccuracyM) return Decision.Reject(RejectionReason.LOW_ACCURACY)
    if (nowElapsedMs - sample.elapsedMs > config.maxSampleAgeMs) return Decision.Reject(RejectionReason.STALE)
    if (anchor == null) return Decision.Accept(0.0, newAnchor = true)
    if (sample.elapsedMs <= anchor.elapsedMs) return Decision.Reject(RejectionReason.STALE)

    val d = Geo.distanceM(anchor.lat, anchor.lng, sample.lat, sample.lng)
    val dtS = (sample.elapsedMs - anchor.elapsedMs) / 1000.0
    if (d / dtS > config.maxSpeedMps) return Decision.Reject(RejectionReason.IMPLAUSIBLE_SPEED)
    val jitter = maxOf(config.minJitterM, config.jitterAccuracyFactor * acc)
    if (d < jitter) return Decision.Reject(RejectionReason.JITTER)
    return Decision.Accept(d, newAnchor = false)
  }

  /** True when going from [from] to [to] is physically possible (time moves forward, speed within limit). */
  fun plausibleStep(from: LocationSample, to: LocationSample): Boolean {
    if (to.elapsedMs <= from.elapsedMs) return false
    val dtS = (to.elapsedMs - from.elapsedMs) / 1000.0
    return Geo.distanceM(from.lat, from.lng, to.lat, to.lng) / dtS <= config.maxSpeedMps
  }
}
