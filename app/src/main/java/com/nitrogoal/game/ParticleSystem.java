package com.nitrogoal.game;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

public final class ParticleSystem {
    private final Particle[] particles;
    private final int capacity;
    private final Random random = new Random();

    public enum Type {
        SMOKE, FIRE, SPARK, BOOST
    }

    public ParticleSystem(int capacity) {
        this.capacity = capacity;
        this.particles = new Particle[capacity];
        for (int i = 0; i < capacity; i++) {
            this.particles[i] = new Particle();
        }
    }

    public void emit(float x, float y, int count, Type type) {
        int emitted = 0;
        for (int i = 0; i < capacity && emitted < count; i++) {
            if (particles[i].life <= 0f) {
                spawn(particles[i], x, y, type);
                emitted++;
            }
        }
    }

    private void spawn(Particle p, float x, float y, Type type) {
        p.reset();
        p.x = x;
        p.y = y;
        p.life = 1.0f;

        float speed, angle;

        switch (type) {
            case SMOKE:
                speed = 20f + random.nextFloat() * 20f;
                angle = random.nextFloat() * 6.28f;
                p.vx = (float) Math.cos(angle) * speed;
                p.vy = (float) Math.sin(angle) * speed;
                p.color = 0x88CCCCCC;
                p.decay = 1.5f + random.nextFloat();
                p.size = 6f + random.nextFloat() * 6f;
                break;
            case FIRE:
                speed = 40f + random.nextFloat() * 40f;
                angle = random.nextFloat() * 6.28f;
                p.vx = (float) Math.cos(angle) * speed;
                p.vy = (float) Math.sin(angle) * speed;
                p.color = 0xFFFF5500;
                p.decay = 2.0f + random.nextFloat() * 2f;
                p.size = 4f + random.nextFloat() * 4f;
                break;
            case SPARK:
                speed = 80f + random.nextFloat() * 120f;
                angle = random.nextFloat() * 6.28f;
                p.vx = (float) Math.cos(angle) * speed;
                p.vy = (float) Math.sin(angle) * speed;
                p.color = 0xFFFFFF88;
                p.decay = 3.0f + random.nextFloat() * 3f;
                p.size = 2f + random.nextFloat() * 2f;
                break;
            case BOOST:
                // Directional boost trails handled by caller setting vx/vy, but for now random
                // burst
                speed = 10f + random.nextFloat() * 30f;
                angle = random.nextFloat() * 6.28f;
                p.vx = (float) Math.cos(angle) * speed;
                p.vy = (float) Math.sin(angle) * speed;
                p.color = 0xFF00FFFF; // Cyan
                p.decay = 4.0f + random.nextFloat();
                p.size = 3f + random.nextFloat() * 3f;
                break;
        }
    }

    public void emitValid(float x, float y, float vx, float vy, int color, float size, float decay) {
        // Manual emit with specific properties
        for (int i = 0; i < capacity; i++) {
            if (particles[i].life <= 0f) {
                Particle p = particles[i];
                p.reset();
                p.x = x;
                p.y = y;
                p.vx = vx;
                p.vy = vy;
                p.color = color;
                p.size = size;
                p.decay = decay;
                p.life = 1.0f;
                return; // One at a time for manual control
            }
        }
    }

    public void update(float dt) {
        for (int i = 0; i < capacity; i++) {
            Particle p = particles[i];
            if (p.life > 0f) {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.life -= p.decay * dt;

                // Simple drag
                p.vx *= 0.95f;
                p.vy *= 0.95f;
            }
        }
    }

    public void draw(Canvas c, Paint p) {
        for (int i = 0; i < capacity; i++) {
            Particle part = particles[i];
            if (part.life > 0f) {
                int originalColor = part.color;
                int alpha = (originalColor >>> 24) & 0xFF;
                alpha = (int) (alpha * part.life);
                int color = (alpha << 24) | (originalColor & 0x00FFFFFF);

                p.setColor(color);
                c.drawCircle(part.x, part.y, part.size, p);
            }
        }
    }
}
