package com.fitora.tracking.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsQualityMonitorTest {
  @Test fun bandsFollowAccuracyAndFixAge() {
    val m = GpsQualityMonitor(EngineConfig())
    assertEquals(GpsQuality.SEARCHING, m.quality(0))
    m.onFix(1_000, 8.0); assertEquals(GpsQuality.GOOD, m.quality(1_000))
    m.onFix(2_000, 15.0); assertEquals(GpsQuality.FAIR, m.quality(2_000))
    m.onFix(3_000, 25.0); assertEquals(GpsQuality.POOR, m.quality(3_000))
    m.onFix(4_000, 5.0)
    assertEquals(GpsQuality.GOOD, m.quality(14_000))
    assertEquals(GpsQuality.POOR, m.quality(14_001)) // no fix for > 10 s
    assertEquals(GpsQuality.UNAVAILABLE, m.quality(34_001)) // no fix for > 30 s
  }

  @Test fun degradesOnlyAfterSustainedPoorQualityAndRecoversWithHysteresis() {
    val m = GpsQualityMonitor(EngineConfig())
    m.onFix(0, 5.0)
    assertNull(m.evaluate(0))
    // poor from t=1 s
    for (t in 1..14) { m.onFix(t * 1000L, 25.0); assertNull("t=$t", m.evaluate(t * 1000L)) }
    m.onFix(16_000, 25.0)
    assertEquals(GpsQualityMonitor.Change(true), m.evaluate(16_000))
    assertTrue(m.degraded)
    // a single good fix does not recover
    m.onFix(17_000, 5.0); assertNull(m.evaluate(17_000))
    m.onFix(18_000, 25.0); assertNull(m.evaluate(18_000))
    for (t in 19..28) { m.onFix(t * 1000L, 5.0); assertNull("t=$t", m.evaluate(t * 1000L)) }
    m.onFix(29_000, 5.0)
    assertEquals(GpsQualityMonitor.Change(false), m.evaluate(29_000))
    assertFalse(m.degraded)
  }

  @Test fun searchingIsNotDegraded() {
    val m = GpsQualityMonitor(EngineConfig())
    assertNull(m.evaluate(60_000))
  }
}
