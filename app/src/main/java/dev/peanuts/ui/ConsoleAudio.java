package dev.peanuts.ui;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.SystemClock;
import android.widget.LinearLayout;

/** PS5 home player. Source: github.com/baunov/ps5-ui/tree/main/public/sounds */
public final class ConsoleAudio {
    static final String EFFECTS = "effects";
    private static final String MUSIC = "music", PS5_PREFS = "console_audio";
    private final SharedPreferences prefs;
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final Context app;
    private final AudioManager manager;
    private final AudioFocusRequest focus;
    private final int menuRes, introRes, backgroundRes;
    private SoundPool pool;
    private MediaPlayer music;
    private int intro, step, stream;
    private boolean active, focused, prepared, introReady, stepReady, welcomed;
    private long lastStep;
    private float volume;
    private ValueAnimator ramp;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::startMusic;
    private int attempts;
    private final SharedPreferences.OnSharedPreferenceChangeListener changed = (prefs,key) -> {
        if (active) visible(true);
    };

    public ConsoleAudio(Context context) {
        app = context.getApplicationContext();
        menuRes = optionalSound("station_menu");
        introRes = optionalSound("station_home_menu_load");
        backgroundRes = optionalSound("station_background");
        manager = app.getSystemService(AudioManager.class);
        prefs = app.getSharedPreferences(PS5_PREFS, Context.MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(changed);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(MEDIA).setOnAudioFocusChangeListener(this::focusChanged).build();
    }

    // Local theme audio is optional and may be absent from R.raw.
    private int optionalSound(String name) {
        return app.getResources().getIdentifier(name, "raw", app.getPackageName());
    }

    static void settings(Activity a, LinearLayout card) {
        toggle(a,card,EFFECTS,"Home sound effects");
        if (Themes.homeMusic(a)) toggle(a,card,MUSIC,"Home music");
    }

    private static void toggle(Activity a, LinearLayout card, String key, String label) {
        boolean ns = StationTheme.current(a).audio == StationTheme.Audio.NS;
        SharedPreferences target = a.getSharedPreferences(ns ? NsSound.PREFS : PS5_PREFS, Context.MODE_PRIVATE);
        PUi.Setting setting = new PUi.Setting(a,"",label,null).value(ns ? "NS" : "PS5")
                .toggle(a,target.getBoolean(key,true),(button,on) -> {
                    target.edit().putBoolean(key,on).apply();
                    Haptics.buzz(button,Haptics.Word.CLICK);
                });
        setting.view.setOnClickListener(v -> setting.toggle.toggle());
        card.addView(setting.view);
    }

    public void visible(boolean show) {
        if (!show && !active) return;
        active = show;
        handler.removeCallbacks(retry);
        attempts = 0;
        if (!show) {
            if (pool != null) pool.autoPause();
            fade(0);
            return;
        }
        if ((menuRes != 0 || introRes != 0) && prefs.getBoolean(EFFECTS,true)) {
            if (pool == null) {
                pool = new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
                pool.setOnLoadCompleteListener((source,id,status) -> {
                    if (source != pool || status != 0) return;
                    if (id == step) stepReady = true;
                    if (id == intro) { introReady = true; welcome(); }
                });
                if (menuRes != 0) step = pool.load(app,menuRes,1);
                if (introRes != 0) intro = pool.load(app,introRes,1);
            }
            welcome();
        }
        if (backgroundRes == 0 || !prefs.getBoolean(MUSIC,true)) { fade(0); return; }
        if (music == null) {
            music = new MediaPlayer();
            try (android.content.res.AssetFileDescriptor fd = app.getResources().openRawResourceFd(backgroundRes)) {
                music.setAudioAttributes(MEDIA);
                music.setDataSource(fd);
                music.setLooping(true);
                volume = 0;
                music.setVolume(0,0);
                music.setOnPreparedListener(p -> {
                    if (music != p) return;
                    prepared = true;
                    startMusic();
                });
                music.setOnErrorListener((p,what,extra) -> {
                    if (music == p) releaseMusic();
                    return true;
                });
                music.prepareAsync();
            } catch (java.io.IOException | RuntimeException e) {
                releaseMusic();
                android.util.Log.w("ConsoleAudio","Home music unavailable",e);
            }
        } else startMusic();
    }

    private void welcome() {
        if (!active || welcomed || !introReady || !prefs.getBoolean(EFFECTS,true)) return;
        welcomed = pool.play(intro,.3f,.3f,1,0,1f) != 0;
    }

    public void move() {
        if (!active || !stepReady || !prefs.getBoolean(EFFECTS,true)) return;
        long now = SystemClock.uptimeMillis();
        if (now-lastStep < 65) return;
        lastStep = now;
        if (stream != 0) pool.stop(stream);
        stream = pool.play(step,.3f,.3f,1,0,1f);
    }

    private void startMusic() {
        if (!active || !prepared || !prefs.getBoolean(MUSIC,true)) return;
        if (!focused) focused = manager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (focused) {
            if (!music.isPlaying()) music.start();
            fade(.2f);
        } else if (++attempts <= 4) handler.postDelayed(retry, 350L * attempts);
    }

    private void fade(float target) {
        if (ramp != null) ramp.cancel();
        if (!prepared || volume == target) {
            if (target == 0) pause();
            return;
        }
        ramp = ValueAnimator.ofFloat(volume, target).setDuration(target == 0 ? 260 : 750);
        ramp.addUpdateListener(v -> {
            volume = (float) v.getAnimatedValue();
            music.setVolume(volume, volume);
            if (target == 0 && v.getAnimatedFraction() >= 1) pause();
        });
        ramp.start();
    }

    private void focusChanged(int change) {
        if (!active || !focused || !prepared) return;
        if (change == AudioManager.AUDIOFOCUS_GAIN) startMusic();
        else {
            if (ramp != null) ramp.cancel();
            volume = 0;
            music.setVolume(0,0);
            if (change == AudioManager.AUDIOFOCUS_LOSS) pause();
            else music.pause();
        }
    }

    private void pause() {
        if (prepared && music.isPlaying()) music.pause();
        if (focused) manager.abandonAudioFocusRequest(focus);
        focused = false;
    }

    private void releaseMusic() {
        if (ramp != null) ramp.cancel();
        prepared = false;
        pause();
        music.release();
        music = null;
    }

    public void release() {
        active = false;
        prefs.unregisterOnSharedPreferenceChangeListener(changed);
        handler.removeCallbacks(retry);
        if (music != null) releaseMusic();
        if (pool != null) { pool.release(); pool = null; }
    }
}
