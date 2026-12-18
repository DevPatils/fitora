package com.fitora.tracking.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.fitora.tracking.coaching.CoachingState
import com.fitora.tracking.core.Checkpoint
import com.fitora.tracking.core.EngineConfig
import com.fitora.tracking.core.LocationSample
import com.fitora.tracking.core.RouteSimplifier
import com.fitora.tracking.core.RunSettings
import com.fitora.tracking.core.SessionState
import com.fitora.tracking.core.SplitQuality
import com.fitora.tracking.core.SplitResult
import com.fitora.tracking.core.TrackingEngine
import com.fitora.tracking.core.Units

/** Writes captured at one instant on the engine thread; persisted as one transaction. */
data class PendingWrite(
  val runId: String,
  val samples: List<LocationSampleEntity>,
  val splits: List<SplitEntity>,
  val coachingEvents: List<CoachingEventEntity>,
  val checkpoint: Checkpoint,
  val bootCount: Int?,
  val lowQuality: Boolean,
  val recoveryNotice: String?,
)

data class RunDetailRecord(
  val run: RunEntity,
  val splits: List<SplitEntity>,
  val route: List<LocationSampleEntity>,
  val coachingEvents: List<CoachingEventEntity>,
)

data class OutboxRecord(val item: SyncOutboxEntity, val detail: RunDetailRecord?)

/**
 * All local persistence for runs, recovery and the sync outbox. Every multi-row change is a
 * single write transaction so a crash never leaves a run half-written (docs/DATABASE_SCHEMA.md).
 */
class RunRepository(private val db: FitoraDatabase) {
  private val runs get() = db.runs()
  private val session get() = db.session()
  private val outbox get() = db.outbox()
  private val prefs get() = db.preferences()

  /** First durable write of a run: the run row and the recovery record, together. */
  suspend fun createRun(cp: Checkpoint, bootCount: Int?, nowMs: Long) = db.withWriteTransaction {
    runs.insertRun(
      RunEntity(
        id = cp.runId, status = cp.state.runStatus, startedAtMs = cp.startedAtWallMs, endedAtMs = null,
        distanceM = 0.0, movingMs = 0, elapsedMs = 0, avgPaceSPerKm = null, splitUnitM = cp.settings.units.splitUnitM,
        units = cp.settings.units.wire, algorithmVersion = EngineConfig.ALGORITHM_VERSION, lowQuality = false,
        syncState = SYNC_LOCAL_ONLY, createdAtMs = nowMs, updatedAtMs = nowMs,
      ),
    )
    session.save(toSessionEntity(cp, bootCount, null, nowMs))
  }

  suspend fun write(w: PendingWrite, nowMs: Long) = db.withWriteTransaction {
    val run = runs.run(w.runId) ?: return@withWriteTransaction
    if (w.samples.isNotEmpty()) runs.insertSamples(w.samples)
    w.splits.forEach { runs.insertSplit(it) }
    w.coachingEvents.forEach { runs.insertCoachingEvent(it) }
    runs.upsertRun(updatedRun(run, w.checkpoint, w.lowQuality, nowMs, endedAtMs = null))
    session.save(toSessionEntity(w.checkpoint, w.bootCount, w.recoveryNotice, nowMs))
  }

  /**
   * Completes a run atomically: last buffered rows, final totals, recovery record removed, and
   * (only when cloud backup is on) an upsert outbox row. Network I/O never happens here.
   */
  suspend fun finishRun(w: PendingWrite, endedAtMs: Long, nowMs: Long) = db.withWriteTransaction {
    val run = runs.run(w.runId) ?: return@withWriteTransaction
    if (w.samples.isNotEmpty()) runs.insertSamples(w.samples)
    w.splits.forEach { runs.insertSplit(it) }
    w.coachingEvents.forEach { runs.insertCoachingEvent(it) }
    val backup = prefs.load()?.cloudBackupEnabled == true
    val finished = updatedRun(run, w.checkpoint, w.lowQuality, nowMs, endedAtMs).copy(
      status = "completed",
      elapsedMs = (endedAtMs - run.startedAtMs).coerceAtLeast(0),
      syncState = if (backup) SYNC_QUEUED else SYNC_LOCAL_ONLY,
    )
    runs.upsertRun(finished)
    if (backup) outbox.enqueue(upsertItem(w.runId, nowMs))
    session.clear()
  }

  /** Discarding an active run removes it entirely; it was never visible in history. */
  suspend fun discardRun(runId: String) = db.withWriteTransaction {
    deleteChildren(runId)
    runs.deleteRun(runId)
    session.clear()
  }

  suspend fun loadSession(): ActiveSessionEntity? = session.load()

  suspend fun runExists(runId: String): Boolean = runs.run(runId) != null

  suspend fun saveSession(cp: Checkpoint, bootCount: Int?, notice: String?, nowMs: Long) = db.withWriteTransaction {
    val run = runs.run(cp.runId) ?: return@withWriteTransaction
    runs.upsertRun(run.copy(status = cp.state.runStatus, updatedAtMs = nowMs))
    session.save(toSessionEntity(cp, bootCount, notice, nowMs))
  }

  /** Orphaned recovery record (run row missing) — clear it so startup cannot loop. */
  suspend fun clearSession() = session.clear()

  suspend fun lastSplit(runId: String): SplitResult? = runs.lastSplit(runId)?.toResult()

  // ---- reads for the UI -------------------------------------------------------------------

  suspend fun listCompleted(limit: Int, before: Long?): List<RunEntity> =
    runs.completedRuns(limit.coerceIn(1, 500), before)

  suspend fun detail(runId: String, maxRoutePoints: Int = 600): RunDetailRecord? =
    db.withReadTransaction { loadDetail(runId, maxRoutePoints) }

  /** Must be called inside a transaction. */
  private suspend fun loadDetail(runId: String, maxRoutePoints: Int): RunDetailRecord? {
    val run = runs.run(runId) ?: return null
    return RunDetailRecord(
      run = run,
      splits = runs.splits(runId),
      route = RouteSimplifier.stride(runs.acceptedSamples(runId), maxRoutePoints),
      coachingEvents = runs.coachingEvents(runId),
    )
  }

  /** Deletes a completed run locally; if it may exist in the cloud, queues a delete. */
  suspend fun deleteRun(runId: String, nowMs: Long): Int = db.withWriteTransaction {
    val run = runs.run(runId) ?: return@withWriteTransaction 0
    if (run.status != "completed") return@withWriteTransaction 0 // active runs use discardActive
    outbox.deleteUpsertFor(runId)
    if (run.syncState != SYNC_LOCAL_ONLY) outbox.enqueue(deleteItem(runId, nowMs))
    deleteChildren(runId)
    runs.deleteRun(runId)
  }

  suspend fun deleteAllCompleted(nowMs: Long): Int = db.withWriteTransaction {
    var count = 0
    for (r in runs.completedSyncStates()) {
      outbox.deleteUpsertFor(r.id)
      if (r.syncState != SYNC_LOCAL_ONLY) outbox.enqueue(deleteItem(r.id, nowMs))
      deleteChildren(r.id)
      count += runs.deleteRun(r.id)
    }
    count
  }

  // ---- preferences ------------------------------------------------------------------------

  suspend fun preferences(nowMs: Long): PreferencesEntity = prefs.load() ?: PreferencesEntity.defaults(nowMs)

  /** Saves preferences; turning cloud backup on queues every local-only completed run. */
  suspend fun savePreferences(next: PreferencesEntity, nowMs: Long): PreferencesEntity = db.withWriteTransaction {
    val before = prefs.load() ?: PreferencesEntity.defaults(nowMs)
    prefs.save(next)
    if (!before.cloudBackupEnabled && next.cloudBackupEnabled) {
      for (id in runs.localOnlyCompletedIds()) {
        outbox.enqueue(upsertItem(id, nowMs))
        runs.setSyncState(id, SYNC_QUEUED, nowMs)
      }
    }
    next
  }

  // ---- sync outbox ------------------------------------------------------------------------

  suspend fun pendingSync(limit: Int, nowMs: Long): List<OutboxRecord> = db.withReadTransaction {
    outbox.due(limit.coerceIn(1, 50), nowMs).map { item ->
      OutboxRecord(item, if (item.op == OP_UPSERT) loadDetail(item.entityId, maxRoutePoints = 2000) else null)
    }
  }

  suspend fun completeSync(id: Long, nowMs: Long) = db.withWriteTransaction {
    val item = outbox.get(id) ?: return@withWriteTransaction
    outbox.delete(id)
    if (item.op == OP_UPSERT) runs.setSyncState(item.entityId, SYNC_SYNCED, nowMs)
  }

  suspend fun failSync(id: Long, errorCode: String, nextAttemptAtMs: Long, park: Boolean, nowMs: Long) = db.withWriteTransaction {
    val item = outbox.get(id) ?: return@withWriteTransaction
    outbox.markFailed(id, errorCode.take(64), nextAttemptAtMs, if (park) "parked" else "pending")
    if (park && item.op == OP_UPSERT) runs.setSyncState(item.entityId, SYNC_NEEDS_ATTENTION, nowMs)
  }

  // ---- helpers ----------------------------------------------------------------------------

  private suspend fun deleteChildren(runId: String) {
    runs.deleteSamples(runId)
    runs.deleteSplits(runId)
    runs.deleteCoachingEvents(runId)
  }

  private fun updatedRun(run: RunEntity, cp: Checkpoint, lowQuality: Boolean, nowMs: Long, endedAtMs: Long?) = run.copy(
    status = cp.state.runStatus,
    endedAtMs = endedAtMs,
    distanceM = cp.distanceM,
    movingMs = cp.movingMs,
    elapsedMs = (cp.checkpointWallMs - run.startedAtMs).coerceAtLeast(0),
    avgPaceSPerKm = TrackingEngine.averagePace(cp.movingMs, cp.distanceM),
    lowQuality = lowQuality,
    updatedAtMs = nowMs,
  )

  private fun upsertItem(runId: String, nowMs: Long) = SyncOutboxEntity(
    entity = "run", entityId = runId, op = OP_UPSERT, payloadVersion = PAYLOAD_VERSION,
    createdAtMs = nowMs, attempts = 0, nextAttemptAtMs = nowMs, lastError = null, state = "pending",
  )

  private fun deleteItem(runId: String, nowMs: Long) = upsertItem(runId, nowMs).copy(op = OP_DELETE)

  companion object {
    const val SYNC_LOCAL_ONLY = "local_only"
    const val SYNC_QUEUED = "queued"
    const val SYNC_SYNCED = "synced"
    const val SYNC_NEEDS_ATTENTION = "needs_attention"
    const val OP_UPSERT = "upsert"
    const val OP_DELETE = "delete"
    const val PAYLOAD_VERSION = 1

    fun toSessionEntity(cp: Checkpoint, bootCount: Int?, notice: String?, nowMs: Long) = ActiveSessionEntity(
      runId = cp.runId,
      state = cp.state.wire,
      startedAtMs = cp.startedAtWallMs,
      units = cp.settings.units.wire,
      voiceEnabled = cp.settings.voiceEnabled,
      milestonesEnabled = cp.settings.milestonesEnabled,
      adaptiveCoachingEnabled = cp.settings.adaptiveCoachingEnabled,
      movingMs = cp.movingMs,
      checkpointElapsedMs = cp.checkpointElapsedMs,
      checkpointWallMs = cp.checkpointWallMs,
      bootCount = bootCount,
      distanceM = cp.distanceM,
      anchorLat = cp.anchor?.lat,
      anchorLng = cp.anchor?.lng,
      anchorElapsedMs = cp.anchor?.elapsedMs,
      anchorWallMs = cp.anchor?.wallTimeMs,
      anchorAccuracyM = cp.anchor?.accuracyM,
      anchorMovingMs = cp.anchorMovingMs,
      lastSplitIndex = cp.lastSplitIndex,
      lastSplitBoundaryMovingMs = cp.lastSplitBoundaryMovingMs,
      splitDegraded = cp.splitDegraded,
      degradedMs = cp.degradedMs,
      lastFixElapsedMs = cp.lastFixElapsedMs,
      lastAccuracyM = cp.lastAccuracyM,
      lastMilestoneMovingMs = cp.coaching.lastMilestoneMovingMs,
      lastDriftMovingMs = cp.coaching.lastDriftMovingMs,
      driftCount = cp.coaching.driftCount,
      lastGpsAnnounceMovingMs = cp.coaching.lastGpsAnnounceMovingMs,
      recoveryNotice = notice,
      updatedAtMs = nowMs,
    )

    fun ActiveSessionEntity.toCheckpoint(): Checkpoint? {
      val st = SessionState.fromWire(state) ?: return null
      val anchor = if (anchorLat != null && anchorLng != null && anchorElapsedMs != null) {
        LocationSample(anchorElapsedMs, anchorWallMs ?: checkpointWallMs, anchorLat, anchorLng, anchorAccuracyM)
      } else null
      return Checkpoint(
        runId = runId,
        state = st,
        startedAtWallMs = startedAtMs,
        settings = RunSettings(Units.fromWire(units), voiceEnabled, milestonesEnabled, adaptiveCoachingEnabled),
        movingMs = movingMs,
        checkpointElapsedMs = checkpointElapsedMs,
        checkpointWallMs = checkpointWallMs,
        distanceM = distanceM,
        anchor = anchor,
        anchorMovingMs = anchorMovingMs,
        lastSplitIndex = lastSplitIndex,
        lastSplitBoundaryMovingMs = lastSplitBoundaryMovingMs,
        splitDegraded = splitDegraded,
        degradedMs = degradedMs,
        lastFixElapsedMs = lastFixElapsedMs,
        lastAccuracyM = lastAccuracyM,
        coaching = CoachingState(lastMilestoneMovingMs, lastDriftMovingMs, driftCount, lastGpsAnnounceMovingMs),
      )
    }

    fun SplitEntity.toResult() = SplitResult(
      splitIndex, distanceM, durationMs, paceSPerKm,
      SplitQuality.entries.firstOrNull { it.wire == quality } ?: SplitQuality.VALID,
    )
  }
}
