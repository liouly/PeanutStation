package dev.peanuts.ui;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.view.Display;
import java.util.function.BooleanSupplier;

import dev.nxnative.android.R;

/** An in-app wake screen. Only the activity visible at screen-off owns the next wake. */
public final class ConsoleWake {
    private static final String ENABLED = "enabled", TRIPLE = "triple", AUDIO = "audio", COVER = "cover";
    private final Activity host;
    private final BooleanSupplier available;
    private final Runnable sleep, unlocked;
    private static final java.util.Set<Activity> previews =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private boolean registered, visible, resumed, pending;
    private WakeDialog screen;

    public ConsoleWake(Activity host, BooleanSupplier available, Runnable sleep, Runnable unlocked) {
        this.host = host;
        this.available = available;
        this.sleep = sleep;
        this.unlocked = unlocked;
    }

    @SuppressWarnings("deprecation")
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("console_wake", Context.MODE_MULTI_PROCESS);
    }

    static void settings(Activity a) {
        Sheet.Body body = new Sheet.Body(a);
        body.note(AppLanguage.get(a, R.string.wake_note));
        toggle(a, body, ENABLED, R.string.wake_auto, "lock");
        toggle(a, body, TRIPLE, R.string.wake_triple, "controller");
        toggle(a, body, COVER, R.string.wake_cover, "picture");
        toggle(a, body, AUDIO, R.string.wake_audio, "sound");
        for (String theme : new String[]{Themes.NS, Themes.NS_DARK, Themes.PS5}) {
            String label = AppLanguage.get(a, R.string.wake_preview, Themes.name(theme));
            PUi.Setting item = new PUi.Setting(a, "", label, v -> {
                if (!previews.add(a)) return;
                WakeDialog preview = dialog(a, theme, true, () -> {});
                preview.setOnDismissListener(d -> previews.remove(a));
                preview.show();
            }).chevron(a);
            Icons.tile((android.widget.TextView)item.view.getChildAt(0), "play");
            body.row(item.view);
        }
        new Sheet(a).setTitle(AppLanguage.get(a, R.string.wake_title)).setView(body)
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void toggle(Activity a, Sheet.Body body, String key, int label, String icon) {
        SharedPreferences p = prefs(a);
        PUi.Setting item = new PUi.Setting(a, "", AppLanguage.get(a, label), null)
                .toggle(a, p.getBoolean(key, true), (button, on) -> p.edit().putBoolean(key, on).apply());
        item.view.setOnClickListener(v -> item.toggle.toggle());
        Icons.tile((android.widget.TextView)item.view.getChildAt(0), icon);
        body.row(item.view);
    }

    private static WakeDialog dialog(Activity a, String theme, boolean preview, Runnable done) {
        SharedPreferences p = prefs(a);
        return new WakeDialog(a, theme, preview, p.getBoolean(TRIPLE, true),
                p.getBoolean(AUDIO, true), p.getBoolean(COVER, true), done);
    }

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) arm();
            else showIfReady();
        }
    };

    public boolean blocking() { return pending; }

    public static boolean blocksKey(android.view.KeyEvent e) {
        return android.view.KeyEvent.isGamepadButton(e.getKeyCode()) || !e.isSystem();
    }

    private boolean interactive() { return host.getSystemService(PowerManager.class).isInteractive(); }

    private boolean enabled() {
        return !host.isFinishing() && !host.isDestroyed() && !host.isInPictureInPictureMode()
                && host.getDisplay() != null && host.getDisplay().getDisplayId() == Display.DEFAULT_DISPLAY
                && available.getAsBoolean() && Themes.console(host) && prefs(host).getBoolean(ENABLED, true)
                && LauncherMode.active(host);
    }

    private void arm() {
        if (!visible || previews.contains(host)) return;
        if (screen != null) {
            screen.dismiss();
            screen = null;
        }
        if (pending || !enabled()) return;
        pending = true;
        sleep.run();
    }

    public void resume() {
        if (!registered) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            host.registerReceiver(power, filter);
            registered = true;
        }
        visible = resumed = true;
        showIfReady();
    }

    public void showIfReady() {
        if (!pending || !resumed || screen != null || !interactive()) return;
        KeyguardManager guard = host.getSystemService(KeyguardManager.class);
        if (guard.isKeyguardLocked() || guard.isDeviceLocked()) return;
        if (!enabled()) {
            finish();
            return;
        }
        screen = dialog(host, Themes.current(host), false, this::finish);
        screen.show();
    }

    private void finish() {
        screen = null;
        pending = false;
        unlocked.run();
    }

    public void pause() {
        resumed = false;
        if (!interactive()) arm();
    }

    public void stop() {
        if (!interactive()) arm();
        visible = false;
    }

    public void destroy() {
        if (registered) host.unregisterReceiver(power);
        if (screen != null) screen.dismiss();
        screen = null;
    }
}
