package dev.nxnative.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import dev.peanuts.ingame.Look;
import dev.peanuts.ui.AppLanguage;
import dev.peanuts.ui.MenuFeel;
import java.util.function.IntConsumer;

/** Game-window brightness and media volume. Android owns the network and device pickers. */
final class DeviceControls {
    static final String TAB = "Device controls";
    private final Activity activity;
    private final LinearLayout box;

    static void fill(Activity activity, LinearLayout box) {
        new DeviceControls(activity, box).build();
    }

    private DeviceControls(Activity activity, LinearLayout box) {
        this.activity = activity;
        this.box = box;
    }

    private void build() {
        SeekBar brightness = slider(R.string.device_brightness, 2, 100, brightnessPercent(),
                value -> setBrightness(value / 100f));
        brightness.setKeyProgressIncrement(5);
        action(R.string.device_reset, "display", () -> {
            setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
            brightness.setProgress(brightnessPercent());
        });

        AudioManager audio = activity.getSystemService(AudioManager.class);
        int stream = AudioManager.STREAM_MUSIC;
        if (audio == null || audio.isVolumeFixed() || audio.getStreamMaxVolume(stream) <= audio.getStreamMinVolume(stream)) {
            box.addView(label(R.string.device_fixed));
        } else {
            SeekBar volume = slider(R.string.device_volume, audio.getStreamMinVolume(stream),
                    audio.getStreamMaxVolume(stream), audio.getStreamVolume(stream), value -> {
                        try { audio.setStreamVolume(stream, value, 0); }
                        catch (SecurityException denied) { open(Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS); }
                    });
            volume.setKeyProgressIncrement(1);
        }
        action(R.string.device_wifi, "wifi", () -> open(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS));
        action(R.string.device_bluetooth, "bluetooth", () -> open(Settings.ACTION_BLUETOOTH_SETTINGS));
        action(R.string.device_battery, "battery", () -> open(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        action(R.string.device_display, "display", () -> open(Settings.ACTION_DISPLAY_SETTINGS));
        action(R.string.device_sound, "sound", () -> open(Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS));
        action(R.string.home_system_settings, "settings", () -> open(Settings.ACTION_SETTINGS));
    }

    private void setBrightness(float level) {
        WindowManager.LayoutParams params = activity.getWindow().getAttributes();
        params.screenBrightness = level;
        activity.getWindow().setAttributes(params);
    }

    private int brightnessPercent() {
        float level = activity.getWindow().getAttributes().screenBrightness;
        if (level >= 0) return Math.round(level * 100);
        try {
            android.content.res.Resources system = android.content.res.Resources.getSystem();
            int id = system.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android");
            int max = id == 0 ? 255 : Math.max(1, system.getInteger(id));
            int raw = Settings.System.getInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, max / 2);
            return Math.min(100, Math.max(2, Math.round(100f * raw / max)));
        } catch (RuntimeException unavailable) { return 50; }
    }

    private TextView label(int id) {
        TextView label = new TextView(activity);
        label.setText(AppLanguage.get(activity, id));
        label.setTextSize(15);
        label.setTextColor(Look.menu.text);
        label.setGravity(Gravity.CENTER_VERTICAL);
        return label;
    }

    private SeekBar slider(int title, int min, int max, int initial, IntConsumer change) {
        LinearLayout row = new LinearLayout(activity);
        TextView caption = label(title);
        TextView value = new TextView(activity);
        value.setTextColor(Look.menu.heading);
        value.setTextSize(14);
        row.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(value);
        box.addView(row);
        boolean brightness = title == R.string.device_brightness;
        SeekBar bar = new SeekBar(activity) {
            private final Runnable syncVolume = new Runnable() {
                @Override public void run() {
                    if (!isShown()) return;
                    if (!isPressed()) {
                        AudioManager audio = activity.getSystemService(AudioManager.class);
                        setMax(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                        setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
                    }
                    postDelayed(this, 600);
                }
            };

            @Override public void onVisibilityAggregated(boolean visible) {
                super.onVisibilityAggregated(visible);
                removeCallbacks(syncVolume);
                if (!visible) return;
                if (brightness) setProgress(brightnessPercent());
                else post(syncVolume);
            }
        };
        bar.setContentDescription(caption.getText());
        bar.setMin(min);
        bar.setMax(max);
        bar.setMinimumHeight(Look.dp(activity, 44));
        IntConsumer show = n -> {
            int percent = brightness ? n : Math.round(100f * (n - min) / Math.max(1, bar.getMax() - min));
            value.setText(percent + "%");
        };
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int n, boolean user) {
                show.accept(n);
                if (user) {
                    change.accept(n);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { MenuFeel.select(s); }
        });
        bar.setProgress(initial);
        show.accept(initial);
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        return bar;
    }

    private void action(int title, String icon, Runnable run) {
        TextView view = label(title);
        view.setFocusable(true);
        view.setMinHeight(Look.dp(activity, 46));
        view.setCompoundDrawablePadding(Look.dp(activity, 12));
        android.graphics.drawable.Drawable glyph = Look.menuIcon(activity, icon, Look.Ink.MENU);
        if (glyph == null) {
            glyph = dev.peanuts.ui.Icons.get(activity, icon, dev.peanuts.ui.Icons.Ink.NORMAL);
            if (glyph != null) glyph.mutate().setTint(Look.menu.text);
        }
        android.graphics.drawable.Drawable arrow = activity.getDrawable(R.drawable.ic_chevron);
        if (arrow != null) arrow.mutate().setTint(Look.menu.quiet);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(glyph, null,
                title == R.string.device_reset ? null : arrow, null);
        view.setOnClickListener(v -> {
            if (v.isInTouchMode()) MenuFeel.select(v);
            run.run();
        });
        box.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    private void open(String... actions) {
        for (String action : actions) {
            try {
                activity.startActivity(new Intent(action));
                return;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // Some vendors only expose the full settings page.
            }
        }
        dev.peanuts.ui.Toasts.makeText(activity, AppLanguage.get(activity, R.string.device_unavailable), Toast.LENGTH_SHORT).show();
    }
}
