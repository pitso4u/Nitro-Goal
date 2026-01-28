package com.nitrogoal.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GameClient {

    public interface Listener {
        void onStatus(String message);
        void onDisconnected(String reason);
        void onState(NetProtocol.State state);
    }

    private final Listener listener;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;

    private final NetProtocol.Input localInput = new NetProtocol.Input();

    private Thread readThread;
    private Thread sendThread;

    public GameClient(Listener listener) {
        this.listener = listener;
    }

    public void connect(String hostIp) {
        if (running.getAndSet(true)) return;
        readThread = new Thread(() -> connectAndRead(hostIp), "ClientReadState");
        readThread.start();
        sendThread = new Thread(this::sendLoop, "ClientSendInput");
        sendThread.start();
    }

    public void stop() {
        running.set(false);
        closeQuietly();
    }

    public void setLocalInput(boolean left, boolean right, boolean accel, boolean reverse) {
        synchronized (localInput) {
            localInput.left = left;
            localInput.right = right;
            localInput.accel = accel;
            localInput.reverse = reverse;
        }
    }

    private void connectAndRead(String hostIp) {
        try {
            listener.onStatus("Connecting to " + hostIp + ":" + NetConfig.PORT + "…");
            socket = new Socket();
            socket.connect(new InetSocketAddress(hostIp, NetConfig.PORT), 4000);
            socket.setTcpNoDelay(true);
            in = new DataInputStream(socket.getInputStream());
            out = new DataOutputStream(socket.getOutputStream());
            listener.onStatus("Connected. Waiting for host…");

            while (running.get() && socket.isConnected() && !socket.isClosed()) {
                NetProtocol.State s = NetProtocol.readState(in);
                listener.onState(s);
            }
        } catch (IOException e) {
            if (running.get()) listener.onDisconnected("Client error: " + e.getMessage());
        } finally {
            closeQuietly();
        }
    }

    private void sendLoop() {
        // Send inputs at ~30Hz for lower perceived latency.
        while (running.get()) {
            try {
                Thread.sleep(33);
            } catch (InterruptedException ignored) {}
            DataOutputStream o = out;
            if (o == null) continue;
            NetProtocol.Input snap = new NetProtocol.Input();
            synchronized (localInput) {
                snap.left = localInput.left;
                snap.right = localInput.right;
                snap.accel = localInput.accel;
                snap.reverse = localInput.reverse;
            }
            try {
                synchronized (o) {
                    NetProtocol.writeInput(o, snap);
                }
            } catch (IOException e) {
                if (running.get()) listener.onDisconnected("Send failed: " + e.getMessage());
                closeQuietly();
            }
        }
    }

    private void closeQuietly() {
        try { if (in != null) in.close(); } catch (Exception ignored) {}
        try { if (out != null) out.close(); } catch (Exception ignored) {}
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
        in = null;
        out = null;
        socket = null;
    }
}


