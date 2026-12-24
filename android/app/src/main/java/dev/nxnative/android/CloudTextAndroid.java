package dev.nxnative.android;

import android.content.Context;

import dev.peanuts.ui.AppLanguage;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

/** CloudText.Source backed by AppLanguage: every cloud_* key resolves to its English or Chinese string */
final class CloudTextAndroid {
    private static final Map<String, Integer> IDS = new HashMap<>();

    private CloudTextAndroid() {}

    static CloudText.Source of(Context c) {
        if (IDS.isEmpty()) {
            synchronized (IDS) {
                if (IDS.isEmpty()) for (Field f : R.string.class.getDeclaredFields())
                    if (Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                        try { IDS.put(f.getName(), f.getInt(null)); }
                        catch (IllegalAccessException ignored) { /* not a string id */ }
                    }
            }
        }
        return (key, args) -> {
            Integer id = IDS.get(key);
            return id == null ? key : AppLanguage.get(c, id, args);
        };
    }
}
