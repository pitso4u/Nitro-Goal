package com.nitrogoal.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Very small binary protocol:
 * - Client -> Host: INPUT packets (type=1)
 * - Host -> Client: STATE packets (type=2)
 *
 * We keep it fixed-format for speed and simplicity.
 */
public final class NetProtocol {
    private NetProtocol() {}

    public static final int MAGIC = 0x4E47504B; // "NGPK"

    public static final byte TYPE_INPUT = 1;
    public static final byte TYPE_STATE = 2;

    public static final class Input {
        public boolean left;
        public boolean right;
        public boolean accel;
        public boolean reverse;
    }

    public static final class State {
        public int seq;
        public long hostTimeMs;
        public boolean matchStarted;
        public int remainingSeconds;
        public int blueScore;
        public int redScore;

        public float blueX, blueY, blueVx, blueVy, blueAngle;
        public float redX, redY, redVx, redVy, redAngle;
        public float ballX, ballY, ballVx, ballVy, ballRotation, ballOmega;
    }

    public static void writeInput(DataOutputStream out, Input in) throws IOException {
        out.writeInt(MAGIC);
        out.writeInt(NetConfig.PROTOCOL_VERSION);
        out.writeByte(TYPE_INPUT);
        out.writeBoolean(in.left);
        out.writeBoolean(in.right);
        out.writeBoolean(in.accel);
        out.writeBoolean(in.reverse);
        out.flush();
    }

    public static Input readInput(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != MAGIC) throw new IOException("Bad magic");
        int ver = in.readInt();
        if (ver != NetConfig.PROTOCOL_VERSION) throw new IOException("Bad protocol version: " + ver);
        byte type = in.readByte();
        if (type != TYPE_INPUT) throw new IOException("Expected INPUT");
        Input r = new Input();
        r.left = in.readBoolean();
        r.right = in.readBoolean();
        r.accel = in.readBoolean();
        r.reverse = in.readBoolean();
        return r;
    }

    public static void writeState(DataOutputStream out, State s) throws IOException {
        out.writeInt(MAGIC);
        out.writeInt(NetConfig.PROTOCOL_VERSION);
        out.writeByte(TYPE_STATE);

        out.writeInt(s.seq);
        out.writeLong(s.hostTimeMs);
        out.writeBoolean(s.matchStarted);
        out.writeInt(s.remainingSeconds);
        out.writeInt(s.blueScore);
        out.writeInt(s.redScore);

        out.writeFloat(s.blueX); out.writeFloat(s.blueY); out.writeFloat(s.blueVx); out.writeFloat(s.blueVy); out.writeFloat(s.blueAngle);
        out.writeFloat(s.redX); out.writeFloat(s.redY); out.writeFloat(s.redVx); out.writeFloat(s.redVy); out.writeFloat(s.redAngle);
        out.writeFloat(s.ballX); out.writeFloat(s.ballY); out.writeFloat(s.ballVx); out.writeFloat(s.ballVy);
        out.writeFloat(s.ballRotation); out.writeFloat(s.ballOmega);
        out.flush();
    }

    public static State readState(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != MAGIC) throw new IOException("Bad magic");
        int ver = in.readInt();
        if (ver != NetConfig.PROTOCOL_VERSION) throw new IOException("Bad protocol version: " + ver);
        byte type = in.readByte();
        if (type != TYPE_STATE) throw new IOException("Expected STATE");

        State s = new State();
        s.seq = in.readInt();
        s.hostTimeMs = in.readLong();
        s.matchStarted = in.readBoolean();
        s.remainingSeconds = in.readInt();
        s.blueScore = in.readInt();
        s.redScore = in.readInt();

        s.blueX = in.readFloat(); s.blueY = in.readFloat(); s.blueVx = in.readFloat(); s.blueVy = in.readFloat(); s.blueAngle = in.readFloat();
        s.redX = in.readFloat(); s.redY = in.readFloat(); s.redVx = in.readFloat(); s.redVy = in.readFloat(); s.redAngle = in.readFloat();
        s.ballX = in.readFloat(); s.ballY = in.readFloat(); s.ballVx = in.readFloat(); s.ballVy = in.readFloat();
        s.ballRotation = in.readFloat(); s.ballOmega = in.readFloat();
        return s;
    }
}


