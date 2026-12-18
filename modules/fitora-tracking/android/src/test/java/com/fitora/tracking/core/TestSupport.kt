package com.fitora.tracking.core

import com.fitora.tracking.coaching.CoachingSettings

/** Metres per degree of latitude for the engine's sphere (R = 6 371 008.8 m). */
const val M_PER_DEG_LAT = 6_371_008.8 * Math.PI / 180.0

val DEFAULT_SETTINGS = RunSettings(Units.METRIC, voiceEnabled = true, milestonesEnabled = true, adaptiveCoachingEnabled = true)
val ALL_ON = CoachingSettings(voiceEnabled = true, milestonesEnabled = true, adaptiveCoachingEnabled = true)

/**
 * Deterministic replay harness: a runner moving due north at a given speed, one fix per second.
 * The same engine code path as live tracking — only the clock and fixes are synthetic.
 */
class Sim(val engine: TrackingEngine = TrackingEngine()) {
  var elapsed = 5_000_000L
  var wall = 1_766_000_000_000L
  var distance = 0.0
  val effects = mutableListOf<EngineEffect>()

  fun start(settings: RunSettings = DEFAULT_SETTINGS, runId: String = "run-1") {
    effects += engine.start(runId, settings, elapsed, wall)
    effects += engine.onStarted(elapsed)
  }

  fun run(seconds: Int, speedMps: Double, accuracyM: Double = 5.0, emitFixes: Boolean = true) {
    repeat(seconds) {
      elapsed += 1000
      wall += 1000
      distance += speedMps
      if (emitFixes) effects += engine.onLocation(fix(accuracyM), elapsed)
      effects += engine.tick(elapsed)
    }
  }

  /** Time passes and the runner moves, but the engine hears nothing (process dead). */
  fun gap(seconds: Int, speedMps: Double) {
    elapsed += seconds * 1000L
    wall += seconds * 1000L
    distance += speedMps * seconds
  }

  fun fix(accuracyM: Double = 5.0) = LocationSample(elapsed, wall, 51.5 + distance / M_PER_DEG_LAT, -0.12, accuracyM)

  fun splits() = effects.filterIsInstance<EngineEffect.SplitCompleted>().map { it.split }
  fun states() = effects.filterIsInstance<EngineEffect.StateChanged>().map { it.to }
  fun coaching() = effects.filterIsInstance<EngineEffect.Coaching>().map { it.decision }
}
