package com.nitrogoal.audio;

import android.content.Context;
import android.content.res.Resources;
import android.media.AudioManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.media.ToneGenerator;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Central audio manager for Nitro Goal.
 *
 * - Short SFX: SoundPool
 * - Looping music/ambience: MediaPlayer
 *
 * This manager loads raw resources by *name* (Resources.getIdentifier) so the app still compiles
 * even if audio assets are not present in the repo yet. When a resource name is missing, that
 * sound simply becomes a no-op.
 */
public final class SoundManager {
    private static final String TAG = "SoundManager";

    public enum SfxGroup {
        UI_CLICK,
        COUNTDOWN_3,
        COUNTDOWN_2,
        COUNTDOWN_1,
        GOAL_SCORE,
        CROWD_GOAL,
        CAR_WALL,
        CAR_CAR,
        DRIFT_LIGHT,
        REVERSE,
        ENGINE_IDLE,
        ENGINE_LOW,
        ENGINE_HIGH,
        BALL_ROLL,
        BALL_HIT,
        BALL_BOUNCE
    }

    public enum MusicLoop {
        MENU,
        GAME
    }

    public enum AmbienceLoop {
        STADIUM
    }

    private final Context appContext;
    private final String packageName;
    private final Random rng = new Random();
    private final AudioManager audioManager;

    private ToneGenerator tone;
    private boolean anyAudioLoaded = false;

    private SoundPool soundPool;
    private final Map<SfxGroup, int[]> sfxSampleIds = new HashMap<>();
    private final Map<Integer, Boolean> sampleLoaded = new HashMap<>();

    private MediaPlayer musicPlayer;
    private MediaPlayer stadiumPlayer;
    private MusicLoop currentMusicLoop;

    // Looping SFX stream ids (SoundPool)
    private int engineStreamId = 0;
    private int engineSampleId = 0;
    private int ballRollStreamId = 0;
    private int ballRollSampleId = 0;

    private float musicVolume = 1.0f;
    private float stadiumVolume = 0.35f;

    public SoundManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.packageName = appContext.getPackageName();
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        initSoundPool();
        preloadDefaults();
    }

    private void initSoundPool() {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build();

        soundPool.setOnLoadCompleteListener((sp, sampleId, status) -> sampleLoaded.put(sampleId, status == 0));
    }

    private void preloadDefaults() {
        // Recommended Android-safe raw names (variants use _1.._4).
        loadGroup(SfxGroup.UI_CLICK, new String[]{"ui_click_1", "ui_click_2", "ui_click_3", "ui_click_4"});

        // Countdown mapping: 3..2..1 -> countdown_3/2/1. (You can add countdown_go_1 later if desired.)
        loadGroup(SfxGroup.COUNTDOWN_3, new String[]{"countdown_3"});
        loadGroup(SfxGroup.COUNTDOWN_2, new String[]{"countdown_2"});
        loadGroup(SfxGroup.COUNTDOWN_1, new String[]{"countdown_1"});

        loadGroup(SfxGroup.GOAL_SCORE, new String[]{"goal_score_1", "goal_score_2", "goal_score_3", "goal_score_4"});
        loadGroup(SfxGroup.CROWD_GOAL, new String[]{"crowd_goal_1", "crowd_goal_2", "crowd_goal_3", "crowd_goal_4"});

        loadGroup(SfxGroup.CAR_WALL, new String[]{"car_wall_1", "car_wall_2", "car_wall_3"});
        loadGroup(SfxGroup.CAR_CAR, new String[]{"car_car_1", "car_car_2", "car_car_3", "car_car_4"});

        loadGroup(SfxGroup.DRIFT_LIGHT, new String[]{"drift_light_1", "drift_light_2", "drift_light_3", "drift_light_4"});
        loadGroup(SfxGroup.REVERSE, new String[]{"reverse_1", "reverse_2", "reverse_3", "reverse_4"});

        loadGroup(SfxGroup.ENGINE_IDLE, new String[]{"engine_idle_1", "engine_idle_2", "engine_idle_3", "engine_idle_4"});
        loadGroup(SfxGroup.ENGINE_LOW, new String[]{"engine_low_1", "engine_low_2", "engine_low_3", "engine_low_4"});
        loadGroup(SfxGroup.ENGINE_HIGH, new String[]{"engine_high_1", "engine_high_2", "engine_high_3", "engine_high_4"});

        loadGroup(SfxGroup.BALL_ROLL, new String[]{"ball_roll_1", "ball_roll_2", "ball_roll_3", "ball_roll_4"});
        loadGroup(SfxGroup.BALL_HIT, new String[]{"ball_hit_1"});
        loadGroup(SfxGroup.BALL_BOUNCE, new String[]{"ball_bounce_1"});

        if (!anyAudioLoaded) {
            Log.w(TAG, "No audio resources found in res/raw yet. Add files like res/raw/ui_click_1.mp3 etc.");
        }
    }

    public void setMusicVolume(float volume01) {
        musicVolume = clamp01(volume01);
        if (musicPlayer != null) musicPlayer.setVolume(musicVolume, musicVolume);
    }

    public void setStadiumVolume(float volume01) {
        stadiumVolume = clamp01(volume01);
        if (stadiumPlayer != null) stadiumPlayer.setVolume(stadiumVolume, stadiumVolume);
    }

    public void play(SfxGroup group) {
        play(group, 1.0f, 1.0f);
    }

    public void play(SfxGroup group, float volume01, float rate) {
        if (soundPool == null) return;
        int sampleId = chooseLoadedSample(group);
        if (sampleId == 0) {
            playToneFallback(group);
            return;
        }
        float v = clamp01(volume01);
        float r = clamp(rate, 0.5f, 2.0f);
        soundPool.play(sampleId, v, v, 1, 0, r);
    }

    public void startEngineLoop(SfxGroup engineGroup, float volume01, float rate) {
        if (soundPool == null) return;
        int sampleId = chooseLoadedSample(engineGroup);
        if (sampleId == 0) return;
        if (engineStreamId != 0 && engineSampleId == sampleId) return; // already playing this loop
        stopEngineLoop();
        float v = clamp01(volume01);
        float r = clamp(rate, 0.5f, 2.0f);
        engineSampleId = sampleId;
        engineStreamId = soundPool.play(sampleId, v, v, 1, -1, r);
    }

    public void stopEngineLoop() {
        if (soundPool == null) return;
        if (engineStreamId != 0) soundPool.stop(engineStreamId);
        engineStreamId = 0;
        engineSampleId = 0;
    }

    public void startBallRollLoop(float volume01, float rate) {
        if (soundPool == null) return;
        int sampleId = chooseLoadedSample(SfxGroup.BALL_ROLL);
        if (sampleId == 0) return;
        if (ballRollStreamId != 0 && ballRollSampleId == sampleId) return;
        stopBallRollLoop();
        float v = clamp01(volume01);
        float r = clamp(rate, 0.5f, 2.0f);
        ballRollSampleId = sampleId;
        ballRollStreamId = soundPool.play(sampleId, v, v, 1, -1, r);
    }

    public void stopBallRollLoop() {
        if (soundPool == null) return;
        if (ballRollStreamId != 0) soundPool.stop(ballRollStreamId);
        ballRollStreamId = 0;
        ballRollSampleId = 0;
    }

    public void startMusicLoop(MusicLoop loop) {
        if (currentMusicLoop == loop && musicPlayer != null) return;
        int resId = rawId(loop == MusicLoop.MENU ? "menu_music_1" : "game_music_1");
        if (resId == 0) {
            Log.w(TAG, "Missing music raw resource for loop=" + loop + ". Expected " +
                    (loop == MusicLoop.MENU ? "res/raw/menu_music_1.*" : "res/raw/game_music_1.*"));
            return;
        }
        stopMusicLoop();
        musicPlayer = MediaPlayer.create(appContext, resId);
        if (musicPlayer == null) return;
        musicPlayer.setLooping(true);
        musicPlayer.setVolume(musicVolume, musicVolume);
        musicPlayer.start();
        currentMusicLoop = loop;
    }

    public void stopMusicLoop() {
        if (musicPlayer == null) return;
        try {
            musicPlayer.stop();
        } catch (Exception ignored) {}
        try {
            musicPlayer.release();
        } catch (Exception ignored) {}
        musicPlayer = null;
        currentMusicLoop = null;
    }

    public void startAmbienceLoop(AmbienceLoop loop) {
        if (loop != AmbienceLoop.STADIUM) return;
        int resId = rawId("stadium_loop_1");
        if (resId == 0) {
            Log.w(TAG, "Missing stadium ambience raw resource. Expected res/raw/stadium_loop_1.*");
            return;
        }
        stopAmbienceLoop(loop);
        stadiumPlayer = MediaPlayer.create(appContext, resId);
        if (stadiumPlayer == null) return;
        stadiumPlayer.setLooping(true);
        stadiumPlayer.setVolume(stadiumVolume, stadiumVolume);
        stadiumPlayer.start();
    }

    public void stopAmbienceLoop(AmbienceLoop loop) {
        if (loop != AmbienceLoop.STADIUM) return;
        if (stadiumPlayer == null) return;
        try {
            stadiumPlayer.stop();
        } catch (Exception ignored) {}
        try {
            stadiumPlayer.release();
        } catch (Exception ignored) {}
        stadiumPlayer = null;
    }

    public void duckMusicForGoal() {
        // Small "game feel" win: dip music during goal stings if music is playing.
        if (musicPlayer != null) musicPlayer.setVolume(musicVolume * 0.45f, musicVolume * 0.45f);
    }

    public void unduckMusicAfterGoal() {
        if (musicPlayer != null) musicPlayer.setVolume(musicVolume, musicVolume);
    }

    public void pauseAll() {
        // SoundPool has no global pause without tracking streams; we keep it simple and stop loops.
        stopEngineLoop();
        stopBallRollLoop();
        if (musicPlayer != null && musicPlayer.isPlaying()) {
            try { musicPlayer.pause(); } catch (Exception ignored) {}
        }
        if (stadiumPlayer != null && stadiumPlayer.isPlaying()) {
            try { stadiumPlayer.pause(); } catch (Exception ignored) {}
        }
    }

    public void resumeAll() {
        if (musicPlayer != null) {
            try { musicPlayer.start(); } catch (Exception ignored) {}
        }
        if (stadiumPlayer != null) {
            try { stadiumPlayer.start(); } catch (Exception ignored) {}
        }
    }

    public void release() {
        stopEngineLoop();
        stopBallRollLoop();
        stopMusicLoop();
        stopAmbienceLoop(AmbienceLoop.STADIUM);

        if (soundPool != null) {
            try { soundPool.release(); } catch (Exception ignored) {}
            soundPool = null;
        }
        if (tone != null) {
            try { tone.release(); } catch (Exception ignored) {}
            tone = null;
        }
        sfxSampleIds.clear();
        sampleLoaded.clear();
    }

    private void loadGroup(SfxGroup group, String[] rawNames) {
        if (soundPool == null) return;
        int[] ids = new int[rawNames.length];
        int count = 0;
        for (String rawName : rawNames) {
            int resId = rawId(rawName);
            if (resId == 0) continue;
            int sampleId = soundPool.load(appContext, resId, 1);
            if (sampleId != 0) {
                ids[count++] = sampleId;
                sampleLoaded.put(sampleId, false);
                anyAudioLoaded = true;
            }
        }
        if (count == 0) return;
        if (count != ids.length) {
            int[] trimmed = new int[count];
            System.arraycopy(ids, 0, trimmed, 0, count);
            ids = trimmed;
        }
        sfxSampleIds.put(group, ids);
    }

    private int rawId(String rawName) {
        try {
            Resources res = appContext.getResources();
            return res.getIdentifier(rawName, "raw", packageName);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void playToneFallback(SfxGroup group) {
        // Minimal fallback: lets you confirm audio output works even before MP3s are added.
        if (audioManager == null) return;
        if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return;

        int toneType;
        int durationMs;
        switch (group) {
            case UI_CLICK:
                toneType = ToneGenerator.TONE_PROP_BEEP;
                durationMs = 40;
                break;
            case COUNTDOWN_3:
            case COUNTDOWN_2:
            case COUNTDOWN_1:
                toneType = ToneGenerator.TONE_PROP_BEEP2;
                durationMs = 120;
                break;
            case GOAL_SCORE:
            case CROWD_GOAL:
                toneType = ToneGenerator.TONE_PROP_ACK;
                durationMs = 180;
                break;
            default:
                return; // avoid noisy fallbacks for continuous gameplay groups
        }

        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
            tone.startTone(toneType, durationMs);
        } catch (Exception ignored) {}
    }

    private int chooseLoadedSample(SfxGroup group) {
        int[] ids = sfxSampleIds.get(group);
        if (ids == null || ids.length == 0) return 0;

        // Try a few picks to find a loaded sample; otherwise allow it to be skipped.
        int tries = Math.min(3, ids.length);
        for (int i = 0; i < tries; i++) {
            int idx = rng.nextInt(ids.length);
            int id = ids[idx];
            Boolean loaded = sampleLoaded.get(id);
            if (loaded == null || loaded) return id;
        }
        // Fallback to first if we don't know load state.
        int first = ids[0];
        Boolean loaded = sampleLoaded.get(first);
        return (loaded == null || loaded) ? first : 0;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clamp01(float v) {
        return clamp(v, 0f, 1f);
    }
}


