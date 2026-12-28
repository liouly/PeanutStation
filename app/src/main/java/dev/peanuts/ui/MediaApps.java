package dev.peanuts.ui;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import java.text.Collator;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.JSONArray;

/** Only exported launcher entries in the current profile. Identity is the component, never the translated label. */
final class MediaApps {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String STORE = "media_shortcuts";
    static final class Entry {
        final ComponentName component;
        final String key, label;
        final Drawable icon;
        Entry(LauncherActivityInfo info) {
            component = info.getComponentName();
            key = component.flattenToString();
            label = info.getLabel().toString();
            Drawable image;
            try { image = info.getBadgedIcon(0); }
            catch (RuntimeException missing) { image = null; }
            icon = image;
        }
        void launch(Activity a) {
            try {
                a.getSystemService(LauncherApps.class).startMainActivity(component, Process.myUserHandle(), null, null);
            } catch (RuntimeException missing) { LauncherMode.unavailable(a); }
        }
    }

    static LinkedHashSet<String> pins(Context c) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        String json = c.getSharedPreferences(STORE, 0).getString("pins", "[]");
        try {
            JSONArray ids = new JSONArray(json);
            for (int i = 0; i < ids.length(); i++) keys.add(ids.getString(i));
        } catch (org.json.JSONException invalid) { keys.clear(); }
        return keys;
    }

    static void save(Context c, Set<String> keys) {
        c.getSharedPreferences(STORE, 0).edit().putString("pins", new JSONArray(keys).toString()).apply();
    }

    static void load(Context context, boolean pinnedOnly, Consumer<List<Entry>> receive) {
        Context c = context.getApplicationContext();
        Set<String> saved = pins(c);
        IO.execute(() -> {
            Map<String, Entry> entries = new HashMap<>();
            List<Entry> result = new ArrayList<>();
            try {
                if (!pinnedOnly || !saved.isEmpty()) {
                    for (LauncherActivityInfo info : c.getSystemService(LauncherApps.class).getActivityList(null, Process.myUserHandle())) {
                        ComponentName component = info.getComponentName();
                        String key = component.flattenToString();
                        if (component.getPackageName().equals(c.getPackageName()) || pinnedOnly && !saved.contains(key)) continue;
                        try { entries.put(key, new Entry(info)); }
                        catch (RuntimeException removed) { /* Package changed during enumeration. */ }
                    }
                }
                if (pinnedOnly) {
                    for (String key : saved) if (entries.containsKey(key)) result.add(entries.get(key));
                } else {
                    result.addAll(entries.values());
                    Collator order = Collator.getInstance();
                    result.sort((x,y) -> order.compare(x.label, y.label));
                }
            } catch (SecurityException denied) { android.util.Log.w("MediaApps", "Profile unavailable"); }
            MAIN.post(() -> receive.accept(result));
        });
    }
}
