package dev.peanuts.ui;

import dev.nxnative.android.R;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

final class MediaPage extends ConsolePages.Page {
    private final Activity a;
    private final ConsolePages.State state;
    private final LinearLayout rail, actions;
    private final HorizontalScrollView scroll;
    private final TextView title, primary, remove, count;
    private final int gutter, side, gap;
    private List<MediaApps.Entry> apps = Collections.emptyList();
    private boolean selected, loaded;
    private final android.content.pm.LauncherApps.Callback packages = new android.content.pm.LauncherApps.Callback() {
        private void changed(android.os.UserHandle user) {
            if (!android.os.Process.myUserHandle().equals(user)) return;
            loaded = false;
            if (selected && isAttachedToWindow()) reload();
        }
        @Override public void onPackageAdded(String name, android.os.UserHandle user) { changed(user); }
        @Override public void onPackageRemoved(String name, android.os.UserHandle user) { changed(user); }
        @Override public void onPackageChanged(String name, android.os.UserHandle user) { changed(user); }
        @Override public void onPackagesAvailable(String[] names, android.os.UserHandle user, boolean replacing) { changed(user); }
        @Override public void onPackagesUnavailable(String[] names, android.os.UserHandle user, boolean replacing) { changed(user); }
    };
    private int index, request;

    private int dp(float v) { return PUi.dp(a,v); }
    @Override String tab() { return AppLanguage.get(a, R.string.home_media); }

    MediaPage(Activity host, ConsolePages.State saved, Runnable settings) {
        super(host);
        a = host;
        state = saved;
        int w = getResources().getConfiguration().screenWidthDp;
        int h = getResources().getConfiguration().screenHeightDp;
        boolean compact = h < 445, portrait = h > w;
        gutter = dp(w < 500 ? 22 : w < 850 ? 38 : 60);
        side = dp(compact ? 64 : portrait ? 72 : h < 580 ? 84 : 102);
        gap = dp(compact ? 11 : 16);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xc2030a16,0x49051424,0x1a031122}));
        setClickable(true);
        LinearLayout tools = new LinearLayout(a);
        tool(tools,"add",AppLanguage.get(a, R.string.home_add_apps),this::edit);
        tool(tools,"library",AppLanguage.get(a, R.string.home_all_apps),() -> AppPicker.open(a,false,null));
        tool(tools,"settings",AppLanguage.get(a, R.string.ui_settings),settings);
        if (w >= 660) {
            TextClock clock = new TextClock(a);
            clock.setFormat12Hour("HH:mm");
            clock.setFormat24Hour("HH:mm");
            clock.setGravity(Gravity.CENTER);
            clock.setTextColor(Color.WHITE);
            clock.setTextSize(16);
            clock.setPadding(dp(15),0,0,0);
            tools.addView(clock,new LinearLayout.LayoutParams(-2,-1));
        }
        LayoutParams header = new LayoutParams(-2,dp(46),Gravity.TOP|Gravity.RIGHT);
        header.setMargins(0,dp(compact ? 6 : portrait ? 28 : 14),gutter,0);
        addView(tools,header);

        scroll = new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFocusable(false);
        rail = new LinearLayout(a);
        rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setPadding(gutter,0,gutter,0);
        scroll.addView(rail,new LayoutParams(-2,-1));
        LayoutParams shelf = new LayoutParams(-1,Math.round(side*1.5f));
        shelf.topMargin = dp(compact ? 49 : portrait ? 82 : 69);
        addView(scroll,shelf);

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        count = label(13,600);
        count.setTextColor(0xffc1d9f6);
        info.addView(count);
        title = label(compact ? 27 : portrait ? 30 : 40,750);
        title.setPadding(0,dp(6),0,dp(compact ? 10 : 22));
        info.addView(title,new LinearLayout.LayoutParams(-1,-2));
        actions = new LinearLayout(a);
        primary = button("",true,this::open);
        remove = button(AppLanguage.get(a, R.string.cheats_remove),false,this::remove);
        info.addView(actions);
        LayoutParams panel = new LayoutParams(-1,-2,Gravity.BOTTOM);
        panel.setMargins(gutter,0,gutter,dp(compact ? 55 : 86));
        addView(info,panel);

        LinearLayout footer = new LinearLayout(a);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(link("library", AppLanguage.get(a, R.string.home_all_apps), () -> AppPicker.open(a,false,null)));
        footer.addView(link("settings", AppLanguage.get(a, R.string.home_system_settings), () -> LauncherMode.settings(a)));
        LayoutParams bottom = new LayoutParams(-2,dp(48),Gravity.BOTTOM|Gravity.LEFT);
        bottom.setMargins(gutter,0,0,dp(compact ? 0 : 9));
        addView(footer,bottom);
    }

    private TextView label(int size, int weight) {
        TextView t = new TextView(a);
        t.setTypeface(Typeface.create(Typeface.DEFAULT,weight,false));
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setShadowLayer(10,0,2,0xc8000000);
        return t;
    }

    private View link(String icon, String text, Runnable click) {
        TextView t = label(14,600);
        t.setText(text);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(46));
        t.setPadding(0,0,dp(20),0);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(Icons.get(a,icon,Icons.Ink.NORMAL),null,null,null);
        t.setCompoundDrawablePadding(dp(8));
        t.setFocusable(true);
        t.setOnClickListener(v -> click.run());
        return t;
    }

    private void tool(LinearLayout row, String icon, String name, Runnable action) {
        ImageButton t = new ImageButton(a);
        t.setBackgroundColor(Color.TRANSPARENT);
        t.setImageDrawable(Icons.get(a,icon,Icons.Ink.NORMAL));
        t.setColorFilter(Color.WHITE);
        t.setContentDescription(name);
        t.setTooltipText(name);
        t.setOnClickListener(v -> action.run());
        t.setOnFocusChangeListener((v,on) -> v.setBackground(PUi.round(on ? 0x54ffffff : 0,dp(22),on ? Color.WHITE : 0,dp(1))));
        row.addView(t,new LinearLayout.LayoutParams(dp(44),dp(44)));
    }

    private TextView button(String name, boolean main, Runnable action) {
        TextView t = label(16,700);
        t.setText(name);
        t.setTextColor(main ? 0xff0b1423 : Color.WHITE);
        t.setShadowLayer(0,0,0,0);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20),0,dp(20),0);
        t.setMinWidth(dp(main ? 132 : 88));
        t.setFocusable(true);
        t.setDefaultFocusHighlightEnabled(false);
        t.setOnClickListener(v -> action.run());
        t.setOnFocusChangeListener((v,on) -> v.setBackground(PUi.round(main ? 0xfff6faff : 0x70455669,
                dp(26),on ? 0xff79e9ff : 0x66ffffff,dp(on ? 2 : 1))));
        t.getOnFocusChangeListener().onFocusChange(t,false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,dp(46));
        if (!main) lp.leftMargin = dp(12);
        actions.addView(t,lp);
        return t;
    }

    private void edit() { AppPicker.open(a,true,this::reload); }

    private void open() {
        if (index >= apps.size()) edit();
        else apps.get(index).launch(a);
    }

    private void remove() {
        if (index >= apps.size()) return;
        MediaApps.Entry app = apps.get(index);
        new Sheet(a).setTitle(app.label)
                .setMessage(AppLanguage.get(a, R.string.home_remove_this_shortcut_from_media_the))
                .setPositiveButton(AppLanguage.get(a, R.string.cheats_remove), (d,i) -> {
                    Set<String> saved = MediaApps.pins(a);
                    saved.remove(app.key);
                    MediaApps.save(a,saved);
                    reload();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    @Override void active(boolean on) {
        selected = on;
        if (on && !loaded && isAttachedToWindow()) reload();
    }

    private void reload() {
        int token = ++request;
        MediaApps.load(a,true, entries -> {
            if (token != request || !isAttachedToWindow()) return;
            loaded = true;
            apps = entries;
            rail.removeAllViews();
            int next = Math.min(index, Math.max(0, apps.size()-1));
            for (int i=0; i<=apps.size(); i++) {
                boolean add = i == apps.size();
                MediaApps.Entry app = add ? null : apps.get(i);
                if (!add && app.key.equals(state.app)) next = i;
                ImageView tile = new ImageView(a);
                tile.setFocusable(true);
                tile.setDefaultFocusHighlightEnabled(false);
                tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int pad = Math.round(side*(add ? .27f : .09f));
                tile.setPadding(pad,pad,pad,pad);
                tile.setImageDrawable(add ? Icons.get(a,"add",Icons.Ink.NORMAL) : app.icon);
                if (add) tile.setColorFilter(Color.WHITE);
                tile.setContentDescription(add ? AppLanguage.get(a, R.string.home_add_apps) : app.label);
                int pos = i;
                tile.setOnFocusChangeListener((v,on) -> { if (on) choose(pos,true); });
                tile.setOnClickListener(v -> { choose(pos,true); open(); });
                if (!add) tile.setOnLongClickListener(v -> { choose(pos,true); remove(); return true; });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side,side);
                if (i > 0) lp.leftMargin = gap;
                rail.addView(tile,lp);
            }
            index = -1;
            choose(next,false);
            if (selected) focusContent();
        });
    }

    private void choose(int pos, boolean animate) {
        if (pos == index) return;
        boolean motion = animate && Motion.on();
        for (int i=0; i<rail.getChildCount(); i++) {
            if (index >= 0 && i!=pos && i!=index) continue;
            View tile = rail.getChildAt(i);
            boolean on = i==pos;
            tile.setSelected(on);
            tile.setBackground(PUi.round(on ? 0xa735485e : 0x8821344b,dp(16),on ? Color.WHITE : 0x47ffffff,dp(on ? 2 : 1)));
            float scale = on ? 1.1f : .91f;
            tile.animate().cancel();
            if (motion) tile.animate().scaleX(scale).scaleY(scale).setDuration(180).start();
            else { tile.setScaleX(scale); tile.setScaleY(scale); }
        }
        if (animate) ((dev.nxnative.android.MainActivity)a).consoleMove();
        index = pos;
        boolean add = pos == apps.size();
        state.app = add ? null : apps.get(pos).key;
        title.setText(add ? AppLanguage.get(a, R.string.home_add_apps) : apps.get(pos).label);
        count.setText(add ? AppLanguage.get(a, R.string.home_media) : AppLanguage.get(a, R.string.ui_apps) + "     " + (pos+1) + " / " + apps.size());
        primary.setText(add ? AppLanguage.get(a, R.string.home_choose_apps) : AppLanguage.get(a, R.string.ui_open));
        remove.setVisibility(add ? GONE : VISIBLE);
        if (motion) {
            title.setAlpha(.55f);
            title.animate().alpha(1f).setDuration(155).start();
        }
    }

    @Override void focusContent() {
        View tile = rail.getChildAt(index);
        if (tile != null) tile.requestFocusFromTouch();
    }

    @Override boolean back() {
        if (rail.hasFocus() || !hasFocus()) return false;
        focusContent();
        return true;
    }

    @Override boolean key(KeyEvent e) {
        int code = e.getKeyCode();
        boolean first = e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0;
        if (code==KeyEvent.KEYCODE_BUTTON_Y) { if (first) edit(); return true; }
        if (code==KeyEvent.KEYCODE_BUTTON_B) {
            if (e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled()) a.onBackPressed();
            return true;
        }
        if (code==KeyEvent.KEYCODE_DPAD_DOWN && rail.hasFocus()) {
            if (first) primary.requestFocusFromTouch();
            return true;
        }
        if (code==KeyEvent.KEYCODE_DPAD_UP && actions.hasFocus()) {
            if (first) focusContent();
            return true;
        }
        if (code==KeyEvent.KEYCODE_BUTTON_A || code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER) {
            if (first) {
                View v = findFocus();
                if (v != null) v.performClick(); else open();
            }
            return true;
        }
        return false;
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && selected && loaded && !hasFocus()) focusContent();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        a.getSystemService(android.content.pm.LauncherApps.class).registerCallback(packages);
        if (selected) reload();
    }

    @Override protected void onDetachedFromWindow() {
        a.getSystemService(android.content.pm.LauncherApps.class).unregisterCallback(packages);
        request++;
        super.onDetachedFromWindow();
    }
}
