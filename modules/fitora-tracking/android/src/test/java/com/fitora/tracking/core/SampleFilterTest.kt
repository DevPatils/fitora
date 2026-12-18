package com.fitora.tracking.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleFilterTest {
  private val filter = SampleFilter(EngineConfig())
  private val anchor = LocationSample(10_000, 0, 51.5, -0.12, 5.0)
  private fun north(m: Double, dtMs: Long, acc: Double? = 5.0) =
    LocationSample(anchor.elapsedMs + dtMs, dtMs, 51.5 + m / M_PER_DEG_LAT, -0.12, acc)

  private fun reason(d: SampleFilter.Decision) = (d as SampleFilter.Decision.Reject).reason

  @Test fun firstFixBecomesAnchor() {
    val d = filter.evaluate(anchor, null, anchor.elapsedMs)
    assertEquals(SampleFilter.Decision.Accept(0.0, newAnchor = true), d)
  }

  @Test fun acceptsPlausibleMovement() {
    val d = filter.evaluate(north(4.0, 1000), anchor, anchor.elapsedMs + 1000)
    assertTrue(d is SampleFilter.Decision.Accept)
    assertEquals(4.0, (d as SampleFilter.Decision.Accept).segmentM, 0.01)
  }

  @Test fun rejectsPoorAccuracyMissingAccuracyAndInvalidCoordinates() {
    assertEquals(RejectionReason.LOW_ACCURACY, reason(filter.evaluate(north(4.0, 1000, 31.0), anchor, 11_000)))
    assertEquals(RejectionReason.LOW_ACCURACY, reason(filter.evaluate(north(4.0, 1000, null), anchor, 11_000)))
    assertEquals(RejectionReason.INVALID, reason(filter.evaluate(LocationSample(11_000, 0, 0.0, 0.0, 5.0), anchor, 11_000)))
    assertEquals(RejectionReason.INVALID, reason(filter.evaluate(LocationSample(11_000, 0, Double.NaN, 1.0, 5.0), anchor, 11_000)))
  }

  @Test fun rejectsStaleAndOutOfOrderFixes() {
    assertEquals(RejectionReason.STALE, reason(filter.evaluate(north(4.0, 1000), anchor, 11_000 + 10_001)))
    assertEquals(RejectionReason.STALE, reason(filter.evaluate(north(4.0, 0), anchor, 10_000)))
  }

  @Test fun rejectsImplausibleSpeed() {
    // 13 m in 1 s > 12 m/s
    assertEquals(RejectionReason.IMPLAUSIBLE_SPEED, reason(filter.evaluate(north(13.0, 1000), anchor, 11_000)))
  }

  @Test fun plausibleStepComparesTwoFixesWithEachOther() {
    assertTrue(filter.plausibleStep(anchor, north(3.2, 1000)))
    assertTrue(filter.plausibleStep(anchor, north(0.0, 1000))) // standing still is plausible
    assertTrue(!filter.plausibleStep(anchor, north(13.0, 1000)))
    assertTrue(!filter.plausibleStep(north(3.2, 1000), anchor)) // out of order
  }

  @Test fun jitterThresholdScalesWithAccuracy() {
    // accuracy 5 → threshold 3 m; accuracy 20 → threshold 10 m
    assertEquals(RejectionReason.JITTER, reason(filter.evaluate(north(2.0, 1000), anchor, 11_000)))
    assertEquals(RejectionReason.JITTER, reason(filter.evaluate(north(8.0, 1000, 20.0), anchor, 11_000)))
    assertTrue(filter.evaluate(north(11.0, 1000, 20.0), anchor, 11_000) is SampleFilter.Decision.Accept)
  }

  @Test fun haversineMatchesKnownDistance() {
    // 1 degree of latitude on this sphere
    assertEquals(M_PER_DEG_LAT, Geo.distanceM(0.0, 10.0, 1.0, 10.0), 1e-6)
    // London → Paris ≈ 343.5 km
    assertEquals(343_500.0, Geo.distanceM(51.5074, -0.1278, 48.8566, 2.3522), 1_500.0)
  }
}
