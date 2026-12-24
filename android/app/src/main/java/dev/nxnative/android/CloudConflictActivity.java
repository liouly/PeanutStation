package dev.nxnative.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import dev.peanuts.ui.AppLanguage;
import dev.peanuts.ui.PUi;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A conflict between this device's save and Nutstore's save for one game. Nothing is overwritten until the player
 * chooses a side; the side that loses is backed up first by SaveStore.restore or kept on Nutstore for the other direction.
 */
public final class CloudConflictActivity extends Activity {
    public static final int REQUEST = 21;
    static final String EXTRA_USE_LOCAL = "use_local";
    private static final String EXTRA_TITLE = "title_id", EXTRA_NAME = "game_name",
            EXTRA_LOCAL_TIME = "local_time", EXTRA_LOCAL_BYTES = "local_bytes", EXTRA_LOCAL_FILES = "local_files",
            EXTRA_REMOTE_TIME = "remote_time", EXTRA_REMOTE_BYTES = "remote_bytes";

    static Intent intent(Activity a, CloudSync.State s) {
        Intent i = new Intent(a, CloudConflictActivity.class);
        i.putExtra(EXTRA_TITLE, s.titleId);
        i.putExtra(EXTRA_NAME, s.name);
        i.putExtra(EXTRA_LOCAL_TIME, s.localSaved);
        i.putExtra(EXTRA_LOCAL_BYTES, s.localBytes);
        i.putExtra(EXTRA_LOCAL_FILES, s.localFiles);
        i.putExtra(EXTRA_REMOTE_TIME, s.remoteSaved);
        i.putExtra(EXTRA_REMOTE_BYTES, s.remoteBytes);
        return i;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Intent in = getIntent();
        String name = in.getStringExtra(EXTRA_NAME), id = in.getStringExtra(EXTRA_TITLE);
        long localTime = in.getLongExtra(EXTRA_LOCAL_TIME, 0), remoteTime = in.getLongExtra(EXTRA_REMOTE_TIME, 0);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.bn_bg));
        frame.addView(new BananaBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        LinearLayout content = PUi.page(this, frame, 680);
        content.addView(PUi.header(this, PUi.back(this, v -> skip()), AppLanguage.get(this, R.string.cloud_conflict_title), name, null));
        PUi.add(content, PUi.body(this, AppLanguage.get(this, R.string.cloud_conflict_intro, name, id)), 16);
        PUi.add(content, PUi.small(this, AppLanguage.get(this, R.string.cloud_conflict_backup)), 12);

        LinearLayout sides = PUi.add(content, PUi.row(this), 16);
        sides.addView(side(this, "📱", AppLanguage.get(this, R.string.cloud_this_device), time(localTime),
                bytes(in.getLongExtra(EXTRA_LOCAL_BYTES, 0), in.getIntExtra(EXTRA_LOCAL_FILES, 0)),
                AppLanguage.get(this, R.string.cloud_use_local), PUi.Kind.PRIMARY, v -> choose(true)), PUi.weight());
        sides.addView(side(this, "☁️", AppLanguage.get(this, R.string.cloud_nutstore), time(remoteTime),
                bytes(in.getLongExtra(EXTRA_REMOTE_BYTES, 0), -1),
                AppLanguage.get(this, R.string.cloud_use_remote), PUi.Kind.TONAL, v -> choose(false)), PUi.weight());

        LinearLayout foot = PUi.add(content, PUi.row(this), 16);
        foot.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_skip), PUi.Kind.QUIET, v -> skip()));
    }

    private static LinearLayout side(Activity a, String emoji, String title, String when, String size, String action,
                                     PUi.Kind kind, android.view.View.OnClickListener click) {
        LinearLayout card = PUi.card(a);
        card.addView(PUi.heading(a, emoji + "  " + title));
        PUi.add(card, PUi.small(a, when), 6);
        PUi.add(card, PUi.small(a, size), 4);
        PUi.add(card, PUi.button(a, action, kind, click), 14);
        return card;
    }

    private String time(long ms) {
        if (ms <= 0) return AppLanguage.get(this, R.string.cloud_time_unknown);
        return AppLanguage.get(this, R.string.cloud_saved_time,
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, AppLanguage.chinese(this) ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH).format(new Date(ms)));
    }

    private String bytes(long b, int files) {
        String s = b < 1024 * 1024 ? AppLanguage.get(this, R.string.cloud_kb, Math.max(1, b / 1024))
                : String.format(Locale.ROOT, AppLanguage.get(this, R.string.cloud_mb), b / (1024.0 * 1024.0));
        return files > 0 ? AppLanguage.get(this, R.string.cloud_size_files, s, files) : s;
    }

    private void choose(boolean useLocal) {
        Intent r = new Intent();
        r.putExtra(EXTRA_USE_LOCAL, useLocal);
        setResult(RESULT_OK, r);
        finish();
    }

    private void skip() { setResult(RESULT_CANCELED); finish(); }

    @Override public boolean onKeyUp(int keyCode, android.view.KeyEvent e) {
        if (keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) { skip(); return true; }
        return super.onKeyUp(keyCode, e);
    }
}
