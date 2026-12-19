package dev.peanuts.ui;

import dev.nxnative.android.R;

/** Localize the diagnostic labels only. File names and raw diagnostic lines stay copyable. */
final class PackDetails {
    private PackDetails() {}
    interface Strings { String get(int id, Object... args); }

    static String translate(String detail, Strings strings) {
        String[] lines = detail.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String old = "The pack folder picked before (";
            String suffix = ") is kept as it was; the game now uses this one.";
            if (line.startsWith(old) && line.endsWith(suffix)) {
                lines[i] = strings.get(R.string.pack_previous, line.substring(old.length(), line.length() - suffix.length()));
                continue;
            }
            int split = line.indexOf(": ");
            if (split < 0) continue;
            int id;
            switch (line.substring(0, split)) {
                case "Working files": id = R.string.pack_work; break;
                case "Pack folder": id = R.string.pack_dir; break;
                case "Source": id = R.string.pack_source; break;
                case "The other copy": id = R.string.pack_other; break;
                case "Kept as": id = R.string.pack_kept; break;
                case "Game file": id = R.string.pack_file; break;
                case "The pack's version": id = R.string.pack_version; break;
                case "The pack's title ID":
                    String next = "This game's: ";
                    if (i + 1 < lines.length && lines[i + 1].startsWith(next)) {
                        lines[i] = strings.get(R.string.pack_ids, line.substring(split + 2), lines[i + 1].substring(next.length()));
                        lines[++i] = null;
                    }
                    continue;
                default: continue;
            }
            lines[i] = strings.get(id, line.substring(split + 2));
        }
        java.util.List<String> result = new java.util.ArrayList<>();
        for (String line : lines) if (line != null) result.add(line);
        return String.join("\n", result);
    }
}
