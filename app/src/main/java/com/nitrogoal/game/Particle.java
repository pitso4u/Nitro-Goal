package com.nitrogoal.game;

public final class Particle {
    public float x, y;
    public float vx, vy;
    public int color;
    public float life; // 0.0 to 1.0 (1.0 = full life)
    public float decay; // amount to subtract from life per second
    public float size;

    public void reset() {
        x = 0;
        y = 0;
        vx = 0;
        vy = 0;
        color = 0xFFFFFFFF;
        life = 0;
        decay = 1.0f;
        size = 1.0f;
    }
}
