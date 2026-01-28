package com.nitrogoal.game;

final class Physics {
    private Physics() {}

    static final int WALL_LEFT = 1;
    static final int WALL_RIGHT = 1 << 1;
    static final int WALL_TOP = 1 << 2;
    static final int WALL_BOTTOM = 1 << 3;

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float wrapAngleRad(float a) {
        while (a > Math.PI) a -= (float) (2 * Math.PI);
        while (a < -Math.PI) a += (float) (2 * Math.PI);
        return a;
    }

    static float length(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    static void resolveCircleVsWalls(Circle c, Rect r, float bounce) {
        resolveCircleVsWallsMask(c, r, bounce);
    }

    static int resolveCircleVsWallsMask(Circle c, Rect r, float bounce) {
        int mask = 0;
        // left/right
        if (c.x - c.radius < r.left) {
            c.x = r.left + c.radius;
            c.vx = Math.abs(c.vx) * bounce;
            mask |= WALL_LEFT;
        } else if (c.x + c.radius > r.right) {
            c.x = r.right - c.radius;
            c.vx = -Math.abs(c.vx) * bounce;
            mask |= WALL_RIGHT;
        }
        // top/bottom
        if (c.y - c.radius < r.top) {
            c.y = r.top + c.radius;
            c.vy = Math.abs(c.vy) * bounce;
            mask |= WALL_TOP;
        } else if (c.y + c.radius > r.bottom) {
            c.y = r.bottom - c.radius;
            c.vy = -Math.abs(c.vy) * bounce;
            mask |= WALL_BOTTOM;
        }
        return mask;
    }

    static void resolveCircleVsCircle(Circle a, Circle b, float bounce) {
        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float dist = length(dx, dy);
        float minDist = a.radius + b.radius;
        if (dist <= 0.0001f || dist >= minDist) return;

        float nx = dx / dist;
        float ny = dy / dist;
        float penetration = minDist - dist;

        // Separate equally
        a.x -= nx * penetration * 0.5f;
        a.y -= ny * penetration * 0.5f;
        b.x += nx * penetration * 0.5f;
        b.y += ny * penetration * 0.5f;

        // Relative velocity along normal
        float rvx = b.vx - a.vx;
        float rvy = b.vy - a.vy;
        float velAlongNormal = rvx * nx + rvy * ny;
        if (velAlongNormal > 0) return;

        float j = -(1 + bounce) * velAlongNormal * 0.5f; // equal mass
        float impulseX = j * nx;
        float impulseY = j * ny;

        a.vx -= impulseX;
        a.vy -= impulseY;
        b.vx += impulseX;
        b.vy += impulseY;
    }

    static final class Rect {
        final float left, top, right, bottom;

        Rect(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }
    }

    static final class Circle {
        float x, y;
        float vx, vy;
        final float radius;

        Circle(float x, float y, float radius) {
            this.x = x;
            this.y = y;
            this.radius = radius;
        }
    }
}


