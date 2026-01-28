package com.nitrogoal.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;

public final class Car {
    private final Physics.Circle body;

    private float angleRad;
    private float throttle; // -1..1 (reverse..forward)

    // Tunables per car (player vs AI)
    private final float accel;
    private final float reverseAccel;
    private final float maxSpeed;
    private final float turnRateRad;
    private final int color;

    private Bitmap sprite;
    private final Matrix spriteMatrix = new Matrix();
    // Our physics angle 0 points to the right. These sprites face "up", so rotate
    // by +90 degrees to match.
    // If a future sprite set faces a different direction, adjust via
    // setSpriteRotationOffsetDeg().
    private float spriteRotationOffsetDeg = 90f;

    // Render footprint (more rectangular than the physics circle).
    private float renderLengthMult = 2.9f; // * radius
    private float renderWidthMult = 1.7f; // * radius

    private float dynamicStatMult = 1.0f;

    public Car(float x, float y, int color, float accel, float reverseAccel, float maxSpeed, float turnRateRad) {
        this.body = new Physics.Circle(x, y, GameConfig.CAR_RADIUS_PX);
        this.color = color;
        this.accel = accel;
        this.reverseAccel = reverseAccel;
        this.maxSpeed = maxSpeed;
        this.turnRateRad = turnRateRad;
        this.angleRad = 0f;
    }

    public void setSprite(Bitmap sprite) {
        this.sprite = sprite;
    }

    public void setSpriteRotationOffsetDeg(float offsetDeg) {
        this.spriteRotationOffsetDeg = offsetDeg;
    }

    public void setRenderFootprint(float lengthMult, float widthMult) {
        this.renderLengthMult = lengthMult;
        this.renderWidthMult = widthMult;
    }

    public void setPosition(float x, float y) {
        body.x = x;
        body.y = y;
        body.vx = 0f;
        body.vy = 0f;
        throttle = 0f;
    }

    public void setDynamicStatMult(float mult) {
        this.dynamicStatMult = mult;
    }

    public float x() {
        return body.x;
    }

    public float y() {
        return body.y;
    }

    public float vx() {
        return body.vx;
    }

    public float vy() {
        return body.vy;
    }

    public float radius() {
        return body.radius;
    }

    Physics.Circle circle() {
        return body;
    }

    public float angleRad() {
        return angleRad;
    }

    public void setState(float x, float y, float vx, float vy, float angleRad) {
        body.x = x;
        body.y = y;
        body.vx = vx;
        body.vy = vy;
        this.angleRad = angleRad;
    }

    // Boost state
    private float boostEnergy = 1.0f; // 0..1
    private boolean isBoosting = false;

    public boolean isBoosting() {
        return isBoosting;
    }

    public float getBoostEnergy() {
        return boostEnergy;
    }

    public void update(boolean left, boolean right, boolean accelHeld, boolean reverseHeld, boolean boostHeld) {
        if (left)
            angleRad -= turnRateRad * dynamicStatMult;
        if (right)
            angleRad += turnRateRad * dynamicStatMult;
        angleRad = Physics.wrapAngleRad(angleRad);

        float currentAccel = accel * dynamicStatMult;
        float currentMaxSpeed = maxSpeed * dynamicStatMult;

        // Boost Logic
        isBoosting = false;
        if (boostHeld && accelHeld && boostEnergy > 0f) {
            isBoosting = true;
            currentAccel *= GameConfig.BOOST_ACCEL_MULT;
            currentMaxSpeed *= GameConfig.BOOST_MAX_SPEED_MULT;
            boostEnergy -= GameConfig.BOOST_DRAIN_RATE / 60f; // approx for 60fps
            if (boostEnergy < 0f)
                boostEnergy = 0f;
        } else {
            // Regen
            if (boostEnergy < 1.0f) {
                boostEnergy += GameConfig.BOOST_REGEN_RATE / 60f;
                if (boostEnergy > 1.0f)
                    boostEnergy = 1.0f;
            }
        }

        float ax = 0f;
        float ay = 0f;
        if (accelHeld) {
            throttle = 1f;
            ax += (float) Math.cos(angleRad) * currentAccel;
            ay += (float) Math.sin(angleRad) * currentAccel;
        } else if (reverseHeld) {
            throttle = -1f;
            ax -= (float) Math.cos(angleRad) * reverseAccel * dynamicStatMult;
            ay -= (float) Math.sin(angleRad) * reverseAccel * dynamicStatMult;
        } else {
            throttle = 0f;
        }

        body.vx += ax;
        body.vy += ay;

        // clamp speed
        float sp = Physics.length(body.vx, body.vy);
        if (sp > currentMaxSpeed) {
            float s = currentMaxSpeed / sp;
            body.vx *= s;
            body.vy *= s;
        }

        body.x += body.vx;
        body.y += body.vy;

        body.vx *= GameConfig.CAR_FRICTION;
        body.vy *= GameConfig.CAR_FRICTION;
    }

    // Overload for backward compatibility / AI generic update
    public void update(boolean left, boolean right, boolean accelHeld, boolean reverseHeld) {
        update(left, right, accelHeld, reverseHeld, false);
    }

    public void draw(Canvas c, Paint p, long nowMs) {
        float speed = Physics.length(body.vx, body.vy);
        float r = body.radius;
        float length = r * renderLengthMult;
        float width = r * renderWidthMult;

        // Subtle animation: bob + glow with speed (kept intentionally mild for
        // readability)
        float t = nowMs / 1000f;
        float bob = (float) Math.sin(t * 9.0f + (body.x + body.y) * 0.01f) * (1.2f + Math.min(1f, speed / 10f) * 1.8f);
        float glow = Math.min(1f, speed / 10f);

        // Shadow / neon underglow
        int glowAlpha = (int) (30 + glow * 60);
        p.setColor((glowAlpha << 24) | 0x22D3EE);
        c.save();
        c.translate(0f, 0f);
        c.drawOval(body.x - width * 0.55f, body.y - length * 0.35f + bob, body.x + width * 0.55f,
                body.y + length * 0.35f + bob, p);
        c.restore();

        // Boost flare when accelerating
        if (throttle > 0.5f) {
            float fx = (float) Math.cos(angleRad);
            float fy = (float) Math.sin(angleRad);
            float bx = body.x - fx * (length * 0.55f);
            float by = body.y - fy * (length * 0.55f);
            float flareLen = 10f + glow * 18f + (float) (Math.sin(t * 28f) * 4f);
            p.setColor(0x66FFFFFF);
            c.drawLine(bx, by, bx - fx * flareLen, by - fy * flareLen, p);
        }

        if (sprite != null) {
            float sx = width / sprite.getWidth();
            float sy = length / sprite.getHeight();

            spriteMatrix.reset();
            spriteMatrix.postScale(sx, sy);
            float deg = (float) Math.toDegrees(angleRad) + spriteRotationOffsetDeg;
            spriteMatrix.postRotate(deg, width * 0.5f, length * 0.5f);
            spriteMatrix.postTranslate(body.x - width * 0.5f, body.y - length * 0.5f + bob);

            c.drawBitmap(sprite, spriteMatrix, null);
            return;
        }

        // Fallback: rectangular car (not square), rotated to heading.
        c.save();
        c.translate(body.x, body.y + bob);
        c.rotate((float) Math.toDegrees(angleRad));
        p.setColor(color);
        c.drawRoundRect(-length * 0.5f, -width * 0.5f, length * 0.5f, width * 0.5f, 14f, 14f, p);
        p.setColor(0xAAFFFFFF);
        c.drawRoundRect(-length * 0.12f, -width * 0.30f, length * 0.30f, width * 0.30f, 10f, 10f, p);
        c.restore();
    }
}
