package dev.peanuts.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioTrack;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

import dev.nxnative.android.R;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.launch.RecentGames;
import dev.peanuts.users.UserFace;
import dev.peanuts.users.UserPictures;
import dev.peanuts.users.UsersPort;
import java.io.File;
import java.util.List;

/** A separate, focusable window keeps touches, key releases and joystick axes out of the game. */
final class WakeDialog extends Dialog {
    private final Activity a;
    private final boolean ps, preview, audio, artwork;
    private final WakePresses presses;
    private final Runnable unlocked;
    private final int ink, paper, accent;
    private final FrameLayout root;
    private final LinearLayout content;
    private final View[] dots = new View[3];
    private View target;
    private TextView button;
    private TideView tide;
    private NsSound ns;
    private AudioTrack chime;
    private boolean leaving;
    private final Runnable clear = this::reset;
    private final Runnable finish = () -> complete();

    WakeDialog(Activity a, String theme, boolean preview, boolean triple, boolean audio,
               boolean artwork, Runnable unlocked) {
        super(a, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.a = a;
        this.preview = preview;
        this.audio = audio;
        this.artwork = artwork;
        this.unlocked = unlocked;
        ps = Themes.PS5.equals(theme);
        boolean dark = Themes.NS_DARK.equals(theme);
        ink = dark || ps ? Color.WHITE : 0xff292929;
        accent = dark ? 0xff40efcf : 0xff008c98;
        paper = ps ? 0xff071122 : dark ? 0xff2d2d2d : 0xffebebeb;
        presses = new WakePresses(!ps && triple);
        setOwnerActivity(a);
        setCancelable(false);
        Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setWindowAnimations(0);
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDecorFitsSystemWindows(false);
        root = new FrameLayout(a);
        root.setBackgroundColor(paper);
        root.setSoundEffectsEnabled(false);
        root.setOnClickListener(v -> feedback(presses.tap(SystemClock.uptimeMillis()), WakePresses.TOUCH));
        if (ps) {
            tide = new TideView(a);
            tide.setForeground(new ColorDrawable(0x48000a1c));
            root.addView(tide, -1, -1);
        }
        content = column();
        root.addView(content, -1, -1);
        content.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.displayCutout());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        content.addView(header(), -1, dp(54));
        content.addView(ps ? player() : entrance(), new LinearLayout.LayoutParams(-1, 0, 1));
        if (ps) {
            content.addView(label(str(R.string.wake_ps), 16, 400), -1, dp(64));
        } else {
            View rule = new View(a);
            rule.setBackgroundColor(ink);
            rule.setAlpha(.36f);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, Math.max(1, dp(.7f)));
            line.leftMargin = line.rightMargin = dp(32);
            content.addView(rule, line);
            content.addView(label(presses.required == 3 ? str(R.string.wake_taps) : str(R.string.wake_single),
                    15, 400), -1, dp(48));
        }
        root.setContentDescription(str(ps ? R.string.wake_ps :
                presses.required == 3 ? R.string.wake_three : R.string.wake_single));
        setContentView(root);
        w.setLayout(-1, -1);
    }

    private String str(int id) { return AppLanguage.get(a, id); }
    private int dp(float value) { return PUi.dp(a, value); }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false);
        return l;
    }

    private TextView label(String text, int size, int weight) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(ink);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private View header() {
        LinearLayout row = PUi.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(24), 0, dp(24), 0);
        TextView title = label(preview ? "×   " + str(R.string.wake_close) : "PeanutStation", 16, 500);
        if (preview) {
            title.setOnClickListener(v -> dismiss());
            title.setSoundEffectsEnabled(false);
        }
        row.addView(title, -2, dp(48));
        row.addView(PUi.spacer(a));
        TextClock clock = new TextClock(a);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(17);
        clock.setTextColor(ink);
        row.addView(clock);
        row.addView(new NsHome.Status(a, ink), dp(72), dp(37));
        return row;
    }

    private View player() {
        LinearLayout box = column();
        TextView welcome = label(str(R.string.wake_welcome), 26, 300);
        box.addView(welcome, -1, dp(52));
        List<UsersPort.User> users = UsersPort.list(a);
        String uid = UsersPort.defaultUid(a);
        int pos = 0;
        for (int i = 0; i < users.size(); i++) if (users.get(i).uid.equals(uid)) pos = i;
        UsersPort.User user = users.isEmpty() ? null : users.get(pos);
        String name = user == null ? "PeanutStation" : user.name;
        int height = a.getResources().getConfiguration().screenHeightDp;
        int side = Math.max(48, Math.min(144, Math.min(height / 4, height - 234)));
        FrameLayout ring = new FrameLayout(a);
        ring.setBackground(PUi.round(0x202e689b, dp(side), 0xffc2ecff, dp(2)));
        if (user != null) {
            ring.addView(UserFace.box(a, name, UserPictures.of(a.getFilesDir(), user.uid, pos),
                    side, side, false), new FrameLayout.LayoutParams(dp(side), dp(side), Gravity.CENTER));
        } else {
            ImageView icon = new ImageView(a);
            icon.setImageResource(R.mipmap.ic_launcher);
            ring.addView(icon, new FrameLayout.LayoutParams(dp(side), dp(side), Gravity.CENTER));
        }
        target = ring;
        box.addView(ring, dp(side + 12), dp(side + 12));
        box.addView(label(name, 19, 400), -1, dp(46));
        return box;
    }

    private View entrance() {
        LinearLayout stage = column();
        int height = a.getResources().getConfiguration().screenHeightDp;
        boolean wide = a.getResources().getConfiguration().screenWidthDp > height || height < 504;
        if (wide) stage.setOrientation(LinearLayout.HORIZONTAL);
        if (artwork) {
            int room = (wide ? height - 102 : (height - 102) / 2) - 80;
            stage.addView(recent(Math.max(64, Math.min(216, Math.min(room, height / 3)))), wide
                    ? new LinearLayout.LayoutParams(0, -1, 2) : new LinearLayout.LayoutParams(-1, 0, 1));
            View rule = new View(a);
            rule.setBackgroundColor(ink);
            rule.setAlpha(.14f);
            if (wide) stage.addView(rule, Math.max(1, dp(.6f)), dp(height / 2));
        }
        LinearLayout pad = column();
        int side = dp(Math.max(68, Math.min(128, height / 4)));
        button = label("A", 36, 500);
        button.setBackground(PUi.round(ink, side, 0, 0));
        button.setTextColor(paper);
        FrameLayout ring = new FrameLayout(a);
        ring.setBackground(PUi.round(0, side, accent, dp(3)));
        ring.addView(button, new FrameLayout.LayoutParams(side - dp(18), side - dp(18), Gravity.CENTER));
        pad.addView(ring, side, side);
        target = ring;
        if (presses.required == 3) {
            LinearLayout row = PUi.row(a);
            row.setGravity(Gravity.CENTER);
            for (int i = 0; i < dots.length; i++) {
                dots[i] = new View(a);
                dots[i].setBackground(PUi.round(accent, dp(8), 0, 0));
                dots[i].setAlpha(.22f);
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(dp(12), dp(12));
                slot.leftMargin = slot.rightMargin = dp(7);
                row.addView(dots[i], slot);
            }
            pad.addView(row, -1, dp(42));
            TextView prompt = label(str(R.string.wake_three), 18, 500);
            prompt.setMaxLines(2);
            pad.addView(prompt, -1, -2);
        }
        stage.addView(pad, wide ? new LinearLayout.LayoutParams(0, -1, 3)
                : new LinearLayout.LayoutParams(-1, 0, 1));
        return stage;
    }

    private View recent(int size) {
        LinearLayout box = column();
        box.setPadding(dp(12), 0, dp(12), 0);
        TextView caption = label(str(R.string.wake_recent), 14, 400);
        caption.setAlpha(0);
        box.addView(caption, -1, dp(36));
        ImageView art = new ImageView(a);
        art.setImageResource(R.mipmap.ic_launcher);
        art.setBackground(PUi.round(paper, dp(6), 0, 0));
        art.setClipToOutline(true);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(art, dp(size), dp(size));
        TextView name = label("PeanutStation", 16, 500);
        box.addView(name, -1, dp(36));
        new Thread(() -> {
            RecentGames.Entry entry = RecentGames.latestEntry(a);
            if (entry == null || !entry.titleId.matches("[a-fA-F0-9]{16}")) return;
            File file = new File(PeanutsPrefs.iconsDir(a), entry.titleId + ".png");
            Bitmap icon = file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
            a.runOnUiThread(() -> {
                if (!isShowing() || icon == null) return;
                caption.setAlpha(.72f);
                art.setImageBitmap(icon);
                art.setElevation(dp(4));
                if (!entry.name.equalsIgnoreCase(entry.titleId)) name.setText(entry.name);
                else name.setText("");
            });
        }, "wake-cover").start();
        return box;
    }

    @Override protected void onStart() {
        super.onStart();
        WindowInsetsController bars = getWindow().getInsetsController();
        bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
        if (tide != null) tide.resumed(true);
        if (audio) {
            if (ps) chime = Sounds.tone(UiTones.OPEN, true);
            else {
                ns = new NsSound(a);
                ns.attach();
            }
        }
        if (Motion.on()) {
            content.setAlpha(0);
            content.setTranslationY(dp(ps ? 18 : 9));
            content.animate().alpha(1).translationY(0).setDuration(ps ? 440 : 220)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    @Override protected void onStop() {
        root.removeCallbacks(clear);
        root.removeCallbacks(finish);
        if (tide != null) tide.resumed(false);
        if (ns != null) ns.release();
        if (chime != null) chime.release();
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused && !leaving) reset();
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return true; }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_VOLUME_MUTE || k == KeyEvent.KEYCODE_POWER)
            return super.dispatchKeyEvent(e);
        if (leaving) return true;
        if (k == KeyEvent.KEYCODE_BACK || (preview && ps && k == KeyEvent.KEYCODE_BUTTON_B)) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                if (preview) dismiss();
                else reset();
            }
            return true;
        }
        boolean confirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_BUTTON_MODE
                || k == KeyEvent.KEYCODE_BUTTON_START || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_SPACE;
        if (!confirm && (ps || !KeyEvent.isGamepadButton(k))) return true;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
            presses.down(k, e.getDeviceId());
        if (e.getAction() == KeyEvent.ACTION_UP)
            feedback(presses.up(k, e.getDeviceId(), e.isCanceled(), e.getEventTime()), k);
        return true;
    }

    private void reset() {
        root.removeCallbacks(clear);
        presses.reset();
        if (button != null) button.setText("A");
        for (View dot : dots) if (dot != null) dot.setAlpha(.22f);
        root.setStateDescription(null);
    }

    private void feedback(int count, int key) {
        if (leaving || count == 0) return;
        root.removeCallbacks(clear);
        boolean done = count == presses.required;
        if (button != null) {
            String symbol = key == WakePresses.TOUCH ? "●" : KeyEvent.keyCodeToString(key).replace("KEYCODE_BUTTON_", "");
            button.setText(symbol.length() <= 2 ? symbol : "✓");
        }
        if (presses.required == 3) {
            for (int i = 0; i < dots.length; i++) dots[i].setAlpha(i < count ? 1 : .22f);
            root.setStateDescription(AppLanguage.get(a, R.string.wake_progress, count));
        }
        Haptics.buzz(root, done ? Haptics.Word.DONE : Haptics.Word.CLICK);
        if (ns != null) ns.playMenu(done ? NsSound.OK : count == 1 ? NsSound.MOVE : NsSound.FOCUS);
        if (chime != null) Sounds.playTrack(chime);
        if (Motion.on()) {
            target.setScaleX(.88f);
            target.setScaleY(.88f);
            target.animate().scaleX(1).scaleY(1).setDuration(180)
                    .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
        }
        if (!done) {
            root.postDelayed(clear, WakePresses.TIMEOUT);
            return;
        }
        leaving = true;
        if (Motion.on()) {
            content.animate().setStartDelay(80).scaleX(ps ? 1.12f : 1.04f)
                    .scaleY(ps ? 1.12f : 1.04f).alpha(0).setDuration(ps ? 300 : 160).start();
            root.animate().alpha(0).setStartDelay(ps ? 200 : 130).setDuration(ps ? 220 : 145).start();
        }
        root.postDelayed(finish, Motion.on() ? (ps ? 430 : 285) : 180);
    }

    private void complete() {
        if (!isShowing()) return;
        dismiss();
        unlocked.run();
    }
}
