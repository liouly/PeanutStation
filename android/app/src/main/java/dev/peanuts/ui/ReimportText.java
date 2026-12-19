package dev.peanuts.ui;

import android.content.Context;
import dev.nxnative.android.R;
import dev.peanuts.build.Reimport;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import static dev.peanuts.ui.AppLanguage.get;
import static dev.peanuts.build.Reimport.size;
import static dev.peanuts.build.Reimport.version;

final class ReimportText {
    private ReimportText() {}

    static String missing(Context c, Reimport.Plan p) {
        List<String> parts = new ArrayList<>();
        if (p.base == null) parts.add(get(c, R.string.dialog_base));
        if (p.missingPicked >= 0) parts.add(get(c, R.string.dialog_picked, version(p.missingPicked)));
        if (p.olderName != null)
            parts.add(get(c, R.string.dialog_older, version(p.missingUpdate), p.olderName, version(p.olderVersion)));
        else if (p.missingUpdate >= 0) parts.add(get(c, R.string.dialog_update, version(p.missingUpdate)));
        if (!p.missingDlc.isEmpty())
            parts.add(get(c, R.string.dialog_dlc, p.missingDlc.size(), String.join(", ", p.missingDlc)));
        return get(c, R.string.dialog_missing, String.join("\n", parts),
                p.searched.isEmpty() ? get(c, R.string.dialog_no_dirs) : String.join("\n", p.searched));
    }

    static String lowSpace(Context c, Reimport.Plan p) {
        String message = get(c, R.string.dialog_space, p.nup.getAbsoluteFile().getParent(),
                size(p.needBytes), size(p.freeBytes), size(p.needBytes - p.freeBytes));
        return p.fitsWithoutOld() ? message + "\n\n" + get(c, R.string.dialog_space_alt, size(p.oldBytes)) : message;
    }

    static String deleteFirst(Context c, Reimport.Plan p, String name) {
        return get(c, R.string.dialog_first, p.nup, size(p.oldBytes), name);
    }

    static String confirm(Context c, Reimport.Plan p, String name) {
        List<String> inputs = new ArrayList<>(), omitted = new ArrayList<>();
        for (File file : p.inputs()) inputs.add(file.getName());
        if (p.skippedUpdate >= 0) omitted.add(get(c, R.string.dialog_update, version(p.skippedUpdate)));
        if (p.skippedDlc > 0) omitted.add(get(c, R.string.dialog_skip_dlc, p.skippedDlc));
        return get(c, R.string.dialog_confirm, name, p.nup, size(p.oldBytes), String.join("\n", inputs),
                omitted.isEmpty() ? "" : "\n\n" + get(c, R.string.dialog_skipped, String.join(", ", omitted)));
    }
}
