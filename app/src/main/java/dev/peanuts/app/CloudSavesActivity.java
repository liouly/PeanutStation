package dev.peanuts.app;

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

/**
 * Cloud saves for Nutstore (Settings › Cloud saves, and a game's Saves tab › Sync cloud save). If the player is not
 * signed in, CloudLoginActivity opens first. Shows every imported game with a check box and its own Sync button, a
 * bulk Sync button and a progress bar; checks each game's local, base and remote save before copying anything, and
 * opens CloudConflictActivity when both sides changed.
 */
public final class CloudSavesActivity extends Activity {
    private static final String EXTRA_TITLE_ID = "title_id", EXTRA_GAME_NAME = "game_name";

    static void copyGame(Intent from, Intent to) {
        if (from.hasExtra(EXTRA_TITLE_ID)) to.putExtra(EXTRA_TITLE_ID, from.getStringExtra(EXTRA_TITLE_ID))
                .putExtra(EXTRA_GAME_NAME, from.getStringExtra(EXTRA_GAME_NAME));
    }

    static void open(Activity a) {
        Intent intent = new Intent(a, CloudSavesActivity.class);
        if (a instanceof CloudLoginActivity) copyGame(a.getIntent(), intent);
        a.startActivity(intent);
    }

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
    private final Map<String, Button> actions = new HashMap<>();
    private final Map<String, CloudSync.State> states = new LinkedHashMap<>();
    private String onlyTitleId, onlyName;
    private LinearLayout content;
    private ProgressBar bar;
    private TextView status;
    private Button syncButton;
    private boolean initialized, running, enabled;
    private volatile int page;
    private Game conflict;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        onlyTitleId = getIntent().getStringExtra(EXTRA_TITLE_ID);
        onlyName = getIntent().getStringExtra(EXTRA_GAME_NAME);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.pn_bg));
        frame.addView(new PeanutBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        content = PUi.page(this, frame, 760);
        ((ViewGroup) content.getParent()).setFocusable(false);
    }

    @Override protected void onStart() {
        super.onStart();
        if (!CloudConfig.signedIn(this)) {
            CloudLoginActivity.open(this);
            finish();
            return;
        }
        if (!initialized || enabled != CloudConfig.enabled(this)) {
            initialized = true;
            render();
        }
    }

    @Override protected void onDestroy() { page++; super.onDestroy(); }

    private void render() {
        page++;
        enabled = CloudConfig.enabled(this);
        running = false;
        conflict = null;
        actions.clear();
        states.clear();
        syncButton = null;
        content.removeAllViews();
        statusViews.clear();
        detailViews.clear();
        boxes.clear();
        games.clear();

        content.addView(PUi.header(this, PUi.back(this, v -> finish()), AppLanguage.get(this, R.string.cloud_title),
                onlyTitleId == null ? CloudConfig.account(this) : AppLanguage.gameName(onlyTitleId, onlyName), null));

        LinearLayout settings = PUi.add(content, PUi.listCard(this), 16);
        PUi.Setting toggle = new PUi.Setting(this, "☁️", AppLanguage.get(this, R.string.cloud_enabled), null)
                .toggle(this, enabled, (button, on) -> {
                    CloudConfig.enabled(this, on);
                    render();
                });
        settings.addView(toggle.view);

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
                page++;
                CloudConfig.signOut(this);
                CloudLoginActivity.open(this);
                finish();
            }), PUi.weight());
        }

        if (!enabled) {
            PUi.add(content, PUi.small(this, AppLanguage.get(this, R.string.cloud_disabled)), 12);
            return;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Game g : Game.load(this))
            if ((onlyTitleId == null || onlyTitleId.equals(g.titleId)) && seen.add(g.titleId)) games.add(g);
        if (onlyTitleId == null) {
            LinearLayout buttons = PUi.add(content, PUi.row(this), 12);
            syncButton = PUi.button(this, AppLanguage.get(this, R.string.cloud_sync_selected), PUi.Kind.PRIMARY, v -> sync());
            buttons.addView(syncButton, PUi.weight());
            buttons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_select_all), PUi.Kind.SOFT, v -> checkAll(true)));
            buttons.addView(PUi.button(this, AppLanguage.get(this, R.string.cloud_clear), PUi.Kind.QUIET, v -> checkAll(false)));
        }
        bar = PUi.add(content, PUi.progress(this), 14);
        bar.setMax(100);
        status = PUi.add(content, PUi.small(this, AppLanguage.get(this, R.string.cloud_checking_readonly)), 10);
        PUi.add(content, PUi.small(this, AppLanguage.get(this, R.string.cloud_note_readonly)), 10);

        PUi.add(content, PUi.section(this, AppLanguage.get(this, R.string.cloud_games)), 16);
        LinearLayout list = PUi.add(content, PUi.listCard(this), 8);
        for (Game g : games) {
            LinearLayout row = PUi.row(this);
            row.setPadding(PUi.dp(this, 10), PUi.dp(this, 10), PUi.dp(this, 10), PUi.dp(this, 10));
            row.setMinimumHeight(PUi.dp(this, 64));
            CheckBox box = null;
            if (onlyTitleId == null) {
                box = new CheckBox(this);
                box.setEnabled(false);
                box.setContentDescription(AppLanguage.gameName(g.titleId, g.name));
                box.setOnCheckedChangeListener((button, checked) -> updateSelection());
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bp.rightMargin = PUi.dp(this, 12);
                row.addView(box, bp);
                boxes.put(g.titleId, box);
            }
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(PUi.text(this, AppLanguage.gameName(g.titleId, g.name), 15, R.color.pn_text, 600));
            TextView st = PUi.text(this, g.titleId + " · " + AppLanguage.get(this, R.string.cloud_checking), 13, R.color.pn_text_2, 400);
            col.addView(st);
            TextView detail = PUi.text(this, "", 12, R.color.pn_text_2, 400);
            detail.setVisibility(android.view.View.GONE);
            col.addView(detail);
            detailViews.put(g.titleId, detail);
            statusViews.put(g.titleId, st);
            row.addView(col, PUi.weight());
            Button action = PUi.button(this, "", PUi.Kind.TONAL, v -> syncOne(g));
            action.setVisibility(android.view.View.GONE);
            actions.put(g.titleId, action);
            row.addView(action);
            list.addView(row);
            list.addView(PUi.divider(this));
        }
        runGames(new ArrayList<>(games), true, null);
    }

    private void checkAll(boolean on) {
        if (!running) for (CheckBox box : boxes.values()) if (box.isEnabled()) box.setChecked(on);
    }

    private void updateSelection() {
        if (syncButton == null) return;
        boolean any = false;
        for (CheckBox box : boxes.values()) if (box.isChecked()) { any = true; break; }
        syncButton.setEnabled(!running && any);
    }

    private void show(String id, CloudSync.State s) {
        states.put(id, s);
        TextView label = statusViews.get(id);
        label.setText(id + " · " + s.label());
        label.setTextColor(PUi.col(this, stateColor(s.kind())));
        TextView detail = detailViews.get(id);
        detail.setText(s.detail());
        detail.setVisibility(s.detail() == null ? android.view.View.GONE : android.view.View.VISIBLE);
        Button action = actions.get(id);
        int text = s.error != null ? R.string.cloud_retry
                : s.action == CloudDecision.Action.CONFLICT ? R.string.cloud_resolve
                : s.action == CloudDecision.Action.PUSH ? R.string.cloud_state_push
                : s.action == CloudDecision.Action.PULL ? R.string.cloud_sync : 0;
        action.setVisibility(text == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        if (text != 0) action.setText(AppLanguage.get(this, text));
        CheckBox box = boxes.get(id);
        if (box != null) box.setChecked(s.error == null && CloudDecision.automatic(s.action, false));
    }

    private void busy(boolean working) {
        running = working;
        for (Map.Entry<String, CheckBox> e : boxes.entrySet()) {
            CloudSync.State s = states.get(e.getKey());
            e.getValue().setEnabled(!working && s != null && s.error == null && CloudDecision.automatic(s.action, false));
        }
        for (Button b : actions.values()) b.setEnabled(!working);
        updateSelection();
        bar.setIndeterminate(working);
        bar.setVisibility(working ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private static int stateColor(CloudDecision.StateKind k) {
        switch (k) {
            case SYNCED: return R.color.pn_leaf;
            case UPDATED: return R.color.pn_primary_deep;
            case CONFLICT: return R.color.pn_danger;
            case FAILED: return R.color.pn_danger;
            default: return R.color.pn_text_2;
        }
    }

    private void syncOne(Game g) {
        if (running || !CloudConfig.enabled(this)) return;
        CloudSync.State s = states.get(g.titleId);
        if (s == null) return;
        if (s.error == null && s.action == CloudDecision.Action.CONFLICT) {
            conflict = g;
            startActivityForResult(CloudConflictActivity.intent(this, s), CloudConflictActivity.REQUEST);
        } else runGames(Collections.singletonList(g), s.error != null, null);
    }

    private void sync() {
        List<Game> picked = new ArrayList<>();
        for (Game g : games) {
            CheckBox b = boxes.get(g.titleId);
            if (b != null && b.isEnabled() && b.isChecked()) picked.add(g);
        }
        if (!picked.isEmpty()) runGames(picked, false, null);
    }

    private void post(int token, Runnable update) {
        ui.post(() -> { if (page == token && !isFinishing()) update.run(); });
    }

    private void runGames(List<Game> picked, boolean inspectOnly, Boolean useLocal) {
        if (running || !CloudConfig.enabled(this)) return;
        int token = page;
        Context app = getApplicationContext();
        Map<String, CloudSync.State> previous = new HashMap<>(states);
        busy(true);
        status.setText(AppLanguage.get(this, R.string.cloud_checking_n, picked.size()));
        CloudTasks.submit(app, () -> page == token, dav -> {
            int updated = 0, errors = 0, conflicts = 0;
            for (Game g : picked) {
                if (page != token) return;
                CloudSync.State result;
                try {
                    if (dav == null) throw new java.io.IOException(AppLanguage.get(app, R.string.cloud_login_expired));
                    File save = Folders.save(app, g);
                    try (CloudSync.State s = CloudSync.inspect(app, dav, g.titleId, g.name, save)) {
                        result = s;
                        CloudSync.State before = previous.get(g.titleId);
                        if (!inspectOnly && s.error == null && before != null && before.action == s.action
                                && (CloudDecision.automatic(s.action, false) || (useLocal != null
                                && s.action == CloudDecision.Action.CONFLICT && s.localHash.equals(before.localHash)
                                && s.remoteHash.equals(before.remoteHash)))) {
                            CloudSync.apply(app, dav, g.titleId, save, SaveUi.target(app, g), s,
                                    Boolean.TRUE.equals(useLocal), progress(token, g.name));
                            try (CloudSync.State after = CloudSync.inspect(app, dav, g.titleId, g.name, save)) {
                                result = after;
                                if (after.kind() == CloudDecision.StateKind.SYNCED) {
                                    updated++;
                                    boolean push = s.action == CloudDecision.Action.PUSH || Boolean.TRUE.equals(useLocal);
                                    after.doneStatus = AppLanguage.get(app, push ? R.string.cloud_status_uploaded : R.string.cloud_status_downloaded);
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    result = new CloudSync.State(g.titleId, g.name, CloudTextAndroid.of(app));
                    result.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                if (result.error != null) errors++;
                else if (result.action == CloudDecision.Action.CONFLICT) conflicts++;
                CloudSync.State row = result;
                post(token, () -> show(g.titleId, row));
            }
            String summary = updated > 0 ? AppLanguage.get(app, R.string.cloud_sync_ok, updated)
                    : AppLanguage.get(app, R.string.cloud_done, picked.size());
            if (errors > 0) summary += AppLanguage.get(app, R.string.cloud_done_failed, errors);
            if (conflicts > 0) summary += AppLanguage.get(app, conflicts == 1
                    ? R.string.cloud_done_conflict_one : R.string.cloud_done_conflict_many, conflicts);
            String line = summary;
            post(token, () -> { busy(false); status.setText(line); });
        });
    }

    private CloudWebDav.Progress progress(int token, String name) {
        return (done, total) -> post(token, () -> {
            bar.setIndeterminate(total <= 0);
            bar.setProgress(total > 0 ? (int) Math.min(100, done * 100 / total) : 0);
            status.setText(name + " · " + (total > 0
                    ? AppLanguage.get(this, R.string.cloud_percent, (int) Math.min(100, done * 100 / total))
                    : AppLanguage.get(this, R.string.cloud_transferring)));
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CloudConflictActivity.REQUEST || conflict == null) return;
        Game g = conflict;
        conflict = null;
        if (result == RESULT_OK && data != null && data.hasExtra(CloudConflictActivity.EXTRA_USE_LOCAL))
            runGames(Collections.singletonList(g), false, data.getBooleanExtra(CloudConflictActivity.EXTRA_USE_LOCAL, false));
    }

    @Override public boolean onKeyUp(int keyCode, android.view.KeyEvent e) {
        if (keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) { finish(); return true; }
        return super.onKeyUp(keyCode, e);
    }
}
