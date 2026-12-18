package com.fitora.tracking.contract

import com.fitora.tracking.core.EngineSnapshot
import com.fitora.tracking.core.GpsQuality
import com.fitora.tracking.core.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Cross-language contract test: Kotlin wire values must equal the TypeScript contract in
 * modules/fitora-tracking/src/FitoraTracking.types.ts (Gradle runs unit tests from the
 * module's android/ directory).
 */
class ContractTest {
  private val ts: String by lazy {
    val candidates = listOf("../src/FitoraTracking.types.ts", "modules/fitora-tracking/src/FitoraTracking.types.ts")
    val f = candidates.map(::File).firstOrNull { it.exists() } ?: error("TS contract not found from ${File(".").absolutePath}")
    f.readText()
  }

  private fun tsArray(name: String): List<String> {
    val body = Regex("export const $name = \\[(.*?)] as const", RegexOption.DOT_MATCHES_ALL).find(ts)?.groupValues?.get(1)
      ?: error("$name not found")
    return Regex("'([^']+)'").findAll(body).map { it.groupValues[1] }.toList()
  }

  private fun tsInterfaceKeys(name: String): List<String> {
    val body = Regex("export interface $name \\{(.*?)\\n}", RegexOption.DOT_MATCHES_ALL).find(ts)?.groupValues?.get(1)
      ?: error("$name not found")
    return Regex("^\\s+(\\w+)\\??:", RegexOption.MULTILINE).findAll(body).map { it.groupValues[1] }.toList()
  }

  @Test fun versionMatches() {
    val v = Regex("export const CONTRACT_VERSION = (\\d+);").find(ts)!!.groupValues[1].toInt()
    assertEquals(v, Contract.VERSION)
  }

  @Test fun enumsMatch() {
    assertEquals(tsArray("SESSION_STATES"), Contract.sessionStates)
    assertEquals(tsArray("GPS_QUALITIES"), Contract.gpsQualities)
    assertEquals(tsArray("ERROR_CODES"), Contract.errorCodes)
  }

  @Test fun snapshotKeysMatch() {
    assertEquals(tsInterfaceKeys("SessionSnapshot").toSet(), Contract.snapshotKeys.toSet())
    val body = Contract.snapshot(
      EngineSnapshot(SessionState.IDLE, null, null, 0, 0, 0.0, null, null, GpsQuality.UNKNOWN, null, null, 0, null, 1000.0, null),
      nowWallMs = 1,
    )
    assertEquals(Contract.snapshotKeys.toSet(), body.keys)
    assertEquals(1, body["contractVersion"])
  }

  @Test fun recordFieldsMatchTsTypes() {
    // Field names the Expo module reads/writes must exist in the TS interfaces.
    assertTrue(tsInterfaceKeys("StartOptions").containsAll(listOf("units", "voiceEnabled", "milestonesEnabled", "adaptiveCoachingEnabled")))
    assertEquals(
      setOf("units", "voiceEnabled", "milestonesEnabled", "adaptiveCoachingEnabled", "keepScreenOn", "cloudBackupEnabled", "cloudRouteSyncEnabled", "updatedAtMs"),
      tsInterfaceKeys("Preferences").toSet(),
    )
    assertEquals(
      setOf("id", "status", "startedAtMs", "endedAtMs", "distanceM", "movingMs", "elapsedMs", "averagePaceSecPerKm", "units", "splitUnitM", "algorithmVersion", "lowQuality", "syncState"),
      tsInterfaceKeys("RunSummary").toSet(),
    )
    assertEquals(setOf("id", "atMs", "type", "reasonCode", "confidence", "messageKey", "delivered", "suppressionReason"), tsInterfaceKeys("CoachingEvent").toSet())
  }

  /** Every AsyncFunction the Kotlin module defines is declared on the TS module class, and vice versa. */
  @Test fun moduleFunctionsMatch() {
    fun read(vararg paths: String) = paths.map(::File).firstOrNull { it.exists() }?.readText() ?: error("not found: ${paths.toList()}")
    val kt = read("src/main/java/com/fitora/tracking/FitoraTrackingModule.kt", "modules/fitora-tracking/android/src/main/java/com/fitora/tracking/FitoraTrackingModule.kt")
    val tsModule = read("../src/FitoraTrackingModule.ts", "modules/fitora-tracking/src/FitoraTrackingModule.ts")
    val kotlinFns = Regex("AsyncFunction\\(\"(\\w+)\"\\)").findAll(kt).map { it.groupValues[1] }.toSet()
    val classBody = Regex("class FitoraTrackingNativeModule[^{]*\\{(.*?)\\n}", RegexOption.DOT_MATCHES_ALL).find(tsModule)?.groupValues?.get(1)
      ?: error("FitoraTrackingNativeModule not found")
    val tsFns = Regex("^\\s+(\\w+)\\(", RegexOption.MULTILINE).findAll(classBody).map { it.groupValues[1] }.toSet()
    assertTrue("setKeepScreenOn" in kotlinFns)
    assertEquals(kotlinFns, tsFns)
  }
}
