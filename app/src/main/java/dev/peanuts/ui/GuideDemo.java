package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import dev.peanuts.app.R;

/** Original miniature dashboard and driving scene. No library or game files are needed. */
final class GuideDemo extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF bounds = new RectF();
    private final boolean ps, dark, pip;
    private final TextView caption;
    private final int[] colors = {0xffea645d,0xff2483ab,0xff6e57ae,0xffdc8b38,0xff048e85,0xff315798};
    private final LinearGradient sky = new LinearGradient(0,0,0,205,0xff56359c,0xffffa45c,Shader.TileMode.CLAMP);
    private final LinearGradient night = new LinearGradient(0,0,580,340,0xff11234d,0xff237390,Shader.TileMode.CLAMP);
    private long start;
    private int lastCaption;

    GuideDemo(Context c, String theme, boolean pip, TextView caption) {
        super(c);
        this.caption = caption;
        this.pip = pip;
        ps = StationTheme.of(theme).layout == StationTheme.Layout.STATION;
        dark = !StationTheme.of(theme).light;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onMeasure(int width, int height) {
        int w = MeasureSpec.getSize(width);
        setMeasuredDimension(w, resolveSize(Math.round(w * 9f / 16), height));
    }

    private void rect(float x, float y, float w, float h, float r, int color) {
        p.setColor(color);
        canvas.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }

    private Canvas canvas;

    private void disc(float x, float y, float r, int color) {
        p.setColor(color);
        canvas.drawCircle(x,y,r,p);
    }

    private void polygon(int color, float... xy) {
        path.rewind();
        path.moveTo(xy[0],xy[1]);
        for (int i=2; i<xy.length; i+=2) path.lineTo(xy[i],xy[i+1]);
        path.close();
        p.setColor(color);
        canvas.drawPath(path,p);
    }

    private void dashboard(float reveal) {
        canvas.drawColor(ps ? 0xff0d1b33 : dark ? 0xff303030 : 0xffededed);
        int ink = dark ? Color.WHITE : 0xff323232;
        if (ps) {
            p.setShader(night);
            canvas.drawRect(0,0,640,360,p);
            p.setShader(null);
            for (int i=0; i<74; i++) disc(i*127%640, i*53%360, 1+i%3, 0x48ffeac6);
        }
        disc(47,36,17,0xff16a393);
        disc(47,32,6,Color.WHITE);
        rect(38,39,18,9,5,Color.WHITE);
        if (ps) {
            rect(82,31,60,9,4,ink);
            rect(159,31,53,9,4,0x77ffffff);
        }
        rect(559,30,44,16,3,ink);
        rect(603,34,4,8,1,ink);
        rect(592,33,8,10,1,dark ? 0xff303030 : 0xffeeeeee);
        for (int i=0; i<6; i++) {
            float x = (ps ? 36 + i*83 + (i>0 ? 21 : 0) : 38+i*135) + (1-reveal)*(180+45*i);
            float y = ps ? 78 : 91;
            float s = ps ? (i==0 ? 95 : 72) : 120;
            if (i==0) rect(x-6,y-6,s+12,s+12,ps ? 15 : 5,ps ? Color.WHITE : 0xff00ccbd);
            canvas.save();
            canvas.translate(x,y);
            canvas.scale(s/120,s/120);
            path.rewind();
            bounds.set(0,0,120,120);
            path.addRoundRect(bounds,ps ? 12 : 3,ps ? 12 : 3,Path.Direction.CW);
            canvas.clipPath(path);
            if (i==0) {
                canvas.scale(1f/3,1f/3);
                canvas.translate(-140,0);
                race(0);
            } else {
                canvas.drawColor(colors[i]);
                disc(38+i*7,43,26,0xffffe5a9);
                polygon(0x9affffff,0,120,24,52,72,120);
                polygon(0xff182c49,0,120,86,41,120,100,120,120);
                rect(14,98,55,6,2,Color.WHITE);
            }
            canvas.restore();
        }
        if (ps) {
            rect(37,211,165,15,7,0xeeffffff);
            rect(37,240,222,7,3,0x99ffffff);
            rect(37,284,122,36,18,Color.WHITE);
            polygon(0xff112244,90,293,105,302,90,311);
        } else {
            for (int i=0; i<5; i++) {
                disc(190+i*65,272,24,dark ? 0xff484848 : Color.WHITE);
                disc(190+i*65,272,12,colors[i]);
            }
            rect(30,318,580,1,0,ink);
            rect(44,334,43,8,3,ink);
            disc(589,338,8,ink);
        }
    }

    private void race(float time) {
        p.setShader(sky);
        canvas.drawRect(0,0,640,360,p);
        p.setShader(null);
        disc(394,123,58,0xffffd572);
        polygon(0xff573571,0,121,105,68,217,172,287,145,380,182,539,88,640,136,640,360,0,360);
        polygon(0xff252448,0,111,200,186,480,186,640,126,640,360,0,360);
        polygon(0xff40385c,298,178,342,178,692,360,-52,360);
        polygon(0xfff08083,301,180,307,180,14,360,-6,360);
        polygon(0xfff08083,333,180,339,180,646,360,626,360);
        for (int j=0;j<7;j++) {
            float z = (j + time/230f)%7/7f;
            float f = z*z;
            for (int sign=-1;sign<=1;sign+=2) {
                float x=320+sign*(6+f*115), y=181+f*180;
                polygon(0xffeee5d3,x,y,x+3+4*f,y,x+sign*22*f+4+4*f,y+34*f,x+sign*22*f,y+34*f);
                float post=320+sign*(60+f*420);
                rect(post,166+f*100,3+f*5,30+f*45,1,0xfffeb472);
            }
        }
        canvas.save();
        canvas.translate(320+(float)Math.sin(time/620f)*24,262);
        rect(-83,15,166,42,12,0xaa141425);
        rect(-72,6,25,44,6,0xff0b0f20);
        rect(47,6,25,44,6,0xff0b0f20);
        polygon(0xfffc524c,-74,32,-69,1,-47,-9,-32,-34,32,-34,47,-9,69,1,74,32);
        polygon(0xff132143,-40,-8,-29,-29,29,-29,40,-8);
        rect(-66,5,132,19,4,0xff381b38);
        rect(-59,9,36,7,3,0xffffb484);
        rect(23,9,36,7,3,0xffffb484);
        rect(-12,14,24,11,2,Color.WHITE);
        rect(-56,-6,112,4,2,0xff121932);
        canvas.restore();
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1,t));
        return t*t*(3-2*t);
    }

    @Override protected void onDraw(Canvas c) {
        canvas = c;
        c.save();
        c.scale(getWidth()/640f,getHeight()/360f);
        bounds.set(0,0,640,360);
        path.rewind();
        path.addRoundRect(bounds,12,12,Path.Direction.CW);
        c.clipPath(path);
        if (caption == null) dashboard(1);
        else {
            if (start==0) start = SystemClock.uptimeMillis();
            boolean moving = Motion.on() && ValueAnimator.areAnimatorsEnabled();
            float t = moving ? (SystemClock.uptimeMillis()-start)%7200 : 3600;
            float small = ease((t-1550)/700) - ease((t-5100)/720);
            dashboard(ease((t-1630)/950));
            if (pip || small < 1) {
                c.save();
                float s = 1 - (pip ? .63f : 1)*small;
                c.translate((pip ? 384 : 320)*small,(pip ? 210 : 180)*small);
                c.scale(s,s);
                if (small>0) {
                    rect(-5,-5,650,370,19,Color.WHITE);
                    bounds.set(0,0,640,360);
                    path.rewind();
                    path.addRoundRect(bounds,14,14,Path.Direction.CW);
                    c.clipPath(path);
                }
                race(t);
                c.restore();
            }
            boolean pulse = t>1050 && t<1960 || pip && t>4650 && t<5550;
            if (pulse) {
                disc(320,180,54,0x55ffffff);
                disc(320,180,42,ps ? 0xff235cba : 0xff008e8a);
                polygon(Color.WHITE,296,180,320,159,344,180,338,180,338,200,324,200,324,185,316,185,316,200,302,200,302,180);
            }
            int message = !pip ? R.string.guide_desktop : t<1050 || t>=6000 ? R.string.guide_full
                    : t<4650 ? R.string.guide_small : R.string.guide_restore_game;
            if (message != lastCaption) {
                lastCaption = message;
                caption.setText(AppLanguage.get(getContext(), message));
            }
            if (moving && hasWindowFocus() && isShown()) postInvalidateOnAnimation();
        }
        c.restore();
        canvas = null;
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) invalidate();
    }
}
