package com.nitrogoal.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GameHost {

    public interface Listener {
        void onStatus(String message);
        void onClientConnected(InetAddress clientAddress);
        void onClientDisconnected(String reason);
    }

    private final Listener listener;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ServerSocket serverSocket;
    private Socket clientSocket;
    private DataInputStream in;
    private DataOutputStream out;

    private final NetProtocol.Input lastClientInput = new NetProtocol.Input();

    private Thread acceptThread;
    private Thread readThread;

    public GameHost(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        if (running.getAndSet(true)) return;
        acceptThread = new Thread(this::acceptLoop, "HostAccept");
        acceptThread.start();
    }

    public void stop() {
        running.set(false);
        closeQuietly();
    }

    public boolean isClientConnected() {
        Socket s = clientSocket;
        return s != null && s.isConnected() && !s.isClosed();
    }

    public NetProtocol.Input snapshotClientInput() {
        NetProtocol.Input r = new NetProtocol.Input();
        synchronized (lastClientInput) {
            r.left = lastClientInput.left;
            r.right = lastClientInput.right;
            r.accel = lastClientInput.accel;
            r.reverse = lastClientInput.reverse;
        }
        return r;
    }

    public void sendState(NetProtocol.State s) {
        DataOutputStream o = out;
        if (o == null) return;
        try {
            synchronized (o) {
                NetProtocol.writeState(o, s);
            }
        } catch (IOException e) {
            listener.onClientDisconnected("Send failed: " + e.getMessage());
            closeQuietly();
        }
    }

    private void acceptLoop() {
        try {
            listener.onStatus("Hosting on port " + NetConfig.PORT + "…");
            serverSocket = new ServerSocket(NetConfig.PORT);
            while (running.get()) {
                Socket s = serverSocket.accept();
                s.setTcpNoDelay(true);
                // single-client only: replace previous connection
                closeClientQuietly();
                clientSocket = s;
                in = new DataInputStream(s.getInputStream());
                out = new DataOutputStream(s.getOutputStream());
                listener.onClientConnected(s.getInetAddress());
                startReadThread();
            }
        } catch (IOException e) {
            if (running.get()) listener.onStatus("Host error: " + e.getMessage());
        } finally {
            closeQuietly();
        }
    }

    private void startReadThread() {
        readThread = new Thread(() -> {
            try {
                while (running.get() && isClientConnected()) {
                    NetProtocol.Input input = NetProtocol.readInput(in);
                    synchronized (lastClientInput) {
                        lastClientInput.left = input.left;
                        lastClientInput.right = input.right;
                        lastClientInput.accel = input.accel;
                        lastClientInput.reverse = input.reverse;
                    }
                }
            } catch (IOException e) {
                if (running.get()) listener.onClientDisconnected("Read failed: " + e.getMessage());
            } finally {
                closeClientQuietly();
            }
        }, "HostReadInputs");
        readThread.start();
    }

    private void closeClientQuietly() {
        try { if (in != null) in.close(); } catch (Exception ignored) {}
        try { if (out != null) out.close(); } catch (Exception ignored) {}
        try { if (clientSocket != null) clientSocket.close(); } catch (Exception ignored) {}
        in = null;
        out = null;
        clientSocket = null;
    }

    private void closeQuietly() {
        closeClientQuietly();
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        serverSocket = null;
    }
}


