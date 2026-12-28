package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.*;
import android.widget.HorizontalScrollView;
import java.util.ArrayList;

/** One entry into the console library. View animations compose with the shelf's own focus transforms. */
final class HomeEntrance {
    private static final Interpolator GLIDE = new PathInterpolator(.16f,.74f,.22f,1);
    private final ArrayList<View> moving = new ArrayList<>();
    private final ViewGroup host;
    private final Runnable finish = this::end;
    private long start;
    private int focusAt;

    HomeEntrance(ViewGroup host) { this.host = host; }

    void end() {
        if (moving.isEmpty()) return;
        host.removeCallbacks(finish);
        for (View v : moving) v.clearAnimation();
        moving.clear();
        host.invalidate();
    }

    float focus() {
        if (moving.isEmpty()) return 1;
        long elapsed = AnimationUtils.currentAnimationTimeMillis() - start;
        return Math.max(0, Math.min(1, (elapsed - focusAt) / 125f));
    }

    private AnimationSet show(View v, int delay, int duration, float dx, float dy, float scale) {
        AnimationSet set = new AnimationSet(true);
        set.setInterpolator(GLIDE);
        set.addAnimation(new AlphaAnimation(0,1));
        if (dx != 0 || dy != 0) set.addAnimation(new TranslateAnimation(dx,0,dy,0));
        if (scale != 1) set.addAnimation(new ScaleAnimation(scale,1,scale,1,
                Animation.RELATIVE_TO_SELF,.5f,Animation.RELATIVE_TO_SELF,.5f));
        for (Animation part : set.getAnimations()) part.setDuration(duration);
        set.setStartOffset(delay);
        set.setFillBefore(true);
        v.startAnimation(set);
        moving.add(v);
        return set;
    }

    void play(HorizontalScrollView scroll, ViewGroup row, int selected, View art, View title, View details, ViewGroup dock) {
        end();
        if (!Motion.on() || !ValueAnimator.areAnimatorsEnabled() || !host.isShown()) return;
        boolean ns = art == null;
        start = AnimationUtils.currentAnimationTimeMillis();
        focusAt = ns ? 320 : 730;
        int left = scroll.getScrollX(), right = left + scroll.getWidth();
        int order = 0;
        for (int i=0; i<row.getChildCount(); i++) {
            View tile = row.getChildAt(i);
            if (tile.getRight() <= left) continue;
            if (tile.getLeft() >= right) break;
            int delay = Math.min(7,order++) * (ns ? 24 : 12);
            float side = tile.getWidth();
            if (ns) {
                show(tile,delay,300,side*.16f,side*.09f,.86f);
            } else {
                // Small, evenly spaced icons sweep in as one row before the selected cover opens up.
                AnimationSet phases = show(tile,delay,635,scroll.getWidth()*.52f,0,.24f);
                if (i == selected) {
                    ScaleAnimation pop = new ScaleAnimation(.76f,1,.76f,1,
                            Animation.RELATIVE_TO_SELF,.5f,Animation.RELATIVE_TO_SELF,.5f);
                    pop.setStartOffset(645-delay);
                    pop.setDuration(240);
                    phases.addAnimation(pop);
                }
            }
        }
        if (order == 0) return;
        if (!ns) show(art,620,410,0,0,1.045f);
        float step = PUi.dp(host.getContext(),12);
        for (int i=0; i<host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (child == scroll || child == art || child == dock) continue;
            int delay = child == details ? 830 : child == title ? focusAt + 45 : ns ? 165 : 575;
            show(child,delay,ns ? 195 : 280,0,child == title || child == details ? step : 0,1);
        }
        if (dock != null) {
            for (int i=0; i<dock.getChildCount(); i++)
                show(dock.getChildAt(i),160+i*24,205,0,step,.83f);
        }
        ViewGroup pages = (ViewGroup)host.getParent();
        for (int i=1; i<pages.getChildCount(); i++) {
            View v = pages.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE) show(v,575,270,0,-step*.5f,1);
        }
        host.postDelayed(finish, ns ? 580 : 1120);
    }
}
