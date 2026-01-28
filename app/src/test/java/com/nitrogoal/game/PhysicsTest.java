package com.nitrogoal.game;

import org.junit.Test;

import static org.junit.Assert.*;

public class PhysicsTest {

    @Test
    public void resolveCircleVsWalls_pushesInsideAndBounces() {
        Physics.Rect bounds = new Physics.Rect(0f, 0f, 100f, 100f);
        Physics.Circle c = new Physics.Circle(5f, 50f, 10f);
        c.vx = -4f;

        Physics.resolveCircleVsWalls(c, bounds, 1.0f);

        assertTrue("circle should be inside left bound", c.x >= 10f - 0.0001f);
        assertTrue("velocity should bounce to the right", c.vx >= 0f);
    }

    @Test
    public void resolveCircleVsCircle_separatesOverlappingCircles() {
        Physics.Circle a = new Physics.Circle(0f, 0f, 10f);
        Physics.Circle b = new Physics.Circle(15f, 0f, 10f); // overlap by 5

        Physics.resolveCircleVsCircle(a, b, 1.0f);

        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        assertTrue("circles should no longer overlap", dist >= 20f - 0.01f);
    }

    @Test
    public void resolveCircleVsCircle_bouncesVelocitiesAlongNormal() {
        Physics.Circle a = new Physics.Circle(0f, 0f, 10f);
        Physics.Circle b = new Physics.Circle(19f, 0f, 10f); // slight overlap
        a.vx = 5f;
        b.vx = 0f;

        Physics.resolveCircleVsCircle(a, b, 1.0f);

        assertTrue("a should slow down after collision", a.vx < 5f);
        assertTrue("b should gain some velocity", b.vx > 0f);
    }
}


