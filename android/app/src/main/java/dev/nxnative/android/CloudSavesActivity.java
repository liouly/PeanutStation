package dev.nxnative.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import dev.peanuts.ui.AppLanguage;
import dev.peanuts.ui.PUi;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

/**
 * Cloud saves for Nutstore (Settings › Cloud saves, and a game's Saves tab › Sync cloud save). If the player is not
 * signed in, CloudLoginActivity opens first. Shows every imported game with a check box and its own Sync button, a
 * bulk Sync button and a progress bar; checks each game's local, base and remote save before copying anything, and
 * opens CloudConflictActivity when both sides changed.
 */
public final class CloudSavesActivity extends Activity {
    private static final String EXTRA_TITLE_ID = "title_id", EXTRA_GAME_NAME = "game_name";

    static void open(Activity a) { a.startActivity(new Intent(a, CloudSavesActivity.class)); }

    static void openForGame(Activity a, Game g) {
        Intent i = new Intent(a, CloudSavesActivity.class);
        i.putExtra(EXTRA_TITLE_ID, g.titleId);
        i.putExtra(EXTRA_GAME_NAME, g.name);
        a.startActivity(i);
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Game> games = new ArrayList<>();
    private final Map<String, TextView> statusViews = new HashMap<>();
    private final Map<String, TextView> detailViews = new HashMap<>();
    private final Map<String, CheckBox> boxes = new HashMap<>();
    private final Map<String, CloudSync.State> states = new LinkedHashMap<>();
    private String onlyTitleId, onlyName;
    private LinearLayout content;
    private ProgressBar bar;
    private TextView status;
    private Button syncButton;
    private boolean initialized, inspecting, running, stopped;
    private CountDownLatch conflictLatch;
    private int conflictChoice = -1;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        onlyTitleId = getIntent().getStringExtra(EXTRA_TITLE_ID);
        onlyName = getIntent().getStringExtra(EXTRA_GAME_NAME);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.bn_bg));
        frame.addView(new BananaBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        content = PUi.page(this, frame, 760);
        ((ViewGroup) content.getParent()).setFocusable(false);
    }

    @Override protected void onStart() {
        super.onStart();
        stopped = false;
        if (!CloudConfig.signedIn(this)) {
            CloudLoginActivity.open(this);
            finish();
            return;
        }
        if (!initialized) {
            initialized = true;
            render();
            inspectAll();
        }
    }

    @Override protected void onDestroy() { stopped = true; super.onDestroy(); }

    private void render() {
        content.removeAllViews();
        statusViews.clear();
        detailViews.clear();
        boxes.clear();
        games.clear();
        for (Game g : Game.load(this)) if (onlyTitleId == null || onlyTitleId.equals(g.titleId)) games.add(g);
        if (onlyTitleId != null && games.isEmpty())
            games.add(new Game(onlyTitleId, onlyName == null ? onlyTitleId : onlyName, "", ""));

        content.addView(PUi.header(this, PUi.back(this, v -> finish()), AppLanguage.get(this, R.string.cloud_title),
                onlyTitleId == null ? CloudConfig.account(this) : onlyName, null));

        if (onlyTitleId == null) {
            LinearLayout account = PUi.add(content, PUi.listCard(this), 16);
            PUi.Setting row = new PUi.Setting(this, "☁️", AppLanguage.get(this, R.string.cloud_nutstore), null)
                    .value(CloudConfig.account(this));
            row.view.setClickable(false);
            account.addView(row.view);
            LinearLayout accountButtons = PUi.add(account, PUi.row(this), 8);
            accountButtons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_help), PUi.Kind.TONAL,
                    v -> CloudHelpActivity.open(this)), PUi.weight());
            accountButtons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_sign_out), PUi.Kind.SOFT, v -> {
                CloudConfig.signOut(this);
                CloudLoginActivity.open(this);
                finish();
            }), PUi.weight());
        }

        LinearLayout actions = PUi.add(content, PUi.card(this), 16);
        actions.addView(PUi.heading(this, AppLanguage.get(this, R.string.cloud_sync)));
        LinearLayout buttons = PUi.add(actions, PUi.row(this), 12);
        syncButton = PUi.button(this, onlyTitleId == null ? AppLanguage.get(this, R.string.cloud_sync_selected)
                : AppLanguage.get(this, R.string.cloud_sync_this_game), PUi.Kind.PRIMARY, v -> sync());
        buttons.addView(syncButton, PUi.weight());
        if (onlyTitleId == null) {
            buttons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_select_all), PUi.Kind.SOFT, v -> checkAll(true)));
            buttons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_clear), PUi.Kind.QUIET, v -> checkAll(false)));
        }
        bar = PUi.add(actions, PUi.progress(this), 14);
        bar.setMax(100);
        status = PUi.add(actions, PUi.small(this, AppLanguage.get(this, R.string.cloud_checking_readonly)), 10);
        PUi.add(actions, PUi.small(this, AppLanguage.get(this, R.string.cloud_note_readonly)), 10);

        PUi.add(content, PUi.section(this, AppLanguage.get(this, R.string.cloud_games)), 16);
        LinearLayout list = PUi.add(content, PUi.listCard(this), 8);
        for (Game g : games) {
            LinearLayout row = PUi.row(this);
            row.setPadding(PUi.dp(this, 10), PUi.dp(this, 10), PUi.dp(this, 10), PUi.dp(this, 10));
            row.setMinimumHeight(PUi.dp(this, 64));
            CheckBox box = null;
            if (onlyTitleId == null) {
                box = new CheckBox(this);
                box.setChecked(true);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bp.rightMargin = PUi.dp(this, 12);
                row.addView(box, bp);
                boxes.put(g.titleId, box);
            }
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(PUi.text(this, g.name, 15, R.color.bn_text, 600));
            TextView st = PUi.text(this, g.titleId + " · " + AppLanguage.get(this, R.string.cloud_checking), 13, R.color.bn_text_2, 400);
            col.addView(st);
            TextView detail = PUi.text(this, "", 12, R.color.bn_text_2, 400);
            detail.setVisibility(android.view.View.GONE);
            col.addView(detail);
            detailViews.put(g.titleId, detail);
            statusViews.put(g.titleId, st);
            row.addView(col, PUi.weight());
            row.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_sync), PUi.Kind.TONAL, v -> syncOne(g)));
            list.addView(row);
            list.addView(PUi.divider(this));
        }
    }

    private void checkAll(boolean on) { for (CheckBox b : boxes.values()) b.setChecked(on); }

    private void inspectAll() {
        inspecting = true;
        ui.post(() -> {
            if (syncButton != null) syncButton.setEnabled(false);
            if (bar != null) bar.setIndeterminate(true);
            if (status != null) status.setText(AppLanguage.get(this, R.string.cloud_checking_readonly));
        });
        new Thread(() -> {
            final CloudWebDav dav = CloudConfig.dav(getApplicationContext());
            final Context app = getApplicationContext();
            for (Game g : games) {
                if (stopped) return;
                // Read-only three-way check: downloads the remote zip to a temp file for hashing, changes no save
                final CloudSync.State s = dav == null
                        ? failed(g, app, AppLanguage.get(app, R.string.cloud_login_expired))
                        : CloudSync.inspect(app, dav, g.titleId, g.name, Folders.save(app, g), true);
                ui.post(() -> show(g.titleId, s));
            }
            if (!stopped) ui.post(() -> {
                inspecting = false;
                if (syncButton != null) syncButton.setEnabled(!running);
                if (bar != null) bar.setIndeterminate(false);
                if (status != null) status.setText(AppLanguage.get(this, games.size() == 1 ? R.string.cloud_account_line : R.string.cloud_account_line_many,
                        CloudConfig.account(this), games.size()));
            });
        }, "nx-cloud-inspect").start();
    }

    private static CloudSync.State failed(Game g, Context c, String why) {
        CloudSync.State s = new CloudSync.State(g.titleId, g.name, CloudTextAndroid.of(c));
        s.error = why;
        return s;
    }

    private void show(String titleId, CloudSync.State s) {
        states.put(titleId, s);
        TextView v = statusViews.get(titleId);
        if (v != null) {
            v.setText(titleId + " · " + s.label());
            v.setTextColor(PUi.col(this, stateColor(s.kind())));
        }
        TextView d = detailViews.get(titleId);
        if (d != null) {
            String detail = s.detail();
            d.setText(detail == null ? "" : detail);
            d.setVisibility(detail == null ? android.view.View.GONE : android.view.View.VISIBLE);
        }
    }

    private static int stateColor(CloudDecision.StateKind k) {
        switch (k) {
            case SYNCED: return R.color.bn_leaf;
            case UPDATED: return R.color.bn_banana_deep;
            case CONFLICT: return R.color.bn_danger;
            case FAILED: return R.color.bn_danger;
            default: return R.color.bn_text_2;
        }
    }

    private void syncOne(Game g) { syncList(g.titleId == null ? null : Collections.singletonList(g)); }

    private void sync() {
        List<Game> picked = new ArrayList<>();
        for (Game g : games) {
            CheckBox b = boxes.get(g.titleId);
            if (onlyTitleId != null || b == null || b.isChecked()) picked.add(g);
        }
        syncList(picked);
    }

    private void syncList(List<Game> picked) {
        if (running || inspecting || picked == null || picked.isEmpty()) return;
        running = true;
        final int total = picked.size();
        ui.post(() -> {
            if (syncButton != null) syncButton.setEnabled(false);
            if (bar != null) { bar.setIndeterminate(true); bar.setProgress(0); }
            if (status != null) status.setText(AppLanguage.get(this, R.string.cloud_checking_n, total));
        });
        new Thread(() -> {
            final Context app = getApplicationContext();
            final CloudWebDav dav = CloudConfig.dav(app);
            int done = 0, errors = 0, conflicts = 0, updated = 0;
            if (dav == null) {
                errors = total;
                for (Game g : picked) ui.post(() -> show(g.titleId, failed(g, app, AppLanguage.get(app, R.string.cloud_login_expired))));
            } else {
                for (Game g : picked) {
                    if (stopped) break;
                    final File save = Folders.save(app, g), backups = SaveUi.target(app, g);
                    final CloudSync.State s = CloudSync.inspect(app, dav, g.titleId, g.name, save);
                    if (s.error != null) {
                        errors++;
                        ui.post(() -> show(g.titleId, s));
                    } else if (s.action == CloudDecision.Action.CONFLICT) {
                        conflicts++;
                        int choice = askConflict(s);
                        if (choice < 0) {
                            ui.post(() -> show(g.titleId, s));
                        } else {
                            try {
                                CloudSync.apply(app, dav, g.titleId, save, backups, s, choice == 1, progress(g.name));
                                updated++;
                                CloudSync.State after = CloudSync.inspect(app, dav, g.titleId, g.name, save);
                                after.kindOverride = CloudDecision.StateKind.SYNCED;
                                after.doneStatus = AppLanguage.get(app, choice == 1 ? R.string.cloud_status_uploaded : R.string.cloud_status_downloaded);
                                ui.post(() -> show(g.titleId, after));
                            } catch (Exception e) {
                                errors++;
                                ui.post(() -> show(g.titleId, err(s, e)));
                            }
                        }
                    } else if (s.action != CloudDecision.Action.KEEP) {
                        try {
                            CloudSync.apply(app, dav, g.titleId, save, backups, s, false, progress(g.name));
                            updated++;
                            CloudSync.State after = CloudSync.inspect(app, dav, g.titleId, g.name, save);
                            after.kindOverride = CloudDecision.StateKind.SYNCED;
                            after.doneStatus = AppLanguage.get(app, s.action == CloudDecision.Action.PUSH ? R.string.cloud_status_uploaded : R.string.cloud_status_downloaded);
                            ui.post(() -> show(g.titleId, after));
                        } catch (Exception e) {
                            errors++;
                            ui.post(() -> show(g.titleId, err(s, e)));
                        }
                    } else ui.post(() -> show(g.titleId, s));
                    done++;
                    final int fd = done, percent = fd * 100 / total;
                    ui.post(() -> {
                        if (bar != null) { bar.setIndeterminate(false); bar.setProgress(percent); }
                        if (status != null) status.setText(AppLanguage.get(this, R.string.cloud_synced_n, fd, total, percent));
                    });
                }
            }
            final int fe = errors, fc = conflicts, fu = updated;
            ui.post(() -> {
                running = false;
                if (syncButton != null) syncButton.setEnabled(true);
                if (bar != null) bar.setIndeterminate(false);
                String line = fu > 0 && fe == 0 && fc == 0
                        ? AppLanguage.get(this, R.string.cloud_sync_ok, fu)
                        : AppLanguage.get(this, R.string.cloud_done, total);
                if (fe > 0) line += AppLanguage.get(this, R.string.cloud_done_failed, fe);
                if (fc > 0) line += AppLanguage.get(this, fc == 1 ? R.string.cloud_done_conflict_one : R.string.cloud_done_conflict_many, fc);
                if (status != null) status.setText(line);
            });
        }, "nx-cloud-sync").start();
    }

    private static CloudSync.State err(CloudSync.State s, Exception e) {
        s.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return s;
    }

    private CloudWebDav.Progress progress(String name) {
        return (done, total) -> ui.post(() -> {
            if (bar != null) {
                bar.setIndeterminate(total <= 0);
                bar.setProgress(total > 0 ? (int) Math.min(100, done * 100 / total) : 0);
            }
            if (status != null) status.setText(name + " · " + (total > 0
                    ? AppLanguage.get(this, R.string.cloud_percent, (int) Math.min(100, done * 100 / total))
                    : AppLanguage.get(this, R.string.cloud_transferring)));
        });
    }

    /** Blocks the sync worker until the conflict page returns; -1 means skip this game */
    private int askConflict(CloudSync.State s) {
        if (stopped) return -1;
        CountDownLatch latch = new CountDownLatch(1);
        conflictLatch = latch;
        conflictChoice = -1;
        ui.post(() -> {
            if (!isFinishing()) startActivityForResult(CloudConflictActivity.intent(this, s), CloudConflictActivity.REQUEST);
            else latch.countDown();
        });
        try { latch.await(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return -1; }
        return conflictChoice;
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == CloudConflictActivity.REQUEST) {
            conflictChoice = result == RESULT_OK && data != null && data.getBooleanExtra(CloudConflictActivity.EXTRA_USE_LOCAL, false) ? 1 : result == RESULT_OK ? 0 : -1;
            if (conflictLatch != null) conflictLatch.countDown();
        }
    }

    @Override public boolean onKeyUp(int keyCode, android.view.KeyEvent e) {
        if (keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) { finish(); return true; }
        return super.onKeyUp(keyCode, e);
    }
}
