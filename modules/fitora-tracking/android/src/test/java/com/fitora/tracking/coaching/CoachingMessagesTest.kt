package com.fitora.tracking.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachingMessagesTest {
  private fun decision(key: String, index: Int? = 2, pace: Double? = 332.0) =
    CoachingDecision(CoachingType.MILESTONE, "R", 1.0, key, 0, speak = true, suppressionReason = null, splitIndex = index, paceSecPerKm = pace)

  private val keys = listOf("milestone.split_pace", "milestone.distance_only", "pace_drift.slower", "pace_drift.faster", "gps.degraded", "gps.recovered")

  @Test fun everyKeyRendersNonEmptyCopy() {
    for (k in keys) for (imperial in listOf(false, true)) {
      assertTrue("$k/$imperial", CoachingMessages.render(decision(k), imperial).isNotBlank())
    }
  }

  @Test fun copyNeverMakesPhysiologicalClaims() {
    val banned = listOf("heart", "tired", "fatigue", "effort", "breath", "hydrat", "oxygen", "exhaust", "recover your", "lactate", "zone")
    for (k in keys) for (imperial in listOf(false, true)) {
      val text = CoachingMessages.render(decision(k), imperial).lowercase()
      banned.forEach { assertFalse("'$text' contains '$it'", text.contains(it)) }
    }
  }

  @Test fun milestoneCopy() {
    assertEquals("2 kilometres. Split pace 5 minutes 32 per kilometre.", CoachingMessages.render(decision("milestone.split_pace"), false))
    assertEquals("1 mile. GPS was weak, so no split pace.", CoachingMessages.render(decision("milestone.distance_only", index = 1), true))
    assertEquals("8 minutes 54 per mile", CoachingMessages.spokenPace(332.0, imperial = true))
    assertEquals(null, CoachingMessages.spokenPace(Double.POSITIVE_INFINITY, imperial = false))
  }
}
