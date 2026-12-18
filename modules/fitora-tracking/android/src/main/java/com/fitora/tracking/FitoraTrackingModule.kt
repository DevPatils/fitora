package com.fitora.tracking

import android.view.WindowManager
import com.fitora.tracking.contract.Contract
import com.fitora.tracking.contract.ErrorCode
import com.fitora.tracking.contract.TrackingException
import com.fitora.tracking.core.RunSettings
import com.fitora.tracking.core.Units
import com.fitora.tracking.data.CoachingEventEntity
import com.fitora.tracking.data.PreferencesEntity
import com.fitora.tracking.data.RunDetailRecord
import com.fitora.tracking.data.RunEntity
import com.fitora.tracking.runtime.TrackingListener
import com.fitora.tracking.runtime.TrackingRuntime
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import expo.modules.kotlin.exception.CodedException
import expo.modules.kotlin.exception.Exceptions
import expo.modules.kotlin.functions.Coroutine
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record

class StartOptionsRecord : Record {
  @Field val units: String = "metric"
  @Field val voiceEnabled: Boolean = true
  @Field val milestonesEnabled: Boolean = true
  @Field val adaptiveCoachingEnabled: Boolean = true
}

class ListRunsRecord : Record {
  @Field val limit: Int = 50
  @Field val beforeStartedAtMs: Double? = null
}

class PreferencesPatchRecord : Record {
  @Field val units: String? = null
  @Field val voiceEnabled: Boolean? = null
  @Field val milestonesEnabled: Boolean? = null
  @Field val adaptiveCoachingEnabled: Boolean? = null
  @Field val keepScreenOn: Boolean? = null
  @Field val cloudBackupEnabled: Boolean? = null
  @Field val cloudRouteSyncEnabled: Boolean? = null
}

/** JS error whose `code` is one of the contract ERROR_CODES. */
class FitoraTrackingError(code: ErrorCode, message: String?, cause: Throwable?) :
  CodedException(code.name, message ?: code.name, cause)

/**
 * Thin, typed facade over [TrackingRuntime] (ADR-002). No tracking logic lives here; the module
 * may be destroyed with the JS runtime while the service keeps recording.
 */
class FitoraTrackingModule : Module() {
  private val context get() = appContext.reactContext ?: throw Exceptions.ReactContextLost()
  private val tracking get() = TrackingRuntime.get(context)

  private val listener = object : TrackingListener {
    override fun onSnapshot(body: Map<String, Any?>) = sendEvent("onSnapshot", body)
    override fun onSplit(body: Map<String, Any?>) = sendEvent("onSplit", body)
    override fun onCoaching(body: Map<String, Any?>) = sendEvent("onCoaching", body)
    override fun onTrackingError(body: Map<String, Any?>) = sendEvent("onTrackingError", body)
  }

  override fun definition() = ModuleDefinition {
    Name("FitoraTracking")

    Constant("contractVersion") { Contract.VERSION }

    Events("onSnapshot", "onSplit", "onCoaching", "onTrackingError")

    OnStartObserving { tracking.addListener(listener) }
    OnStopObserving { tracking.removeListener(listener) }
    OnDestroy { runCatching { tracking.removeListener(listener) } }

    AsyncFunction("getSnapshot") Coroutine { -> guard { tracking.snapshot() } }

    AsyncFunction("getEnvironment") { ->
      val rt = tracking
      mapOf(
        "locationPermission" to if (rt.hasFineLocation()) "granted" else "denied",
        "notificationPermission" to if (rt.notificationsAllowed()) "granted" else "denied",
        "locationServicesEnabled" to rt.locationEnabled(),
        "playServicesAvailable" to (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS),
      )
    }

    AsyncFunction("start") Coroutine { options: StartOptionsRecord ->
      guard {
        tracking.start(RunSettings(Units.fromWire(options.units), options.voiceEnabled, options.milestonesEnabled, options.adaptiveCoachingEnabled))
      }
    }

    AsyncFunction("pause") Coroutine { -> guard { tracking.pause() } }
    AsyncFunction("resume") Coroutine { -> guard { tracking.resume() } }
    AsyncFunction("finish") Coroutine { -> guard { mapOf("runId" to tracking.finish()) } }
    AsyncFunction("discardActive") Coroutine { -> guard { tracking.discardActive() } }

    AsyncFunction("listRuns") Coroutine { options: ListRunsRecord ->
      guard {
        tracking.repository.listCompleted(options.limit, options.beforeStartedAtMs?.toLong()).map { runSummary(it) }
      }
    }

    AsyncFunction("getRun") Coroutine { id: String ->
      guard { tracking.repository.detail(id)?.let { runDetail(it) } }
    }

    AsyncFunction("deleteRun") Coroutine { id: String ->
      guard { mapOf("deleted" to tracking.repository.deleteRun(id, now())) }
    }

    AsyncFunction("deleteAllRuns") Coroutine { ->
      guard { mapOf("deleted" to tracking.repository.deleteAllCompleted(now())) }
    }

    AsyncFunction("getPreferences") Coroutine { -> guard { preferences(tracking.repository.preferences(now())) } }

    AsyncFunction("updatePreferences") Coroutine { patch: PreferencesPatchRecord ->
      guard {
        val repo = tracking.repository
        val current = repo.preferences(now())
        val next = current.copy(
          units = patch.units?.let { Units.fromWire(it).wire } ?: current.units,
          voiceEnabled = patch.voiceEnabled ?: current.voiceEnabled,
          milestonesEnabled = patch.milestonesEnabled ?: current.milestonesEnabled,
          adaptiveCoachingEnabled = patch.adaptiveCoachingEnabled ?: current.adaptiveCoachingEnabled,
          keepScreenOn = patch.keepScreenOn ?: current.keepScreenOn,
          cloudBackupEnabled = patch.cloudBackupEnabled ?: current.cloudBackupEnabled,
          cloudRouteSyncEnabled = patch.cloudRouteSyncEnabled ?: current.cloudRouteSyncEnabled,
          updatedAtMs = now(),
        )
        val saved = repo.savePreferences(next, now())
        tracking.applyPreferenceToActiveRun(saved.voiceEnabled, saved.milestonesEnabled, saved.adaptiveCoachingEnabled)
        preferences(saved)
      }
    }

    // Window flag only: no permission, no wake lock, cleared by Android when the activity goes
    // away. Tracking never depends on it (the service holds its own partial wake lock).
    AsyncFunction("setKeepScreenOn") { on: Boolean ->
      val activity = appContext.currentActivity
      activity?.runOnUiThread {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
      activity != null
    }

    AsyncFunction("getPendingSync") Coroutine { limit: Int, nowMs: Double ->
      guard {
        tracking.repository.pendingSync(limit, nowMs.toLong()).map { rec ->
          mapOf(
            "id" to rec.item.id,
            "entity" to rec.item.entity,
            "entityId" to rec.item.entityId,
            "op" to rec.item.op,
            "attempts" to rec.item.attempts,
            "nextAttemptAtMs" to rec.item.nextAttemptAtMs,
            "lastError" to rec.item.lastError,
            "state" to rec.item.state,
            "detail" to rec.detail?.let { runDetail(it) },
          )
        }
      }
    }

    AsyncFunction("completeSync") Coroutine { id: Double ->
      guard { tracking.repository.completeSync(id.toLong(), now()) }
    }

    AsyncFunction("failSync") Coroutine { id: Double, errorCode: String, nextAttemptAtMs: Double, park: Boolean ->
      guard { tracking.repository.failSync(id.toLong(), errorCode, nextAttemptAtMs.toLong(), park, now()) }
    }
  }

  private suspend fun <T> guard(block: suspend () -> T): T = try {
    block()
  } catch (e: TrackingException) {
    throw FitoraTrackingError(e.code, e.message, e)
  } catch (e: CodedException) {
    throw e
  } catch (e: Exception) {
    throw FitoraTrackingError(ErrorCode.PERSISTENCE_FAILED, e.message, e)
  }

  private fun now() = System.currentTimeMillis()

  private fun runSummary(r: RunEntity): Map<String, Any?> = mapOf(
    "id" to r.id,
    "status" to r.status,
    "startedAtMs" to r.startedAtMs,
    "endedAtMs" to r.endedAtMs,
    "distanceM" to r.distanceM,
    "movingMs" to r.movingMs,
    "elapsedMs" to r.elapsedMs,
    "averagePaceSecPerKm" to r.avgPaceSPerKm,
    "units" to r.units,
    "splitUnitM" to r.splitUnitM,
    "algorithmVersion" to r.algorithmVersion,
    "lowQuality" to r.lowQuality,
    "syncState" to r.syncState,
  )

  private fun runDetail(d: RunDetailRecord): Map<String, Any?> = mapOf(
    "run" to runSummary(d.run),
    "splits" to d.splits.map {
      mapOf("index" to it.splitIndex, "distanceM" to it.distanceM, "durationMs" to it.durationMs, "paceSecPerKm" to it.paceSPerKm, "quality" to it.quality)
    },
    "route" to d.route.map { listOf(it.lat, it.lng, (it.tsMs - d.run.startedAtMs).coerceAtLeast(0)) },
    "coachingEvents" to d.coachingEvents.map { coachingEvent(it) },
  )

  private fun coachingEvent(e: CoachingEventEntity): Map<String, Any?> = mapOf(
    "id" to e.id,
    "atMs" to e.tsMs,
    "type" to e.type,
    "reasonCode" to e.reasonCode,
    "confidence" to e.confidence,
    "messageKey" to e.messageKey,
    "delivered" to e.delivered,
    "suppressionReason" to e.suppressionReason,
  )

  private fun preferences(p: PreferencesEntity): Map<String, Any?> = mapOf(
    "units" to p.units,
    "voiceEnabled" to p.voiceEnabled,
    "milestonesEnabled" to p.milestonesEnabled,
    "adaptiveCoachingEnabled" to p.adaptiveCoachingEnabled,
    "keepScreenOn" to p.keepScreenOn,
    "cloudBackupEnabled" to p.cloudBackupEnabled,
    "cloudRouteSyncEnabled" to p.cloudRouteSyncEnabled,
    "updatedAtMs" to p.updatedAtMs,
  )
}
