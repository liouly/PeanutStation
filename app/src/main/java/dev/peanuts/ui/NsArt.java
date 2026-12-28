package dev.peanuts.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small, resolution-independent HOME symbols. Coordinates are in a 48-unit viewport. */
final class NsArt extends View {
    static final int MARK=0, SEARCH=1, APPS=2, ALBUM=3, PAD=4, GEAR=5, POWER=6, SYSTEM=7;
    static final class Boot extends View {
        private final long start;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint art=new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds=new RectF();
        private Bitmap banner;
        private long revealAt;
        private final Paint shade=new Paint();
        private final String gameId;
        private int request;
        private View caption;
        Boot(Context c,long at,String id) { super(c); start=at; gameId=id; setBackgroundColor(Color.BLACK); }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            int token=++request;
            if (gameId!=null) TitleArtwork.cachedBanner(getContext(),gameId,image -> {
                if (token==request) reveal(image);
            });
        }

        void caption(View v) {
            caption=v;
            if (v!=null && banner!=null) v.setAlpha(0f);
        }

        void reveal(Bitmap image) {
            if (image==null || banner!=null || !isAttachedToWindow()) return;
            banner=image;
            if (caption!=null) caption.animate().alpha(0).setDuration(Motion.on()?220:0).start();
            revealAt=Math.max(start,android.os.SystemClock.uptimeMillis()-180);
            invalidate();
        }

        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            super.onSizeChanged(w,h,oldW,oldH);
            if (banner!=null) shade.setShader(null);
        }

        private void drawBanner(Canvas c,long elapsed) {
            float fade=Motion.on() ? Math.min(1,Math.max(0,elapsed)/1300f) : 1;
            float zoom=Motion.on() ? Math.min(1,elapsed/6800f) : 1;
            float scale=Math.max((float)getWidth()/banner.getWidth(),.84f*getHeight()/banner.getHeight());
            if (shade.getShader()==null) {
                float bottom=Math.min(getHeight(),scale*banner.getHeight());
                shade.setShader(new LinearGradient(0,0,0,bottom,
                        new int[]{0xb0000000,0x10000000,0x10000000,0xff000000},
                        new float[]{0,.26f,.71f,1},Shader.TileMode.CLAMP));
            }
            scale*=1+.022f*zoom*(2-zoom);
            float x=(getWidth()-banner.getWidth()*scale)*.5f;
            float y=Math.min(0,(getHeight()-banner.getHeight()*scale)*.5f);
            bounds.set(x,y,getWidth()-x,y+banner.getHeight()*scale);
            art.setAlpha((int)(227*fade*fade*(3-2*fade)));
            c.drawBitmap(banner,null,bounds,art);
            c.drawRect(0,0,getWidth(),getHeight(),shade);
            if (zoom<1 && isShown()) postInvalidateOnAnimation();
        }

        @Override protected void onDetachedFromWindow() {
            request++; caption=null; banner=null;
            super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas c) {
            if (banner!=null) drawBanner(c,android.os.SystemClock.uptimeMillis()-revealAt);
            long ms=Math.max(0,android.os.SystemClock.uptimeMillis()-start);
            float size=Math.min(getWidth(),getHeight())*.105f;
            float unit=size/48;
            c.save();
            c.translate(getWidth()-size*1.42f,getHeight()-size*1.35f);
            c.scale(unit,unit);
            float f=Motion.on() ? Math.min(1,ms/390f) : 1;
            joy(c,paint,0xff05c8e1,0xffff4244,22*(1-f*f));
            c.restore();
            paint.setColor(Color.WHITE);
            paint.setTextSize(size*.32f);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText("PeanutStation",size*.55f,size*.85f,paint);
            if (Motion.on() && isShown()) {
                if (f<1) postInvalidateOnAnimation();
                else {
                    for (int i=0;i<3;i++) {
                        paint.setAlpha((int)(145+95*Math.cos(ms*.005-i*1.2)));
                        c.drawCircle(getWidth()-size*(1.13f-.12f*i),getHeight()-size*.29f,size*.028f,paint);
                    }
                    postInvalidateDelayed(50);
                }
            }
        }
    }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int symbol, ink;
    private final Path path = new Path();

    NsArt(Context c, int symbol, int ink) {
        super(c);
        this.symbol=symbol;
        this.ink=ink;
    }

    @Override protected void onDraw(Canvas c) {
        float size = Math.min(getWidth(),getHeight());
        c.translate((getWidth()-size)/2,(getHeight()-size)/2);
        c.scale(size/48,size/48);
        p.setColor(ink);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.3f);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        switch (symbol) {
            case MARK:
                joy(c,p,ink,ink,0);
                break;
            case SEARCH:
                c.drawCircle(20,20,13,p);
                c.drawLine(29,29,41,41,p);
                break;
            case APPS:
                p.setStyle(Paint.Style.FILL);
                for (int x=0;x<2;x++) for (int y=0;y<2;y++)
                    c.drawRoundRect(6+20*x,6+20*y,22+20*x,22+20*y,3,3,p);
                break;
            case ALBUM:
                c.drawRect(4,7,44,41,p);
                c.drawRect(9,12,39,36,p);
                path.reset();
                path.moveTo(9,24); path.cubicTo(12,16,23,19,22,26);
                path.cubicTo(30,21,36,30,33,36);
                c.drawPath(path,p);
                break;
            case PAD:
                c.rotate(44,24,24);
                c.drawRoundRect(14,3,34,45,8,8,p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(24,32,5,p);
                for (int i=0;i<4;i++) {
                    c.drawCircle(24,9,1.8f,p);
                    c.rotate(90,24,14);
                }
                break;
            case GEAR:
                p.setStrokeWidth(6);
                c.drawCircle(24,24,13,p);
                p.setStrokeCap(Paint.Cap.SQUARE);
                p.setStrokeWidth(4);
                for (int i=0;i<8;i++) {
                    c.drawLine(24,4,24,10,p);
                    c.rotate(45,24,24);
                }
                break;
            case POWER:
                p.setStrokeWidth(4);
                c.drawArc(6,7,42,43,-57,294,false,p);
                c.drawLine(24,4,24,23,p);
                break;
            case SYSTEM:
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(0,13,48,35,5,5,p);
                p.setColor(Themes.NS_DARK.equals(Themes.current(getContext())) ? 0xff2d2d2d : 0xffebebeb);
                c.drawRect(9,15,39,33,p);
                for (int x : new int[]{4,44}) {
                    c.drawCircle(x,19,2,p);
                    c.drawCircle(x,26,1.4f,p);
                    c.drawCircle(x,30,1.4f,p);
                }
                break;
        }
    }

    static void joy(Canvas c,Paint p,int left,int right,float offset) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(left);
        c.drawRoundRect(6,5,21,43,7,7,p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(13.5f,15,3.2f,p);
        p.setColor(right);
        c.drawRoundRect(26,4-offset,44,44-offset,8,8,p);
        p.setColor(right==Color.WHITE ? 0xffe60012 : 0xff182028);
        c.drawCircle(35,29-offset,3.6f,p);
    }

    static void preview(Canvas c,Paint p,int w,int h,boolean dark) {
        c.save();
        float k=Math.min(w/16f,h/9f);
        c.translate((w-16*k)/2,(h-9*k)/2);
        c.scale(k,k);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xffe60012);
        c.drawCircle(1,.83f,.38f,p);
        p.setColor(dark ? Color.WHITE : 0xff363636);
        c.drawRect(13,.7f,15,.93f,p);
        int[] colors={0xff08b9b2,0xfffc674e,0xff355e80,0xffe9b348,0xff3389cc};
        for (int i=0;i<5;i++) {
            p.setColor(colors[i]);
            float x=.8f+i*3.03f;
            c.drawRect(x,2.3f,x+2.8f,5.1f,p);
            p.setColor(0x45ffffff);
            c.drawCircle(x+1.4f,3.7f,.83f,p);
        }
        p.setColor(0xff00cfc4);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.09f);
        c.drawRect(.66f,2.16f,3.74f,5.24f,p);
        p.setStyle(Paint.Style.FILL);
        for (int i=0;i<7;i++) {
            p.setColor(i==0 ? 0xffe60012 : dark ? 0xff505050 : Color.WHITE);
            c.drawCircle(4.1f+i*1.3f,6.65f,.53f,p);
            p.setColor(i==0 ? Color.WHITE : colors[i%5]);
            c.drawCircle(4.1f+i*1.3f,6.65f,.19f,p);
        }
        p.setColor(dark ? 0xffeeeeee : 0xff555555);
        c.drawRect(.6f,8,15.4f,8.05f,p);
        c.restore();
    }
}
