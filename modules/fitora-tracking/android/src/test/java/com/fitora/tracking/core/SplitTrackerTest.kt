package com.fitora.tracking.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTrackerTest {
  private val config = EngineConfig()

  @Test fun interpolatesCrossingTime() {
    val s = SplitTracker(1000.0, config)
    assertTrue(s.onSegment(0.0, 0, 990.0, 300_000).isEmpty())
    val out = s.onSegment(990.0, 300_000, 1010.0, 306_000)
    assertEquals(1, out.size)
    assertEquals(1, out[0].index)
    assertEquals(303_000, out[0].durationMs)
    assertEquals(303.0, out[0].paceSecPerKm!!, 1e-9)
    assertEquals(SplitQuality.VALID, out[0].quality)
  }

  @Test fun eachBoundaryIsEmittedExactlyOnceEvenWhenOneSegmentCrossesSeveral() {
    val s = SplitTracker(1000.0, config)
    val out = s.onSegment(0.0, 0, 2500.0, 750_000)
    assertEquals(listOf(1, 2), out.map { it.index })
    assertEquals(listOf(300_000L, 300_000L), out.map { it.durationMs })
    assertTrue(s.onSegment(2500.0, 750_000, 2600.0, 780_000).isEmpty())
    assertTrue(s.onSegment(2600.0, 780_000, 2600.0, 781_000).isEmpty())
  }

  @Test fun restoredTrackerDoesNotReEmitPersistedSplits() {
    val s = SplitTracker(1000.0, config, lastIndex = 1, lastBoundaryMovingMs = 300_000)
    assertTrue(s.onSegment(1100.0, 330_000, 1200.0, 360_000).isEmpty())
    assertEquals(listOf(2), s.onSegment(1990.0, 600_000, 2010.0, 606_000).map { it.index })
  }

  @Test fun degradedSegmentsMarkTheSplitLowConfidence() {
    val s = SplitTracker(1000.0, config)
    s.degradedInCurrent = true
    assertEquals(SplitQuality.LOW_CONFIDENCE, s.onSegment(0.0, 0, 1001.0, 300_000).single().quality)
    assertEquals(SplitQuality.VALID, s.onSegment(1001.0, 300_000, 2001.0, 600_000).single().quality)
  }

  @Test fun finalPartialSplitOnlyWhenMeaningful() {
    val s = SplitTracker(1000.0, config)
    s.onSegment(0.0, 0, 1030.0, 309_000)
    assertNull(s.finalPartial(1030.0, 309_000)) // 30 m remainder < 50 m
    val p = s.finalPartial(1500.0, 450_000)!!
    assertEquals(2, p.index)
    assertEquals(500.0, p.distanceM, 1e-9)
    assertEquals(SplitQuality.PARTIAL, p.quality)
  }

  @Test fun imperialSplitsAreMiles() {
    val s = SplitTracker(Units.IMPERIAL.splitUnitM, config)
    assertTrue(s.onSegment(0.0, 0, 1600.0, 480_000).isEmpty())
    assertEquals(1, s.onSegment(1600.0, 480_000, 1610.0, 483_000).size)
  }
}
