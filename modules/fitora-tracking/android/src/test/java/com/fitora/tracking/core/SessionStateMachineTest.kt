package com.fitora.tracking.core

import com.fitora.tracking.core.SessionStateMachine.Transition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateMachineTest {
  private fun t(from: SessionState, cmd: SessionCommand) = SessionStateMachine.transition(from, cmd)

  @Test fun happyPath() {
    assertEquals(Transition.To(SessionState.STARTING), t(SessionState.IDLE, SessionCommand.START))
    assertEquals(Transition.To(SessionState.RUNNING), t(SessionState.STARTING, SessionCommand.STARTED))
    assertEquals(Transition.To(SessionState.PAUSED), t(SessionState.RUNNING, SessionCommand.PAUSE))
    assertEquals(Transition.To(SessionState.RUNNING), t(SessionState.PAUSED, SessionCommand.RESUME))
    assertEquals(Transition.To(SessionState.FINISHING), t(SessionState.RUNNING, SessionCommand.FINISH))
    assertEquals(Transition.To(SessionState.COMPLETED), t(SessionState.FINISHING, SessionCommand.FINISHED))
    assertEquals(Transition.To(SessionState.STARTING), t(SessionState.COMPLETED, SessionCommand.START))
  }

  @Test fun degradedAndRecovery() {
    assertEquals(Transition.To(SessionState.TRACKING_DEGRADED), t(SessionState.RUNNING, SessionCommand.DEGRADE))
    assertEquals(Transition.To(SessionState.RUNNING), t(SessionState.TRACKING_DEGRADED, SessionCommand.GPS_RECOVERED))
    assertEquals(Transition.To(SessionState.RECOVERING), t(SessionState.RUNNING, SessionCommand.INTERRUPT))
    assertEquals(Transition.To(SessionState.RUNNING), t(SessionState.RECOVERING, SessionCommand.RESUME))
    assertEquals(Transition.To(SessionState.PAUSED), t(SessionState.RECOVERING, SessionCommand.RESTORE_PAUSED))
    assertEquals(Transition.To(SessionState.FINISHING), t(SessionState.RECOVERING, SessionCommand.FINISH))
    assertEquals(Transition.To(SessionState.PAUSED), t(SessionState.FINISHING, SessionCommand.FINISH_FAILED))
  }

  @Test fun repeatedCommandsAreIdempotent() {
    assertEquals(Transition.NoOp, t(SessionState.PAUSED, SessionCommand.PAUSE))
    assertEquals(Transition.NoOp, t(SessionState.RUNNING, SessionCommand.RESUME))
    assertEquals(Transition.NoOp, t(SessionState.RUNNING, SessionCommand.START))
    assertEquals(Transition.NoOp, t(SessionState.FINISHING, SessionCommand.FINISH))
    assertEquals(Transition.NoOp, t(SessionState.IDLE, SessionCommand.DISCARD))
    // GPS changes while paused are not state changes.
    assertEquals(Transition.NoOp, t(SessionState.PAUSED, SessionCommand.DEGRADE))
  }

  @Test fun invalidCommandsAreRejected() {
    assertEquals(Transition.Invalid, t(SessionState.IDLE, SessionCommand.PAUSE))
    assertEquals(Transition.Invalid, t(SessionState.IDLE, SessionCommand.FINISH))
    assertEquals(Transition.Invalid, t(SessionState.STARTING, SessionCommand.PAUSE))
    assertEquals(Transition.Invalid, t(SessionState.FINISHING, SessionCommand.RESUME))
    assertEquals(Transition.Invalid, t(SessionState.COMPLETED, SessionCommand.PAUSE))
  }

  @Test fun finishingCannotBeDiscardedMidWrite() {
    assertEquals(Transition.Invalid, t(SessionState.FINISHING, SessionCommand.DISCARD))
  }

  @Test fun everyStateIsReachableFromIdle() {
    val reached = mutableSetOf(SessionState.IDLE)
    var frontier = listOf(SessionState.IDLE)
    while (frontier.isNotEmpty()) {
      frontier = SessionStateMachine.edges().filter { it.first in frontier && reached.add(it.third) }.map { it.third }
    }
    assertEquals(SessionState.entries.toSet(), reached)
  }

  @Test fun statusMappingMatchesSchemaDoc() {
    assertEquals("active", SessionState.RUNNING.runStatus)
    assertEquals("active", SessionState.TRACKING_DEGRADED.runStatus)
    assertEquals("paused", SessionState.PAUSED.runStatus)
    assertEquals("interrupted", SessionState.RECOVERING.runStatus)
    assertEquals("completed", SessionState.COMPLETED.runStatus)
    assertTrue(SessionState.RUNNING.isMoving && SessionState.TRACKING_DEGRADED.isMoving && !SessionState.PAUSED.isMoving)
  }
}
