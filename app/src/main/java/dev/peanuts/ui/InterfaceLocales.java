package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Persist language tags, never positions. Retain the original three choices in order. */
final class InterfaceLocales {
    static final String DEFAULT = "zh-CN";
    private final List<String> tags = new ArrayList<>();
    private final List<Locale> locales = new ArrayList<>();

    InterfaceLocales(String packaged) {
        tags.add(DEFAULT);
        tags.add("en");
        tags.add("system");
        for (String tag : packaged.split(",")) {
            if (tag.isEmpty()) continue;
            String code = Locale.forLanguageTag(tag).toLanguageTag();
            if (!tags.contains(code)) tags.add(code);
        }
        for (String tag : tags) locales.add(Locale.forLanguageTag(tag));
    }

    String code(int index) { return tags.get(index); }
    int size() { return tags.size(); }
    int choice(String code) { return Math.max(0, tags.indexOf(code)); }

    Locale resolve(int index, Locale system) {
        if (!"system".equals(code(index))) return locales.get(index);
        Locale fallback = Locale.ENGLISH;
        int best = 0;
        for (Locale candidate : locales) {
            if (!candidate.getLanguage().equals(system.getLanguage())) continue;
            if (candidate.equals(system.stripExtensions())) return candidate;
            int score = candidate.getCountry().isEmpty() && candidate.getScript().isEmpty() ? 2 : 1;
            if (!candidate.getCountry().isEmpty() && candidate.getCountry().equals(system.getCountry())) score += 4;
            if (!candidate.getScript().isEmpty() && candidate.getScript().equals(system.getScript())) score += 8;
            if (score > best) {
                best = score;
                fallback = candidate;
            }
        }
        return fallback;
    }
}
