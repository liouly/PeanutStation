package dev.peanuts.ui;

import dev.nxnative.android.R;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.List;
import java.util.Locale;

/** Full-window library. The underlying Library owns every action and the source of truth for games. */
final class ConsoleHome extends ConsolePages.Games {
    @Override String tab() { return AppLanguage.get(a, R.string.ui_games); }
    @Override void focusContent() { if (!expanded || !primary.requestFocus()) focusRail(); }
    @Override void active(boolean on) { if (!on) cancelPress(); }
    @Override void enterHome() {
        if (!expanded) entrance.play(scroll,rail,index,scene,caption,info,null);
    }
    static final String MODE = "console";
    static final class Game {
        String id, name, state, action, version, publisher;
        long last, time;
        boolean ready, separateManage;
        View cover;
        Runnable select, primary, manage, card;
    }

    private final Activity a;
    private final List<Game> games;
    private final ConsoleScene scene;
    void leaveForMenu(View background) { scene.fadeOutOver(background); }
    private final boolean compact, portrait;
    private final int side, gap, gutter;
    private final LinearLayout rail, tools, info, actions, stats;
    private final HorizontalScrollView scroll;
    private final TextView title, state, primary, details, more, position, meta, summary, playClock, about;
    private final LinearLayout caption;
    private final TextView captionName;
    private final boolean spacious;
    private final View indicator;
    private int index = -1;
    private boolean expanded;
    private ValueAnimator zoom, slide;
    private float cursor;
    private boolean dragging;
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF outline = new RectF();
    private View pressed;
    private int pressedCode, pressedIndex;
    private long lastActivation, lastRepeat;
    private int lastTool;
    private final Runnable readBanner = () -> loadBanner();
    private final Runnable bottomCard = () -> gamesAtRest();
    private final DecelerateInterpolator ease = new DecelerateInterpolator(2);

    private int dp(float v) { return PUi.dp(a, v); }
    private LinearLayout row() {
        LinearLayout v = new LinearLayout(a);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    ConsoleHome(Activity host, List<Game> list, int at, boolean detail, Runnable settings,
                Runnable search, Runnable sort, Runnable views, Runnable tasks, Runnable access, boolean filtered) {
        super(host);
        a = host;
        games = list;
        int w = getResources().getConfiguration().screenWidthDp, h = getResources().getConfiguration().screenHeightDp;
        compact = h < 445;
        portrait = h > w;
        spacious = h >= 620 && w >= 650;
        gutter = dp(w < 500 ? 22 : w < 850 ? 38 : 60);
        side = dp(compact ? 64 : portrait ? 72 : h < 580 ? 84 : 102);
        gap = dp(compact ? 11 : 16);
        setClickable(true);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setFocusedByDefault(true);
        setDefaultFocusHighlightEnabled(false);
        setOnFocusChangeListener((view,focused) -> updateFocus());
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(dp(1.5f));
        setClipChildren(false);
        scene = new ConsoleScene(a, false);
        addView(scene, new LayoutParams(-1,-1));

        LinearLayout head = row();
        head.addView(new Space(a), new LinearLayout.LayoutParams(0,-2,1));
        tools = row();
        head.addView(tools);
        if (access != null) tool("lock", AppLanguage.get(a, R.string.home_file_access), access);
        tool("search", AppLanguage.get(a, R.string.home_find_a_game), search);
        if (w >= 520) tool("sort", AppLanguage.get(a, R.string.ui_sort), sort);
        tool("library", AppLanguage.get(a, R.string.ui_home_view), views);
        if (tasks != null) tool("build", AppLanguage.get(a, R.string.ui_builds), tasks);
        tool("settings", AppLanguage.get(a, R.string.ui_settings), settings);
        if (w >= 660) {
            TextClock clock = new TextClock(a);
            clock.setFormat12Hour("HH:mm");
            clock.setFormat24Hour("HH:mm");
            clock.setTextColor(Color.WHITE);
            clock.setTextSize(16);
            clock.setPadding(dp(15),0,0,0);
            head.addView(clock);
        }
        LayoutParams header = new LayoutParams(-1,dp(46), Gravity.TOP);
        header.setMargins(gutter,dp(compact ? 6 : portrait ? 28 : 14),gutter,0);
        addView(head, header);

        scroll = new HorizontalScrollView(a) {
            private float startX;
            private int anchor;
            private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();

            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    cancelPress();
                    stopSlide();
                    startX = e.getX();
                    anchor = index;
                    dragging = false;
                }
                float dx = startX - e.getX();
                if (!dragging && action == MotionEvent.ACTION_MOVE && Math.abs(dx) > slop) {
                    dragging = true;
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    focusRail();
                }
                if (dragging) {
                    if (action != MotionEvent.ACTION_CANCEL) {
                        float at = Math.max(0, Math.min(games.size()-1, anchor + dx/(side+gap)));
                        choose(Math.round(at));
                        moveTo(at);
                    }
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        dragging = false;
                        reveal(true);
                    }
                    return true;
                }
                boolean result = super.dispatchTouchEvent(e);
                if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) reveal(true);
                return result;
            }
            @Override public boolean onInterceptTouchEvent(MotionEvent e) { return false; }
            @Override public boolean onTouchEvent(MotionEvent e) { return true; }
        };
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setFocusable(false);
        scroll.setClipToPadding(false);
        final float coverRadius = ThemeParts.radius(a, ThemeParts.Part.COVER, dp(16));
        final float halfStroke = rim.getStrokeWidth() / 2f;
        rail = new LinearLayout(a) {
            @Override protected void dispatchDraw(Canvas c) {
                super.dispatchDraw(c);
                if (index < 0 || LaunchLift.active(a)) return;
                View cover = getChildAt(index);
                outline.set(0,0,cover.getWidth(),cover.getHeight());
                cover.getMatrix().mapRect(outline);
                outline.offset(cover.getLeft(),cover.getTop());
                outline.inset(halfStroke,halfStroke);
                float radius = Math.max(0,coverRadius * cover.getScaleX() - halfStroke);
                rim.setColor(hasFocusInRail() ? 0xfff3fcff : 0x66ffffff);
                float focus = entrance.focus();
                rim.setAlpha(Math.round(rim.getAlpha()*focus));
                if (focus < 1) postInvalidateOnAnimation();
                c.drawRoundRect(outline, radius, radius, rim);
            }
        };
        rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setPadding(gutter,0,gutter,0);
        scroll.addView(rail, new LayoutParams(-2,-1));
        LayoutParams railLp = new LayoutParams(-1,Math.round(side*1.5f));
        railLp.topMargin = dp(compact ? 49 : portrait ? 82 : 69);
        addView(scroll,railLp);
        caption = row();
        TextView platform = label(10,800,0xff101321);
        platform.setText("SWITCH");
        platform.setShadowLayer(0,0,0,0);
        platform.setPadding(dp(6),dp(2),dp(6),dp(2));
        platform.setBackground(PUi.round(0xeaffffff,dp(3),0,0));
        caption.addView(platform);
        captionName = label(15,600,Color.WHITE);
        captionName.setPadding(dp(10),0,0,0);
        caption.addView(captionName,new LinearLayout.LayoutParams(0,-2,1));
        LayoutParams captionLp = new LayoutParams(Math.min(dp(410),dp(w)-2*gutter-side-gap),dp(30));
        captionLp.topMargin = railLp.topMargin + Math.round(side*1.13f);
        caption.setVisibility(spacious ? VISIBLE : GONE);
        addView(caption,captionLp);
        if (spacious) rail.setPadding(gutter,0,gutter+captionLp.width+dp(12),0);
        for (int i=0; i<list.size(); ++i) {
            int n = i;
            Game g = list.get(i);
            View v = g.cover;
            if (spacious) {
                v.setPivotX(side*.5f);
                v.setPivotY(side*.12f);
            }
            v.setContentDescription(g.name + ", " + g.state);
            v.setFocusable(false);
            v.setOnClickListener(x -> tapCover(n));
            v.setOnLongClickListener(x -> { focusRail(); choose(n); g.manage.run(); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side,side);
            if (i != 0) lp.leftMargin = gap;
            rail.addView(v,lp);
        }


        info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.BOTTOM);
        info.setClipChildren(false);
        info.setClipToPadding(false);
        LinearLayout tags = row();
        indicator = new View(a);
        tags.addView(indicator,new LinearLayout.LayoutParams(dp(7),dp(7)));
        state = label(12,650,0xfff2f6ff);
        state.setPadding(dp(8),0,0,0);
        tags.addView(state,new LinearLayout.LayoutParams(0,-2,1));
        info.addView(tags);
        title = label(compact ? 28 : portrait ? 33 : 43, 800, Color.WHITE);
        title.setMaxLines(compact ? 1 : 2);
        title.setPadding(0,dp(compact ? 2 : 8),0,dp(5));
        title.setAccessibilityHeading(true);
        title.setAutoSizeTextTypeUniformWithConfiguration(18,compact ? 28 : portrait ? 33 : 43,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        info.addView(title,new LinearLayout.LayoutParams(-1,dp(compact ? 46 : spacious ? 78 : 72)));
        title.setGravity(Gravity.CENTER_VERTICAL);
        summary = label(16,500,0xfff6f7fb);
        summary.setMaxLines(2);
        summary.setLineSpacing(dp(3),1f);
        summary.setPadding(0,0,0,dp(9));
        info.addView(summary,new LinearLayout.LayoutParams(-1,-2));
        meta = label(13,500,0xffe3ebf6);
        info.addView(meta);
        stats = row();
        stats.setPadding(0,dp(compact ? 6 : 18),0,dp(2));
        info.addView(stats);
        actions = row();
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        actions.setPadding(dp(2),dp(compact ? 10 : 21),dp(2),dp(4));
        primary = button(true, () -> games.get(index).primary.run());
        details = button(false, () -> detail(!expanded));
        more = button(false, () -> games.get(index).manage.run());
        more.setText(AppLanguage.get(a, R.string.ui_manage));
        about = button(false, () -> TitleDetail.show(a,games.get(index).id,games.get(index).time));
        about.setText(AppLanguage.get(a, R.string.home_game_info));
        icon(about,"picture",16,Color.WHITE);
        if (w < 650) {
            about.setContentDescription(about.getText());
            about.setTooltipText(about.getText());
            about.setText("");
            about.setCompoundDrawablePadding(0);
            about.setMinWidth(dp(44));
            for (TextView action : new TextView[]{primary,details,more,about}) {
                action.setPadding(dp(10),0,dp(10),0);
                action.setMinWidth(dp(action==primary ? 94 : action==about ? 40 : 52));
                action.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            }
        }
        info.addView(actions);
        LayoutParams panel = new LayoutParams(portrait ? -1 : Math.min(dp(640),Math.min(dp(w)-2*gutter, Math.max(dp(548),dp(w*.68f)))), -2, Gravity.BOTTOM|Gravity.LEFT);
        panel.setMargins(gutter,0,portrait ? gutter : 0,dp(compact ? 48 : 76));
        addView(info,panel);
        playClock = label(13,650,Color.WHITE);
        playClock.setGravity(Gravity.CENTER);
        playClock.setPadding(dp(13),dp(7),dp(13),dp(7));
        playClock.setBackground(PUi.round(0x85060910,dp(9),0x24ffffff,dp(1)));
        icon(playClock,"clock",15,Color.WHITE);
        LayoutParams clockLp = new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);
        clockLp.setMargins(0,0,gutter,dp(88));
        addView(playClock,clockLp);
        LinearLayout foot = row();
        position = label(12,650,0xffe2eaf4);
        foot.addView(position,new LinearLayout.LayoutParams(0,-2,1));
        if (w >= 580) {
            key(foot,"A",AppLanguage.get(a, R.string.home_select), primary::performClick);
            key(foot,"Y",AppLanguage.get(a, R.string.ui_details), details::performClick);
            key(foot,"X",AppLanguage.get(a, R.string.ui_settings), settings);
            key(foot,"B",AppLanguage.get(a, R.string.ui_back), a::onBackPressed);
        }
        LayoutParams footer = new LayoutParams(-1,dp(48),Gravity.BOTTOM);
        footer.setMargins(gutter,0,gutter,dp(compact ? 0 : 9));
        addView(foot,footer);
        if (filtered) {
            icon(position, "search", 15, Color.WHITE);
            position.setOnClickListener(v -> search.run());
        }
        choose(at);
        if (detail) detail(true);
        cursor = index;
        post(() -> {
            if (!isAttachedToWindow()) return;
            reveal(false);
            if (isShown()) focusContent();
        });
    }

    private TextView label(int size, int weight, int color) {
        TextView t = new TextView(a);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setTypeface(PUi.face(weight));
        t.setSingleLine(false);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setShadowLayer(dp(5),0,dp(1),0x66000000);
        return t;
    }

    private void icon(TextView v, String name, int size, int color) {
        Drawable d = Icons.get(a,name,Icons.Ink.NORMAL);
        if (d == null) return;
        d = d.mutate();
        d.setTint(color);
        d.setBounds(0,0,dp(size),dp(size));
        v.setCompoundDrawablesRelative(d,null,null,null);
        v.setCompoundDrawablePadding(dp(9));
    }

    private void tool(String name, String hint, Runnable action) {
        ImageButton b = new ImageButton(a);
        Drawable d = Icons.get(a,name,Icons.Ink.NORMAL);
        if (d == null) d = Icons.get(a,"menu",Icons.Ink.NORMAL);
        b.setImageDrawable(d);
        b.setColorFilter(Color.WHITE);
        b.setContentDescription(hint);
        b.setTooltipText(hint);
        b.setPadding(dp(10),dp(10),dp(10),dp(10));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setFocusable(true);
        b.setDefaultFocusHighlightEnabled(false);
        b.setOnFocusChangeListener((v,on) -> {
            if (on) lastTool = tools.indexOfChild(v);
            v.setBackground(PUi.round(on ? 0x54ffffff : 0,dp(23),on ? Color.WHITE : 0,dp(1)));
            updateFocus();
        });
        b.setOnClickListener(v -> action.run());
        tools.addView(b,new LinearLayout.LayoutParams(dp(44),dp(44)));
    }

    private void key(LinearLayout into, String letter, String label, Runnable action) {
        LinearLayout hit = row();
        hit.setPadding(dp(8),0,dp(8),0);
        hit.setContentDescription(letter + " " + label);
        hit.setBackground(new RippleDrawable(ColorStateList.valueOf(0x42ffffff), null,
                PUi.round(Color.WHITE,dp(24),0,0)));
        hit.setOnClickListener(v -> {
            if (dragging || LaunchLift.active(a) || !isShown()) return;
            cancelPress();
            action.run();
        });
        hit.setFocusable(false); // Keep the controller on the shelf, actions and toolbar.
        into.addView(hit,new LinearLayout.LayoutParams(-2,-1));
        TextView cap = label(12,800,0xff0b1422);
        cap.setGravity(Gravity.CENTER);
        cap.setText(letter);
        cap.setShadowLayer(0,0,0,0);
        cap.setBackground(PUi.round(0xffe8edf6,dp(11),0,0));
        cap.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        hit.addView(cap,new LinearLayout.LayoutParams(dp(20),dp(20)));
        TextView text = label(12,550,0xffe8edf6);
        text.setText(label);
        text.setPadding(dp(6),0,0,0);
        text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        hit.addView(text);
    }

    private TextView button(boolean main, Runnable click) {
        TextView t = label(15,700,main ? 0xff0a1622 : Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(0,0,0,0);
        t.setFocusable(true);
        t.setDefaultFocusHighlightEnabled(false);
        t.setPadding(dp(portrait ? 12 : 20),0,dp(portrait ? 12 : 20),0);
        t.setMinWidth(dp(main ? (portrait ? 110 : spacious ? 174 : 154) : (portrait ? 66 : 96)));
        t.setOnClickListener(v -> {
            if (LaunchLift.active(a) || dragging) return;
            if (main) {
                long now = android.os.SystemClock.uptimeMillis();
                if (lastActivation != 0 && now - lastActivation < 420) return;
                lastActivation = now;
                Motion.pressed(v);
            }
            Haptics.play(v,Haptics.Word.CLICK);
            click.run();
        });
        t.setOnFocusChangeListener((v,on) -> {
            updateFocus();
            v.setBackground(PUi.round(main ? 0xf3ffffff : 0x685e677c,dp(27),on ? 0xff75eaff : 0x55ffffff,dp(on ? 2 : 1)));
        });
        t.getOnFocusChangeListener().onFocusChange(t,false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,dp(compact ? 42 : 49));
        if (!main) lp.leftMargin = dp(portrait ? 7 : 12);
        actions.addView(t,lp);
        return t;
    }

    private boolean hasFocusInRail() { return isFocused() || !hasFocus(); }
    private void updateFocus() { if (rail != null) rail.invalidate(); }
    private void focusRail() { requestFocus(); updateFocus(); }

    private void stopSlide() {
        if (slide != null) slide.cancel();
    }

    private void moveTo(float at) {
        cursor = at;
        // Hold the selection near the first third, clamped at both ends of the shelf.
        int target = Math.round(gutter + at*(side+gap) + side*.5f - scroll.getWidth()*.32f);
        scroll.scrollTo(Math.max(0, Math.min(rail.getWidth()-scroll.getWidth(),target)),0);
        caption.setTranslationX(gutter+at*(side+gap)+side+gap+dp(5)-scroll.getScrollX());
        rail.invalidate();
    }

    private void reveal(boolean smooth) {
        stopSlide();
        float distance = Math.abs(cursor-index);
        if (!smooth || !Motion.on() || distance < .001f) {
            moveTo(index);
            return;
        }
        slide = ValueAnimator.ofFloat(cursor,index);
        slide.setDuration(Math.min(280,120 + Math.round(distance*64)));
        slide.setInterpolator(Motion.OUT);
        slide.addUpdateListener(v -> moveTo((Float)v.getAnimatedValue()));
        slide.start();
    }

    private void tile(int i, boolean active) {
        View item = games.get(i).cover;
        item.setSelected(active);
        float s = active ? 1.14f : spacious ? .80f : .91f;
        float alpha = active ? 1 : .76f;
        item.animate().cancel();
        if (index < 0 || !Motion.on()) {
            item.setScaleX(s);
            item.setScaleY(s);
            item.setAlpha(alpha);
        } else {
            item.animate().scaleX(s).scaleY(s).alpha(alpha)
                    .setUpdateListener(animation -> rail.invalidate())
                    .setInterpolator(Motion.OUT).setDuration(active ? 185 : 145).start();
        }
    }

    private void choose(int n) {
        if (n == index || n < 0 || n >= games.size()) return;
        cancelPress();
        Game g = games.get(n);
        if (index < 0) {
            for (int i=0; i<games.size(); i++) tile(i,i==n);
        } else {
            tile(index,false);
            tile(n,true);
            Haptics.buzz(this,Haptics.Word.TICK);
            ((dev.nxnative.android.MainActivity)a).consoleMove();
        }
        int old = index;
        index = n;
        g.select.run();
        removeCallbacks(bottomCard);
        postDelayed(bottomCard, old < 0 ? 0 : 84);
        title.setText(g.name);
        captionName.setText(g.name);
        String category = TitleArtwork.field(g.id,"category");
        state.setText((category.isEmpty() ? "Nintendo Switch" : category) + "     /     " + g.state);
        String intro = TitleArtwork.field(g.id,"intro");
        if (intro.isEmpty()) intro = TitleArtwork.field(g.id,"description");
        summary.setText(intro.replace('\n',' ').trim());
        String publisher = TitleArtwork.field(g.id,"publisher");
        if (publisher.isEmpty()) publisher = g.publisher;
        String last = g.last <= 0 ? "" : AppLanguage.get(a, R.string.home_last_played) +
                android.text.format.DateFormat.format(AppLanguage.get(a, R.string.home_mmm_d_hh_mm),g.last);
        meta.setText(publisher + (last.isEmpty() || publisher.isEmpty() ? "" : "    ·    ") + last);
        clock(g);
        meta.setVisibility(meta.length()==0 || compact && expanded ? GONE : VISIBLE);
        primary.setText(g.action);
        icon(primary, g.ready ? "play" : "folder", 17, 0xff0b1727);
        position.setText(String.format(Locale.ROOT,"%02d    /    %02d      ",index+1,games.size()) + AppLanguage.get(a, R.string.ui_library));
        position.setContentDescription(g.name + ", " + position.getText());
        position.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        if (expanded) facts(g);
        art(g.id);
        detail(expanded);
        if (old >= 0) {
            if (!dragging) reveal(true);
            info.animate().cancel();
            if (Motion.on()) {
                info.setAlpha(.56f);
                info.setTranslationX(dp(n > old ? 12 : -12));
                info.animate().alpha(1).translationX(0).setDuration(215).setInterpolator(Motion.OUT).start();
            } else {
                info.setAlpha(1);
                info.setTranslationX(0);
            }
        }
    }

    private void tapCover(int n) {
        focusRail();
        if (index == n) primary.performClick();
        else choose(n);
    }

    private void gamesAtRest() { games.get(index).card.run(); }
    private final Runnable preload = () -> preloadNeighbors();
    private void preloadNeighbors() {
        if (!isShown() || !hasWindowFocus()) return;
        for (int i=Math.max(0,index-1);i<=Math.min(games.size()-1,index+1);i++) {
            Game g = games.get(i);
            if (i != index) TitleArtwork.banner(a,g.id,ignored -> {});
            if (Library.iconNow(g.id)==null && g.cover instanceof FrameLayout) {
                View tile = ((FrameLayout)g.cover).getChildAt(0);
                if (tile instanceof TextView) TitleArtwork.load(a,TitleArtwork.field(g.id,"iconUrl"),512,b -> {
                    if (b!=null && tile.isAttachedToWindow() && Library.iconNow(g.id)==null) PUi.tileIcon((TextView)tile,b);
                });
            }
        }
    }
    private void loadBanner() {
        scene.show(games.get(index).id);
        postDelayed(preload,380);
    }

    void art(String id) {
        if (index < 0 || !games.get(index).id.equals(id)) return;
        int color = ConsoleScene.accent(Library.iconNow(id),id);
        scene.tint(color);
        scene.selectionChanged();
        removeCallbacks(preload);
        removeCallbacks(readBanner);
        postDelayed(readBanner, isAttachedToWindow() ? 66 : 0);
        indicator.setBackground(PUi.round(color,dp(6),0,0));
    }

    private void fact(String name, String value) {
        LinearLayout pair = new LinearLayout(a);
        pair.setOrientation(LinearLayout.VERTICAL);
        TextView k = label(11,500,0xffb5c6d9);
        k.setText(name);
        TextView v = label(portrait ? 13 : 15,650,Color.WHITE);
        v.setText(value);
        v.setPadding(0,dp(3),0,0);
        pair.addView(k);
        pair.addView(v);
        stats.addView(pair,new LinearLayout.LayoutParams(0,-2,1));
    }

    private String duration(Game g) {
        return TitleDetail.duration(a, g.time);
    }

    private void clock(Game g) {
        playClock.setVisibility(!portrait && spacious && g.time>0 && !expanded ? VISIBLE : GONE);
        playClock.setText(duration(g));
    }

    private void facts(Game g) {
        stats.removeAllViews();
        fact(AppLanguage.get(a, R.string.home_play_time), duration(g));
        fact(AppLanguage.get(a, R.string.ui_last_played), g.last <= 0 ? AppLanguage.get(a, R.string.home_never)
                : android.text.format.DateFormat.format(AppLanguage.get(a, R.string.home_mmm_d_hh_mm),g.last).toString());
    }

    boolean expanded() { return expanded; }
    boolean back() {
        if (tools.hasFocus()) { focusRail(); return true; }
        if (!expanded && !actions.hasFocus()) return false;
        if (expanded) detail(false);
        focusRail();
        return true;
    }

    private void detail(boolean on) {
        boolean changed = expanded != on;
        expanded = on;
        clock(games.get(index));
        caption.setVisibility(spacious && !on ? VISIBLE : GONE);
        summary.setVisibility(spacious && !on && summary.length()>0 ? VISIBLE : GONE);
        boolean hasDetails = TitleMetadata.get(games.get(index).id) != null;
        about.setVisibility(on && hasDetails ? VISIBLE : GONE);
        if (on && changed) facts(games.get(index));
        stats.setVisibility(on || changed && Motion.on() ? VISIBLE : GONE);
        more.setVisibility(on && games.get(index).separateManage ? VISIBLE : GONE);
        if (changed && isAttachedToWindow()) {
            if (on) primary.requestFocusFromTouch();
            else focusRail();
        }
        details.setText(on ? AppLanguage.get(a, R.string.home_back) : AppLanguage.get(a, R.string.ui_details));
        meta.setVisibility(meta.length() == 0 || compact && expanded ? GONE : VISIBLE);
        if (!changed) return;
        float from = zoom == null ? 0 : (Float)zoom.getAnimatedValue();
        if (zoom != null) zoom.cancel();
        zoom = ValueAnimator.ofFloat(from,on ? 1 : 0);
        zoom.setDuration(Motion.on() && isAttachedToWindow() ? 255 : 0);
        zoom.setInterpolator(ease);
        zoom.addUpdateListener(anim -> {
            float progress = (Float)anim.getAnimatedValue();
            scene.depth(progress);
            scroll.setAlpha(1 - .48f*progress);
            scroll.setTranslationY(-dp(5)*progress);
            float scale = 1 - (compact ? .26f : .08f)*progress;
            scroll.setPivotX(gutter);
            scroll.setPivotY(0);
            scroll.setScaleX(scale);
            scroll.setScaleY(scale);
            stats.setAlpha(progress);
            if (progress == 0 && !expanded) stats.setVisibility(GONE);
            offsetHeading(progress);
        });
        zoom.start();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed,l,t,r,b);
        if (zoom != null && zoom.isRunning()) offsetHeading((Float)zoom.getAnimatedValue());
        if (changed && !dragging) moveTo(cursor);
    }

    private void offsetHeading(float progress) {
        float offset = stats.getVisibility() == GONE ? 0 : stats.getHeight()*(1-progress);
        for (int i=0; i<info.indexOfChild(stats); i++) info.getChildAt(i).setTranslationY(offset);
        stats.setTranslationY(offset*.3f);
    }

    void buildProgress(String id, int percent, boolean failed) {
        for (Game game : games) if (game.id.equalsIgnoreCase(id)) {
            game.state = failed ? AppLanguage.get(a, R.string.ui_build_stopped) : AppLanguage.get(a, R.string.ui_building) + "  " + percent + " %";
            game.cover.setContentDescription(game.name + ", " + game.state);
            if (game == games.get(index)) state.setText("Nintendo Switch     /     " + game.state);
            break;
        }
    }

    void playTime(String id, long ms, long last) {
        for (Game game : games) if (game.id.equalsIgnoreCase(id)) {
            game.time = ms;
            game.last = last;
            if (game == games.get(index)) clock(game);
            if (expanded && game == games.get(index)) facts(game);
            break;
        }
    }

    private void cancelPress() {
        if (pressed != null) pressed.setPressed(false);
        pressed = null;
    }

    private View target() {
        View f = findFocus();
        return f == null || f == this ? primary : f;
    }

    private void step(LinearLayout row, int direction) {
        for (int n=row.indexOfChild(row.findFocus())+direction; n>=0 && n<row.getChildCount(); n+=direction) {
            View v=row.getChildAt(n);
            if (v.getVisibility()==VISIBLE && v.isEnabled()) { v.requestFocusFromTouch(); break; }
        }
    }

    boolean key(KeyEvent e) {
        int code=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if (dragging) return KeyEvent.isGamepadButton(code) || code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER
                || code==KeyEvent.KEYCODE_DPAD_LEFT || code==KeyEvent.KEYCODE_DPAD_RIGHT;
        if (code==KeyEvent.KEYCODE_BUTTON_A || code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER) {
            if (down && e.getRepeatCount()==0) {
                cancelPress();
                if (!hasFocus()) focusRail();
                pressed=target();
                pressedCode=code;
                pressedIndex=index;
                pressed.setPressed(true);
            } else if (!down && code==pressedCode) {
                View selected=pressed;
                cancelPress();
                if (!e.isCanceled() && selected!=null && selected==target() && pressedIndex==index
                        && selected.isShown() && selected.isEnabled()) selected.performClick();
            }
            return true;
        }
        if (down) cancelPress();
        if (code==KeyEvent.KEYCODE_BUTTON_B && (expanded || tools.hasFocus() || actions.hasFocus())) {
            if (!down && !e.isCanceled()) back();
            return true;
        }
        if (code==KeyEvent.KEYCODE_BUTTON_Y) {
            if (down && e.getRepeatCount()==0) detail(!expanded);
            return true;
        }
        if (code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN) {
            if (!down || e.getRepeatCount()!=0) return true;
            if (code==KeyEvent.KEYCODE_DPAD_UP) {
                if (actions.hasFocus()) back();
                else if (!tools.hasFocus()) tools.getChildAt(lastTool).requestFocusFromTouch();
            } else if (tools.hasFocus()) focusRail();
            else if (!actions.hasFocus()) primary.requestFocusFromTouch();
            else if (!expanded) detail(true);
            return true;
        }
        if (code==KeyEvent.KEYCODE_DPAD_LEFT || code==KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (!down) return true;
            if (e.getRepeatCount()>0 && e.getEventTime()-lastRepeat < 100) return true;
            lastRepeat=e.getEventTime();
            int delta=code==KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            if (tools.hasFocus()) step(tools,delta);
            else if (actions.hasFocus()) step(actions,delta);
            else {
                if (!expanded) focusRail();
                else if (actions.hasFocus()) primary.requestFocus();
                choose(index+delta);
            }
            return true;
        }
        return false;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) cancelPress();
    }

    @Override protected void onDetachedFromWindow() {
        cancelPress();
        stopSlide();
        removeCallbacks(readBanner);
        removeCallbacks(bottomCard);
        removeCallbacks(preload);
        if (zoom != null) zoom.cancel();
        super.onDetachedFromWindow();
    }
}
