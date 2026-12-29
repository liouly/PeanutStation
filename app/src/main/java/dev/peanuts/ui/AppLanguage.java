package dev.peanuts.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import dev.peanuts.app.R;
import java.util.Locale;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.TextView;

/** Display language only. Never change the process locale or the console's language. */
public final class AppLanguage {
    private AppLanguage() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("interface_language", Context.MODE_PRIVATE);
    }

    private static final InterfaceLocales LANGUAGES = new InterfaceLocales(dev.peanuts.app.BuildConfig.STATION_LOCALES);

    private static int choice(Context c) {
        return LANGUAGES.choice(prefs(c).getString("language", InterfaceLocales.DEFAULT));
    }

    public static boolean chinese(Context c) {
        return "zh".equals(locale(c).getLanguage());
    }

    public static Locale locale(Context c) {
        return LANGUAGES.resolve(choice(c), c.getResources().getConfiguration().getLocales().get(0));
    }

    public static boolean localized(Context c) {
        return !Locale.ENGLISH.equals(locale(c));
    }

    private static final java.util.concurrent.ConcurrentMap<Locale, UiWords> catalogs = new java.util.concurrent.ConcurrentHashMap<>();

    // Resource-only contexts keep the console, device locale and game process independent.
    private static Resources resources(Context app, Locale locale) {
        Configuration config = new Configuration();
        config.setLocale(locale);
        return app.createConfigurationContext(config).getResources();
    }

    static UiWords words(Context c) {
        return catalog(c, locale(c));
    }

    static UiWords searchWords(Context c) {
        Locale language = locale(c);
        return catalog(c, Locale.ENGLISH.equals(language) ? Locale.SIMPLIFIED_CHINESE : language);
    }

    private static UiWords catalog(Context c, Locale language) {
        return catalogs.computeIfAbsent(language, selected -> {
            Context app = c.getApplicationContext();
            Resources en = resources(app, Locale.ENGLISH);
            Resources local = resources(app, selected);
            TypedArray entries = en.obtainTypedArray(R.array.legacy_ui);
            int[] ids = new int[entries.length()];
            try {
                for (int i = 0; i < ids.length; i++) ids[i] = entries.getResourceId(i, 0);
            } finally {
                entries.recycle();
            }
            return new UiWords(en::getString, local::getString, ids, selected);
        });
    }

    public static String get(Context c, int id, Object... args) {
        return words(c).get(true, id, args);
    }

    public static String sessionSettings(Context c, String settings) {
        return settings == null || !localized(c) ? settings : words(c).sessionSettings(settings);
    }

    public static String fileDetail(Context c, String kind, String detail) {
        return localized(c) ? words(c).fileDetail(kind, detail) : detail;
    }

    public static String gameName(String id, String fallback) {
        return TitleMetadata.name(id, fallback);
    }

    public static dev.peanuts.local.LocalText.Strings local(Context c) {
        return (id, args) -> get(c, id, args);
    }

    static String label(Context c) {
        return words(c).names(LANGUAGES)[choice(c)];
    }

    static void choose(Activity a) {
        int current = choice(a);
        new Sheet(a).setTitle(get(a, R.string.ui_app_language))
                .setSingleChoiceItems(words(a).names(LANGUAGES), current, (d, index) -> {
                    d.dismiss();
                    if (index == current) return;
                    prefs(a).edit().putString("language", LANGUAGES.code(index)).apply();
                    a.recreate();
                }).setNegativeButton("Cancel", null).show();
    }

    /** Catalog and user data can have the same spelling as a menu item. */
    public static CharSequence literal(String value) {
        return value == null ? null : new android.text.SpannedString(value);
    }

    public static CharSequence text(Context c, CharSequence source) {
        if (source == null || source.length() == 0 || !localized(c)) return source;
        if (source instanceof String) return words(c).translate((String) source);
        if (source instanceof android.text.Spanned) return PUi.localizeJoined(words(c), (android.text.Spanned) source);
        return source;
    }

    static CharSequence[] labels(Context c, CharSequence[] items) {
        if (items == null || !localized(c)) return items;
        CharSequence[] result = new CharSequence[items.length];
        for (int i = 0; i < items.length; ++i) result[i] = text(c, items[i]);
        return result;
    }

    // SettingsPage and GamePage harvest rows from views and identify them by their original titles.
    public static CharSequence source(TextView view) {
        if (view instanceof Label) return ((Label) view).source;
        if (view instanceof Action) return ((Action) view).source;
        return view.getText();
    }

    public static final class Label extends TextView {
        private CharSequence source;
        public Label(Context c) { super(c); }
        @Override public void setText(CharSequence s, BufferType type) {
            // TextView reapplies its displayed text when changing transformation or buffer type.
            if (source == null || s != getText()) source = s == null ? "" : s;
            super.setText(text(getContext(), s), type);
        }
    }

    public static class Action extends Button {
        private CharSequence source;
        public Action(Context c) { super(c); }
        @Override public void setText(CharSequence s, BufferType type) {
            // TextView reapplies its displayed text when changing transformation or buffer type.
            if (source == null || s != getText()) source = s == null ? "" : s;
            super.setText(text(getContext(), s), type);
        }
    }
}
