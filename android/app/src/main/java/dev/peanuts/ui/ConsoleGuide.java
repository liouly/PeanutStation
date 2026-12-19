package dev.peanuts.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioTrack;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;

import dev.nxnative.android.R;
import dev.peanuts.PeanutsPrefs;

/** The last step of setup. Replaying it never writes the previewed theme. */
public final class ConsoleGuide extends Activity {
    public static final int REQUEST = 0x4744;
    private static final String FIRST = "first";
    private static final String CONTINUE = "continue";
    // Some role pickers launch the singleTask HOME directly, clearing the guide above it.
    private static Intent pendingHome;
    private static final String[] THEMES = {Themes.NS, Themes.NS_DARK, Themes.PS5};
    private static final int[] LABELS = {R.string.guide_white, R.string.guide_black, 0};
    private boolean first, intro, waiting, wide, held, pip, allowed;
    private int selected, ink, muted, accent, paper;
    private FrameLayout frame;
    private LinearLayout page;
    private TideView tide;
    private NsSound sound;
    private AudioTrack confirm, move;
    private View primary;

    static void afterSetup(Activity a) {
        if (a.isFinishing() || a.isDestroyed() || LauncherMode.active(a)) return;
        // SetupPage checks first completion, including setup started before an APK update.
        configure(a);
    }

    static void configure(Activity a) {
        a.startActivityForResult(new Intent(a, ConsoleGuide.class).putExtra(FIRST, true), REQUEST);
    }

    static void preview(Activity a) { a.startActivity(new Intent(a, ConsoleGuide.class)); }

    public static void resumeHome(Activity a) {
        Intent next = pendingHome;
        if (next == null) return;
        pendingHome = null;
        if (LauncherMode.active(a)) a.startActivityForResult(next, REQUEST);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        first = getIntent().getBooleanExtra(FIRST, false);
        boolean continuation = getIntent().hasExtra(CONTINUE);
        intro = saved == null ? !continuation : saved.getBoolean("intro");
        waiting = saved == null ? continuation : saved.getBoolean("waiting");
        for (int i=0; i<THEMES.length; i++) if (THEMES[i].equals(Themes.current(this))) selected=i;
        selected = saved == null ? getIntent().getIntExtra(CONTINUE,selected) : saved.getInt("selected",selected);
        Motion.refresh(this);
        Haptics.refresh(this);
        wide = getResources().getConfiguration().screenWidthDp >= 640
                && getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        frame = new FrameLayout(this);
        setContentView(frame);
        getWindow().setDecorFitsSystemWindows(false);
        frame.setOnApplyWindowInsetsListener((v,insets) -> {
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        sound = new NsSound(this);
        sound.attach();
        confirm = Sounds.tone(UiTones.OPEN,true);
        move = Sounds.tone(UiTones.MOVE,true);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("intro",intro);
        out.putBoolean("waiting",waiting);
        out.putInt("selected",selected);
    }

    @Override protected void onResume() {
        super.onResume();
        WindowInsetsController bars = getWindow().getInsetsController();
        bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
        boolean requested = waiting;
        if (requested) pendingHome=null;
        waiting = false;
        held = LauncherMode.active(this);
        pip = LauncherMode.supportsPip(this);
        allowed = pip && LauncherMode.pipAllowed(this);
        if (requested && !held) {
            done();
            return;
        }
        render();
        if (tide != null) tide.resumed(true);
        if (requested && held) cue(true);
    }

    @Override protected void onPause() {
        if (tide != null) tide.resumed(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (sound != null) sound.release();
        if (confirm != null) confirm.release();
        if (move != null) move.release();
        super.onDestroy();
    }

    private String str(int id) { return AppLanguage.get(this,id); }
    private int dp(float n) { return PUi.dp(this,n); }
    private boolean ps() { return selected==2; }

    private void cue(boolean ok) {
        Haptics.buzz(frame,ok ? Haptics.Word.DONE : Haptics.Word.TICK);
        if (ps()) {
            SharedPreferences prefs = getSharedPreferences("console_audio",MODE_PRIVATE);
            AudioTrack track = ok ? confirm : move;
            if (track != null && prefs.getBoolean(ConsoleAudio.EFFECTS,true)) Sounds.playTrack(track);
        } else sound.play(ok ? NsSound.OK : NsSound.MOVE);
    }

    private void applyTheme() {
        if (first && !intro && !THEMES[selected].equals(Themes.current(this))) {
            Themes.choose(this,THEMES[selected]);
            PeanutsPrefs.homeView(this, ConsoleHome.MODE);
            setResult(RESULT_OK);
        }
    }

    private void done() {
        applyTheme();
        finish();
    }

    @Override public void onBackPressed() {
        if (!intro && !waiting) {
            intro=true;
            render();
        } else done();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k=e.getKeyCode();
        if (k==KeyEvent.KEYCODE_BUTTON_B || k==KeyEvent.KEYCODE_BUTTON_A || k==KeyEvent.KEYCODE_BUTTON_START) {
            if (e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled() && !waiting) {
                if (k==KeyEvent.KEYCODE_BUTTON_B) onBackPressed();
                else {
                    View target = getCurrentFocus();
                    if (target==null || !target.isClickable()) target=primary;
                    if (target!=null) target.performClick();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setClipChildren(false);
        return col;
    }

    private TextView label(String text, int size, int color, int weight) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT,weight,false));
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(dp(2),1);
        return t;
    }

    private void render() {
        if (tide!=null) tide.resumed(false);
        tide=null;
        frame.removeAllViews();
        ink = selected==0 ? 0xff232627 : Color.WHITE;
        muted = selected==0 ? 0xff505859 : 0xffcdd6dd;
        accent = ps() ? 0xffc7e9ff : selected==0 ? 0xff007f80 : 0xff40efcf;
        paper = ps() ? 0xff061224 : selected==0 ? 0xfff0f2f2 : 0xff292b2c;
        frame.setBackgroundColor(paper);
        if (ps()) {
            tide=new TideView(this);
            tide.setForeground(new android.graphics.drawable.ColorDrawable(0x60000b16));
            frame.addView(tide,-1,-1);
            tide.resumed(true);
        }
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        page=column();
        int pad=dp(wide ? 32 : 20);
        page.setPadding(pad,dp(16),pad,dp(16));
        scroll.addView(page,-1,-2);
        frame.addView(scroll,new FrameLayout.LayoutParams(Math.min(dp(1140),getResources().getDisplayMetrics().widthPixels),-1,Gravity.CENTER));
        if (intro) picker();
        else benefits();
        if (Motion.on()) {
            page.setAlpha(.2f);
            page.setTranslationY(dp(ps()?18:9));
            page.animate().alpha(1).translationY(0).setDuration(ps()?350:195).setInterpolator(Motion.OUT).start();
        }
        if (!frame.isInTouchMode()) primary.requestFocus();
    }


    private LinearLayout brand() {
        LinearLayout row=PUi.row(this);
        row.setGravity(Gravity.CENTER);
        row.addView(AboutPage.appIcon(this,30));
        TextView name=label(getString(R.string.app_name),16,ink,700);
        name.setPadding(dp(9),0,0,0);
        row.addView(name);
        return row;
    }

    private void picker() {
        page.addView(brand());
        TextView title=label(str(first ? R.string.guide_pick : R.string.guide_preview),26,ink,700);
        title.setAccessibilityHeading(true);
        PUi.add(page,title,12);
        PUi.add(page,label(str(first ? R.string.guide_choose : R.string.guide_try),14,muted,400),5);
        LinearLayout cards=wide ? PUi.row(this) : column();
        cards.setClipChildren(false);
        for (int i=0; i<THEMES.length; i++) {
            int index=i;
            LinearLayout item=column();
            item.setPadding(dp(6),dp(6),dp(6),dp(8));
            item.setFocusable(true);
            item.setSoundEffectsEnabled(false);
            String text=LABELS[i]==0 ? "PS5" : str(LABELS[i]);
            item.setContentDescription(text);
            item.addView(new GuideDemo(this,THEMES[i],false,null),-1,-2);
            PUi.add(item,label(text,15,ink,600),6);
            item.setOnClickListener(v -> {
                selected=index;
                cue(true);
                intro=false;
                render();
            });
            item.setOnFocusChangeListener((v,focus) -> {
                if (focus && index!=selected) {
                    selected=index;
                    cue(false);
                }
                highlight(v,focus);
            });
            highlight(item,false);
            if (i==selected) primary=item;
            LinearLayout.LayoutParams lp=wide ? PUi.weight() : new LinearLayout.LayoutParams(dp(226),-2);
            lp.setMargins(dp(6),dp(6),dp(6),dp(6));
            cards.addView(item,lp);
        }
        PUi.add(page,cards,12);
        PUi.add(page,button(str(first ? R.string.guide_skip : R.string.ui_close),false,this::done),10,PUi.wrap());
    }

    private void highlight(View v,boolean on) {
        v.setBackground(PUi.round(paper==0xfff0f2f2 ? Color.WHITE : 0x24ffffff,
                dp(8),on ? accent : 0x44909090,dp(on ? 3 : 1)));
        if (Motion.on()) v.animate().scaleX(on ? 1.025f : 1).scaleY(on ? 1.025f : 1).setDuration(130).start();
    }

    private TextView button(String text,boolean main,Runnable action) {
        TextView b=label(text,15,main ? (selected==0 ? Color.WHITE : 0xff10262b) : ink,600);
        b.setFocusable(true);
        b.setSoundEffectsEnabled(false);
        b.setMinimumHeight(dp(46));
        b.setPadding(dp(14),dp(8),dp(14),dp(8));
        b.setOnClickListener(v -> {
            if (!waiting) {
                cue(true);
                action.run();
            }
        });
        b.setOnFocusChangeListener((v,focused) -> {
            if (focused) cue(false);
            decorate(v,main,focused);
        });
        decorate(b,main,false);
        return b;
    }

    private void decorate(View v,boolean main,boolean focused) {
        int fill=main ? (ps() ? Color.WHITE : accent) : 0;
        v.setBackground(PUi.round(fill,dp(ps()?24:7),focused ? ink : main ? fill : muted,dp(focused?3:1)));
        if (Motion.on()) v.animate().scaleX(focused?1.04f:1).scaleY(focused?1.04f:1).setDuration(145).start();
    }

    private void feature(LinearLayout parent,String icon,int text) {
        LinearLayout row=PUi.row(this);
        ImageView pic=new ImageView(this);
        pic.setImageDrawable(Icons.get(this,icon,Icons.Ink.NORMAL));
        pic.setColorFilter(accent);
        row.addView(pic,dp(22),dp(22));
        TextView info=label(str(text),14,ink,500);
        info.setPadding(dp(10),0,0,0);
        info.setGravity(Gravity.START);
        row.addView(info,PUi.weight());
        PUi.add(parent,row,9);
    }

    private void benefits() {
        boolean ask=held && pip && !allowed;
        LinearLayout stage=wide ? PUi.row(this) : column();
        stage.setClipChildren(false);
        LinearLayout demo=column();
        TextView caption=label("",14,accent,600);
        demo.addView(new GuideDemo(this,THEMES[selected],pip,caption),-1,-2);
        PUi.add(demo,caption,12);
        LinearLayout info=column();
        info.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        if (wide) {
            demo.setPadding(0,0,dp(26),0);
            stage.addView(demo,PUi.weight());
            stage.addView(info,PUi.weight());
        } else {
            stage.addView(demo,PUi.fill());
            PUi.add(stage,info,16);
        }
        info.addView(brand(),PUi.wrap());
        TextView title=label(str(held ? R.string.guide_success : R.string.guide_home),25,held ? accent : ink,700);
        if (held && Motion.on()) {
            title.setScaleX(.86f);
            title.setScaleY(.86f);
            title.animate().scaleX(1).scaleY(1).setDuration(480)
                    .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
        }
        title.setGravity(Gravity.START);
        title.setAccessibilityHeading(true);
        PUi.add(info,title,10);
        TextView summary=label(str(ask ? R.string.guide_ask : held ? R.string.guide_ready : R.string.guide_intro),15,muted,400);
        summary.setGravity(Gravity.START);
        PUi.add(info,summary,6);
        feature(info,"controller",R.string.guide_apps);
        feature(info,"display",pip ? R.string.guide_pip : R.string.guide_nopip);
        feature(info,"lock",R.string.guide_wake);
        String note=(!held && pip && !allowed ? str(R.string.guide_pip_note)+" " : "")+str(R.string.guide_restore);
        TextView hint=label(note,12,muted,400);
        hint.setGravity(Gravity.START);
        PUi.add(info,hint,12);
        LinearLayout actions=PUi.row(this);
        actions.setClipChildren(false);
        int label=!held ? R.string.home_set_as_default_home : ask ? R.string.guide_allow
                : first ? R.string.guide_begin : R.string.ui_done;
        primary=button(str(label),true,() -> {
            if (!held) {
                applyTheme();
                waiting=true;
                pendingHome=new Intent(this,ConsoleGuide.class).putExtra(FIRST,first).putExtra(CONTINUE,selected);
                if (!LauncherMode.change(this)) {
                    pendingHome=null;
                    waiting=false;
                }
            } else if (ask) LauncherMode.pipSettings(this);
            else done();
        });
        actions.addView(primary,new LinearLayout.LayoutParams(0,-2,1.55f));
        if (!held || ask) {
            actions.addView(new Space(this),dp(12),1);
            actions.addView(button(str(R.string.guide_skip),false,this::done),PUi.weight());
        }
        PUi.add(info,actions,16);
        page.addView(stage,PUi.fill());
    }
}
