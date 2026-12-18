package com.fitora.tracking.contract

import com.fitora.tracking.core.EngineSnapshot
import com.fitora.tracking.core.GpsQuality
import com.fitora.tracking.core.SessionState

/**
 * Native contract v1 — mirrors modules/fitora-tracking/src/FitoraTracking.types.ts.
 * ContractTest asserts the wire values below against the TypeScript file.
 */
object Contract {
  const val VERSION = 1

  val sessionStates: List<String> = SessionState.entries.map { it.wire }
  val gpsQualities: List<String> = GpsQuality.entries.map { it.wire }
  val errorCodes: List<String> = ErrorCode.entries.map { it.name }

  val snapshotKeys = listOf(
    "contractVersion", "state", "runId", "startedAtMs", "movingMs", "elapsedMs", "distanceM",
    "currentPaceSecPerKm", "averagePaceSecPerKm", "gpsQuality", "lastAccuracyM", "lastFixAgeMs",
    "splitsCompleted", "lastSplit", "splitUnitM", "recoveryNotice", "updatedAtMs",
  )

  fun snapshot(s: EngineSnapshot, nowWallMs: Long): Map<String, Any?> = mapOf(
    "contractVersion" to VERSION,
    "state" to s.state.wire,
    "runId" to s.runId,
    "startedAtMs" to s.startedAtWallMs,
    "movingMs" to s.movingMs,
    "elapsedMs" to s.elapsedMs,
    "distanceM" to s.distanceM,
    "currentPaceSecPerKm" to s.currentPaceSecPerKm,
    "averagePaceSecPerKm" to s.averagePaceSecPerKm,
    "gpsQuality" to s.gpsQuality.wire,
    "lastAccuracyM" to s.lastAccuracyM,
    "lastFixAgeMs" to s.lastFixAgeMs,
    "splitsCompleted" to s.splitsCompleted,
    "lastSplit" to s.lastSplit?.let {
      mapOf("index" to it.index, "durationMs" to it.durationMs, "paceSecPerKm" to it.paceSecPerKm)
    },
    "splitUnitM" to s.splitUnitM,
    "recoveryNotice" to s.recoveryNotice?.wire,
    "updatedAtMs" to nowWallMs,
  )
}

enum class ErrorCode {
  PERMISSION_DENIED,
  LOCATION_DISABLED,
  PROVIDER_UNAVAILABLE,
  FGS_START_FAILED,
  PERSISTENCE_FAILED,
  INVALID_TRANSITION,
  NOT_FOUND,
  RECOVERABLE_INTERRUPTION,
}

/** Thrown across the module boundary; the Expo module maps it to a coded JS error. */
class TrackingException(val code: ErrorCode, message: String, cause: Throwable? = null) : Exception(message, cause)
