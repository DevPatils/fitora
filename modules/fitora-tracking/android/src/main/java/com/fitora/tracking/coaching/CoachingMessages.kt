package com.fitora.tracking.coaching

import kotlin.math.roundToInt

/**
 * Spoken copy for each message key. Short, factual, no physiological claims (PRD voice rules).
 * English only in V1; keys are stable so copy can be localised later.
 */
object CoachingMessages {
  fun render(decision: CoachingDecision, imperial: Boolean): String {
    val unit = if (imperial) "mile" else "kilometre"
    return when (decision.messageKey) {
      "milestone.split_pace" -> {
        val pace = decision.paceSecPerKm?.let { spokenPace(it, imperial) }
        if (pace != null) "${ordinalUnit(decision.splitIndex, unit)}. Split pace $pace." else "${ordinalUnit(decision.splitIndex, unit)}."
      }
      "milestone.distance_only" -> "${ordinalUnit(decision.splitIndex, unit)}. GPS was weak, so no split pace."
      "pace_drift.slower" -> "Your pace has eased over the last minute."
      "pace_drift.faster" -> "You've picked up the pace over the last minute."
      "gps.degraded" -> "GPS signal is weak. Distance may be less accurate."
      "gps.recovered" -> "GPS signal is back."
      else -> ""
    }
  }

  private fun ordinalUnit(index: Int?, unit: String): String =
    if (index == null) unit.replaceFirstChar { it.uppercase() } else "${index} ${if (index == 1) unit else unit + "s"}"

  /** "5 32" style is ambiguous in speech; say minutes and seconds explicitly. */
  fun spokenPace(secPerKm: Double, imperial: Boolean): String? {
    if (!secPerKm.isFinite() || secPerKm <= 0) return null
    val perUnit = if (imperial) secPerKm * 1.609344 else secPerKm
    if (perUnit >= 60 * 60) return null
    val total = perUnit.roundToInt()
    val min = total / 60
    val sec = total % 60
    val unit = if (imperial) "per mile" else "per kilometre"
    return if (sec == 0) "$min minutes $unit" else "$min ${if (min == 1) "minute" else "minutes"} $sec $unit"
  }
}
