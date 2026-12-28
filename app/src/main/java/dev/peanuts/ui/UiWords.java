package dev.peanuts.ui;

import dev.peanuts.app.R;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.function.IntFunction;

/** Display strings only. Preserve original values used for navigation, profiles and file names. */
final class UiWords {


    static final String DEFAULT = "zh-CN";
    private static final String[] CODES = {DEFAULT, "en", "system"};

    static String code(int index) { return CODES[index]; }

    static int choice(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return 0;
    }

    static boolean chinese(int index, Locale system) {
        return index == 0 || (index == 2 && "zh".equals(system.getLanguage()));
    }

    private final Map<String, Integer> legacy = new HashMap<>();
    private final IntFunction<String> english, chinese;

    UiWords(IntFunction<String> english, IntFunction<String> chinese, int[] keys) {
        this.english = english;
        this.chinese = chinese;
        for (int id : keys) legacy.put(english.apply(id), id);
    }

    String get(boolean zh, int id, Object... args) {
        String template = (zh ? chinese : english).apply(id);
        return args.length == 0 ? template : String.format(zh ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH, template, args);
    }

    String zh(String source) {
        Integer id = legacy.get(source);
        return id == null ? source : chinese.apply(id);
    }

    String[] names(boolean zh) {
        return new String[] {get(zh, R.string.language_chinese), get(zh, R.string.language_english), get(zh, R.string.ui_follow_system)};
    }

    String search(String title, String section, String group, CharSequence value) {
        return SettingsSearch.text(title, section, group, value) + " " + zh(title) + " " + zh(section)
                + ("Console home (default launcher)".equals(title) ? " 主机模式（默认桌面）" : "")
                + ("Picture-in-picture on Home".equals(title) ? " pip 小窗" : "")
                + " " + zh(group) + " " + (value == null ? "" : zh(value.toString()));
    }

    // The reporter also writes these values to diagnostics. Translate only the panel copy.
    String sessionSettings(String settings) {
        String[] parts = settings.split(", ", -1);
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i];
            if (s.matches("[0-9]{1,5} fps limit"))
                parts[i] = get(true, R.string.session_cap, Integer.parseInt(s.substring(0, s.indexOf(' '))));
            else if (s.startsWith("play for ")) parts[i] = get(true, R.string.session_goal, s.substring(9));
            else parts[i] = zh(s);
        }
        return String.join("，", parts);
    }

    String gameState(String s) {
        if (s.startsWith("Queued, ")) return get(true, R.string.game_state_queue, s.substring(8).replace(" of ", " / "));
        if (s.startsWith("Building ")) return get(true, R.string.game_state_build, zh(s.substring(9)));
        if (s.startsWith("Ready ")) return get(true, R.string.game_state_ready, zh(s.substring(6)));
        return zh(s);
    }
}
