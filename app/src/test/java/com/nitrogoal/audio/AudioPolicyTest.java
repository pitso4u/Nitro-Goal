package com.nitrogoal.audio;

import org.junit.Test;

import static org.junit.Assert.*;

public class AudioPolicyTest {

    @Test
    public void isDrifting_requiresAccelAndSteeringAndSlipAndSpeed() {
        // No accel -> never drifting.
        assertFalse(AudioPolicy.isDrifting(10f, 0f, 0f, true, false, false));

        // No steering -> never drifting.
        assertFalse(AudioPolicy.isDrifting(10f, 0f, 0f, false, false, true));

        // Too slow -> never drifting.
        assertFalse(AudioPolicy.isDrifting(1f, 0f, 0f, true, false, true));

        // High speed, steering, but velocity aligned with facing -> not drifting.
        assertFalse(AudioPolicy.isDrifting(10f, 0f, 0f, true, false, true));

        // High speed, steering, velocity significantly off from facing -> drifting.
        // Facing right (0 rad), moving up (pi/2 rad) => 90 deg slip.
        assertTrue(AudioPolicy.isDrifting(0f, 10f, 0f, true, false, true));
    }

    @Test
    public void pickEngineLoop_reverseWinsWhenMoving() {
        assertEquals(
                AudioPolicy.EngineLoop.REVERSE,
                AudioPolicy.pickEngineLoop(2f, 0f, 0f, false, true, false, false)
        );
    }

    @Test
    public void pickEngineLoop_idleWhenStoppedOrNotAccelerating() {
        assertEquals(
                AudioPolicy.EngineLoop.IDLE,
                AudioPolicy.pickEngineLoop(0.2f, 0f, 0f, true, false, false, false)
        );
        assertEquals(
                AudioPolicy.EngineLoop.IDLE,
                AudioPolicy.pickEngineLoop(6f, 0f, 0f, false, false, false, false)
        );
    }

    @Test
    public void pickEngineLoop_lowVsHighBySpeed() {
        assertEquals(
                AudioPolicy.EngineLoop.LOW,
                AudioPolicy.pickEngineLoop(6.5f, 0f, 0f, true, false, false, false)
        );
        assertEquals(
                AudioPolicy.EngineLoop.HIGH,
                AudioPolicy.pickEngineLoop(10f, 0f, 0f, true, false, false, false)
        );
    }
}


