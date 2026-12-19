package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Keeps both content trees mounted. Only the selected page accepts input or accessibility focus. */
final class ConsolePages extends FrameLayout {
    static final class State {
        int page;
        String app;
    }

    static abstract class Page extends FrameLayout {
        Page(Activity a) { super(a); }
        abstract String tab();
        abstract boolean key(KeyEvent e);
        abstract boolean back();
        abstract void focusContent();
        void active(boolean on) {}
    }

    static abstract class Games extends Page {
        final HomeEntrance entrance = new HomeEntrance(this);
        Games(Activity a) { super(a); }
        abstract void enterHome();
        @Override protected void onDetachedFromWindow() {
            entrance.end();
            super.onDetachedFromWindow();
        }
        boolean expanded() { return false; }
        void art(String id) {}
        void gameStarted() {}
        void leaveForMenu(View background) {}
        void playTime(String id, long ms, long last) {}
        abstract void buildProgress(String id, int percent, boolean failed);
    }

    private final Activity a;
    private final State state;
    private final Page[] pages;
    private final TextView[] tabs;
    private final View line;
    private final int width, travel;
    private ValueAnimator animation;
    private float position;
    private boolean enterPending;

    void enterHome() {
        enterPending = true;
        invalidate();
    }

    private void finishEntry() {
        enterPending = false;
        ((Games)pages[0]).entrance.end();
    }

    @Override protected void dispatchDraw(Canvas c) {
        if (enterPending) {
            enterPending = false;
            if (state.page == 0 && (animation == null || !animation.isRunning()))
                ((Games)pages[0]).enterHome();
        }
        super.dispatchDraw(c);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) finishEntry();
        return super.dispatchTouchEvent(event);
    }

    ConsolePages(Activity host, State saved, Games games, Runnable settings) {
        super(host);
        a = host;
        state = saved;
        pages = Themes.ns(host) ? new Page[]{games} : new Page[]{games, new MediaPage(host, saved, settings)};
        tabs = new TextView[pages.length];
        int w = getResources().getConfiguration().screenWidthDp;
        int h = getResources().getConfiguration().screenHeightDp;
        width = PUi.dp(a,w < 450 ? 64 : 82);
        travel = PUi.dp(a, w < 600 ? 28 : 54);
        int top = PUi.dp(a,h < 445 ? 6 : h > w ? 28 : 14);
        int left = PUi.dp(a,w < 500 ? 22 : w < 850 ? 38 : 60);
        for (int i=0; i<pages.length; i++) {
            addView(pages[i],new LayoutParams(-1,-1));
        }
        // NS switches shelves within HOME, without the PS5 tab strip.
        if (pages.length == 1) { line = null; return; }
        for (int i=0; i<pages.length; i++) {
            int index = i;
            TextView t = tabs[i] = new TextView(a);
            t.setText(pages[i].tab());
            t.setTextSize(w < 450 ? 16 : 20);
            t.setTypeface(Typeface.create(Typeface.DEFAULT,700,false));
            t.setShadowLayer(8,0,2,0xee000000);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setSingleLine();
            t.setFocusable(true);
            t.setOnClickListener(v -> select(index));
            LayoutParams p = new LayoutParams(width,PUi.dp(a,46));
            p.leftMargin = left + i*width;
            p.topMargin = top;
            addView(t,p);
        }
        line = new View(a);
        line.setBackground(PUi.round(0xffc4edff,PUi.dp(a,2),0,0));
        LayoutParams bar = new LayoutParams(PUi.dp(a,24),PUi.dp(a,2));
        bar.leftMargin = left;
        bar.topMargin = top + PUi.dp(a,42);
        addView(line,bar);
        target(state.page);
        drawAt(state.page);
    }

    private void target(int index) {
        state.page = index;
        for (int i=0; i<pages.length; i++) {
            boolean on = i == index;
            tabs[i].setSelected(on);
            pages[i].setImportantForAccessibility(on ? IMPORTANT_FOR_ACCESSIBILITY_AUTO : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            // The game shelf is the page itself. Only Media focuses individual tiles.
            int order = pages[i] instanceof Games ? FOCUS_BEFORE_DESCENDANTS : FOCUS_AFTER_DESCENDANTS;
            pages[i].setDescendantFocusability(on ? order : FOCUS_BLOCK_DESCENDANTS);
            pages[i].active(on);
        }
    }

    private void drawAt(float at) {
        position = at;
        line.setTranslationX(width*at);
        for (int i=0; i<pages.length; i++) {
            float distance = Math.min(1,Math.abs(i-at));
            tabs[i].setTextColor(Color.WHITE);
            tabs[i].setAlpha(1f - .46f*distance);
            Page p = pages[i];
            p.setAlpha(1f-distance);
            p.setTranslationX((i-at)*travel);
            p.setVisibility(distance == 1 && state.page != i ? INVISIBLE : VISIBLE);
        }
    }

    private void select(int index) {
        if (index < 0 || index >= pages.length || index == state.page || LaunchLift.active(a)) return;
        if (animation != null) animation.cancel();
        target(index);
        drawAt(position);
        pages[index].focusContent();
        ((dev.nxnative.android.MainActivity)a).consoleMove();
        if (!Motion.on()) { drawAt(index); return; }
        animation = ValueAnimator.ofFloat(position,index);
        animation.setInterpolator(new android.view.animation.PathInterpolator(.22f,.76f,.22f,1));
        animation.setDuration((long)(160+170*Math.abs(index-position)));
        animation.addUpdateListener(v -> drawAt((float)v.getAnimatedValue()));
        animation.start();
    }

    boolean key(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) finishEntry();
        if (pages.length == 1) return pages[0].key(e);
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1 || code == KeyEvent.KEYCODE_TAB) {
            if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) {
                int step = code==KeyEvent.KEYCODE_BUTTON_L1 || e.isShiftPressed() ? -1 : 1;
                select(Math.floorMod(state.page + step,pages.length));
            }
            return true;
        }
        for (TextView t: tabs) if (t.isFocused()) {
            if (code != KeyEvent.KEYCODE_DPAD_DOWN) return false;
            if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) pages[state.page].focusContent();
            return true;
        }
        return pages[state.page].key(e);
    }

    boolean back() {
        if (pages.length == 1) return pages[0].back();
        if (pages[state.page].back()) return true;
        if (state.page==0) return false;
        select(0);
        return true;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        return animation != null && animation.isRunning() && e.getY() > tabs[0].getBottom();
    }

    @Override protected void onDetachedFromWindow() {
        if (animation != null) animation.cancel();
        super.onDetachedFromWindow();
    }
}
