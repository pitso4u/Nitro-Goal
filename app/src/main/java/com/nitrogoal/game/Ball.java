package com.nitrogoal.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

public final class Ball {
    private final Physics.Circle body;

    private Bitmap sprite;
    private final RectF dst = new RectF();
    private final Matrix matrix = new Matrix();

    // For visual rolling + a bit of "spin" feel.
    private float rotationRad = 0f;
    private float angularVelocity = 0f;

    public Ball(float x, float y) {
        this.body = new Physics.Circle(x, y, GameConfig.BALL_RADIUS_PX);
    }

    public void setSprite(Bitmap sprite) {
        this.sprite = sprite;
    }

    public void setPosition(float x, float y) {
        body.x = x;
        body.y = y;
        body.vx = 0f;
        body.vy = 0f;
        rotationRad = 0f;
        angularVelocity = 0f;
    }

    public float x() { return body.x; }
    public float y() { return body.y; }
    public float vx() { return body.vx; }
    public float vy() { return body.vy; }
    public float radius() { return body.radius; }
    Physics.Circle circle() { return body; }

    public void setState(float x, float y, float vx, float vy) {
        body.x = x;
        body.y = y;
        body.vx = vx;
        body.vy = vy;
    }

    public void setState(float x, float y, float vx, float vy, float rotationRad, float angularVelocity) {
        body.x = x;
        body.y = y;
        body.vx = vx;
        body.vy = vy;
        this.rotationRad = rotationRad;
        this.angularVelocity = angularVelocity;
    }

    public float rotationRad() { return rotationRad; }
    public float angularVelocity() { return angularVelocity; }

    void onWallBounce(int wallMask) {
        // Wall impacts reduce spin and can flip it depending on surface direction.
        if ((wallMask & (Physics.WALL_LEFT | Physics.WALL_RIGHT)) != 0) {
            angularVelocity = -angularVelocity * GameConfig.BALL_WALL_SPIN_DAMPING;
        }
        if ((wallMask & (Physics.WALL_TOP | Physics.WALL_BOTTOM)) != 0) {
            angularVelocity = -angularVelocity * GameConfig.BALL_WALL_SPIN_DAMPING;
        }
    }

    void applySpinFromTangent(float tangentImpulse) {
        angularVelocity += tangentImpulse * GameConfig.BALL_SPIN_FROM_TANGENT;
        angularVelocity = Physics.clamp(angularVelocity, -GameConfig.BALL_MAX_ANGULAR_VEL, GameConfig.BALL_MAX_ANGULAR_VEL);
    }

    public void addImpulse(float ix, float iy) {
        body.vx += ix;
        body.vy += iy;
    }

    public void update() {
        body.x += body.vx;
        body.y += body.vy;

        // Rolling: tie angular velocity loosely to linear speed (reduces "sliding" feel).
        float sp = Physics.length(body.vx, body.vy);
        float sign = ((body.vx * 0.8f + body.vy * 0.2f) >= 0f) ? 1f : -1f;
        float targetOmega = sign * (sp / Math.max(1f, body.radius));
        // Blend so collisions/spin can still influence it.
        angularVelocity += (targetOmega - angularVelocity) * 0.06f;
        angularVelocity = Physics.clamp(angularVelocity, -GameConfig.BALL_MAX_ANGULAR_VEL, GameConfig.BALL_MAX_ANGULAR_VEL);
        rotationRad = Physics.wrapAngleRad(rotationRad + angularVelocity);

        body.vx *= GameConfig.BALL_FRICTION;
        body.vy *= GameConfig.BALL_FRICTION;

        angularVelocity *= GameConfig.BALL_ANGULAR_DAMPING;
    }

    public void draw(Canvas c, Paint p) {
        if (sprite != null) {
            float r = body.radius;
            float diameter = r * 2f;

            float sx = diameter / sprite.getWidth();
            float sy = diameter / sprite.getHeight();
            float deg = (float) Math.toDegrees(rotationRad);

            matrix.reset();
            matrix.postScale(sx, sy);
            matrix.postRotate(deg, diameter * 0.5f, diameter * 0.5f);
            matrix.postTranslate(body.x - diameter * 0.5f, body.y - diameter * 0.5f);
            c.drawBitmap(sprite, matrix, null);
            return;
        }

        p.setColor(0xFFFFD54F); // amber-ish
        c.drawCircle(body.x, body.y, body.radius, p);
    }
}


