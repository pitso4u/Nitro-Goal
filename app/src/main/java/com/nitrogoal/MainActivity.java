package com.nitrogoal;

import android.app.AlertDialog;
import android.os.Bundle;
import android.media.AudioManager;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.nitrogoal.audio.SoundManager;
import com.nitrogoal.game.GameView;
import com.nitrogoal.net.NetConfig;
import com.nitrogoal.net.NetworkUtils;

public class MainActivity extends AppCompatActivity implements GameView.GameEvents {

    private GameView gameView;
    private TextView scoreText;
    private TextView timeText;
    private View startButton;
    private View multiplayerPanel;
    private TextView connectionText;
    private TextView hostIpText;
    private EditText hostIpInput;

    private View gameOverPanel;
    private TextView resultText;
    private TextView finalScoreText;
    private Button btnRematch;
    private Button btnMenu;

    private volatile boolean leftHeld = false;
    private volatile boolean rightHeld = false;
    private volatile boolean accelHeld = false;
    private volatile boolean reverseHeld = false;
    private volatile boolean boostHeld = false;

    private SoundManager soundManager;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        hideSystemUI();

        gameView = findViewById(R.id.gameView);
        scoreText = findViewById(R.id.scoreText);
        timeText = findViewById(R.id.timeText);
        startButton = findViewById(R.id.startButton);
        multiplayerPanel = findViewById(R.id.multiplayerPanel);
        connectionText = findViewById(R.id.connectionText);
        hostIpText = findViewById(R.id.hostIpText);
        hostIpInput = findViewById(R.id.hostIpInput);

        gameOverPanel = findViewById(R.id.gameOverPanel);
        resultText = findViewById(R.id.resultText);
        finalScoreText = findViewById(R.id.finalScoreText);
        btnRematch = findViewById(R.id.btnRematch);
        btnMenu = findViewById(R.id.btnMenu);

        btnRematch.setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            gameOverPanel.setVisibility(View.GONE);
            if (soundManager != null) {
                soundManager.stopMusicLoop();
                soundManager.startMusicLoop(SoundManager.MusicLoop.GAME);
                soundManager.startAmbienceLoop(SoundManager.AmbienceLoop.STADIUM);
            }
            gameView.startMatch();
        });

        btnMenu.setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            gameOverPanel.setVisibility(View.GONE);
            if (soundManager != null) {
                soundManager.stopAmbienceLoop(SoundManager.AmbienceLoop.STADIUM);
                soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);
            }
            multiplayerPanel.setVisibility(View.VISIBLE);
            hostIpText.setVisibility(View.GONE);
            gameView.resetToStartScreen();
        });

        gameView.setGameEvents(this);
        gameView.setInputSource(() -> leftHeld, () -> rightHeld, () -> accelHeld, () -> reverseHeld, () -> boostHeld);

        soundManager = new SoundManager(this);
        gameView.setSoundManager(soundManager);
        soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);

        startButton.setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            multiplayerPanel.setVisibility(View.GONE);
            gameOverPanel.setVisibility(View.GONE);
            // In client mode, host controls match start.
            if (gameView.getMode() != GameView.Mode.CLIENT) {
                if (soundManager != null) {
                    soundManager.stopMusicLoop();
                    soundManager.startMusicLoop(SoundManager.MusicLoop.GAME);
                    soundManager.startAmbienceLoop(SoundManager.AmbienceLoop.STADIUM);
                }
                gameView.startMatch();
            }
        });

        findViewById(R.id.btnSingleplayer).setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            gameView.setModeSingle();
            connectionText.setText("Singleplayer");
            multiplayerPanel.setVisibility(View.VISIBLE);
            hostIpText.setVisibility(View.GONE);
            if (soundManager != null)
                soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);
        });

        findViewById(R.id.btnHost).setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            gameView.startHosting();
            connectionText.setText("Hosting…");
            String ip = NetworkUtils.getLocalIpv4();
            if (ip != null) {
                hostIpText.setText("Your IP: " + ip + ":" + NetConfig.PORT);
                hostIpText.setVisibility(View.VISIBLE);
            } else {
                hostIpText.setText("Your IP: (couldn't detect)");
                hostIpText.setVisibility(View.VISIBLE);
            }
            // Host can start match immediately, but typically waits for join.
            multiplayerPanel.setVisibility(View.VISIBLE);
            if (soundManager != null)
                soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);
        });

        findViewById(R.id.btnJoin).setOnClickListener(v -> {
            if (soundManager != null)
                soundManager.play(SoundManager.SfxGroup.UI_CLICK, 0.9f, 1.0f);
            String ip = hostIpInput.getText() != null ? hostIpInput.getText().toString().trim() : "";
            if (ip.isEmpty()) {
                connectionText.setText("Enter host IP to join");
                return;
            }
            gameView.joinHost(ip);
            connectionText.setText("Joining " + ip + "…");
            // host starts match; we keep panel for status
            hostIpText.setVisibility(View.GONE);
            if (soundManager != null)
                soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);
        });

        wireHoldButton(findViewById(R.id.btnLeft), held -> leftHeld = held);
        wireHoldButton(findViewById(R.id.btnRight), held -> rightHeld = held);
        wireHoldButton(findViewById(R.id.btnAccel), held -> accelHeld = held);
        wireHoldButton(findViewById(R.id.btnReverse), held -> reverseHeld = held);
        wireHoldButton(findViewById(R.id.btnBoost), held -> boostHeld = held);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
        }
    }

    private void hideSystemUI() {
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    private interface HoldSetter {
        void setHeld(boolean held);
    }

    private void wireHoldButton(Button button, HoldSetter setter) {
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                setter.setHeld(true);
                v.setPressed(true);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_UP) {
                setter.setHeld(false);
                v.setPressed(false);
                return true;
            }
            return false;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameView.resume();
        if (soundManager != null) {
            if (gameView.isMatchStarted()) {
                soundManager.startMusicLoop(SoundManager.MusicLoop.GAME);
                soundManager.startAmbienceLoop(SoundManager.AmbienceLoop.STADIUM);
            } else {
                soundManager.startMusicLoop(SoundManager.MusicLoop.MENU);
            }
            soundManager.resumeAll();
        }
    }

    @Override
    protected void onPause() {
        if (soundManager != null)
            soundManager.pauseAll();
        gameView.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (soundManager != null) {
            soundManager.release();
            soundManager = null;
        }
        super.onDestroy();
    }

    @Override
    public void onHudUpdated(int blueScore, int redScore, String timeRemainingText) {
        runOnUiThread(() -> {
            scoreText.setText(blueScore + " - " + redScore);
            timeText.setText(timeRemainingText);
            // Hide menu automatically when the match actually starts (covers client too).
            if (gameView.isMatchStarted()) {
                multiplayerPanel.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onGameOver(int blueScore, int redScore) {
        runOnUiThread(() -> {
            finalScoreText.setText(blueScore + " - " + redScore);

            if (blueScore > redScore) {
                resultText.setText("YOU WIN!");
                resultText.setTextColor(0xFF66BBFF); // Blue
            } else if (redScore > blueScore) {
                resultText.setText("AI WINS!");
                resultText.setTextColor(0xFFFF6B6B); // Red
            } else {
                resultText.setText("DRAW");
                resultText.setTextColor(0xFFFFFFFF); // White
            }

            gameOverPanel.setVisibility(View.VISIBLE);
            multiplayerPanel.setVisibility(View.GONE);
        });
    }

    @Override
    public void onStatus(String message) {
        runOnUiThread(() -> {
            connectionText.setText(message);
            // Keep the IP line visible while hosting; it helps the other player join.
            if (gameView.getMode() != GameView.Mode.HOST) {
                // Non-host status messages shouldn't show host ip line.
                // (Host mode toggles visibility on Host button press.)
            }
        });
    }
}
