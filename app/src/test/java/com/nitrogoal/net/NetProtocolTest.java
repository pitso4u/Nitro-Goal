package com.nitrogoal.net;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

import static org.junit.Assert.*;

public class NetProtocolTest {

    @Test
    public void input_roundTrips() throws Exception {
        NetProtocol.Input in = new NetProtocol.Input();
        in.left = true;
        in.right = false;
        in.accel = true;
        in.reverse = false;

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(bos);
        NetProtocol.writeInput(dos, in);

        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(bos.toByteArray()));
        NetProtocol.Input out = NetProtocol.readInput(dis);

        assertEquals(in.left, out.left);
        assertEquals(in.right, out.right);
        assertEquals(in.accel, out.accel);
        assertEquals(in.reverse, out.reverse);
    }

    @Test
    public void state_roundTrips() throws Exception {
        NetProtocol.State s = new NetProtocol.State();
        s.seq = 42;
        s.hostTimeMs = 123456789L;
        s.matchStarted = true;
        s.remainingSeconds = 123;
        s.blueScore = 2;
        s.redScore = 1;
        s.blueX = 1.25f; s.blueY = 2.5f; s.blueVx = 0.1f; s.blueVy = -0.2f; s.blueAngle = 0.33f;
        s.redX = 5.25f; s.redY = 6.5f; s.redVx = 1.1f; s.redVy = -1.2f; s.redAngle = -2.33f;
        s.ballX = 9.0f; s.ballY = 10.0f; s.ballVx = 0.9f; s.ballVy = -0.9f;
        s.ballRotation = 0.77f;
        s.ballOmega = -0.12f;

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(bos);
        NetProtocol.writeState(dos, s);

        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(bos.toByteArray()));
        NetProtocol.State out = NetProtocol.readState(dis);

        assertEquals(s.seq, out.seq);
        assertEquals(s.hostTimeMs, out.hostTimeMs);
        assertEquals(s.matchStarted, out.matchStarted);
        assertEquals(s.remainingSeconds, out.remainingSeconds);
        assertEquals(s.blueScore, out.blueScore);
        assertEquals(s.redScore, out.redScore);

        assertEquals(s.blueX, out.blueX, 0.0001f);
        assertEquals(s.blueY, out.blueY, 0.0001f);
        assertEquals(s.blueVx, out.blueVx, 0.0001f);
        assertEquals(s.blueVy, out.blueVy, 0.0001f);
        assertEquals(s.blueAngle, out.blueAngle, 0.0001f);

        assertEquals(s.redX, out.redX, 0.0001f);
        assertEquals(s.redY, out.redY, 0.0001f);
        assertEquals(s.redVx, out.redVx, 0.0001f);
        assertEquals(s.redVy, out.redVy, 0.0001f);
        assertEquals(s.redAngle, out.redAngle, 0.0001f);

        assertEquals(s.ballX, out.ballX, 0.0001f);
        assertEquals(s.ballY, out.ballY, 0.0001f);
        assertEquals(s.ballVx, out.ballVx, 0.0001f);
        assertEquals(s.ballVy, out.ballVy, 0.0001f);
        assertEquals(s.ballRotation, out.ballRotation, 0.0001f);
        assertEquals(s.ballOmega, out.ballOmega, 0.0001f);
    }
}


