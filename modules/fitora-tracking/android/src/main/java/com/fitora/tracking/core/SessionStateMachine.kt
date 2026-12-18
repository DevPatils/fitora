package com.fitora.tracking.core

/** Wire names are part of native contract v1 (FitoraTracking.types.ts SESSION_STATES). */
enum class SessionState(val wire: String) {
  IDLE("idle"),
  STARTING("starting"),
  RUNNING("running"),
  PAUSED("paused"),
  TRACKING_DEGRADED("tracking_degraded"),
  FINISHING("finishing"),
  COMPLETED("completed"),
  RECOVERING("recovering");

  /** A run exists and has not been finished or discarded. */
  val isActive: Boolean get() = this in ACTIVE
  /** Moving time accumulates in these states. */
  val isMoving: Boolean get() = this == RUNNING || this == TRACKING_DEGRADED

  /** Local `runs.status` (docs/DATABASE_SCHEMA.md "State ↔ status mapping"). */
  val runStatus: String get() = when (this) {
    STARTING, RUNNING, TRACKING_DEGRADED -> "active"
    PAUSED -> "paused"
    RECOVERING -> "interrupted"
    FINISHING, COMPLETED -> "completed"
    IDLE -> "completed"
  }

  companion object {
    private val ACTIVE = setOf(STARTING, RUNNING, PAUSED, TRACKING_DEGRADED, RECOVERING, FINISHING)
    fun fromWire(wire: String?): SessionState? = entries.firstOrNull { it.wire == wire }
  }
}

enum class SessionCommand {
  START, STARTED, START_FAILED,
  PAUSE, RESUME,
  DEGRADE, GPS_RECOVERED,
  INTERRUPT, RESTORE_PAUSED,
  FINISH, FINISHED, FINISH_FAILED,
  DISCARD, RESET,
}

/**
 * Explicit transition table. Repeating a command that is already satisfied (pause while
 * paused, finish while finishing) is a [Transition.NoOp] so commands are idempotent.
 */
object SessionStateMachine {
  sealed interface Transition {
    data class To(val state: SessionState) : Transition
    data object NoOp : Transition
    data object Invalid : Transition
  }

  private val table: Map<SessionState, Map<SessionCommand, SessionState>> = mapOf(
    SessionState.IDLE to mapOf(
      SessionCommand.START to SessionState.STARTING,
      SessionCommand.INTERRUPT to SessionState.RECOVERING,
    ),
    SessionState.COMPLETED to mapOf(
      SessionCommand.START to SessionState.STARTING,
      SessionCommand.RESET to SessionState.IDLE,
    ),
    SessionState.STARTING to mapOf(
      SessionCommand.STARTED to SessionState.RUNNING,
      SessionCommand.START_FAILED to SessionState.IDLE,
      SessionCommand.DISCARD to SessionState.IDLE,
    ),
    SessionState.RUNNING to mapOf(
      SessionCommand.PAUSE to SessionState.PAUSED,
      SessionCommand.DEGRADE to SessionState.TRACKING_DEGRADED,
      SessionCommand.INTERRUPT to SessionState.RECOVERING,
      SessionCommand.FINISH to SessionState.FINISHING,
      SessionCommand.DISCARD to SessionState.IDLE,
    ),
    SessionState.TRACKING_DEGRADED to mapOf(
      SessionCommand.PAUSE to SessionState.PAUSED,
      SessionCommand.GPS_RECOVERED to SessionState.RUNNING,
      SessionCommand.INTERRUPT to SessionState.RECOVERING,
      SessionCommand.FINISH to SessionState.FINISHING,
      SessionCommand.DISCARD to SessionState.IDLE,
    ),
    SessionState.PAUSED to mapOf(
      SessionCommand.RESUME to SessionState.RUNNING,
      SessionCommand.INTERRUPT to SessionState.RECOVERING,
      SessionCommand.FINISH to SessionState.FINISHING,
      SessionCommand.DISCARD to SessionState.IDLE,
    ),
    SessionState.RECOVERING to mapOf(
      SessionCommand.RESUME to SessionState.RUNNING,
      SessionCommand.RESTORE_PAUSED to SessionState.PAUSED,
      SessionCommand.FINISH to SessionState.FINISHING,
      SessionCommand.DISCARD to SessionState.IDLE,
    ),
    SessionState.FINISHING to mapOf(
      SessionCommand.FINISHED to SessionState.COMPLETED,
      SessionCommand.FINISH_FAILED to SessionState.PAUSED,
    ),
  )

  private val noOps: Map<SessionCommand, Set<SessionState>> = mapOf(
    SessionCommand.START to setOf(SessionState.STARTING, SessionState.RUNNING, SessionState.PAUSED, SessionState.TRACKING_DEGRADED, SessionState.RECOVERING),
    SessionCommand.PAUSE to setOf(SessionState.PAUSED),
    SessionCommand.RESUME to setOf(SessionState.RUNNING, SessionState.TRACKING_DEGRADED),
    SessionCommand.DEGRADE to setOf(SessionState.TRACKING_DEGRADED, SessionState.PAUSED, SessionState.RECOVERING),
    SessionCommand.GPS_RECOVERED to setOf(SessionState.RUNNING, SessionState.PAUSED, SessionState.RECOVERING),
    SessionCommand.FINISH to setOf(SessionState.FINISHING, SessionState.COMPLETED),
    SessionCommand.DISCARD to setOf(SessionState.IDLE, SessionState.COMPLETED),
    SessionCommand.INTERRUPT to setOf(SessionState.RECOVERING),
    SessionCommand.RESET to setOf(SessionState.IDLE),
  )

  fun transition(from: SessionState, command: SessionCommand): Transition {
    table[from]?.get(command)?.let { return Transition.To(it) }
    if (noOps[command]?.contains(from) == true) return Transition.NoOp
    return Transition.Invalid
  }

  /** For tests/docs: every legal edge. */
  fun edges(): List<Triple<SessionState, SessionCommand, SessionState>> =
    table.flatMap { (from, m) -> m.map { (cmd, to) -> Triple(from, cmd, to) } }
}
