package com.fitora.tracking.coaching

import com.fitora.tracking.core.ALL_ON
import com.fitora.tracking.core.SplitQuality
import com.fitora.tracking.core.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachingPolicyTest {
  /** Feeds 1 Hz points and evaluates drift every second; returns all decisions. */
  private class Feed(val policy: CoachingPolicy = CoachingPolicy(), val settings: CoachingSettings = ALL_ON) {
    var t = 0L
    var d = 0.0
    val decisions = mutableListOf<CoachingDecision>()
    fun run(seconds: Int, speed: Double, reliable: Boolean = true) {
      repeat(seconds) {
        t += 1000
        d += speed
        policy.onAcceptedPoint(t, d, reliable)
        policy.evaluateDrift(t, settings)?.let { decisions += it }
      }
    }
  }

  @Test fun steadyPaceIsSilent() {
    val f = Feed()
    f.run(40 * 60, 3.0)
    assertTrue(f.decisions.isEmpty())
  }

  @Test fun sustainedSlowdownTriggersExactlyOneExplainedIntervention() {
    val f = Feed()
    f.run(600, 3.0)
    f.run(300, 2.5)
    val d = f.decisions.single()
    assertEquals(CoachingType.PACE_DRIFT, d.type)
    assertEquals("PACE_SLOWER_THAN_RECENT", d.reasonCode)
    assertEquals("pace_drift.slower", d.messageKey)
    assertTrue(d.speak)
    assertNull(d.suppressionReason)
    assertTrue(d.confidence in 0.5..1.0)
    // condition first holds ~33 s into the slowdown and must persist 60 s
    assertTrue("fired at ${d.atMovingMs}", d.atMovingMs in 690_000L..700_000L)
  }

  @Test fun speedUpIsAlsoDetected() {
    val f = Feed()
    f.run(600, 2.5)
    f.run(300, 3.1)
    assertEquals("PACE_FASTER_THAN_RECENT", f.decisions.single().reasonCode)
  }

  @Test fun nothingBeforeWarmup() {
    val f = Feed()
    f.run(120, 3.0)
    f.run(300, 2.4)
    assertTrue(f.decisions.none { it.atMovingMs < 480_000 })
  }

  @Test fun briefSurgesBelowSustainWindowAreIgnored() {
    val f = Feed()
    f.run(600, 3.0)
    repeat(10) { f.run(40, 2.4); f.run(40, 3.0) }
    assertTrue(f.decisions.isEmpty())
  }

  @Test fun walkingOrStoppingIsNotCoached() {
    val f = Feed()
    f.run(600, 3.0)
    f.run(300, 1.2) // < 100 m per minute
    assertTrue(f.decisions.isEmpty())
  }

  @Test fun unreliableGpsInTheWindowSuppresses() {
    val f = Feed()
    f.run(600, 3.0)
    f.run(300, 2.5, reliable = false)
    assertTrue(f.decisions.isEmpty())
  }

  @Test fun cooldownAndPerRunCapAreRespected() {
    val f = Feed()
    f.run(600, 3.0)
    // alternate pace every 4 minutes for 90 minutes
    repeat(22) { i -> f.run(240, if (i % 2 == 0) 2.5 else 3.0) }
    val delivered = f.decisions.filter { it.speak }
    assertTrue(delivered.isNotEmpty())
    assertTrue(delivered.size <= 4)
    delivered.zipWithNext().forEach { (a, b) -> assertTrue(b.atMovingMs - a.atMovingMs >= 6 * 60_000) }
    // once capped, further episodes are recorded silently with a reason
    f.decisions.filter { !it.speak }.forEach { assertEquals(SuppressionReason.MAX_PER_RUN, it.suppressionReason) }
  }

  @Test fun disabledAdaptiveCoachingIsCompletelySilent() {
    val f = Feed(settings = ALL_ON.copy(adaptiveCoachingEnabled = false))
    f.run(600, 3.0)
    f.run(300, 2.5)
    assertTrue(f.decisions.isEmpty())
  }

  @Test fun voiceOffRecordsTheDecisionUnspoken() {
    val f = Feed(settings = ALL_ON.copy(voiceEnabled = false))
    f.run(600, 3.0)
    f.run(300, 2.5)
    val d = f.decisions.single()
    assertFalse(d.speak)
    assertEquals(SuppressionReason.VOICE_DISABLED, d.suppressionReason)
  }

  @Test fun driftWaitsUntilMilestoneQuietPeriodHasPassed() {
    val f = Feed()
    f.run(600, 3.0)
    f.run(80, 2.5)
    // condition is sustained from ~693 s; a milestone at 685 s blocks until 715 s
    f.policy.onSplit(SplitResult(2, 1000.0, 330_000, 330.0, SplitQuality.VALID), 685_000, ALL_ON)
    f.run(220, 2.5)
    val drift = f.decisions.single()
    assertTrue("fired at ${drift.atMovingMs}", drift.atMovingMs >= 715_000)
  }

  @Test fun milestoneDecisions() {
    val p = CoachingPolicy()
    val valid = SplitResult(3, 1000.0, 330_000, 330.0, SplitQuality.VALID)
    val m = p.onSplit(valid, 990_000, ALL_ON)!!
    assertEquals("milestone.split_pace", m.messageKey)
    assertEquals(330.0, m.paceSecPerKm!!, 0.0)
    assertEquals(1.0, m.confidence, 0.0)
    val low = p.onSplit(valid.copy(quality = SplitQuality.LOW_CONFIDENCE), 1_320_000, ALL_ON)!!
    assertEquals("milestone.distance_only", low.messageKey)
    assertNull(low.paceSecPerKm)
    assertNull(p.onSplit(valid, 1, ALL_ON.copy(milestonesEnabled = false)))
    val quiet = p.onSplit(valid, 2, ALL_ON.copy(voiceEnabled = false))!!
    assertFalse(quiet.speak)
    assertEquals(SuppressionReason.VOICE_DISABLED, quiet.suppressionReason)
  }

  @Test fun gpsAnnouncementsHaveCooldownAndRecoveredOnlyFollowsAnAnnouncedDegrade() {
    val p = CoachingPolicy()
    assertTrue(p.onGpsDegraded(100_000, ALL_ON).speak)
    assertTrue(p.onGpsRecovered(130_000, ALL_ON).speak)
    val second = p.onGpsDegraded(200_000, ALL_ON)
    assertFalse(second.speak)
    assertEquals(SuppressionReason.COOLDOWN, second.suppressionReason)
    val rec = p.onGpsRecovered(230_000, ALL_ON)
    assertFalse(rec.speak)
    assertEquals(SuppressionReason.NOT_ANNOUNCED, rec.suppressionReason)
    assertTrue(p.onGpsDegraded(100_000 + 5 * 60_000, ALL_ON).speak)
  }

  @Test fun stateSurvivesRestore() {
    val p = CoachingPolicy()
    p.restore(CoachingState(lastDriftMovingMs = 900_000, driftCount = 4))
    val f = Feed(policy = p)
    f.t = 1_000_000
    f.run(600, 3.0)
    f.run(300, 2.5)
    assertEquals(SuppressionReason.MAX_PER_RUN, f.decisions.single().suppressionReason)
  }
}
