package dev.peanuts.ui;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single current backdrop and its outgoing frame. Decode only on selection, never during draw. */
final class ConsoleScene extends View {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private long launchedAt;
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dest = new RectF();
    private LinearGradient side, floor;
    private Bitmap current, previous;
    private long start;
    private long tintAt;
    private int fromTint, toTint;
    private final Paint wash = new Paint();
    private volatile int serial;
    void selectionChanged() { serial++; }
    void fadeOutOver(View background) {
        if (current == null || !Motion.on() || !background.isLaidOut()) return;
        android.graphics.drawable.BitmapDrawable art = new android.graphics.drawable.BitmapDrawable(getResources(), current);
        art.setBounds(Math.round(dest.left), Math.round(dest.top), Math.round(dest.right), Math.round(dest.bottom));
        art.setAlpha(image.getAlpha());
        background.getOverlay().add(art);
        android.animation.ObjectAnimator fade = android.animation.ObjectAnimator.ofInt(art, "alpha", art.getAlpha(), 0);
        fade.setDuration(270);
        fade.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animator) { background.getOverlay().remove(art); }
        });
        fade.start();
    }
    private boolean running = true;
    private float depth;
    private final boolean launch;

    ConsoleScene(Context c, boolean launch) {
        super(c);
        this.launch = launch;
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void depth(float f) { depth = f; invalidate(); }
    void launchedAt(long at) { launchedAt = at; }
    void tint(int color) {
        if (toTint == color) return;
        long now = SystemClock.uptimeMillis();
        fromTint = toTint == 0 ? color : blend(amount(now));
        toTint = color;
        tintAt = now;
        invalidate();
    }

    private int blend(float f) {
        return Color.rgb(Math.round(Color.red(fromTint)*(1-f)+Color.red(toTint)*f),
                Math.round(Color.green(fromTint)*(1-f)+Color.green(toTint)*f),
                Math.round(Color.blue(fromTint)*(1-f)+Color.blue(toTint)*f));
    }

    private float amount(long now) { return Math.min(1f,(now-tintAt)/260f); }
    void setRunning(boolean on) { running = on; invalidate(); }

    static int accent(Bitmap cover, String id) {
        float[] hsv = {Math.floorMod(id.hashCode(), 360), .73f, 1};
        if (cover != null && !cover.isRecycled() && cover.getConfig() != Bitmap.Config.HARDWARE) {
            float score = 0;
            float[] sample = new float[3];
            for (int i = 1; i <= 6; i++) for (int j = 1; j <= 6; j++) {
                int pixel = cover.getPixel(i * cover.getWidth() / 7, j * cover.getHeight() / 7);
                Color.colorToHSV(pixel, sample);
                float weight = sample[1] * sample[2] * Color.alpha(pixel);
                if (weight > score) { score = weight; hsv[0] = sample[0]; }
            }
        }
        return Color.HSVToColor(hsv);
    }

    void show(String id) {
        final int request = ++serial;
        Context c = getContext().getApplicationContext();
        WORK.execute(() -> {
            if (serial != request) return;
            File banner = id != null && id.matches("[a-fA-F0-9]{16}") ? GamePictures.banner(c, id) : null;
            Bitmap frame = banner != null && banner.isFile() ? TitleArtwork.decode(banner,2304) : null;
            Bitmap result = launch && frame == null ? TitleArtwork.launch(c,id) : frame;
            if (request == serial) post(() -> {
                if (serial != request) return;
                if (result != null || launch) present(request,result);
                else TitleArtwork.banner(c,id,b -> present(request,b));
            });
        });
    }

    private void present(int request, Bitmap next) {
        if (serial != request || current == next || !isAttachedToWindow()) return;
        long now = SystemClock.uptimeMillis();
        if (!Motion.on()) previous = null;
        else if (previous == null || now-start > 140) previous = current;
        current = next;
        start = now;
        invalidate();
    }


    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        side = new LinearGradient(0,h*.76f,w*.79f,h*.35f,new int[]{0xea040913,0x95050912,0x24050811,0x00040811},
                new float[]{0,.38f,.80f,1}, Shader.TileMode.CLAMP);
        floor = new LinearGradient(0,0,0,h,new int[]{0xae030812,0x3204060a,0x00061118,0x35020711,0xdf030612},
                new float[]{0,.18f,.38f,.75f,1}, Shader.TileMode.CLAMP);
    }

    private void photo(Canvas c, Bitmap bitmap, float alpha, float shift, float zoom) {
        if (bitmap == null) return;
        float w = getWidth(), h = getHeight();
        float scale = Math.max(w / bitmap.getWidth(), h / bitmap.getHeight()) * (1.015f + depth * .045f + zoom);
        float bw = scale * bitmap.getWidth(), bh = scale * bitmap.getHeight();
        float left = Math.min(0,Math.max(w-bw,(w-bw)*(w<h ? .56f : .35f) + w * shift));
        dest.set(left, (h-bh)*.5f, left + bw, (h+bh)*.5f);
        image.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(bitmap, null, dest, image);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        boolean animate = running && Motion.on() && hasWindowFocus() && isShown();
        if (launch) animate = running && Motion.on() && isShown();
        float f = !animate || (previous == null && current == null) ? 1 : launch
                ? Math.min(1f, Math.max(0, now - launchedAt - 210) / 1300f)
                : Math.min(1, (now - start) / 440f);
        f = f*f*(3-2*f);
        float push = !animate || current == null ? 1 : launch
                ? Math.min(1f, Math.max(0, now-launchedAt)/6800f) : Math.min(1,(now-start)/1350f);
        if (f == 1) previous = null;
        float opacity = .93f;
        photo(c, previous, opacity*(1-f)/(1-opacity*f), -.006f*f, 0);
        if (launch) photo(c, current, .97f*f, 0, .095f*push*(2-push));
        else photo(c, current, opacity*f, .006f*(1-f), .027f*(1-push)*(1-push));
        if (!launch && toTint != 0) {
            float tint = animate ? amount(now) : 1;
            wash.setColor(blend(tint));
            wash.setAlpha(Math.round((current == null ? 18 : 6) + 6*depth));
            c.drawRect(0,0,w,h,wash);
            if (tint<1) postInvalidateOnAnimation();
        }
        light.setColor(Color.WHITE);
        if (w >= h && !launch) {
            light.setShader(side);
            c.drawRect(0,0,w,h,light);
        }
        light.setShader(floor);
        c.drawRect(0,0,w,h,light);
        light.setShader(null);
        if (launch) c.drawColor(current == null ? 0x30050b18 : 0x68050b18);
        else if (h > w) c.drawColor(0x40070b18);
        if (f < 1 || push < 1) postInvalidateOnAnimation();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        serial++;
        previous = current = null;
        super.onDetachedFromWindow();
    }
}
