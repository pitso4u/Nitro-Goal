package com.nitrogoal.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Enhanced top-down stadium rendering with lightweight, time-based animations.
 * Keeps the gameplay view top-down and readable (no perspective).
 */
final class StadiumRenderer {
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fieldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markingsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint neonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint neonGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalFramePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF field = new RectF();
    private final RectF leftGoal = new RectF();
    private final RectF rightGoal = new RectF();
    private final RectF tmpRect = new RectF();

    private float midX;
    private float midY;

    // Cached shaders
    private Shader fieldShader;
    private Shader vignetteShader;

    void onLayout(RectF fieldRect, RectF leftGoalRect, RectF rightGoalRect) {
        field.set(fieldRect);
        leftGoal.set(leftGoalRect);
        rightGoal.set(rightGoalRect);
        midX = (field.left + field.right) * 0.5f;
        midY = (field.top + field.bottom) * 0.5f;

        // Base field gradient (blue/purple cyber vibe)
        fieldShader = new LinearGradient(
                field.left, field.top,
                field.right, field.bottom,
                0xFF061A16, // deep teal
                0xFF140A24, // deep purple
                Shader.TileMode.CLAMP
        );
        fieldPaint.setShader(fieldShader);

        // Vignette around play area (keeps focus central)
        float radius = Math.max(field.width(), field.height()) * 0.75f;
        vignetteShader = new RadialGradient(
                midX, midY,
                radius,
                new int[]{0x00000000, 0xB0000000},
                new float[]{0.55f, 1f},
                Shader.TileMode.CLAMP
        );
        vignettePaint.setShader(vignetteShader);

        markingsPaint.setStyle(Paint.Style.STROKE);
        markingsPaint.setStrokeWidth(3f);
        markingsPaint.setColor(0x66E3F2FF);

        neonPaint.setStyle(Paint.Style.STROKE);
        neonPaint.setStrokeWidth(5f);
        neonPaint.setColor(0xFF38BDF8); // cyan neon

        neonGlowPaint.setStyle(Paint.Style.STROKE);
        neonGlowPaint.setStrokeWidth(16f);
        neonGlowPaint.setColor(0x4438BDF8);

        goalFramePaint.setStyle(Paint.Style.STROKE);
        goalFramePaint.setStrokeWidth(4f);
        goalFramePaint.setColor(0xFFB388FF); // purple

        goalGlowPaint.setStyle(Paint.Style.STROKE);
        goalGlowPaint.setStrokeWidth(14f);
        goalGlowPaint.setColor(0x33B388FF);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1.5f);
        gridPaint.setColor(0x2210B981); // subtle green

        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(0xFF020617); // near-black outside field
    }

    void draw(Canvas c, long nowMs) {
        // Outside field
        c.drawPaint(bgPaint);

        // Field base
        c.drawRect(field, fieldPaint);

        // Animated subtle grid drift
        drawGrid(c, nowMs);

        // Mid line + center circle (neon)
        c.drawLine(midX, field.top, midX, field.bottom, markingsPaint);
        c.drawCircle(midX, midY, 90f, markingsPaint);

        // Neon boundary with pulse glow
        drawNeonBoundary(c, nowMs);

        // Goals with glow + "energy barrier" effect
        drawGoals(c, nowMs);

        // Light sweep across field (very subtle)
        drawLightSweep(c, nowMs);

        // Vignette overlay
        c.drawRect(field, vignettePaint);
    }

    private void drawGrid(Canvas c, long nowMs) {
        float spacing = 56f;
        float speed = 18f; // px/sec
        float offset = (nowMs / 1000f) * speed;
        float ox = offset % spacing;
        float oy = (offset * 0.7f) % spacing;

        // Vertical lines
        for (float x = field.left + ox; x <= field.right; x += spacing) {
            c.drawLine(x, field.top, x, field.bottom, gridPaint);
        }
        // Horizontal lines
        for (float y = field.top + oy; y <= field.bottom; y += spacing) {
            c.drawLine(field.left, y, field.right, y, gridPaint);
        }
    }

    private void drawNeonBoundary(Canvas c, long nowMs) {
        float t = nowMs / 1000f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 2.2f);
        int glowAlpha = (int) (40 + pulse * 80); // 40..120
        int coreAlpha = (int) (180 + pulse * 60); // 180..240

        neonGlowPaint.setAlpha(glowAlpha);
        neonPaint.setAlpha(coreAlpha);

        // Slightly rounded feel by drawing multiple strokes
        c.drawRect(field, neonGlowPaint);
        c.drawRect(field, neonPaint);

        // Second hue glow (purple) to match cyber theme
        neonGlowPaint.setColor(0x44A78BFA);
        neonGlowPaint.setAlpha((int) (20 + pulse * 60));
        c.drawRect(field, neonGlowPaint);

        // Restore cyan color for next frame
        neonGlowPaint.setColor(0x4438BDF8);
    }

    private void drawGoals(Canvas c, long nowMs) {
        float t = nowMs / 1000f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 3.1f + 0.9f);
        int glowAlpha = (int) (25 + pulse * 70);
        int frameAlpha = (int) (170 + pulse * 70);

        goalGlowPaint.setAlpha(glowAlpha);
        goalFramePaint.setAlpha(frameAlpha);

        // Left goal frame glow + core
        c.drawRect(leftGoal, goalGlowPaint);
        c.drawRect(leftGoal, goalFramePaint);

        // Right goal frame glow + core
        c.drawRect(rightGoal, goalGlowPaint);
        c.drawRect(rightGoal, goalFramePaint);

        // "Energy barrier" in mouth (animated scan lines)
        drawEnergyBarrier(c, leftGoal, nowMs, true);
        drawEnergyBarrier(c, rightGoal, nowMs, false);
    }

    private void drawEnergyBarrier(Canvas c, RectF goal, long nowMs, boolean leftSide) {
        float mouthLeft = leftSide ? goal.right : goal.left;
        float mouthRight = leftSide ? goal.right + 18f : goal.left - 18f;

        tmpRect.set(
                Math.min(mouthLeft, mouthRight),
                goal.top,
                Math.max(mouthLeft, mouthRight),
                goal.bottom
        );

        // Animated stripes
        Paint p = markingsPaint;
        int base = 0xFF22D3EE;
        float spacing = 10f;
        float speed = 60f; // px/sec
        float offset = ((nowMs / 1000f) * speed) % spacing;

        for (float y = tmpRect.top + offset; y < tmpRect.bottom; y += spacing) {
            int a = 28 + (int) (18 * Math.sin((y + nowMs * 0.01f) * 0.12f));
            p.setColor((a << 24) | (base & 0x00FFFFFF));
            c.drawLine(tmpRect.left, y, tmpRect.right, y, p);
        }

        // restore markings paint color
        p.setColor(0x66E3F2FF);
    }

    private void drawLightSweep(Canvas c, long nowMs) {
        float t = nowMs / 1000f;
        float sweepW = field.width() * 0.28f;
        float x = field.left + (float) (((t * 0.09f) % 1f) * (field.width() + sweepW)) - sweepW;

        Shader s = new LinearGradient(
                x, field.top,
                x + sweepW, field.top,
                new int[]{0x00000000, 0x120EA5E9, 0x00000000},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        );
        sweepPaint.setShader(s);
        sweepPaint.setStyle(Paint.Style.FILL);
        c.drawRect(field, sweepPaint);
        sweepPaint.setShader(null);
    }
}


