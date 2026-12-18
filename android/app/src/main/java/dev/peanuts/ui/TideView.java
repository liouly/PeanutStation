package dev.peanuts.ui;

import android.content.Context;
import android.animation.ValueAnimator;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Choreographer;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import dev.nxnative.android.R;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Behind Home's scroll view. The UI thread owns time and allows at most one GL frame in flight. */
public final class TideView extends FrameLayout implements TextureView.SurfaceTextureListener, Choreographer.FrameCallback {
    private final TideClock clock = new TideClock();
    private final TextureView texture;
    private final ImageView poster;
    private Worker worker;
    private boolean resumed, game, queued;
    private long lastDraw;
    private long launchNs = -1;
    void launchAt(long uptimeMillis) { launchNs = uptimeMillis * 1_000_000L; }

    private ValueAnimator transition;
    private float frost;
    private boolean blurred;

    public TideView(Context a) {
        super(a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setBackgroundColor(0xff071122);
        texture = new TextureView(a);
        texture.setSurfaceTextureListener(this);
        addView(texture,new LayoutParams(-1,-1));
        poster = new ImageView(a);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setImageResource(R.drawable.console_tide);
        addView(poster,new LayoutParams(-1,-1));
    }

    public void resumed(boolean on) { resumed=on; schedule(); }
    public void game(boolean on) { game=on; schedule(); }

    public void blurred(boolean on) {
        if (blurred == on) return;
        blurred = on;
        if (transition != null) transition.cancel();
        float target = on ? 1f : 0f;
        if (!isLaidOut() || !Motion.on()) { frost(target); return; }
        transition = ValueAnimator.ofFloat(frost, target).setDuration(320);
        transition.addUpdateListener(v -> frost((float) v.getAnimatedValue()));
        transition.start();
    }

    private void frost(float amount) {
        frost = amount;
        float radius = Math.min(32f, 9 * getResources().getDisplayMetrics().density) * amount;
        setRenderEffect(radius < .5f ? null : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        setForeground(new android.graphics.drawable.ColorDrawable(Math.round(66 * amount) << 24 | 0x030914));
    }

    @Override protected void onDetachedFromWindow() {
        if (transition != null) transition.end();
        super.onDetachedFromWindow();
        if (queued) Choreographer.getInstance().removeFrameCallback(this);
        queued = false;
        clock.pause();
    }

    private boolean active() {
        return resumed && !game && isShown() && getWindowVisibility()==VISIBLE
                && Motion.on() && worker != null && !worker.failed;
    }

    private void schedule() {
        if (active()) {
            if (!queued) {
                Choreographer.getInstance().postFrameCallback(this);
                queued=true;
            }
        } else {
            if (queued) Choreographer.getInstance().removeFrameCallback(this);
            queued=false;
            lastDraw=0;
            clock.pause();
        }
    }

    @Override public void doFrame(long now) {
        queued=false;
        long interval = blurred ? 32_000_000L : 15_000_000L;
        if (active() && getWidth()>0 && getHeight()>0 && now-lastDraw>=interval && worker.free.compareAndSet(true,false)) {
            lastDraw=now;
            float phase = launchNs < 0 ? clock.phase(now)
                    : (float) ((Math.max(0, now - launchNs) % TideClock.PERIOD_NS) * (2 * Math.PI / TideClock.PERIOD_NS));
            worker.draw(phase,getWidth(),getHeight());
        }
        schedule();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        schedule();
    }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        schedule();
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h) {
        poster.setVisibility(VISIBLE);
        worker=new Worker(s);
        schedule();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h) { schedule(); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {
        if (poster.getVisibility()==VISIBLE) poster.setVisibility(INVISIBLE);
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        Worker old=worker;
        worker=null;
        schedule();
        if (old==null) return true;
        old.stop();
        return false; // Release the texture only after its final swap has finished.
    }

    private final class Worker {
        final HandlerThread thread = new HandlerThread("PeanutTide");
        final Handler gl;
        final SurfaceTexture surface;
        final AtomicBoolean free = new AtomicBoolean(true);
        volatile boolean failed;
        TideGl renderer;

        Worker(SurfaceTexture s) {
            surface=s;
            thread.start();
            gl=new Handler(thread.getLooper());
        }

        void draw(float phase,int w,int h) {
            gl.post(() -> {
                try {
                    if (renderer==null) {
                        renderer=new TideGl();
                        renderer.open(getResources(),surface);
                    }
                    renderer.draw(phase,w,h);
                } catch (IOException | RuntimeException ex) {
                    failed=true;
                    Log.w("PeanutTide","Falling back to still background",ex);
                    post(() -> { if (worker==this) poster.setVisibility(VISIBLE); });
                } finally {
                    free.set(true);
                }
            });
        }

        void stop() {
            gl.post(() -> {
                if (renderer!=null) renderer.close();
                surface.release();
                thread.quitSafely();
            });
        }
    }
}
