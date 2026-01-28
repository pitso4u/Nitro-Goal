package com.nitrogoal.game;

/**
 * Finite-state enemy AI that stays active, escapes corners, and plays to score.
 *
 * NOTE: This is intentionally simple and deterministic (host-authoritative
 * multiplayer friendly).
 */
final class EnemyAI {

    enum AIState {
        CHASE_BALL,
        ATTACK_PLAYER,
        DEFEND_GOAL,
        ESCAPE_CORNER,
        RESET_POSITION
    }

    static final class Output {
        boolean left;
        boolean right;
        boolean accel;
        boolean reverse;
        boolean boost;

        void clear() {
            left = right = accel = reverse = boost = false;
        }
    }

    private AIState state = AIState.CHASE_BALL;
    private long stateSinceMs = 0L;
    private long lastProgressMs = 0L;
    private float stuckSeconds = 0f;

    // Escape behavior timers
    private long escapePhaseStartMs = 0L;

    // Target progress tracking (prevents endless circling around a target)
    private float lastTargetDist = Float.POSITIVE_INFINITY;
    private long lastTargetDistMs = 0L;

    // Orbit breaker (short reverse pulse to stop circling)
    private long orbitBreakUntilMs = 0L;

    void reset(long nowMs) {
        state = AIState.RESET_POSITION;
        stateSinceMs = nowMs;
        lastProgressMs = nowMs;
        stuckSeconds = 0f;
        escapePhaseStartMs = 0L;
        lastTargetDist = Float.POSITIVE_INFINITY;
        lastTargetDistMs = nowMs;
        orbitBreakUntilMs = 0L;
    }

    Output tick(
            long nowMs,
            float dtSeconds,
            Physics.Rect field,
            RectGoals goals,
            Car ai,
            Car player,
            Ball ball,
            int remainingSeconds,
            int aiScore,
            int playerScore) {
        Output out = new Output();
        out.clear();

        // Score differential: positive = AI leading, negative = AI trailing
        int scoreDifferential = aiScore - playerScore;

        // Aggression scaling: increases as time runs out AND when trailing.
        float matchSeconds = GameConfig.MATCH_SECONDS;
        float elapsed = Math.max(0f, matchSeconds - Math.max(0, remainingSeconds));
        float baseAggression = 1.0f + (elapsed / matchSeconds); // 1.0 .. 2.0

        // Score-based aggression modifier
        float scoreAggressionMult = 1.0f;
        if (scoreDifferential < 0) {
            // Trailing: increase aggression significantly (up to 1.5x more aggressive)
            scoreAggressionMult = 1.0f + Math.min(2f, Math.abs(scoreDifferential)) * 0.25f;
        } else if (scoreDifferential > 0) {
            // Leading: reduce aggression slightly, focus on possession
            scoreAggressionMult = 0.85f;
        }
        float aggression = baseAggression * scoreAggressionMult;

        // Tactical ramp based on total goals scored in match
        int totalGoals = aiScore + playerScore;
        float rampFactor = 1.0f + (totalGoals * 0.10f); // 10% tactical boost per goal
        aggression *= rampFactor;

        // Anti-stuck detection (speed too low for too long)
        float speed = Physics.length(ai.vx(), ai.vy());
        boolean makingProgress = speed > 0.8f;
        if (makingProgress) {
            stuckSeconds = 0f;
            lastProgressMs = nowMs;
        } else {
            stuckSeconds += dtSeconds;
        }

        boolean nearCorner = isNearCorner(field, ai.x(), ai.y());
        boolean huggingWall = isHuggingWall(field, ai.x(), ai.y(), ai.radius());
        if (stuckSeconds > 1.35f && (nearCorner || huggingWall)) {
            setState(AIState.ESCAPE_CORNER, nowMs);
        }

        // If we somehow sit too long in any state, force chase (no idle).
        if (nowMs - stateSinceMs > 2000L && state != AIState.ESCAPE_CORNER) {
            setState(AIState.CHASE_BALL, nowMs);
        }

        // IMPORTANT: never loop ESCAPE forever (otherwise it will keep targeting center
        // and orbit).
        if (state == AIState.ESCAPE_CORNER && (nowMs - stateSinceMs) > 750L) {
            setState(AIState.CHASE_BALL, nowMs);
        }

        // Key distances
        float dAiBall = dist(ai.x(), ai.y(), ball.x(), ball.y());
        float dPlayerBall = dist(player.x(), player.y(), ball.x(), ball.y());

        // Decide state based on ball / player / goal context (unless escaping).
        // Add hysteresis to prevent rapid flip-flopping (which often causes circling).
        if (state != AIState.ESCAPE_CORNER) {
            // Adjust attack range based on score: more aggressive when trailing
            float attackRange = scoreDifferential < 0 ? 200f : 165f;

            // When leading, be less defensive (stay in possession mode)
            // When trailing, defend earlier to prevent further goals
            float defensiveThreshold = scoreDifferential > 0 ? 0.68f : 0.62f;
            boolean ballThreateningAiGoal = ball.x() > (field.left + field.right) * defensiveThreshold;
            boolean aiHasBetterLine = dAiBall < (dPlayerBall * 0.92f) || dAiBall < 120f;

            long minStateMs = 250L;
            boolean canSwitch = (nowMs - stateSinceMs) > minStateMs;
            if (canSwitch) {
                if (ballThreateningAiGoal) {
                    setState(AIState.DEFEND_GOAL, nowMs);
                } else if (dPlayerBall < attackRange && !aiHasBetterLine && scoreDifferential <= 0) {
                    // Attack player more when trailing or tied, less when leading
                    setState(AIState.ATTACK_PLAYER, nowMs);
                } else {
                    setState(AIState.CHASE_BALL, nowMs);
                }
            }
        }

        // Choose a target point based on state.
        float targetX;
        float targetY;

        if (state == AIState.DEFEND_GOAL) {
            // Defend the right goal: get between ball and goal mouth center.
            float gx = goals.aiGoalCenterX;
            float gy = goals.goalCenterY;
            float bx = ball.x();
            float by = ball.y();
            float nx = bx - gx;
            float ny = by - gy;
            float len = Math.max(1f, Physics.length(nx, ny));
            nx /= len;
            ny /= len;
            float blockDist = 110f;
            targetX = gx + nx * blockDist;
            // Prefer staying within the goal mouth vertical span when defending.
            float desiredY = gy + ny * blockDist;
            targetY = Physics.clamp(desiredY, gy - goals.goalMouthHalfHeight, gy + goals.goalMouthHalfHeight);
        } else if (state == AIState.ATTACK_PLAYER) {
            // Aggressive: bump player away from ball, then go for ball.
            // More aggressive when trailing
            float px = player.x();
            float py = player.y();
            float bx = ball.x();
            float by = ball.y();
            float nx = px - bx;
            float ny = py - by;
            float len = Math.max(1f, Physics.length(nx, ny));
            nx /= len;
            ny /= len;
            float ramOffset = 55f + 25f * aggression;
            targetX = px + nx * ramOffset;
            targetY = py + ny * ramOffset;
        } else if (state == AIState.ESCAPE_CORNER) {
            // Escape in 2 phases: brief reverse + turn toward center + then accelerate
            // forward.
            if (escapePhaseStartMs == 0L)
                escapePhaseStartMs = nowMs;
            long phaseMs = nowMs - escapePhaseStartMs;
            float cx = (field.left + field.right) * 0.5f;
            float cy = (field.top + field.bottom) * 0.5f;
            targetX = cx;
            targetY = cy;

            if (phaseMs < 320L) {
                // reverse burst
                out.reverse = true;
            } else {
                out.accel = true;
            }
        } else if (state == AIState.RESET_POSITION) {
            // Move back toward a sane "home" spot on the right side.
            targetX = field.left + (field.right - field.left) * 0.75f;
            targetY = (field.top + field.bottom) * 0.5f;
            // After a short moment, switch to chase.
            if (nowMs - stateSinceMs > 450L)
                setState(AIState.CHASE_BALL, nowMs);
        } else {
            // CHASE_BALL (default): aim for a good hit point and predict slightly.
            // Adjust prediction based on score and ramp: better prediction over time/goals
            float predictFrames = (scoreDifferential < 0 ? 24f : 18f) * Math.min(1.5f, rampFactor);
            float px = ball.x() + ball.vx() * predictFrames;
            float py = ball.y() + ball.vy() * predictFrames;

            // Hit point behind the predicted ball toward opponent goal (left).
            float goalX = goals.opponentGoalCenterX;
            float goalY = goals.goalCenterY;
            float toGoalX = goalX - px;
            float toGoalY = goalY - py;
            float toGoalLen = Math.max(1f, Physics.length(toGoalX, toGoalY));
            toGoalX /= toGoalLen;
            toGoalY /= toGoalLen;

            float aiToBallX = px - ai.x();
            float aiToBallY = py - ai.y();
            float aiToBallLen = Math.max(1f, Physics.length(aiToBallX, aiToBallY));
            aiToBallX /= aiToBallLen;
            aiToBallY /= aiToBallLen;

            // If AI is "behind" the ball relative to the goal direction, commit to a
            // strike.
            float behindDot = aiToBallX * toGoalX + aiToBallY * toGoalY; // >0 means behind ball toward goal

            // Score-aware striking strategy
            if (scoreDifferential > 0) {
                // Leading: possession mode - keep ball in midfield, avoid risky shots
                boolean inMidfield = ball.x() > field.left + (field.right - field.left) * 0.35f &&
                        ball.x() < field.left + (field.right - field.left) * 0.55f;
                if (inMidfield && dPlayerBall > 140f) {
                    // Keep ball away from player, don't shoot
                    float awayX = ball.x() - player.x();
                    float awayY = ball.y() - player.y();
                    float awayLen = Math.max(1f, Physics.length(awayX, awayY));
                    awayX /= awayLen;
                    awayY /= awayLen;
                    targetX = px + awayX * 40f;
                    targetY = py + awayY * 40f;
                } else {
                    // Normal shot setup but less aggressive
                    float strikeDist = 80f * rampFactor;
                    boolean strike = (dAiBall < strikeDist) || behindDot > 0.45f;
                    if (strike) {
                        out.boost = true;
                        targetX = px + toGoalX * 28f;
                        targetY = py + toGoalY * 28f;
                    } else {
                        float hitOffset = 62f;
                        targetX = px - toGoalX * hitOffset;
                        targetY = py - toGoalY * hitOffset;
                    }
                }
            } else {
                // Trailing or tied: aggressive scoring mode
                float strikeDist = 105f * rampFactor;
                boolean strike = (dAiBall < strikeDist) || behindDot > (0.25f / rampFactor); // More aggressive strike
                                                                                             // zone
                if (strike) {
                    // Drive through the ball toward goal for cleaner, more powerful shots.
                    out.boost = true;
                    targetX = px + toGoalX * (35f * rampFactor); // Further through for more power
                    targetY = py + toGoalY * (35f * rampFactor);
                } else {
                    // Otherwise, go to the hit point behind the ball to line up a shot.
                    float hitOffset = 62f;
                    targetX = px - toGoalX * hitOffset;
                    targetY = py - toGoalY * hitOffset;
                }
            }
        }

        // Clamp target inside field to reduce wall-sticking.
        float pad = 60f;
        targetX = Physics.clamp(targetX, field.left + pad, field.right - pad);
        targetY = Physics.clamp(targetY, field.top + pad, field.bottom - pad);

        // Steer toward target.
        float dx = targetX - ai.x();
        float dy = targetY - ai.y();
        float targetAngle = (float) Math.atan2(dy, dx);
        float delta = Physics.wrapAngleRad(targetAngle - ai.angleRad());

        float turnDeadzone = 0.12f;
        out.left = delta < -turnDeadzone;
        out.right = delta > turnDeadzone;

        // Throttle strategy: DO NOT full-throttle while misaligned (this is the main
        // cause of orbiting).
        float dist = Physics.length(dx, dy);
        // More permissive alignment when trailing (more aggressive)
        float alignedThresh = 0.42f + 0.06f * (aggression - 1.0f);
        if (scoreDifferential < 0)
            alignedThresh += 0.08f; // Allow slightly less perfect alignment when trailing
        boolean aligned = Math.abs(delta) < alignedThresh;

        // Arrival: when close to target, coast and re-orient rather than orbit.
        boolean nearTarget = dist < 55f;
        if (nearTarget && Math.abs(delta) > 0.22f) {
            aligned = false;
        }

        if (state == AIState.DEFEND_GOAL) {
            out.accel = aligned && dist > 26f;
        } else if (state == AIState.ATTACK_PLAYER) {
            out.accel = aligned && dist > 20f;
        } else if (state == AIState.ESCAPE_CORNER) {
            // already set above
        } else {
            // Chase: be a bit more eager so it stays active.
            out.accel = aligned && dist > 22f;
        }

        // Orbit breaker: if close to target and turning hard, reverse briefly to pivot
        // instead of circling.
        if (orbitBreakUntilMs > nowMs) {
            out.accel = false;
            out.reverse = true;
        } else if (dist < 85f && Math.abs(delta) > 0.95f && speed > 4.0f) {
            orbitBreakUntilMs = nowMs + 180L;
            out.accel = false;
            out.reverse = true;
        }

        // Progress check: if we're accelerating but not actually reducing distance to
        // target, cut throttle.
        if (nowMs - lastTargetDistMs > 120L) {
            lastTargetDistMs = nowMs;
            if (lastTargetDist != Float.POSITIVE_INFINITY) {
                boolean gettingCloser = dist < (lastTargetDist - 0.8f);
                if (!gettingCloser && out.accel && state != AIState.ESCAPE_CORNER) {
                    // If we're not closing, cut throttle (avoid orbit). Let the orbit breaker
                    // handle pivoting.
                    out.accel = false;
                    // If it's really bad, schedule a short pivot.
                    if (speed > 6.5f && Math.abs(delta) > 1.0f)
                        orbitBreakUntilMs = nowMs + 160L;
                }
            }
            lastTargetDist = dist;
        }

        // Extra corner guard: if we're hugging the wall, reverse briefly.
        if (!out.reverse && huggingWall) {
            if (stuckSeconds > 0.7f)
                out.reverse = true;
        }

        return out;
    }

    private void setState(AIState next, long nowMs) {
        if (state == next)
            return;
        state = next;
        stateSinceMs = nowMs;
        if (next != AIState.ESCAPE_CORNER)
            escapePhaseStartMs = 0L;
    }

    private static boolean isNearCorner(Physics.Rect field, float x, float y) {
        float cornerDist = 90f;
        boolean left = x < field.left + cornerDist;
        boolean right = x > field.right - cornerDist;
        boolean top = y < field.top + cornerDist;
        boolean bottom = y > field.bottom - cornerDist;
        return (left || right) && (top || bottom);
    }

    private static boolean isHuggingWall(Physics.Rect field, float x, float y, float r) {
        float m = 6f;
        return x - r <= field.left + m || x + r >= field.right - m || y - r <= field.top + m
                || y + r >= field.bottom - m;
    }

    private static float dist(float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        return Physics.length(dx, dy);
    }

    static final class RectGoals {
        final float goalCenterY;
        final float opponentGoalCenterX; // left (blue goal)
        final float aiGoalCenterX; // right (red goal)
        final float goalMouthHalfHeight;

        RectGoals(float goalCenterY, float opponentGoalCenterX, float aiGoalCenterX, float goalMouthHalfHeight) {
            this.goalCenterY = goalCenterY;
            this.opponentGoalCenterX = opponentGoalCenterX;
            this.aiGoalCenterX = aiGoalCenterX;
            this.goalMouthHalfHeight = goalMouthHalfHeight;
        }
    }
}
