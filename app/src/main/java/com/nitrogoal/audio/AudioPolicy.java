package com.nitrogoal.audio;

/**
 * Pure logic helpers for deciding what should be playing based on gameplay state.
 * Kept separate from {@link SoundManager} so it can be unit-tested on the JVM.
 */
public final class AudioPolicy {
    private AudioPolicy() {}

    public enum EngineLoop {
        NONE,
        IDLE,
        LOW,
        HIGH,
        REVERSE,
        DRIFT
    }

    /**
     * Heuristic "drift" detection (not sliding): moving fast while steering and the velocity vector
     * deviates from the car's facing direction.
     */
    public static boolean isDrifting(
            float vx,
            float vy,
            float carAngleRad,
            boolean steeringLeft,
            boolean steeringRight,
            boolean accelHeld
    ) {
        if (!accelHeld) return false;
        if (!steeringLeft && !steeringRight) return false;

        float speed = length(vx, vy);
        if (speed < 6.0f) return false;

        float velAngle = (float) Math.atan2(vy, vx);
        float slip = Math.abs(wrapAngleRad(velAngle - carAngleRad));
        return slip > 0.55f; // ~31 degrees
    }

    /**
     * Decide which loop group the engine should be in.
     * Order matters (reverse/drift are more distinctive than rpm buckets).
     */
    public static EngineLoop pickEngineLoop(
            float vx,
            float vy,
            float carAngleRad,
            boolean accelHeld,
            boolean reverseHeld,
            boolean steeringLeft,
            boolean steeringRight
    ) {
        float speed = length(vx, vy);
        if (reverseHeld && speed > 1.0f) return EngineLoop.REVERSE;

        if (isDrifting(vx, vy, carAngleRad, steeringLeft, steeringRight, accelHeld)) {
            return EngineLoop.DRIFT;
        }

        if (speed < 0.8f) return EngineLoop.IDLE;
        if (!accelHeld) return EngineLoop.IDLE;
        if (speed < 7.5f) return EngineLoop.LOW;
        return EngineLoop.HIGH;
    }

    private static float length(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    private static float wrapAngleRad(float a) {
        while (a > Math.PI) a -= (float) (2 * Math.PI);
        while (a < -Math.PI) a += (float) (2 * Math.PI);
        return a;
    }
}


