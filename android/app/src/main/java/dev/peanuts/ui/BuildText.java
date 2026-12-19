package dev.peanuts.ui;

import dev.nxnative.android.R;
import dev.peanuts.build.BuildTime;
import dev.peanuts.build.SpaceEstimate;

/** Format the same estimates for the game page, its secondary display and the queue. */
final class BuildText {
    interface Strings { String get(int id, Object... args); }
    private final Strings strings;

    BuildText(Strings strings) { this.strings = strings; }

    String about(long ms) {
        long minutes = BuildTime.roundedMinutes(ms);
        if (minutes == 1) return strings.get(R.string.bt_minute);
        if (minutes < 60) return strings.get(R.string.bt_minutes, minutes);
        long h = minutes / 60, m = minutes % 60;
        if (m == 0) return h == 1 ? strings.get(R.string.bt_hour) : strings.get(R.string.bt_hours, h);
        return h == 1 ? strings.get(R.string.bt_hm, m) : strings.get(R.string.bt_hms, h, m);
    }

    String estimate(BuildTime.Estimate e) {
        String time = about(e.total);
        return e.from < 2 ? strings.get(e.from == 0 ? R.string.bt_first : R.string.bt_one, time)
                : strings.get(R.string.bt_history, time, e.from);
    }

    String left(long ms) {
        if (ms < 0) return "";
        return ms < 60_000 ? strings.get(R.string.bt_soon) : strings.get(R.string.bt_left, about(ms));
    }

    String space(long need, long free) {
        String size = SpaceEstimate.words(need);
        return free <= 0 || free == Long.MAX_VALUE ? strings.get(R.string.bt_rough, size)
                : strings.get(R.string.bt_space, size, SpaceEstimate.words(free));
    }

    String companion(String version, String size, String installed, boolean install) {
        if (installed == null) return strings.get(install ? R.string.bt_comp_on : R.string.bt_comp_off, version, size);
        if (installed.equals(version)) return strings.get(R.string.bt_comp_ok, installed);
        return strings.get(install ? R.string.bt_comp_auto : R.string.bt_comp_update, installed, version);
    }

    String place(int position, int total) {
        return position == 0 || total <= 1 ? "" : strings.get(R.string.bt_place, position, total);
    }

    String keep(String place) {
        return place.isEmpty() ? strings.get(R.string.bt_keep) : strings.get(R.string.bt_keep_at, place);
    }
}
