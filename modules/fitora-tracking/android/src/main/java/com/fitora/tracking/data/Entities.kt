package com.fitora.tracking.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Local schema v1 — docs/DATABASE_SCHEMA.md. Kotlin is the only writer (ADR-004). */
@Entity(tableName = "runs", indices = [Index(value = ["status", "started_at_ms"])])
data class RunEntity(
  @PrimaryKey val id: String,
  val status: String,
  @ColumnInfo(name = "started_at_ms") val startedAtMs: Long,
  @ColumnInfo(name = "ended_at_ms") val endedAtMs: Long?,
  @ColumnInfo(name = "distance_m") val distanceM: Double,
  @ColumnInfo(name = "moving_ms") val movingMs: Long,
  @ColumnInfo(name = "elapsed_ms") val elapsedMs: Long,
  @ColumnInfo(name = "avg_pace_s_per_km") val avgPaceSPerKm: Double?,
  @ColumnInfo(name = "split_unit_m") val splitUnitM: Double,
  val units: String,
  @ColumnInfo(name = "algorithm_version") val algorithmVersion: Int,
  @ColumnInfo(name = "low_quality") val lowQuality: Boolean,
  /** local_only | queued | synced | needs_attention */
  @ColumnInfo(name = "sync_state") val syncState: String,
  @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
  @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
  tableName = "location_samples",
  foreignKeys = [ForeignKey(entity = RunEntity::class, parentColumns = ["id"], childColumns = ["run_id"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["run_id", "id"])],
)
data class LocationSampleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "run_id") val runId: String,
  @ColumnInfo(name = "ts_ms") val tsMs: Long,
  @ColumnInfo(name = "elapsed_realtime_ms") val elapsedRealtimeMs: Long,
  val lat: Double,
  val lng: Double,
  @ColumnInfo(name = "accuracy_m") val accuracyM: Double?,
  @ColumnInfo(name = "altitude_m") val altitudeM: Double?,
  @ColumnInfo(name = "speed_mps") val speedMps: Double?,
  val accepted: Boolean,
  @ColumnInfo(name = "rejection_reason") val rejectionReason: String?,
)

@Entity(
  tableName = "splits",
  primaryKeys = ["run_id", "split_index"],
  foreignKeys = [ForeignKey(entity = RunEntity::class, parentColumns = ["id"], childColumns = ["run_id"], onDelete = ForeignKey.CASCADE)],
)
data class SplitEntity(
  @ColumnInfo(name = "run_id") val runId: String,
  @ColumnInfo(name = "split_index") val splitIndex: Int,
  @ColumnInfo(name = "distance_m") val distanceM: Double,
  @ColumnInfo(name = "duration_ms") val durationMs: Long,
  @ColumnInfo(name = "pace_s_per_km") val paceSPerKm: Double?,
  val quality: String,
)

@Entity(
  tableName = "coaching_events",
  foreignKeys = [ForeignKey(entity = RunEntity::class, parentColumns = ["id"], childColumns = ["run_id"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["run_id", "type", "reason_code", "at_moving_ms"], unique = true)],
)
data class CoachingEventEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "run_id") val runId: String,
  @ColumnInfo(name = "ts_ms") val tsMs: Long,
  @ColumnInfo(name = "at_moving_ms") val atMovingMs: Long,
  val type: String,
  @ColumnInfo(name = "reason_code") val reasonCode: String,
  val confidence: Double,
  @ColumnInfo(name = "message_key") val messageKey: String,
  val delivered: Boolean,
  @ColumnInfo(name = "suppression_reason") val suppressionReason: String?,
)

/** Single row (id = 1) describing the in-progress run. This row is how recovery works. */
@Entity(tableName = "active_session")
data class ActiveSessionEntity(
  @PrimaryKey val id: Int = 1,
  @ColumnInfo(name = "run_id") val runId: String,
  val state: String,
  @ColumnInfo(name = "started_at_ms") val startedAtMs: Long,
  val units: String,
  @ColumnInfo(name = "voice_enabled") val voiceEnabled: Boolean,
  @ColumnInfo(name = "milestones_enabled") val milestonesEnabled: Boolean,
  @ColumnInfo(name = "adaptive_coaching_enabled") val adaptiveCoachingEnabled: Boolean,
  @ColumnInfo(name = "moving_ms") val movingMs: Long,
  @ColumnInfo(name = "checkpoint_elapsed_ms") val checkpointElapsedMs: Long,
  @ColumnInfo(name = "checkpoint_wall_ms") val checkpointWallMs: Long,
  @ColumnInfo(name = "boot_count") val bootCount: Int?,
  @ColumnInfo(name = "distance_m") val distanceM: Double,
  @ColumnInfo(name = "anchor_lat") val anchorLat: Double?,
  @ColumnInfo(name = "anchor_lng") val anchorLng: Double?,
  @ColumnInfo(name = "anchor_elapsed_ms") val anchorElapsedMs: Long?,
  @ColumnInfo(name = "anchor_wall_ms") val anchorWallMs: Long?,
  @ColumnInfo(name = "anchor_accuracy_m") val anchorAccuracyM: Double?,
  @ColumnInfo(name = "anchor_moving_ms") val anchorMovingMs: Long?,
  @ColumnInfo(name = "last_split_index") val lastSplitIndex: Int,
  @ColumnInfo(name = "last_split_boundary_moving_ms") val lastSplitBoundaryMovingMs: Long,
  @ColumnInfo(name = "split_degraded") val splitDegraded: Boolean,
  @ColumnInfo(name = "degraded_ms") val degradedMs: Long,
  @ColumnInfo(name = "last_fix_elapsed_ms") val lastFixElapsedMs: Long?,
  @ColumnInfo(name = "last_accuracy_m") val lastAccuracyM: Double?,
  @ColumnInfo(name = "last_milestone_moving_ms") val lastMilestoneMovingMs: Long?,
  @ColumnInfo(name = "last_drift_moving_ms") val lastDriftMovingMs: Long?,
  @ColumnInfo(name = "drift_count") val driftCount: Int,
  @ColumnInfo(name = "last_gps_announce_moving_ms") val lastGpsAnnounceMovingMs: Long?,
  @ColumnInfo(name = "recovery_notice") val recoveryNotice: String?,
  @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
  tableName = "sync_outbox",
  indices = [Index(value = ["entity", "entity_id", "op"], unique = true), Index(value = ["state", "next_attempt_at_ms"])],
)
data class SyncOutboxEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val entity: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  val op: String,
  @ColumnInfo(name = "payload_version") val payloadVersion: Int,
  @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
  val attempts: Int,
  @ColumnInfo(name = "next_attempt_at_ms") val nextAttemptAtMs: Long,
  @ColumnInfo(name = "last_error") val lastError: String?,
  /** pending | parked */
  val state: String,
)

/** Single row (id = 1). Native owns preferences so the service can read them with JS suspended. */
@Entity(tableName = "preferences")
data class PreferencesEntity(
  @PrimaryKey val id: Int = 1,
  val units: String,
  @ColumnInfo(name = "voice_enabled") val voiceEnabled: Boolean,
  @ColumnInfo(name = "milestones_enabled") val milestonesEnabled: Boolean,
  @ColumnInfo(name = "adaptive_coaching_enabled") val adaptiveCoachingEnabled: Boolean,
  @ColumnInfo(name = "keep_screen_on") val keepScreenOn: Boolean,
  @ColumnInfo(name = "cloud_backup_enabled") val cloudBackupEnabled: Boolean,
  @ColumnInfo(name = "cloud_route_sync_enabled") val cloudRouteSyncEnabled: Boolean,
  @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
) {
  companion object {
    fun defaults(nowMs: Long) = PreferencesEntity(
      units = "metric", voiceEnabled = true, milestonesEnabled = true, adaptiveCoachingEnabled = true,
      keepScreenOn = false, cloudBackupEnabled = false, cloudRouteSyncEnabled = false, updatedAtMs = nowMs,
    )
  }
}
