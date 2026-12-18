package com.fitora.tracking.core

import com.fitora.tracking.coaching.CoachingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEngineTest {
  @Test fun steadyRunProducesExpectedDistanceSplitsAndPace() {
    val sim = Sim()
    sim.start()
    sim.run(700, 3.2)
    val e = sim.engine
    // first fix is the anchor, so 699 segments of 3.2 m
    assertEquals(699 * 3.2, e.distanceM, 0.01)
    val splits = sim.splits()
    assertEquals(listOf(1, 2), splits.map { it.index })
    assertEquals(313_500.0, splits[0].durationMs.toDouble(), 1.0)
    assertEquals(312_500.0, splits[1].durationMs.toDouble(), 1.0)
    assertTrue(splits.all { it.quality == SplitQuality.VALID })
    val snap = e.snapshot(sim.elapsed, sim.wall)
    assertEquals(SessionState.RUNNING, snap.state)
    assertEquals(700_000, snap.movingMs)
    assertEquals(1000.0 / 3.2, snap.currentPaceSecPerKm!!, 1.0)
    assertEquals(GpsQuality.GOOD, snap.gpsQuality)
    assertEquals(2, snap.splitsCompleted)
    // one milestone decision per split, spoken
    val milestones = sim.coaching().filter { it.type == CoachingType.MILESTONE }
    assertEquals(listOf(1, 2), milestones.map { it.splitIndex })
    assertTrue(milestones.all { it.speak })
  }

  @Test fun pauseExcludesTimeAndDistanceMovedWhilePaused() {
    val sim = Sim()
    sim.start()
    sim.run(100, 3.2)
    sim.effects += sim.engine.pause(sim.elapsed)
    assertNull(sim.engine.snapshot(sim.elapsed, sim.wall).currentPaceSecPerKm)
    sim.run(60, 3.2) // runner walks on while paused
    assertEquals(SessionState.PAUSED, sim.engine.state)
    sim.effects += sim.engine.resume(sim.elapsed)
    sim.run(100, 3.2)
    assertEquals(2 * 99 * 3.2, sim.engine.distanceM, 0.01)
    assertEquals(200_000, sim.engine.movingMs(sim.elapsed))
    // paused fixes are not recorded as samples
    val samples = sim.effects.filterIsInstance<EngineEffect.SampleProcessed>()
    assertEquals(200, samples.size)
  }

  @Test fun commandsAreIdempotentAndInvalidOnesThrow() {
    val e = TrackingEngine()
    assertThrows(InvalidTransitionException::class.java) { e.pause(0) }
    e.start("r", DEFAULT_SETTINGS, 0, 0)
    e.onStarted(0)
    assertTrue(e.start("other", DEFAULT_SETTINGS, 0, 0).isEmpty())
    assertEquals("r", e.runId)
    e.pause(1000)
    assertTrue(e.pause(2000).isEmpty())
    assertEquals(1000, e.movingMs(5000))
  }

  @Test fun sustainedPoorGpsDegradesThenRecovers() {
    val sim = Sim()
    sim.start()
    sim.run(60, 3.2)
    sim.run(20, 3.2, accuracyM = 25.0)
    assertEquals(SessionState.TRACKING_DEGRADED, sim.engine.state)
    sim.run(12, 3.2)
    assertEquals(SessionState.RUNNING, sim.engine.state)
    assertEquals(listOf(SessionState.STARTING, SessionState.RUNNING, SessionState.TRACKING_DEGRADED, SessionState.RUNNING), sim.states())
    val gps = sim.coaching().map { it.type }
    assertEquals(listOf(CoachingType.GPS_DEGRADED, CoachingType.GPS_RECOVERED), gps)
    // degraded ≈ 15 s of 92 s → not a low-quality run
    assertFalse(sim.engine.lowQuality(sim.elapsed))
  }

  @Test fun lostFixesDegradeTheSessionViaTicks() {
    val sim = Sim()
    sim.start()
    sim.run(30, 3.2)
    sim.run(30, 3.2, emitFixes = false) // tunnel: no fixes at all
    assertEquals(SessionState.TRACKING_DEGRADED, sim.engine.state)
    assertEquals(GpsQuality.UNAVAILABLE, sim.engine.snapshot(sim.elapsed + 1000, sim.wall).gpsQuality)
  }

  @Test fun splitDuringDegradedGpsIsLowConfidenceAndNotReadOutWithPace() {
    val sim = Sim()
    sim.start()
    sim.run(250, 3.2)
    sim.run(100, 3.2, accuracyM = 25.0)
    val split = sim.splits().single()
    assertEquals(SplitQuality.LOW_CONFIDENCE, split.quality)
    val milestone = sim.coaching().single { it.type == CoachingType.MILESTONE }
    assertEquals("milestone.distance_only", milestone.messageKey)
    assertNull(milestone.paceSecPerKm)
  }

  @Test fun finishEmitsFinalPartialSplitAndFreezesTotals() {
    val sim = Sim()
    sim.start()
    sim.run(400, 3.2)
    val fin = sim.engine.beginFinish(sim.elapsed, sim.wall)
    val partial = fin.filterIsInstance<EngineEffect.SplitCompleted>().single().split
    assertEquals(2, partial.index)
    assertEquals(SplitQuality.PARTIAL, partial.quality)
    assertEquals(399 * 3.2 - 1000.0, partial.distanceM, 0.01)
    sim.engine.completeFinish()
    val snap = sim.engine.snapshot(sim.elapsed + 60_000, sim.wall + 60_000)
    assertEquals(SessionState.COMPLETED, snap.state)
    assertEquals(400_000, snap.movingMs)
    assertEquals(400_000, snap.elapsedMs)
    assertEquals(GpsQuality.UNKNOWN, snap.gpsQuality)
  }

  @Test fun finishFailureReturnsToPausedSoTheRunnerCanRetry() {
    val sim = Sim()
    sim.start()
    sim.run(10, 3.2)
    sim.engine.beginFinish(sim.elapsed, sim.wall)
    sim.engine.finishFailed()
    assertEquals(SessionState.PAUSED, sim.engine.state)
    sim.engine.beginFinish(sim.elapsed, sim.wall)
    sim.engine.completeFinish()
    assertEquals(SessionState.COMPLETED, sim.engine.state)
  }

  @Test fun recoveryAfterProcessDeathNeverDuplicatesSplitsAndBridgesShortGaps() {
    val sim = Sim()
    sim.start()
    sim.run(400, 3.2)
    val cp = sim.engine.checkpoint(sim.elapsed, sim.wall)!!
    val lastSplit = sim.splits().last()

    // process dies; runner keeps running for 30 s; a fresh engine restores the checkpoint
    sim.gap(30, 3.2)
    val restored = Sim(TrackingEngine()).also { it.elapsed = sim.elapsed; it.wall = sim.wall; it.distance = sim.distance }
    restored.effects += restored.engine.restore(cp, RecoveryNotice.RECOVERED, lastSplit)
    assertEquals(SessionState.RECOVERING, restored.engine.state)
    assertEquals(1, restored.engine.snapshot(restored.elapsed, restored.wall).splitsCompleted)
    restored.effects += restored.engine.resumeAfterRecovery(cp, restored.elapsed)
    assertEquals(SessionState.RUNNING, restored.engine.state)
    assertEquals(RecoveryNotice.RECOVERED, restored.engine.recoveryNotice)
    assertEquals(430_000, restored.engine.movingMs(restored.elapsed))

    restored.run(300, 3.2)
    val splits = restored.splits()
    assertEquals(listOf(2), splits.map { it.index })
    assertEquals(SplitQuality.LOW_CONFIDENCE, splits.single().quality)
    // the 30 s gap is bridged by a straight line from the persisted anchor
    assertEquals(sim.distance + 300 * 3.2 - 3.2, restored.engine.distanceM, 0.5)
  }

  @Test fun longGapAfterRecoveryIsTreatedAsAPause() {
    val sim = Sim()
    sim.start()
    sim.run(100, 3.2)
    val cp = sim.engine.checkpoint(sim.elapsed, sim.wall)!!
    sim.gap(600, 3.2)
    val e = TrackingEngine()
    e.restore(cp, RecoveryNotice.RECOVERED, null)
    e.resumeAfterRecovery(cp, sim.elapsed)
    assertEquals(100_000, e.movingMs(sim.elapsed))
  }

  @Test fun pausedCheckpointRestoresToPausedAndRebootKeepsNotice() {
    val sim = Sim()
    sim.start()
    sim.run(50, 3.2)
    sim.engine.pause(sim.elapsed)
    val cp = sim.engine.checkpoint(sim.elapsed, sim.wall)!!
    val e = TrackingEngine()
    e.restore(cp, RecoveryNotice.RECOVERED, null)
    assertEquals(SessionState.PAUSED, e.state)
    assertNull(e.recoveryNotice)
    val r = TrackingEngine()
    r.restore(cp.copy(state = SessionState.RUNNING), RecoveryNotice.REBOOT_GAP, null)
    assertEquals(SessionState.RECOVERING, r.state)
    assertEquals(RecoveryNotice.REBOOT_GAP, r.recoveryNotice)
    // reboot: moving time is frozen at the checkpoint even as time passes
    assertEquals(cp.movingMs, r.movingMs(sim.elapsed + 3_600_000))
  }

  @Test fun discardClearsTheRun() {
    val sim = Sim()
    sim.start()
    sim.run(20, 3.2)
    sim.engine.discard()
    val snap = sim.engine.snapshot(sim.elapsed, sim.wall)
    assertEquals(SessionState.IDLE, snap.state)
    assertNull(snap.runId)
    assertEquals(0.0, snap.distanceM, 0.0)
  }

  @Test fun averagePaceIsSuppressedBelow100Metres() {
    assertNull(TrackingEngine.averagePace(60_000, 99.0))
    assertEquals(300.0, TrackingEngine.averagePace(300_000, 1000.0)!!, 1e-9)
  }

  @Test fun replayIsDeterministic() {
    fun once(): List<String> {
      val sim = Sim()
      sim.start()
      sim.run(300, 3.0)
      sim.run(30, 3.0, accuracyM = 26.0)
      sim.run(700, 2.4)
      return sim.effects.map { it.toString() }
    }
    assertEquals(once(), once())
  }

  // ---- found on the emulator 2026-12-18 (see docs/DECISIONS.md, ADR-003 addendum 2) ----------

  private fun Sim.at(lat: Double, lng: Double): List<EngineEffect> {
    elapsed += 1000
    wall += 1000
    return engine.onLocation(LocationSample(elapsed, wall, lat, lng, 5.0), elapsed).also { effects += it }
  }

  private val reanchorAfter = EngineConfig().reanchorAfterConsistentFixes

  @Test fun aWrongFirstFixDoesNotPoisonTheWholeRun() {
    // The first fix arrived 8,600 km away with ±5 m accuracy; before the fix every true fix after
    // it was rejected as implausible speed and the run stayed at 0 km.
    val sim = Sim()
    sim.start()
    sim.at(37.422, -122.084)
    sim.run(300, 3.2)
    // The jump is never credited: distance counts from the fix that confirmed the new anchor.
    assertEquals((300 - reanchorAfter) * 3.2, sim.engine.distanceM, 0.01)
    val rejected = sim.effects.filterIsInstance<EngineEffect.SampleProcessed>().count { it.rejection == RejectionReason.IMPLAUSIBLE_SPEED }
    assertEquals(reanchorAfter - 1, rejected)
    assertEquals(1000.0 / 3.2, sim.engine.snapshot(sim.elapsed, sim.wall).currentPaceSecPerKm!!, 1.0)
  }

  @Test fun aShortConsistentBurstOfOutliersIsStillRejected() {
    val sim = Sim()
    sim.start()
    sim.run(60, 3.2)
    val before = sim.engine.distanceM
    repeat(reanchorAfter - 1) {
      sim.distance += 3.2
      sim.at(51.5 + sim.distance / M_PER_DEG_LAT, -0.1128) // ~500 m east, moving with the runner
    }
    assertEquals(before, sim.engine.distanceM, 0.0)
    sim.run(60, 3.2)
    // Back on track: the gap is bridged from the last trusted anchor.
    assertEquals(before + (reanchorAfter - 1 + 60) * 3.2, sim.engine.distanceM, 0.01)
  }

  @Test fun scatteredOutliersNeverMoveTheAnchor() {
    val sim = Sim()
    sim.start()
    sim.run(60, 3.2)
    val before = sim.engine.distanceM
    repeat(20) { i ->
      sim.distance += 3.2
      sim.at(51.5 + sim.distance / M_PER_DEG_LAT + if (i % 2 == 0) 0.01 else -0.01, -0.12)
    }
    assertEquals(before, sim.engine.distanceM, 0.0)
    sim.run(60, 3.2)
    assertEquals(before + 80 * 3.2, sim.engine.distanceM, 0.01)
  }

  @Test fun currentPaceClearsWhenTheRunnerStopsWithoutPausing() {
    val sim = Sim()
    sim.start()
    fun pace() = sim.engine.snapshot(sim.elapsed, sim.wall).currentPaceSecPerKm
    sim.run(60, 3.2)
    assertEquals(1000.0 / 3.2, pace()!!, 1.0)
    // Standing at a crossing: fixes keep coming but are rejected as jitter.
    sim.run(5, 0.0)
    assertNotNull("a brief stop keeps the last pace", pace())
    sim.run(10, 0.0)
    assertNull("a longer stop must not show the old running pace", pace())
    sim.run(40, 3.2)
    assertEquals(1000.0 / 3.2, pace()!!, 1.0)
    // Same when GPS goes quiet without a pause.
    sim.run(15, 3.2, emitFixes = false)
    assertNull(pace())
  }
}
