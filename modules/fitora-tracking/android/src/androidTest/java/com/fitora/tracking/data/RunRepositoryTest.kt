package com.fitora.tracking.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitora.tracking.coaching.CoachingState
import com.fitora.tracking.core.Checkpoint
import com.fitora.tracking.core.LocationSample
import com.fitora.tracking.core.RunSettings
import com.fitora.tracking.core.SessionState
import com.fitora.tracking.core.Units
import com.fitora.tracking.data.RunRepository.Companion.toCheckpoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Instrumented tests for the Kotlin-owned run database (ADR-004). They run against the real
 * Android SQLite driver with the production configuration (`FitoraDatabase.create`).
 */
@RunWith(AndroidJUnit4::class)
class RunRepositoryTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var dbName: String
  private lateinit var db: FitoraDatabase
  private lateinit var repo: RunRepository
  private val t0 = 1_766_000_000_000L
  private val runId = UUID.randomUUID().toString()

  @Before fun open() {
    dbName = "fitora-test-${UUID.randomUUID()}.db"
    db = FitoraDatabase.create(context, dbName)
    repo = RunRepository(db)
  }

  @After fun close() {
    db.close()
    context.deleteDatabase(dbName)
  }

  private fun checkpoint(state: SessionState = SessionState.RUNNING, distance: Double = 0.0, moving: Long = 0, splitIndex: Int = 0) = Checkpoint(
    runId = runId, state = state, startedAtWallMs = t0,
    settings = RunSettings(Units.METRIC, voiceEnabled = true, milestonesEnabled = true, adaptiveCoachingEnabled = true),
    movingMs = moving, checkpointElapsedMs = 9_000_000 + moving, checkpointWallMs = t0 + moving, distanceM = distance,
    anchor = LocationSample(9_000_000 + moving, t0 + moving, 51.5, -0.12, 5.0), anchorMovingMs = moving,
    lastSplitIndex = splitIndex, lastSplitBoundaryMovingMs = 0, splitDegraded = false, degradedMs = 0,
    lastFixElapsedMs = 9_000_000 + moving, lastAccuracyM = 5.0, coaching = CoachingState(lastMilestoneMovingMs = 300_000, driftCount = 1),
  )

  private fun sample(i: Int, accepted: Boolean = true) = LocationSampleEntity(
    runId = runId, tsMs = t0 + i * 1000L, elapsedRealtimeMs = 9_000_000L + i * 1000L, lat = 51.5 + i * 1e-5, lng = -0.12,
    accuracyM = 5.0, altitudeM = null, speedMps = 3.0, accepted = accepted, rejectionReason = if (accepted) null else "jitter",
  )

  private fun split(i: Int) = SplitEntity(runId, i, 1000.0, 300_000, 300.0, "valid")

  private fun event(atMoving: Long) = CoachingEventEntity(
    UUID.randomUUID().toString(), runId, t0 + atMoving, atMoving, "milestone", "SPLIT_COMPLETED", 1.0, "milestone.split_pace", true, null,
  )

  private fun write(cp: Checkpoint, samples: List<LocationSampleEntity>, splits: List<SplitEntity> = emptyList(), events: List<CoachingEventEntity> = emptyList()) =
    PendingWrite(runId, samples, splits, events, cp, bootCount = 7, lowQuality = false, recoveryNotice = null)

  @Test fun activeRunRoundTripsAndCheckpointRestores() = runBlocking {
    repo.createRun(checkpoint(), bootCount = 7, nowMs = t0)
    repo.write(write(checkpoint(distance = 1003.0, moving = 301_000, splitIndex = 1), (1..12).map { sample(it) } + sample(13, accepted = false), listOf(split(1)), listOf(event(300_000))), t0 + 301_000)

    val session = repo.loadSession()!!
    val cp = session.toCheckpoint()!!
    assertEquals(SessionState.RUNNING, cp.state)
    assertEquals(1003.0, cp.distanceM, 0.0)
    assertEquals(301_000, cp.movingMs)
    assertEquals(1, cp.lastSplitIndex)
    assertEquals(1, cp.coaching.driftCount)
    assertEquals(7, session.bootCount)
    assertNotNull(cp.anchor)

    val detail = repo.detail(runId)!!
    assertEquals("active", detail.run.status)
    assertEquals(12, detail.route.size) // only accepted fixes
    assertEquals(listOf(1), detail.splits.map { it.splitIndex })
    assertEquals(1, detail.coachingEvents.size)
    // Active runs are not listed in history
    assertTrue(repo.listCompleted(10, null).isEmpty())
  }

  @Test fun splitsAndEventsAreExactlyOnce() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    val e = event(300_000)
    repo.write(write(checkpoint(), emptyList(), listOf(split(1)), listOf(e)), t0)
    repo.write(write(checkpoint(), emptyList(), listOf(split(1), split(2)), listOf(e.copy(id = UUID.randomUUID().toString()))), t0)
    val d = repo.detail(runId)!!
    assertEquals(listOf(1, 2), d.splits.map { it.splitIndex })
    assertEquals(1, d.coachingEvents.size)
  }

  @Test fun finishWithoutBackupStaysLocal() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 5000.0, 1_500_000), (1..5).map { sample(it) }), endedAtMs = t0 + 1_600_000, nowMs = t0 + 1_600_000)
    val run = repo.detail(runId)!!.run
    assertEquals("completed", run.status)
    assertEquals(RunRepository.SYNC_LOCAL_ONLY, run.syncState)
    assertEquals(1_600_000, run.elapsedMs)
    assertEquals(300.0, run.avgPaceSPerKm!!, 1e-9)
    assertNull(repo.loadSession())
    assertTrue(repo.pendingSync(10, Long.MAX_VALUE).isEmpty())
    assertEquals(listOf(runId), repo.listCompleted(10, null).map { it.id })
  }

  @Test fun backupQueuesUploadAndSyncLifecycle() = runBlocking {
    repo.savePreferences(PreferencesEntity.defaults(t0).copy(cloudBackupEnabled = true), t0)
    repo.createRun(checkpoint(), 7, t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 5000.0, 1_500_000), emptyList()), t0 + 1_600_000, t0 + 1_600_000)
    assertEquals(RunRepository.SYNC_QUEUED, repo.detail(runId)!!.run.syncState)

    val due = repo.pendingSync(10, t0 + 1_600_000)
    assertEquals(1, due.size)
    assertEquals("upsert", due[0].item.op)
    assertEquals(runId, due[0].detail!!.run.id)

    repo.failSync(due[0].item.id, "network", nextAttemptAtMs = t0 + 2_000_000, park = false, nowMs = t0)
    assertTrue("not due before backoff", repo.pendingSync(10, t0 + 1_900_000).isEmpty())
    val retry = repo.pendingSync(10, t0 + 2_000_000).single()
    assertEquals(1, retry.item.attempts)

    repo.completeSync(retry.item.id, t0)
    assertEquals(RunRepository.SYNC_SYNCED, repo.detail(runId)!!.run.syncState)
    assertTrue(repo.pendingSync(10, Long.MAX_VALUE).isEmpty())
  }

  @Test fun parkedItemsMarkTheRunNeedsAttention() = runBlocking {
    repo.savePreferences(PreferencesEntity.defaults(t0).copy(cloudBackupEnabled = true), t0)
    repo.createRun(checkpoint(), 7, t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 100.0, 60_000), emptyList()), t0 + 60_000, t0 + 60_000)
    val item = repo.pendingSync(10, Long.MAX_VALUE).single()
    repo.failSync(item.item.id, "validation", Long.MAX_VALUE, park = true, nowMs = t0)
    assertEquals(RunRepository.SYNC_NEEDS_ATTENTION, repo.detail(runId)!!.run.syncState)
    assertTrue(repo.pendingSync(10, Long.MAX_VALUE).isEmpty())
  }

  @Test fun deletingASyncedRunRemovesChildrenAndQueuesCloudDelete() = runBlocking {
    repo.savePreferences(PreferencesEntity.defaults(t0).copy(cloudBackupEnabled = true), t0)
    repo.createRun(checkpoint(), 7, t0)
    repo.write(write(checkpoint(), (1..5).map { sample(it) }, listOf(split(1)), listOf(event(1))), t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 1000.0, 300_000), emptyList()), t0 + 300_000, t0 + 300_000)
    repo.completeSync(repo.pendingSync(10, Long.MAX_VALUE).single().item.id, t0)

    assertEquals(1, repo.deleteRun(runId, t0))
    assertNull(repo.detail(runId))
    assertTrue(db.runs().acceptedSamples(runId).isEmpty())
    assertTrue(db.runs().splits(runId).isEmpty())
    assertTrue(db.runs().coachingEvents(runId).isEmpty())
    val del = repo.pendingSync(10, Long.MAX_VALUE).single()
    assertEquals("delete", del.item.op)
    assertNull(del.detail)
  }

  @Test fun deletingALocalOnlyRunQueuesNothing() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 1000.0, 300_000), emptyList()), t0 + 300_000, t0 + 300_000)
    assertEquals(1, repo.deleteAllCompleted(t0))
    assertTrue(repo.pendingSync(10, Long.MAX_VALUE).isEmpty())
  }

  @Test fun enablingBackupQueuesExistingLocalRuns() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    repo.finishRun(write(checkpoint(SessionState.FINISHING, 1000.0, 300_000), emptyList()), t0 + 300_000, t0 + 300_000)
    assertTrue(repo.pendingSync(10, Long.MAX_VALUE).isEmpty())
    repo.savePreferences(repo.preferences(t0).copy(cloudBackupEnabled = true), t0)
    assertEquals(runId, repo.pendingSync(10, Long.MAX_VALUE).single().item.entityId)
    assertEquals(RunRepository.SYNC_QUEUED, repo.detail(runId)!!.run.syncState)
  }

  @Test fun discardRemovesEverything() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    repo.write(write(checkpoint(), (1..5).map { sample(it) }, listOf(split(1))), t0)
    repo.discardRun(runId)
    assertNull(repo.detail(runId))
    assertNull(repo.loadSession())
    assertTrue(db.runs().acceptedSamples(runId).isEmpty())
  }

  @Test fun dataSurvivesClosingAndReopeningTheDatabase() = runBlocking {
    repo.createRun(checkpoint(), 7, t0)
    repo.write(write(checkpoint(distance = 250.0, moving = 90_000), (1..20).map { sample(it) }), t0 + 90_000)
    db.close()

    db = FitoraDatabase.create(context, dbName)
    repo = RunRepository(db)
    val cp = repo.loadSession()!!.toCheckpoint()!!
    assertEquals(runId, cp.runId)
    assertEquals(250.0, cp.distanceM, 0.0)
    assertEquals(20, repo.detail(runId)!!.route.size)
  }

  @Test fun foreignKeysAreEnforced() = runBlocking {
    try {
      db.runs().insertSamples(listOf(sample(1).copy(runId = "no-such-run")))
      fail("insert of an orphan sample must fail with foreign keys on")
    } catch (e: Exception) {
      assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("FOREIGN KEY", ignoreCase = true))
    }
  }

  @Test fun preferencesDefaultThenPersist() = runBlocking {
    val d = repo.preferences(t0)
    assertEquals("metric", d.units)
    assertTrue(!d.cloudBackupEnabled && !d.cloudRouteSyncEnabled)
    repo.savePreferences(d.copy(units = "imperial", voiceEnabled = false), t0 + 1)
    val p = repo.preferences(t0 + 2)
    assertEquals("imperial", p.units)
    assertEquals(false, p.voiceEnabled)
  }
}
