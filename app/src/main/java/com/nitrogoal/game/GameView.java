package com.nitrogoal.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import com.nitrogoal.R;
import com.nitrogoal.audio.AudioPolicy;
import com.nitrogoal.audio.SoundManager;
import com.nitrogoal.net.GameClient;
import com.nitrogoal.net.GameHost;
import com.nitrogoal.net.NetProtocol;

public final class GameView extends SurfaceView implements Runnable {

    public interface BoolSource {
        boolean get();
    }

    public interface InputSource {
        boolean left();

        boolean right();

        boolean accel();

        boolean reverse();

        boolean boost();
    }

    public interface GameEvents {
        void onHudUpdated(int blueScore, int redScore, String timeRemainingText);

        void onGameOver(int blueScore, int redScore);

        void onStatus(String message);
    }

    public enum Mode {
        SINGLE, HOST, CLIENT
    }

    private Thread gameThread;
    private volatile boolean isRunning = false;

    private final SurfaceHolder holder;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private InputSource inputSource = new InputSource() {
        @Override
        public boolean left() {
            return false;
        }

        @Override
        public boolean right() {
            return false;
        }

        @Override
        public boolean accel() {
            return false;
        }

        @Override
        public boolean reverse() {
            return false;
        }

        @Override
        public boolean boost() {
            return false;
        }
    };
    private GameEvents gameEvents;
    private SoundManager soundManager;

    private int screenW;
    private int screenH;

    private Physics.Rect fieldRect;
    private RectF fieldRectF;
    private RectF leftGoalRect;
    private RectF rightGoalRect;

    private Car player;
    private Car cpu;
    private Ball ball;

    private float aiDifficultyBoost = 1.0f;

    private Bitmap playerSprite;
    private Bitmap enemySprite;
    private Bitmap ballSprite;

    private final StadiumRenderer stadiumRenderer = new StadiumRenderer();
    private final ParticleSystem particleSystem = new ParticleSystem(300);

    private int blueScore = 0;
    private int redScore = 0;

    private boolean matchStarted = false;
    private long matchStartMs = 0L;

    private long lastHudPushMs = 0L;

    // Audio throttles/state
    private int lastFinalCountdownSecond = -1;
    private long goalDuckUntilMs = 0L;
    private long lastBallBounceSfxMs = 0L;
    private long lastCarCarSfxMs = 0L;
    private long lastPlayerWallSfxMs = 0L;
    private long lastCpuWallSfxMs = 0L;
    private long lastPlayerBallHitSfxMs = 0L;
    private long lastCpuBallHitSfxMs = 0L;

    private float shakeAmplitude = 0f;

    private Mode mode = Mode.SINGLE;
    private GameHost host;
    private GameClient client;

    private static final class NetSample {
        final NetProtocol.State state;
        final long recvMs;

        NetSample(NetProtocol.State state, long recvMs) {
            this.state = state;
            this.recvMs = recvMs;
        }
    }

    private final Object netLock = new Object();
    private NetSample netA;
    private NetSample netB;

    private long lastNetSendMs = 0L;
    private int hostSeq = 0;
    private final EnemyAI enemyAI = new EnemyAI();
    private long lastAiTickMs = 0L;

    public GameView(Context context) {
        this(context, null);
    }

    public GameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        holder = getHolder();
        setFocusable(true);
    }

    public void setInputSource(BoolSource left, BoolSource right, BoolSource accel, BoolSource reverse,
            BoolSource boost) {
        this.inputSource = new InputSource() {
            @Override
            public boolean left() {
                return left.get();
            }

            @Override
            public boolean right() {
                return right.get();
            }

            @Override
            public boolean accel() {
                return accel.get();
            }

            @Override
            public boolean reverse() {
                return reverse.get();
            }

            @Override
            public boolean boost() {
                return boost.get();
            }
        };
    }

    public void setGameEvents(GameEvents events) {
        this.gameEvents = events;
    }

    public void setSoundManager(SoundManager soundManager) {
        this.soundManager = soundManager;
    }

    public boolean isMatchStarted() {
        return matchStarted;
    }

    public Mode getMode() {
        return mode;
    }

    public void setModeSingle() {
        stopNetworking();
        mode = Mode.SINGLE;
        if (gameEvents != null)
            gameEvents.onStatus("Singleplayer");
    }

    public void startHosting() {
        stopNetworking();
        mode = Mode.HOST;
        host = new GameHost(new GameHost.Listener() {
            @Override
            public void onStatus(String message) {
                if (gameEvents != null)
                    gameEvents.onStatus(message);
            }

            @Override
            public void onClientConnected(java.net.InetAddress clientAddress) {
                if (gameEvents != null)
                    gameEvents.onStatus("Client connected: " + clientAddress.getHostAddress());
            }

            @Override
            public void onClientDisconnected(String reason) {
                if (gameEvents != null)
                    gameEvents.onStatus("Client disconnected: " + reason);
            }
        });
        host.start();
    }

    public void joinHost(String hostIp) {
        stopNetworking();
        mode = Mode.CLIENT;
        client = new GameClient(new GameClient.Listener() {
            @Override
            public void onStatus(String message) {
                if (gameEvents != null)
                    gameEvents.onStatus(message);
            }

            @Override
            public void onDisconnected(String reason) {
                if (gameEvents != null)
                    gameEvents.onStatus("Disconnected: " + reason);
            }

            @Override
            public void onState(NetProtocol.State state) {
                long now = System.currentTimeMillis();
                synchronized (netLock) {
                    netA = netB;
                    netB = new NetSample(state, now);
                }
            }
        });
        client.connect(hostIp);
    }

    public void stopNetworking() {
        if (host != null) {
            host.stop();
            host = null;
        }
        if (client != null) {
            client.stop();
            client = null;
        }
        synchronized (netLock) {
            netA = null;
            netB = null;
        }
        lastNetSendMs = 0L;
        hostSeq = 0;
    }

    public void startMatch() {
        matchStarted = true;
        matchStartMs = System.currentTimeMillis();
        blueScore = 0;
        redScore = 0;
        lastFinalCountdownSecond = -1;
        lastAiTickMs = 0L;
        enemyAI.reset(System.currentTimeMillis());
        aiDifficultyBoost = 1.0f;
        resetPositions();
        pushHud(true);
    }

    public void resetToStartScreen() {
        matchStarted = false;
        blueScore = 0;
        redScore = 0;
        lastFinalCountdownSecond = -1;
        stopGameplayLoops();
        lastAiTickMs = 0L;
        enemyAI.reset(System.currentTimeMillis());
        aiDifficultyBoost = 1.0f;
        resetPositions();
        pushHud(true);
    }

    public void resume() {
        if (isRunning)
            return;
        isRunning = true;
        gameThread = new Thread(this, "GameThread");
        gameThread.start();
    }

    public void pause() {
        stopNetworking();
        stopGameplayLoops();
        isRunning = false;
        if (gameThread != null) {
            try {
                gameThread.join();
            } catch (InterruptedException ignored) {
            }
        }
    }

    @Override
    public void run() {
        final long targetFrameMs = 1000L / 60L;
        long lastFrame = System.currentTimeMillis();

        while (isRunning) {
            long now = System.currentTimeMillis();
            long dt = now - lastFrame;
            if (dt < targetFrameMs) {
                try {
                    Thread.sleep(targetFrameMs - dt);
                } catch (InterruptedException ignored) {
                }
                continue;
            }
            lastFrame = now;

            update();
            drawFrame();
        }
    }

    private void ensureWorld() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0)
            return;
        if (w == screenW && h == screenH && fieldRect != null)
            return;

        screenW = w;
        screenH = h;

        // Load sprites (once). If they fail to load, we fall back to shapes.
        if (playerSprite == null || enemySprite == null || ballSprite == null) {
            try {
                playerSprite = BitmapFactory.decodeResource(getResources(), R.drawable.player_small);
                enemySprite = BitmapFactory.decodeResource(getResources(), R.drawable.enemy_small);
                ballSprite = BitmapFactory.decodeResource(getResources(), R.drawable.ball);
            } catch (Exception ignored) {
                playerSprite = null;
                enemySprite = null;
                ballSprite = null;
            }
        }

        float pad = GameConfig.FIELD_PADDING_PX;
        fieldRect = new Physics.Rect(pad, pad, screenW - pad, screenH - pad);
        fieldRectF = new RectF(fieldRect.left, fieldRect.top, fieldRect.right, fieldRect.bottom);

        float goalHeight = (fieldRect.bottom - fieldRect.top) * GameConfig.GOAL_MOUTH_HEIGHT_FRACTION;
        float goalTop = (fieldRect.top + fieldRect.bottom - goalHeight) * 0.5f;
        float goalBottom = goalTop + goalHeight;
        float goalDepth = 26f;

        leftGoalRect = new RectF(fieldRect.left - goalDepth, goalTop, fieldRect.left, goalBottom);
        rightGoalRect = new RectF(fieldRect.right, goalTop, fieldRect.right + goalDepth, goalBottom);

        stadiumRenderer.onLayout(fieldRectF, leftGoalRect, rightGoalRect);

        player = new Car(
                fieldRect.left + (fieldRect.right - fieldRect.left) * 0.25f,
                (fieldRect.top + fieldRect.bottom) * 0.5f,
                0xFF1976D2,
                GameConfig.CAR_ACCEL,
                GameConfig.CAR_REVERSE_ACCEL,
                GameConfig.CAR_MAX_SPEED,
                GameConfig.CAR_TURN_RATE_RAD);
        cpu = new Car(
                fieldRect.left + (fieldRect.right - fieldRect.left) * 0.75f,
                (fieldRect.top + fieldRect.bottom) * 0.5f,
                0xFFD32F2F,
                GameConfig.CAR_ACCEL * GameConfig.AI_ACCEL_MULT,
                GameConfig.CAR_REVERSE_ACCEL * GameConfig.AI_ACCEL_MULT,
                GameConfig.CAR_MAX_SPEED * GameConfig.AI_MAX_SPEED_MULT,
                GameConfig.CAR_TURN_RATE_RAD * GameConfig.AI_TURN_MULT);

        ball = new Ball((fieldRect.left + fieldRect.right) * 0.5f, (fieldRect.top + fieldRect.bottom) * 0.5f);
        // Attach sprites (if present). Sprites are drawn scaled to the physics radius.
        player.setSprite(playerSprite);
        cpu.setSprite(enemySprite);
        ball.setSprite(ballSprite);
        cpu.setDynamicStatMult(aiDifficultyBoost);
        resetPositions();
    }

    private void resetPositions() {
        if (fieldRect == null)
            return;
        player.setPosition(
                fieldRect.left + (fieldRect.right - fieldRect.left) * 0.25f,
                (fieldRect.top + fieldRect.bottom) * 0.5f);
        cpu.setPosition(
                fieldRect.left + (fieldRect.right - fieldRect.left) * 0.75f,
                (fieldRect.top + fieldRect.bottom) * 0.5f);
        ball.setPosition((fieldRect.left + fieldRect.right) * 0.5f, (fieldRect.top + fieldRect.bottom) * 0.5f);
        enemyAI.reset(System.currentTimeMillis());
    }

    private void update() {
        ensureWorld();
        if (fieldRect == null)
            return;

        if (mode == Mode.CLIENT) {
            // Send local input to host.
            if (client != null) {
                client.setLocalInput(inputSource.left(), inputSource.right(), inputSource.accel(),
                        inputSource.reverse());
            }

            // HUD comes from newest state; drawing uses interpolation in drawFrame().
            NetSample latest;
            synchronized (netLock) {
                latest = netB;
            }
            if (latest != null) {
                pushHud(false, latest.state.remainingSeconds, latest.state.matchStarted, latest.state.blueScore,
                        latest.state.redScore);
                if (latest.state.matchStarted && latest.state.remainingSeconds <= 0 && gameEvents != null) {
                    gameEvents.onGameOver(latest.state.blueScore, latest.state.redScore);
                }
            } else {
                pushHud(false);
            }
            return;
        }

        if (!matchStarted) {
            // Keep pushing the HUD in "3:00" state while on the start screen.
            stopGameplayLoops();
            pushHud(false);
            return;
        }

        int remaining = secondsRemaining();
        maybePlayFinalCountdown(remaining);
        if (remaining <= 0) {
            matchStarted = false;
            stopGameplayLoops();
            pushHud(true);
            if (gameEvents != null)
                gameEvents.onGameOver(blueScore, redScore);
            return;
        }

        // Particle System Update
        float dtSec = 1f / 60f; // Approx
        particleSystem.update(dtSec);
        if (shakeAmplitude > 0f) {
            shakeAmplitude -= 0.8f;
            if (shakeAmplitude < 0f)
                shakeAmplitude = 0f;
        }

        // Host or singleplayer simulation.
        // Player 1 (Blue): local device input
        player.update(inputSource.left(), inputSource.right(), inputSource.accel(), inputSource.reverse(),
                inputSource.boost());

        // Boost Trails
        if (player.isBoosting()) {
            float bx = player.x() - (float) Math.cos(player.angleRad()) * player.radius() * 2f;
            float by = player.y() - (float) Math.sin(player.angleRad()) * player.radius() * 2f;
            particleSystem.emit(bx, by, 1, ParticleSystem.Type.BOOST);
        }

        if (mode == Mode.HOST && host != null && host.isClientConnected()) {
            // Player 2 (Red): remote input from client
            NetProtocol.Input inp = host.snapshotClientInput();
            cpu.update(inp.left, inp.right, inp.accel, inp.reverse); // No boost for remote/AI yet (simplified)
        } else {
            // Fallback: AI (singleplayer, or host waiting for client)
            updateAi(remaining);
        }

        // Ball update
        ball.update();

        // Walls
        int playerWallMask = Physics.resolveCircleVsWallsMask(player.circle(), fieldRect, 0.35f);
        if (playerWallMask != 0) {
            maybePlayCarWall(true);
            particleSystem.emit(player.x(), player.y(), 5, ParticleSystem.Type.SPARK);
            shakeAmplitude = 2f;
        }
        int cpuWallMask = Physics.resolveCircleVsWallsMask(cpu.circle(), fieldRect, 0.35f);
        if (cpuWallMask != 0) {
            maybePlayCarWall(false);
            particleSystem.emit(cpu.x(), cpu.y(), 5, ParticleSystem.Type.SPARK);
        }
        int wallMask = Physics.resolveCircleVsWallsMask(ball.circle(), fieldRect, GameConfig.BALL_BOUNCE);
        if (wallMask != 0) {
            ball.onWallBounce(wallMask);
            maybePlayBallBounce();
            particleSystem.emit(ball.x(), ball.y(), 3, ParticleSystem.Type.SPARK);
        }

        // Car vs ball
        float hitPlayer = resolveCarBall(player, ball);
        if (hitPlayer > 0f) {
            maybePlayBallHit(true, hitPlayer);
            particleSystem.emit(ball.x(), ball.y(), 8, ParticleSystem.Type.SMOKE);
            shakeAmplitude = 1f + hitPlayer * 1f;
        }
        float hitCpu = resolveCarBall(cpu, ball);
        if (hitCpu > 0f) {
            maybePlayBallHit(false, hitCpu);
            particleSystem.emit(ball.x(), ball.y(), 8, ParticleSystem.Type.SMOKE);
        }

        // Car vs car
        Physics.Circle playerCircle = player.circle();
        Physics.Circle cpuCircle = cpu.circle();
        float dx = cpuCircle.x - playerCircle.x;
        float dy = cpuCircle.y - playerCircle.y;
        float dist = Physics.length(dx, dy);
        float minDist = playerCircle.radius + cpuCircle.radius;
        boolean carCollision = dist < minDist && dist > 0.0001f;

        maybePlayCarCar();
        if (carCollision) {
            Physics.resolveCircleVsCircle(playerCircle, cpuCircle, 0.85f);
            particleSystem.emit((player.x() + cpu.x()) * 0.5f, (player.y() + cpu.y()) * 0.5f, 10,
                    ParticleSystem.Type.FIRE);
            shakeAmplitude = 3f;
        }

        // Goal detection: ball crosses into goal mouth beyond field boundary.
        checkGoals();

        updateGameplayLoops();
        maybeUnduckMusic();

        pushHud(false);

        // Host sends state snapshots to client (~30Hz)
        if (mode == Mode.HOST && host != null && host.isClientConnected()) {
            long now = System.currentTimeMillis();
            if (now - lastNetSendMs >= 33L) {
                lastNetSendMs = now;
                NetProtocol.State s = new NetProtocol.State();
                s.seq = ++hostSeq;
                s.hostTimeMs = now;
                s.matchStarted = matchStarted;
                s.remainingSeconds = secondsRemaining();
                s.blueScore = blueScore;
                s.redScore = redScore;

                s.blueX = player.x();
                s.blueY = player.y();
                s.blueVx = player.vx();
                s.blueVy = player.vy();
                s.blueAngle = player.angleRad();
                s.redX = cpu.x();
                s.redY = cpu.y();
                s.redVx = cpu.vx();
                s.redVy = cpu.vy();
                s.redAngle = cpu.angleRad();
                s.ballX = ball.x();
                s.ballY = ball.y();
                s.ballVx = ball.vx();
                s.ballVy = ball.vy();
                s.ballRotation = ball.rotationRad();
                s.ballOmega = ball.angularVelocity();

                host.sendState(s);
            }
        }
    }

    private float resolveCarBall(Car car, Ball ball) {
        // Custom collision resolver to add tangential friction/spin for the ball.
        Physics.Circle a = car.circle();
        Physics.Circle b = ball.circle();

        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float dist = Physics.length(dx, dy);
        float minDist = a.radius + b.radius;
        if (dist <= 0.0001f || dist >= minDist)
            return 0f;

        float nx = dx / dist;
        float ny = dy / dist;
        float penetration = minDist - dist;

        // Treat car as heavier (moves less on impact)
        float carMove = 0.20f;
        float ballMove = 0.80f;
        a.x -= nx * penetration * carMove;
        a.y -= ny * penetration * carMove;
        b.x += nx * penetration * ballMove;
        b.y += ny * penetration * ballMove;

        // Relative velocity
        float rvx = b.vx - a.vx;
        float rvy = b.vy - a.vy;
        float velAlongNormal = rvx * nx + rvy * ny;
        if (velAlongNormal > 0)
            return 0f;

        // Impulse along normal (car heavier)
        float invMassCar = 0.25f;
        float invMassBall = 1.00f;
        float invMassSum = invMassCar + invMassBall;
        float bounce = 1.02f;

        float j = -(1f + bounce) * velAlongNormal / invMassSum;
        float impulseX = j * nx;
        float impulseY = j * ny;

        a.vx -= impulseX * invMassCar;
        a.vy -= impulseY * invMassCar;
        b.vx += impulseX * invMassBall;
        b.vy += impulseY * invMassBall;

        // Tangential friction -> reduces sliding and creates spin.
        float tx = -ny;
        float ty = nx;
        float vt = rvx * tx + rvy * ty;
        float jt = -vt / invMassSum;
        float maxFriction = j * GameConfig.BALL_TANGENTIAL_FRICTION;
        jt = Physics.clamp(jt, -maxFriction, maxFriction);

        float fX = jt * tx;
        float fY = jt * ty;
        a.vx -= fX * invMassCar;
        a.vy -= fY * invMassCar;
        b.vx += fX * invMassBall;
        b.vy += fY * invMassBall;

        ball.applySpinFromTangent(jt);
        return Math.abs(j);
    }

    private void updateAi(int remainingSeconds) {
        long now = System.currentTimeMillis();
        float dt = 1f / 60f;
        if (lastAiTickMs != 0L) {
            long ms = Math.max(1L, now - lastAiTickMs);
            dt = Math.min(0.06f, ms / 1000f);
        }
        lastAiTickMs = now;

        float goalCenterY = (leftGoalRect.top + leftGoalRect.bottom) * 0.5f;
        float goalMouthHalf = (leftGoalRect.bottom - leftGoalRect.top) * 0.5f;
        EnemyAI.RectGoals goals = new EnemyAI.RectGoals(
                goalCenterY,
                fieldRect.left,
                fieldRect.right,
                goalMouthHalf);

        EnemyAI.Output o = enemyAI.tick(
                now,
                dt,
                fieldRect,
                goals,
                cpu,
                player,
                ball,
                remainingSeconds,
                redScore,
                blueScore);
        cpu.update(o.left, o.right, o.accel, o.reverse, o.boost);
    }

    private void checkGoals() {
        Physics.Circle bc = ball.circle();
        float goalTop = leftGoalRect.top;
        float goalBottom = leftGoalRect.bottom;
        boolean inMouth = (bc.y > goalTop && bc.y < goalBottom);

        if (inMouth && (bc.x - bc.radius) <= fieldRect.left) {
            // ball into LEFT goal => red scores
            redScore++;
            onGoalScored();
            resetPositions();
        } else if (inMouth && (bc.x + bc.radius) >= fieldRect.right) {
            // ball into RIGHT goal => blue scores
            blueScore++;
            onGoalScored();
            resetPositions();
        }
    }

    private void onGoalScored() {
        int totalGoals = redScore + blueScore;
        aiDifficultyBoost = 1.0f + (totalGoals * GameConfig.AI_GOAL_BOOST_FACTOR);
        if (cpu != null)
            cpu.setDynamicStatMult(aiDifficultyBoost);

        if (soundManager == null)
            return;
        soundManager.duckMusicForGoal();
        goalDuckUntilMs = System.currentTimeMillis() + 1500L;
        soundManager.play(SoundManager.SfxGroup.GOAL_SCORE, 1.0f, 1.0f);
        soundManager.play(SoundManager.SfxGroup.CROWD_GOAL, 1.0f, 1.0f);
    }

    private void maybeUnduckMusic() {
        if (soundManager == null)
            return;
        if (goalDuckUntilMs == 0L)
            return;
        if (System.currentTimeMillis() >= goalDuckUntilMs) {
            goalDuckUntilMs = 0L;
            soundManager.unduckMusicAfterGoal();
        }
    }

    private void maybePlayFinalCountdown(int remainingSeconds) {
        if (soundManager == null)
            return;
        if (remainingSeconds <= 0 || remainingSeconds > 3)
            return;
        if (remainingSeconds == lastFinalCountdownSecond)
            return;
        lastFinalCountdownSecond = remainingSeconds;
        if (remainingSeconds == 3) {
            soundManager.play(SoundManager.SfxGroup.COUNTDOWN_3, 0.9f, 1.0f);
        } else if (remainingSeconds == 2) {
            soundManager.play(SoundManager.SfxGroup.COUNTDOWN_2, 0.9f, 1.0f);
        } else {
            soundManager.play(SoundManager.SfxGroup.COUNTDOWN_1, 0.9f, 1.0f);
        }
    }

    private void maybePlayBallBounce() {
        if (soundManager == null)
            return;
        long now = System.currentTimeMillis();
        if (now - lastBallBounceSfxMs < 120L)
            return;
        lastBallBounceSfxMs = now;
        soundManager.play(SoundManager.SfxGroup.BALL_BOUNCE, 0.7f, 1.0f);
    }

    private void maybePlayCarCar() {
        if (soundManager == null)
            return;
        Physics.Circle a = player.circle();
        Physics.Circle b = cpu.circle();
        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float dist = Physics.length(dx, dy);
        float minDist = a.radius + b.radius;
        if (dist >= minDist)
            return;

        float rvx = b.vx - a.vx;
        float rvy = b.vy - a.vy;
        float relSpeed = Physics.length(rvx, rvy);
        if (relSpeed < 4.5f)
            return;

        long now = System.currentTimeMillis();
        if (now - lastCarCarSfxMs < 200L)
            return;
        lastCarCarSfxMs = now;
        soundManager.play(SoundManager.SfxGroup.CAR_CAR, 0.85f, 1.0f);
    }

    private void maybePlayCarWall(boolean isPlayer) {
        if (soundManager == null)
            return;
        long now = System.currentTimeMillis();
        long last = isPlayer ? lastPlayerWallSfxMs : lastCpuWallSfxMs;
        if (now - last < 180L)
            return;

        Car car = isPlayer ? player : cpu;
        float speed = Physics.length(car.vx(), car.vy());
        if (speed < 4.0f)
            return;

        if (isPlayer)
            lastPlayerWallSfxMs = now;
        else
            lastCpuWallSfxMs = now;
        soundManager.play(SoundManager.SfxGroup.CAR_WALL, 0.75f, 1.0f);
    }

    private void maybePlayBallHit(boolean isPlayerCar, float impactStrength) {
        if (soundManager == null)
            return;
        if (impactStrength < 0.6f)
            return;
        long now = System.currentTimeMillis();
        long last = isPlayerCar ? lastPlayerBallHitSfxMs : lastCpuBallHitSfxMs;
        if (now - last < 120L)
            return;
        if (isPlayerCar)
            lastPlayerBallHitSfxMs = now;
        else
            lastCpuBallHitSfxMs = now;
        soundManager.play(SoundManager.SfxGroup.BALL_HIT, 0.9f, 1.0f);
    }

    private void updateGameplayLoops() {
        if (soundManager == null)
            return;

        // Ball roll loop (quiet, only when actually moving).
        float ballSpeed = Physics.length(ball.vx(), ball.vy());
        if (ballSpeed > 2.3f) {
            float vol = Math.min(0.22f, 0.10f + (ballSpeed / 20f) * 0.12f);
            float rate = clamp(0.90f + (ballSpeed / 20f) * 0.35f, 0.75f, 1.35f);
            soundManager.startBallRollLoop(vol, rate);
        } else {
            soundManager.stopBallRollLoop();
        }

        // Engine/drift/reverse loops: based on local player's state (matches
        // single/host view).
        boolean left = inputSource.left();
        boolean right = inputSource.right();
        boolean accel = inputSource.accel();
        boolean reverse = inputSource.reverse();

        AudioPolicy.EngineLoop loop = AudioPolicy.pickEngineLoop(
                player.vx(), player.vy(), player.angleRad(),
                accel, reverse, left, right);

        if (loop == AudioPolicy.EngineLoop.REVERSE) {
            soundManager.startEngineLoop(SoundManager.SfxGroup.REVERSE, 0.18f, 1.0f);
        } else if (loop == AudioPolicy.EngineLoop.DRIFT) {
            soundManager.startEngineLoop(SoundManager.SfxGroup.DRIFT_LIGHT, 0.22f, 1.0f);
        } else if (loop == AudioPolicy.EngineLoop.HIGH) {
            soundManager.startEngineLoop(SoundManager.SfxGroup.ENGINE_HIGH, 0.22f, 1.0f);
        } else if (loop == AudioPolicy.EngineLoop.LOW) {
            soundManager.startEngineLoop(SoundManager.SfxGroup.ENGINE_LOW, 0.20f, 1.0f);
        } else {
            soundManager.startEngineLoop(SoundManager.SfxGroup.ENGINE_IDLE, 0.16f, 1.0f);
        }
    }

    private void stopGameplayLoops() {
        if (soundManager == null)
            return;
        soundManager.stopEngineLoop();
        soundManager.stopBallRollLoop();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private int secondsRemaining() {
        long elapsedMs = System.currentTimeMillis() - matchStartMs;
        int elapsedSec = (int) (elapsedMs / 1000L);
        int remaining = GameConfig.MATCH_SECONDS - elapsedSec;
        return Math.max(0, remaining);
    }

    private void pushHud(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && (now - lastHudPushMs) < 250L)
            return;
        lastHudPushMs = now;
        if (gameEvents != null) {
            int remain = matchStarted ? secondsRemaining() : GameConfig.MATCH_SECONDS;
            int m = remain / 60;
            int s = remain % 60;
            String t = m + ":" + (s < 10 ? "0" + s : String.valueOf(s));
            gameEvents.onHudUpdated(blueScore, redScore, t);
        }
    }

    private void pushHud(boolean force, int remainSeconds, boolean started, int blue, int red) {
        long now = System.currentTimeMillis();
        if (!force && (now - lastHudPushMs) < 250L)
            return;
        lastHudPushMs = now;
        if (gameEvents != null) {
            int remain = started ? remainSeconds : GameConfig.MATCH_SECONDS;
            int m = remain / 60;
            int s = remain % 60;
            String t = m + ":" + (s < 10 ? "0" + s : String.valueOf(s));
            gameEvents.onHudUpdated(blue, red, t);
        }
    }

    private void drawFrame() {
        if (!holder.getSurface().isValid())
            return;
        Canvas c = holder.lockCanvas();
        if (c == null)
            return;
        try {
            long now = System.currentTimeMillis();
            ensureWorld();
            if (fieldRect == null)
                return;

            if (mode == Mode.CLIENT) {
                applyInterpolatedNetState(now);
            }

            // Camera Shake
            float shakeX = 0f;
            float shakeY = 0f;
            if (shakeAmplitude > 0.5f) {
                shakeX = (float) (Math.random() * shakeAmplitude * 2 - shakeAmplitude);
                shakeY = (float) (Math.random() * shakeAmplitude * 2 - shakeAmplitude);
                c.save();
                c.translate(shakeX, shakeY);
            }

            // Enhanced cyber stadium (top-down) with animations.
            stadiumRenderer.draw(c, now);

            // Actors
            paint.setStyle(Paint.Style.FILL);
            ball.draw(c, paint);
            player.draw(c, paint, now);
            cpu.draw(c, paint, now);

            // Particles (on top of cars for sparks)
            particleSystem.draw(c, paint);

            if (shakeAmplitude > 0.5f) {
                c.restore();
            }

            // Start/menu UI is handled by the XML overlay (avoid drawing extra "start"
            // overlays here).
        } finally {
            holder.unlockCanvasAndPost(c);
        }
    }

    private void applyInterpolatedNetState(long nowMs) {
        NetSample a;
        NetSample b;
        synchronized (netLock) {
            a = netA;
            b = netB;
        }
        if (b == null)
            return;
        if (a == null) {
            applyState(b.state);
            return;
        }

        // Render a little "behind" to smooth jitter.
        long renderMs = nowMs - 100L;
        long span = b.recvMs - a.recvMs;
        float alpha = span > 0 ? (renderMs - a.recvMs) / (float) span : 1f;
        alpha = Physics.clamp(alpha, 0f, 1f);

        applyState(lerp(a.state, b.state, alpha));
    }

    private void applyState(NetProtocol.State s) {
        matchStarted = s.matchStarted;
        blueScore = s.blueScore;
        redScore = s.redScore;

        player.setState(s.blueX, s.blueY, s.blueVx, s.blueVy, s.blueAngle);
        cpu.setState(s.redX, s.redY, s.redVx, s.redVy, s.redAngle);
        ball.setState(s.ballX, s.ballY, s.ballVx, s.ballVy, s.ballRotation, s.ballOmega);
    }

    private NetProtocol.State lerp(NetProtocol.State a, NetProtocol.State b, float t) {
        NetProtocol.State s = new NetProtocol.State();
        s.seq = b.seq;
        s.hostTimeMs = b.hostTimeMs;
        s.matchStarted = b.matchStarted;
        s.remainingSeconds = b.remainingSeconds;
        s.blueScore = b.blueScore;
        s.redScore = b.redScore;

        s.blueX = a.blueX + (b.blueX - a.blueX) * t;
        s.blueY = a.blueY + (b.blueY - a.blueY) * t;
        s.blueVx = a.blueVx + (b.blueVx - a.blueVx) * t;
        s.blueVy = a.blueVy + (b.blueVy - a.blueVy) * t;
        s.blueAngle = a.blueAngle + (b.blueAngle - a.blueAngle) * t;

        s.redX = a.redX + (b.redX - a.redX) * t;
        s.redY = a.redY + (b.redY - a.redY) * t;
        s.redVx = a.redVx + (b.redVx - a.redVx) * t;
        s.redVy = a.redVy + (b.redVy - a.redVy) * t;
        s.redAngle = a.redAngle + (b.redAngle - a.redAngle) * t;

        s.ballX = a.ballX + (b.ballX - a.ballX) * t;
        s.ballY = a.ballY + (b.ballY - a.ballY) * t;
        s.ballVx = a.ballVx + (b.ballVx - a.ballVx) * t;
        s.ballVy = a.ballVy + (b.ballVy - a.ballVy) * t;
        s.ballRotation = a.ballRotation + (b.ballRotation - a.ballRotation) * t;
        s.ballOmega = a.ballOmega + (b.ballOmega - a.ballOmega) * t;
        return s;
    }
}
