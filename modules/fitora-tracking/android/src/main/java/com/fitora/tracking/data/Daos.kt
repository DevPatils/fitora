package com.fitora.tracking.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
interface RunDao {
  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertRun(run: RunEntity)
  @Upsert suspend fun upsertRun(run: RunEntity)
  @Query("SELECT * FROM runs WHERE id = :id") suspend fun run(id: String): RunEntity?

  @Query(
    "SELECT * FROM runs WHERE status = 'completed' AND (:before IS NULL OR started_at_ms < :before) " +
      "ORDER BY started_at_ms DESC LIMIT :limit",
  )
  suspend fun completedRuns(limit: Int, before: Long?): List<RunEntity>

  @Query("SELECT id FROM runs WHERE status = 'completed' AND sync_state = 'local_only'")
  suspend fun localOnlyCompletedIds(): List<String>

  @Query("UPDATE runs SET sync_state = :syncState, updated_at_ms = :nowMs WHERE id = :id")
  suspend fun setSyncState(id: String, syncState: String, nowMs: Long)

  @Insert suspend fun insertSamples(samples: List<LocationSampleEntity>)
  @Query("SELECT * FROM location_samples WHERE run_id = :runId AND accepted = 1 ORDER BY id")
  suspend fun acceptedSamples(runId: String): List<LocationSampleEntity>

  /** IGNORE + PK (run_id, split_index) = exactly-once split persistence. Returns -1 if it existed. */
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSplit(split: SplitEntity): Long
  @Query("SELECT * FROM splits WHERE run_id = :runId ORDER BY split_index") suspend fun splits(runId: String): List<SplitEntity>
  @Query("SELECT * FROM splits WHERE run_id = :runId ORDER BY split_index DESC LIMIT 1") suspend fun lastSplit(runId: String): SplitEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCoachingEvent(event: CoachingEventEntity): Long
  @Query("SELECT * FROM coaching_events WHERE run_id = :runId ORDER BY ts_ms") suspend fun coachingEvents(runId: String): List<CoachingEventEntity>

  // Explicit child deletes: deletion must not depend on PRAGMA foreign_keys being on.
  @Query("DELETE FROM location_samples WHERE run_id = :runId") suspend fun deleteSamples(runId: String): Int
  @Query("DELETE FROM splits WHERE run_id = :runId") suspend fun deleteSplits(runId: String): Int
  @Query("DELETE FROM coaching_events WHERE run_id = :runId") suspend fun deleteCoachingEvents(runId: String): Int
  @Query("DELETE FROM runs WHERE id = :runId") suspend fun deleteRun(runId: String): Int
  @Query("SELECT id, sync_state AS syncState FROM runs WHERE status = 'completed'") suspend fun completedSyncStates(): List<RunSyncState>
}

data class RunSyncState(val id: String, val syncState: String)

@Dao
interface SessionDao {
  @Upsert suspend fun save(session: ActiveSessionEntity)
  @Query("SELECT * FROM active_session WHERE id = 1") suspend fun load(): ActiveSessionEntity?
  @Query("DELETE FROM active_session") suspend fun clear()
}

@Dao
interface OutboxDao {
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun enqueue(item: SyncOutboxEntity): Long
  @Query("SELECT * FROM sync_outbox WHERE state = 'pending' AND next_attempt_at_ms <= :nowMs ORDER BY id LIMIT :limit")
  suspend fun due(limit: Int, nowMs: Long): List<SyncOutboxEntity>
  @Query("SELECT * FROM sync_outbox WHERE id = :id") suspend fun get(id: Long): SyncOutboxEntity?
  @Query("DELETE FROM sync_outbox WHERE id = :id") suspend fun delete(id: Long): Int
  @Query("DELETE FROM sync_outbox WHERE entity = 'run' AND entity_id = :runId AND op = 'upsert'") suspend fun deleteUpsertFor(runId: String): Int
  @Query("UPDATE sync_outbox SET attempts = attempts + 1, last_error = :error, next_attempt_at_ms = :nextAt, state = :state WHERE id = :id")
  suspend fun markFailed(id: Long, error: String, nextAt: Long, state: String): Int
}

@Dao
interface PreferencesDao {
  @Upsert suspend fun save(prefs: PreferencesEntity)
  @Query("SELECT * FROM preferences WHERE id = 1") suspend fun load(): PreferencesEntity?
}
