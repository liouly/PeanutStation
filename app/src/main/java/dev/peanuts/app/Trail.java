package dev.peanuts.app;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.io.*;

final class Trail extends ContextWrapper {
    static final int IVORY = 0xfffffae8, HONEY = 0xffffdf8c, SEA = 0xff89ffea;
    final String[][] book = new String[10][];
    int page, level, last = -1;
    boolean expanded, mini, dead, ready;
    FrameLayout.LayoutParams lp;
    LinearLayout host;
    TrailWatch watcher;
    TrailLive live;
    TrailNav.Step step;
    TextView route;
    Compass needle;
    boolean preview;

    void locate(TrailNav.Step s) {
        if (dead || !enabled) return;
        boolean changed = (step == null) != (s == null);
        step = s;
        if (preview) return;
        int target = s != null ? s.page : last;
        if (target >= 0 && target != page) {
            page = target;
            level = 0;
            changed = true;
        }
        if (changed) draw();
        else if (route != null && s != null && !s.line().contentEquals(route.getText())) {
            route.setText(s.line());
            fit();
        }
        if (needle != null) needle.invalidate();
    }

    Handler ui = new Handler(Looper.getMainLooper());
    Runnable fold =
            () -> {
                if (expanded) {
                    expanded = false;
                    draw();
                }
            };

    final FrameLayout container;
    final SharedPreferences prefs;
    File folder;
    boolean enabled;

    static boolean supports(Context ctx, String id) {
        return ctx.getString(R.string.trail_title_id).equalsIgnoreCase(id);
    }

    // Use the same locked save as SaveGuard. A shader preparation boot has none.
    static Trail attach(GameActivity a, FrameLayout root, View panel) {
        TrailLive.clear(a);
        if (!supports(a, a.getIntent().getStringExtra("title_id")) || root == null) return null;
        File save = GameActivity.runSave();
        if (save == null) return null;
        try {
            Trail result = new Trail(a, root, panel);
            result.start(save);
            return result;
        } catch (RuntimeException ex) {
            android.util.Log.w("TrailGuide", "Guide not available", ex);
            return null;
        }
    }

    private Trail(Activity a, FrameLayout root, View panel) {
        super(a);
        prefs = a.getSharedPreferences("trail_botw", 0);
        container = new FrameLayout(a);
        container
                .getViewTreeObserver()
                .addOnWindowFocusChangeListener(
                        focus -> {
                            if (live != null) live.visible = focus;
                        });
        root.addView(container, root.indexOfChild(panel), new FrameLayout.LayoutParams(-1, -1));
        container.setVisibility(View.GONE);
        container.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> {
                    if (r - l != or - ol || b - t != ob - ot) fit();
                });
    }

    void start(File f) {
        if (dead || folder != null) return;
        folder = f;
        if (prefs.getBoolean("enabled", true)) show();
    }

    static void toggleFor(GameActivity a) {
        if (a.trail != null) a.trail.toggle();
    }

    void toggle() {
        if (enabled) hide();
        else {
            prefs.edit().putBoolean("enabled", true).apply();
            if (folder != null) show();
        }
    }

    void hide() {
        prefs.edit().putBoolean("enabled", false).apply();
        detach();
    }

    void detach() {
        enabled = false;
        if (live != null) {
            live.close();
            live = null;
        }
        step = null;
        route = null;
        needle = null;
        preview = false;
        ui.removeCallbacksAndMessages(null);
        if (watcher != null) {
            watcher.close();
            watcher = null;
        }
        container.removeAllViews();
        host = null;
        container.setVisibility(View.GONE);
    }

    void dispose() {
        dead = true;
        detach();
        if (container.getParent() instanceof ViewGroup)
            ((ViewGroup) container.getParent()).removeView(container);
    }

    void show() {
        if (dead || enabled) return;
        try {
            String[] lines = read("trail/guide.txt").split("\n");
            for (int i = 0; i < book.length; i++) {
                book[i] = lines[i].split("\\|");
                if (book[i].length < 4) return;
            }
            page = Math.min(9, Math.max(0, prefs.getInt("page", 0)));
            level = 0;
            last = -1;
            ready = expanded = mini = false;
            enabled = true;
            host = box(false);
            lp = new FrameLayout.LayoutParams(dp(222), -2, Gravity.TOP | Gravity.LEFT);
            lp.leftMargin = prefs.getInt("x", dp(35));
            lp.topMargin = prefs.getInt("y", dp(95));
            container.addView(host, lp);
            container.setVisibility(View.VISIBLE);
            draw();
            live = new TrailLive(this, this::locate);
            watcher =
                    new TrailWatch(
                            folder,
                            n -> {
                                if (dead || !enabled || last == n) return;
                                ready = true;
                                last = n;
                                android.util.Log.i("TrailGuide", "save stage=" + (n + 1));
                                if (step == null && !preview) go(n);
                            });
            android.util.Log.i("TrailGuide", "embedded active");
        } catch (Exception e) {
            android.util.Log.w("TrailGuide", "manual guide", e);
            if (host == null) detach();
        }
    }

    int dp(float x) {
        return Math.round(getResources().getDisplayMetrics().density * x);
    }

    String read(String f) throws IOException {
        try (BufferedReader b =
                new BufferedReader(new InputStreamReader(getAssets().open(f), "UTF-8"))) {
            StringBuilder r = new StringBuilder();
            String s;
            while ((s = b.readLine()) != null) r.append(s).append('\n');
            return r.toString();
        }
    }

    LinearLayout box(boolean row) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(row ? 0 : 1);
        b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }

    TextView label(String s, float size, int col) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(col);
        v.setShadowLayer(dp(1.8f), 0, dp(.6f), 0xee000000);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    // Thin, static compass with an asymmetric ink wash. No textures or animation.
    class Compass extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Compass() {
            super(Trail.this);
        }

        protected void onDraw(Canvas c) {
            float r = Math.min(getWidth(), getHeight()) * .36f;
            c.translate(getWidth() / 2f, getHeight() / 2f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(.6f));
            p.setColor(0xc6fbe6a2);
            c.drawCircle(0, 0, r * .7f, p);
            for (int i = 0; i < 4; i++) {
                c.drawLine(0, -r * 1.2f, r * .51f, -r * .51f, p);
                c.drawLine(r * .51f, -r * .51f, r * 1.2f, 0, p);
                c.rotate(90);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(ready ? SEA : HONEY);
            Path path = new Path();
            path.moveTo(0, -r * .96f);
            path.lineTo(r * .24f, 0);
            path.lineTo(0, r * .96f);
            path.lineTo(-r * .24f, 0);
            path.close();
            if (step != null && !preview && Float.isFinite(step.turn)) {
                c.rotate(step.turn);
                path.reset();
                path.moveTo(0, -r * 1.12f);
                path.lineTo(.62f * r, .74f * r);
                path.lineTo(0, .43f * r);
                path.lineTo(-.62f * r, .74f * r);
                path.close();
                p.setColor(SEA);
                c.drawPath(path, p);
                return;
            }
            c.rotate(26);
            c.drawPath(path, p);
            p.setColor(0xff163c3c);
            c.drawCircle(0, 0, r * .11f, p);
        }
    }

    class Wash extends Drawable {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public void setAlpha(int a) {}

        public void setColorFilter(ColorFilter f) {}

        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height();
            p.setShader(null);
            if (mini) {
                p.setColor(0x980b1d22);
                c.drawCircle(w / 2, h / 2, w * .48f, p);
                return;
            }
            if (expanded) {
                p.setColor(0xd4112328);
                c.drawRoundRect(0, 0, w, h, dp(9), dp(9), p);
            } else {
                p.setShader(
                        new LinearGradient(
                                0,
                                0,
                                w,
                                0,
                                new int[] {
                                    0x00111e1e, 0x97121e20, 0xa3111e20, 0x85121f21, 0x00111e1e
                                },
                                new float[] {0, .09f, .35f, .82f, 1},
                                Shader.TileMode.CLAMP));
                c.drawRoundRect(0, 0, w, h, dp(5), dp(5), p);
            }
            p.setShader(
                    new LinearGradient(
                            0,
                            0,
                            w,
                            0,
                            new int[] {0x00ffdc8a, 0xa8ffdc8a, 0x64fff0bc, 0x00ffdc8a},
                            new float[] {0, .19f, .57f, 1},
                            Shader.TileMode.CLAMP));
            p.setStrokeWidth(dp(.65f));
            c.drawLine(dp(7), 1, w - dp(7), 1, p);
            c.drawLine(dp(7), h - 1, w - dp(7), h - 1, p);
        }
    }

    void button(LinearLayout bar, String s, int color, Runnable fn) {
        TextView v = label(s, 13, color);
        v.setGravity(Gravity.CENTER);
        v.setOnClickListener(q -> fn.run());
        bar.addView(v, new LinearLayout.LayoutParams(0, dp(39), 1));
    }

    void draw() {
        if (dead || host == null) return;
        ui.removeCallbacks(fold);
        route = null;
        host.removeAllViews();
        host.setBackground(new Wash());
        lp.width = dp(mini ? 40 : expanded ? 292 : 256);
        LinearLayout r = box(true);
        r.setPadding(dp(mini ? 3 : 7), dp(mini ? 3 : 5), dp(mini ? 3 : 9), dp(mini ? 3 : 5));
        r.addView(needle = new Compass(), dp(34), dp(34));
        if (!mini) {
            LinearLayout x = box(false);
            x.setPadding(dp(5), 0, 0, 0);
            TextView title = label(book[page][0], expanded ? 15 : 13.5f, HONEY);
            x.addView(title);
            TextView goal = label(book[page][1], 13, IVORY);
            goal.setLineSpacing(dp(1), 1);
            x.addView(goal, -1, -2);
            if (step != null && !preview) {
                route = label(step.line(), 12.5f, SEA);
                route.setPadding(0, dp(3), 0, 0);
                x.addView(route, -1, -2);
            }
            if (expanded && level > 0) {
                String prefix = level == 1 ? "提示：" : "解法：";
                TextView detail = label(prefix + book[page][level + 1], 14, IVORY);
                detail.setPadding(0, dp(4), 0, 0);
                x.addView(detail, -1, -2);
            }
            r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        }
        r.setContentDescription(mini ? "展开向导" : "旅途提示");
        r.setOnClickListener(
                v -> {
                    if (mini) mini = false;
                    else detailTap();
                    draw();
                });
        r.setOnLongClickListener(
                v -> {
                    mini = !mini;
                    expanded = false;
                    draw();
                    return true;
                });
        r.setOnTouchListener(new Move());
        host.addView(r, -1, -2);
        if (!mini) {
            LinearLayout bar = box(true);
            button(bar, "上一关", IVORY, () -> manual(page - 1));
            button(bar, "提示", level == 1 ? HONEY : SEA, () -> detail(1));
            button(bar, "解法", level == 2 ? HONEY : SEA, () -> detail(2));
            button(bar, "下一关", IVORY, () -> manual(page + 1));
            button(bar, "关闭", IVORY, this::hide);
            host.addView(bar, -1, -2);
            if (expanded) ui.postDelayed(fold, 14000);
        }
        fit();
    }

    void detailTap() {
        expanded = !expanded;
        level = expanded ? 1 : 0;
    }

    void detail(int selected) {
        level = expanded && level == selected ? 0 : selected;
        expanded = level != 0;
        draw();
    }

    void fit() {
        if (host == null || dead) return;
        Rect b = new Rect(0, 0, container.getWidth(), container.getHeight());
        if (b.width() == 0) return;
        host.measure(
                View.MeasureSpec.makeMeasureSpec(lp.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        lp.leftMargin = Math.max(0, Math.min(lp.leftMargin, b.width() - lp.width));
        lp.topMargin =
                Math.max(
                        dp(15),
                        Math.min(lp.topMargin, b.height() - host.getMeasuredHeight() - dp(15)));
        host.setLayoutParams(lp);
    }

    class Move implements View.OnTouchListener {
        float x, y;
        int ox, oy;
        boolean moving;

        public boolean onTouch(View v, MotionEvent e) {
            float dx = e.getRawX() - x, dy = e.getRawY() - y;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x = e.getRawX();
                    y = e.getRawY();
                    ox = lp.leftMargin;
                    oy = lp.topMargin;
                    moving = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (moving || Math.hypot(dx, dy) > dp(5)) {
                        moving = true;
                        v.cancelLongPress();
                        v.setPressed(false);
                        lp.leftMargin = ox + Math.round(dx);
                        lp.topMargin = oy + Math.round(dy);
                        fit();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (moving) {
                        prefs.edit().putInt("x", lp.leftMargin).putInt("y", lp.topMargin).apply();
                        return true;
                    }
            }
            return false;
        }
    }

    void manual(int n) {
        if (n < 0 || n > 9) return;
        preview = true;
        go(n);
        ui.removeCallbacks(resumeGuide);
        ui.postDelayed(resumeGuide, 20000);
    }

    final Runnable resumeGuide =
            () -> {
                preview = false;
                if (enabled) {
                    level = 0;
                    expanded = false;
                    if (step != null) page = step.page;
                    else if (last >= 0) page = last;
                    draw();
                }
            };

    void go(int n) {
        if (n < 0 || n > 9) return;
        page = n;
        level = 0;
        mini = expanded = false;
        prefs.edit().putInt("page", page).apply();
        draw();
    }
}
