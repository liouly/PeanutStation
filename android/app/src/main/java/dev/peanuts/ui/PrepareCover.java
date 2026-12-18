package dev.peanuts.ui;

import dev.nxnative.android.BananaBackgroundView;
import dev.nxnative.android.R;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.InputDevice;
import dev.nxnative.android.ControllersBridge;
import dev.peanuts.controllers.PadPrefs;
import dev.peanuts.controllers.PadSetup;
import dev.peanuts.controllers.PadView;
import java.util.Map;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * The screen over the game while its shaders are prepared before it starts (GameActivity.prewarmTick: the startup prewarm's pipelines, then the shader
 * parts of the game's programs, vka_pso.c pp_prepare; minutes for a large game, once per GPU driver). The home screen's drifting background, the game's
 * cover with a peanut that cracks open as the count goes up, the game's name, the app's progress strip with the count, and a line saying it happens once.
 */
public final class PrepareCover extends FrameLayout {
    private final Peanut peanut;
    private final ProgressBar bar;
    private final TextView count;
    private final BananaBackgroundView back;
    private final StartCover shared;
    private final boolean station;
    private final NsArt.Boot boot;
    private boolean finishing;

    private boolean skipped, closed;

    /** driver: the GPU driver's name as the settings show it, null for the system's; playAnyway: the step stops and the game starts; close: the game is left */
    public PrepareCover(Activity a, String titleId, String name, String driver, Runnable playAnyway, Runnable close) {
        super(a);
        setClickable(true);   // nothing under it takes a touch
        station = Themes.console(a);
        boolean ns = Themes.ns(a);
        shared = station ? StartCover.prepare(a) : null;
        boot = !ns ? null : shared != null ? shared.nsBoot() : new NsArt.Boot(a,android.os.SystemClock.uptimeMillis(),titleId);
        if (station) {
            back = null;
            if (shared == null) {
                long at = android.os.SystemClock.uptimeMillis();
                if (ns) addView(boot,new LayoutParams(-1,-1));
                else StartCover.launchGround(a, this, titleId, at);
            }
        } else {
            setBackgroundColor(PUi.col(a, R.color.bn_bg));
            back = new BananaBackgroundView(a);
            addView(back, new LayoutParams(-1, -1));
            back.setRunning(true);
        }

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = PUi.dp(a, ns ? 15 : 24);
        if (ns) col.setGravity(Gravity.START);
        col.setPadding(pad, pad, pad, pad);

        // The cover, the peanut over its lower right corner (alone and larger when the game has no cover yet)
        Bitmap icon = ns ? null : cover(a, titleId);
        int side = PUi.dp(a, 176), nut = PUi.dp(a, icon != null ? 104 : 140), out = PUi.dp(a, 44);
        if (station) {
            out = 0;
            side = PUi.dp(a, Math.min(152, getResources().getConfiguration().screenHeightDp * .27f));
        }
        FrameLayout art = new FrameLayout(a);
        if (icon != null) {
            ImageView img = new ImageView(a);
            img.setImageBitmap(icon);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            final float r = ns ? 0 : PUi.dp(a, 18);
            img.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } });
            img.setClipToOutline(true);
            img.setElevation(PUi.dp(a, 6));
            LayoutParams ip = new LayoutParams(side, side);
            ip.rightMargin = out; ip.bottomMargin = out * 2 / 3;
            art.addView(img, ip);
        }
        peanut = new Peanut(a);
        // on a round card of its own, so it reads on any cover
        peanut.setBackground(PUi.round(PUi.col(a, R.color.bn_card), nut / 2f, PUi.col(a, R.color.bn_banana_deep), PUi.dp(a, 3)));
        peanut.setElevation(PUi.dp(a, 10));
        if (!station || icon == null && !ns) art.addView(peanut, new LayoutParams(nut, nut, icon != null ? Gravity.BOTTOM | Gravity.END : Gravity.CENTER));
        col.addView(art, new LinearLayout.LayoutParams(-2, -2));

        if (name != null && !name.isEmpty() && !"null".equals(name)) {
            TextView title = PUi.text(a, name, 22, R.color.bn_text, 700);
            title.setGravity(Gravity.CENTER);
            if (ns) {
                boot.caption(title);
                title.setTextColor(0xffffffff);
                title.setGravity(Gravity.START);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            title.setMaxLines(2);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ns ? -1 : PUi.dp(a, 420), -2);
            tp.topMargin = PUi.dp(a, 18);
            col.addView(title, tp);
        }
        bar = Strip.of(a, ns ? 0x55ffffff : PUi.col(a, R.color.bn_card_stroke), false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ns ? -1 : PUi.dp(a, 340), -2);
        bp.topMargin = PUi.dp(a, 16);
        col.addView(bar, bp);
        count = PUi.text(a, "Preparing shaders", 15, R.color.bn_text, 500);
        count.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.topMargin = PUi.dp(a, 10);
        col.addView(count, cp);
        TextView drv = PUi.text(a, driver == null ? "For the system's graphics driver" : AppLanguage.get(a, R.string.graphics_driver_name, driver), 14, R.color.bn_text_2, 500);
        drv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.topMargin = PUi.dp(a, 6);
        col.addView(drv, dp);
        TextView once = PUi.small(a, "This happens once for each graphics driver. After that the game starts right away.");
        once.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-2, -2);
        op.topMargin = PUi.dp(a, 14);
        if (ns) {
            count.setTextColor(0xffffffff);
            drv.setTextColor(0xffdddddd);
            int width = getResources().getConfiguration().screenWidthDp;
            LayoutParams panel = new LayoutParams(PUi.dp(a,Math.min(450,width*.75f)),-2,Gravity.BOTTOM|Gravity.START);
            panel.leftMargin = panel.bottomMargin = PUi.dp(a,10);
            addView(col,panel);
        } else {
            col.addView(once, op);
            addView(col, new LayoutParams(-2, -2, Gravity.CENTER));
        }

        // Top right, as Home's header: Play anyway (what is prepared so far is kept, the rest at the next start) and Close
        LinearLayout actions = new LinearLayout(a);

        actions.setOrientation(LinearLayout.HORIZONTAL);
        final View[] play = new View[1];
        play[0] = action(a, true, R.drawable.ic_play, "Play anyway", "Play anyway: start the game now and prepare the rest next time", v -> {
            if (skipped || closed || finishing) return;
            skipped = true;
            play[0].setAlpha(0.4f);
            count.setText(AppLanguage.text(a, "Finishing the shader in progress, then the game starts"));
            playAnyway.run();
        });
        actions.addView(play[0], PUi.wrap());
        View shut = action(a, false, R.drawable.ic_close, "Close", "Close: leave the game. Shaders prepared up to the last half minute are kept", v -> { if (closed || finishing) return; closed = true; close.run(); });
        LinearLayout.LayoutParams sp = PUi.wrap();
        sp.leftMargin = PUi.dp(a, 14);
        actions.addView(shut, sp);
        skipKey=play[0]; closeKey=shut;
        mapping=station ? ControllersBridge.padMap(a,titleId) : "";
        if (station) {
            InputDevice first=null;
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice d=InputDevice.getDevice(id);
                if (PadPrefs.gamepad(d)) { first=d; break; }
            }
            bindPad(first);
        }
        LayoutParams ap = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ap.topMargin = PUi.dp(a, 16); ap.rightMargin = PUi.dp(a, 20);
        addView(actions, ap);
    }

    private final View skipKey, closeKey;
    private final String mapping;
    private TextView skipCap, closeCap;
    private int activePad, skipCode, closeCode;

    private void bindPad(InputDevice d) {
        activePad=d==null ? Integer.MIN_VALUE : d.getId();
        Context c=getContext();
        PadSetup setup=d==null ? new PadSetup() : PadPrefs.get(c,d);
        String kind=d==null ? "generic" : PadView.kind(PadPrefs.kind(d));
        Map<String,String> parts=d==null ? java.util.Collections.emptyMap() :
                PadSetup.parts(kind,d.getVendorId(),d.getProductId(),PadPrefs.parts(c,d));
        Map<String,String> buttons=PadSetup.effective(mapping,setup.map);
        skipCode=bindCap(skipCap,PadSetup.sourceOf(buttons,"A"),parts,setup.layout,kind);
        closeCode=bindCap(closeCap,PadSetup.sourceOf(buttons,"B"),parts,setup.layout,kind);
    }

    private int bindCap(TextView cap,String source,Map<String,String> parts,int layout,String kind) {
        int code=source==null ? KeyEvent.KEYCODE_UNKNOWN : KeyEvent.keyCodeFromString("KEYCODE_"+source);
        cap.setVisibility(code==KeyEvent.KEYCODE_UNKNOWN ? GONE : VISIBLE);
        if (code==KeyEvent.KEYCODE_UNKNOWN) return code;
        String key=layout==PadSetup.UNKNOWN ? "" : PadSetup.partName(parts.get(source),layout,kind);
        if (key.isEmpty()) key=source.replace("BUTTON_","");
        switch (key) {
            case "Cross": key="×"; break;
            case "Circle": key="○"; break;
            case "Square": key="□"; break;
            case "Triangle": key="△"; break;
        }
        cap.setText(key);
        return code;
    }

    private View held;
    private int device;
    private long pressedAt;

    public boolean padKey(KeyEvent e) {
        if (!station) return false;
        int k=e.getKeyCode();
        if (held==null && e.getDeviceId()!=activePad && e.getAction()==KeyEvent.ACTION_DOWN)
            bindPad(e.getDevice());
        if (held!=null && e.getDeviceId()!=device) return true;
        if (k==KeyEvent.KEYCODE_UNKNOWN || (k!=skipCode && k!=closeCode))
            return KeyEvent.isGamepadButton(k);
        View target=k==skipCode ? skipKey : closeKey;
        if (finishing || closed || (target==skipKey && skipped)) return true;
        if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 && held==null) {
            held=target; device=e.getDeviceId(); pressedAt=e.getDownTime();
            held.setPressed(true);
        } else if (e.getAction()==KeyEvent.ACTION_UP && held==target && device==e.getDeviceId()) {
            clearPad();
            if (!e.isCanceled() && pressedAt==e.getDownTime()) target.performClick();
        }
        return true;
    }

    private void clearPad() {
        if (held!=null) held.setPressed(false);
        held=null;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) clearPad();
    }

    private View action(Activity a, boolean play, int icon, String label, String hint, OnClickListener click) {
        if (!station) return Library.headerAction(a,icon,label,hint,null,click);
        boolean ns=Themes.ns(a), dark=!ns || Themes.NS_DARK.equals(Themes.current(a));
        int ink=dark ? 0xfffafafa : 0xff292929;
        int accent=ns ? (dark ? 0xff40efcf : 0xff008c98) : 0xffa3d7ff;
        int fill=ns ? (dark ? 0xe62d2d2d : 0xe6ebebeb) : 0xc0192131;
        int radius=PUi.dp(a,ns ? 7 : 26), edge=PUi.dp(a,2), pad=PUi.dp(a,12);
        LinearLayout chip=new LinearLayout(a);
        chip.setGravity(Gravity.CENTER);
        chip.setMinimumHeight(PUi.dp(a,48));
        chip.setPadding(pad,0,pad,0);
        chip.setFocusable(true);
        chip.setDefaultFocusHighlightEnabled(false);
        chip.setContentDescription(AppLanguage.text(a,hint));
        chip.setOnClickListener(click);
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},PUi.round(dark?0xff354c53:0xffbdeae8,radius,accent,edge));
        states.addState(new int[]{android.R.attr.state_focused},PUi.round(fill,radius,accent,edge));
        states.addState(new int[0],PUi.round(fill,radius,0x40ffffff,PUi.dp(a,1)));
        chip.setBackground(states);
        TextView cap=PUi.text(a,"",14,R.color.bn_text,700);
        if (play) skipCap=cap; else closeCap=cap;
        cap.setGravity(Gravity.CENTER); cap.setIncludeFontPadding(false);
        cap.setTextColor(dark?0xff22262d:0xffffffff);
        int size=PUi.dp(a,24), inset=PUi.dp(a,5);
        cap.setMinWidth(size); cap.setPadding(inset,0,inset,0);
        cap.setBackground(PUi.round(ink,size,0,0));
        chip.addView(cap,new LinearLayout.LayoutParams(-2,size));
        TextView text=PUi.text(a,label,14,R.color.bn_text,600);
        text.setSingleLine(true); text.setTextColor(ink);
        text.setPadding(PUi.dp(a,8),0,0,0);
        chip.addView(text,PUi.wrap());
        return chip;
    }

    /** done of total, from the host (Native.prewarmProgress) */
    public void set(int done, int total) {
        if (total <= 0 || skipped) return;
        if (done > total) done = total;
        bar.setMax(total);
        bar.setProgress(done);
        count.setText(PUi.joined(AppLanguage.text(getContext(), "Preparing shaders").toString(), String.format(Locale.US, "%,d / %,d", done, total), (int) (100L * done / total) + "%"));
        peanut.open(done / (float) total);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (station && Motion.on()) {
            setAlpha(0f);
            animate().alpha(1f).setDuration(220).start();
        }
    }

    public void finish(FrameLayout parent) {
        finishing=true; clearPad();
        if (boot!=null) boot.caption(null);
        if (!station || !Motion.on()) { parent.removeView(this); return; }
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        animate().alpha(0f).setDuration(170).withEndAction(() -> parent.removeView(this)).start();
    }

    @Override protected void onDetachedFromWindow() {
        if (boot!=null) boot.caption(null);
        if (back != null) back.setRunning(false);
        if (shared != null) shared.prepared();
        super.onDetachedFromWindow();
    }

    private static Bitmap cover(Context c, String titleId) {
        if (titleId == null || titleId.isEmpty() || "null".equals(titleId)) return null;
        File f = new File(c.getFilesDir(), "icons/" + titleId + ".png");
        if (!f.isFile()) return null;
        // about twice the 176 dp it is shown at: a full-size icon is not decoded whole
        int target = Math.round(352 * c.getResources().getDisplayMetrics().density);
        BitmapFactory.Options b = new BitmapFactory.Options(); b.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), b);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 1;
        while (o.inSampleSize < 16 && b.outWidth / (o.inSampleSize * 2) >= target && b.outHeight / (o.inSampleSize * 2) >= target) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /**
     * The app's peanut (PeanutArt: the shell of res/drawable/ic_banana.xml of the peanuts source set, 108 units across) split along its seam: a crack runs down it
     * over the first two fifths of the progress, then the halves swing apart about the foot and show the two kernels. It rocks a little all the while, so the
     * screen is seen to be alive between two counts (still when the system's animations are off).
     */
    private static final class Peanut extends View {
        private final PeanutArt art = new PeanutArt();
        private float open, shown;   // the progress asked for, and the one drawn (eased towards it)
        private float rock;
        private ValueAnimator anim;

        Peanut(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);   // clipPath of the halves, on every device
        }

        void open(float p) { open = Math.max(0f, Math.min(1f, p)); if (anim == null) { shown = open; invalidate(); } }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!ValueAnimator.areAnimatorsEnabled()) return;
            anim = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
            anim.setDuration(1600); anim.setRepeatCount(ValueAnimator.INFINITE); anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(v -> { rock = (float) v.getAnimatedValue(); shown += (open - shown) * 0.12f; invalidate(); });
            anim.start();
        }
        @Override protected void onDetachedFromWindow() { if (anim != null) { anim.cancel(); anim = null; } super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()) / 108f * 1.16f;   // (the shell is 70 of the 108 units high: most of its round card)
            c.save();
            c.translate(getWidth() / 2f - 54 * s, getHeight() / 2f - 55 * s);
            c.scale(s, s);
            // a knock every turn of the clock: two quick rocks, then still
            float k = (float) (Math.sin(rock * 3) * Math.max(0, Math.sin(rock)) * 3.5);
            c.rotate(k, 54, 90);
            float crackT = Math.min(1f, shown / 0.4f), swing = Math.max(0f, (shown - 0.4f) / 0.6f);
            float deg = 30f * swing * swing * (3 - 2 * swing);   // eased
            art.draw(c, crackT, swing, deg, 255);
            c.restore();
        }
    }
}
