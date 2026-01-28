package com.nitrogoal.game;

final class GameConfig {
    private GameConfig() {
    }

    static final float FIELD_PADDING_PX = 24f;

    static final float BALL_RADIUS_PX = 18f;
    static final float BALL_FRICTION = 0.992f;
    static final float BALL_BOUNCE = 0.92f;
    static final float BALL_WALL_SPIN_DAMPING = 0.90f;
    static final float BALL_ANGULAR_DAMPING = 0.985f;
    static final float BALL_MAX_ANGULAR_VEL = 1.25f; // rad/frame-ish (approx; game runs ~60 FPS)
    static final float BALL_SPIN_FROM_TANGENT = 0.030f;
    static final float BALL_TANGENTIAL_FRICTION = 0.24f;

    // Car collision/body size (also drives sprite scaling). Bump up for bigger
    // cars.
    static final float CAR_RADIUS_PX = 34f;
    static final float CAR_ACCEL = 0.55f;
    static final float CAR_REVERSE_ACCEL = 0.42f;
    static final float CAR_TURN_RATE_RAD = (float) Math.toRadians(3.8);
    static final float CAR_FRICTION = 0.965f;
    static final float CAR_MAX_SPEED = 12.0f;
    static final float BOOST_MAX_SPEED_MULT = 1.5f;
    static final float BOOST_ACCEL_MULT = 2.0f;
    static final float BOOST_DRAIN_RATE = 0.50f; // drains full bar in 2 seconds
    static final float BOOST_REGEN_RATE = 0.10f; // regens full bar in 10 seconds

    static final float AI_ACCEL_MULT = 0.90f; // more responsive AI
    static final float AI_MAX_SPEED_MULT = 0.92f; // faster AI
    static final float AI_TURN_MULT = 0.90f; // better maneuverability

    static final float GOAL_MOUTH_HEIGHT_FRACTION = 0.35f;
    static final float AI_GOAL_BOOST_FACTOR = 0.08f; // 8% stat boost per goal scored in match

    static final int MATCH_SECONDS = 3 * 60;
}
