package dev.peanuts.ui;

import dev.peanuts.app.R;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.function.IntFunction;

/** Display strings only. Preserve original values used for navigation, profiles and file names. */
final class UiWords {
    private final Map<String, Integer> legacy = new HashMap<>();
    private final IntFunction<String> english, translated;
    final Locale locale;

    UiWords(IntFunction<String> english, IntFunction<String> translated, int[] keys, Locale locale) {
        this.english = english;
        this.translated = translated;
        this.locale = locale;
        for (int id : keys) legacy.put(english.apply(id), id);
    }

    String get(boolean local, int id, Object... args) {
        String template = (local ? translated : english).apply(id);
        return args.length == 0 ? template : String.format(local ? locale : Locale.ENGLISH, template, args);
    }

    String translate(String source) {
        Integer id = legacy.get(source);
        return id == null ? source : translated.apply(id);
    }

    // DumpLayout also supplies diagnostics. Only translate its generated detail fields on the files page.
    String fileDetail(String kind, String detail) {
        if (detail == null || "problem".equals(kind)) return detail;
        if ("dlc".equals(kind)) {
            if (detail.matches("add-on [0-9]+")) return get(true, R.string.station_file_addon, detail.substring(7));
            if (detail.matches("[0-9]+ versions")) return get(true, R.string.station_file_versions, detail.split(" ")[0]);
            int i = detail.lastIndexOf(" (add-on ");
            if (i > 0 && detail.substring(i + 9).matches("[0-9]+[)]"))
                return get(true, R.string.station_file_dlc, detail.substring(0, i), detail.substring(i + 9, detail.length() - 1));
            return translate(detail);
        }
        String whole = ", a whole game (packed from an update dump)", supports = ", a build this app supports";
        boolean full = detail.endsWith(whole);
        String value = full ? detail.substring(0, detail.length() - whole.length()) : detail;
        boolean supported = value.endsWith(supports);
        if (supported) value = value.substring(0, value.length() - supports.length());
        if ("base".equals(kind) && value.endsWith(" (direct)"))
            value = get(true, R.string.station_file_direct, value.substring(0, value.length() - " (direct)".length()));
        else if ("update".equals(kind) && value.startsWith("version "))
            value = get(true, R.string.station_file_revision, value.substring("version ".length()));
        else value = translate(value);
        if (supported) value = get(true, R.string.station_file_support, value);
        return full ? get(true, R.string.station_file_whole, value) : value;
    }

    String[] names(InterfaceLocales choices) {
        String[] names = new String[choices.size()];
        names[0] = translated.apply(R.string.language_chinese);
        names[1] = translated.apply(R.string.language_english);
        names[2] = translated.apply(R.string.ui_follow_system);
        for (int i = 3; i < names.length; i++) {
            Locale language = Locale.forLanguageTag(choices.code(i));
            names[i] = language.getDisplayName(language);
        }
        return names;
    }

    String search(String title, String section, String group, CharSequence value) {
        return SettingsSearch.text(title, section, group, value) + " " + translate(title) + " " + translate(section)
                + ("Console home (default launcher)".equals(title) ? " 主机模式（默认桌面）" : "")
                + ("Picture-in-picture on Home".equals(title) ? " pip 小窗" : "")
                + " " + translate(group) + " " + (value == null ? "" : translate(value.toString()));
    }

    // The reporter also writes these values to diagnostics. Translate only the panel copy.
    String sessionSettings(String settings) {
        String[] parts = settings.split(", ", -1);
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i];
            if (s.matches("[0-9]{1,5} fps limit"))
                parts[i] = get(true, R.string.session_cap, Integer.parseInt(s.substring(0, s.indexOf(' '))));
            else if (s.startsWith("play for ")) parts[i] = get(true, R.string.session_goal, s.substring(9));
            else parts[i] = translate(s);
        }
        return String.join(get(true, R.string.station_list_separator), parts);
    }

    String gameState(String s) {
        if (s.startsWith("Queued, ")) return get(true, R.string.game_state_queue, s.substring(8).replace(" of ", " / "));
        if (s.startsWith("Building ")) return get(true, R.string.game_state_build, translate(s.substring(9)));
        if (s.startsWith("Ready ")) return get(true, R.string.game_state_ready, translate(s.substring(6)));
        return translate(s);
    }
}
