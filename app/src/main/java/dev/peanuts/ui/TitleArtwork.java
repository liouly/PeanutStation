package dev.peanuts.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Separate from custom pictures and game data. The CDN filenames are content hashes. */
final class TitleArtwork {
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> images = new LruCache<String,Bitmap>(32*1024*1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private static final Map<String,List<Consumer<Bitmap>>> pending = new HashMap<>();
    private static volatile boolean paused;

    static void pause(boolean on) {
        paused = on;
        if (on) images.evictAll();
    }

    static String field(String id,String key) {
        JSONObject item = TitleMetadata.get(id);
        return item == null ? "" : item.optString(key);
    }

    static void banner(Context c, String id, Consumer<Bitmap> done) {
        load(c, field(id,"bannerUrl"),2048,done);
    }

    static void load(Context context, String url, int max, Consumer<Bitmap> done) {
        if (paused || !url.matches("https://img-eshop\\.cdn\\.nintendo\\.net/i/[0-9a-fA-F]{64}\\.jpg")) {
            done.accept(null);
            return;
        }
        String key = max+":"+url;
        Bitmap cached = images.get(key);
        if (cached != null) { done.accept(cached); return; }
        List<Consumer<Bitmap>> callbacks = pending.get(key);
        if (callbacks != null) { callbacks.add(done); return; }
        pending.put(key,new ArrayList<>(Collections.singletonList(done)));
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            Bitmap decoded = null;
            try {
                if (!paused) decoded = read(app,url,max);
            } catch (IOException | RuntimeException ignored) { /* Keep the local cover or the particle background. */ }
            Bitmap result = decoded;
            UI.post(() -> {
                if (result != null && !paused) images.put(key,result);
                for (Consumer<Bitmap> callback : pending.remove(key)) callback.accept(paused ? null : result);
            });
        });
    }

    private static Bitmap read(Context c,String url,int max) throws IOException {
        return read(c,url,max,false);
    }

    static Bitmap launch(Context c, String id) {
        String url = TitleMetadata.launchBanner(c, id);
        if (!url.matches("https://img-eshop\\.cdn\\.nintendo\\.net/i/[0-9a-fA-F]{64}\\.jpg")) return null;
        try { return read(c,url,2048,true); }
        catch (IOException | RuntimeException missing) { return null; }
    }

    static void cachedBanner(Context context,String id,Consumer<Bitmap> done) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            File custom = id != null && id.matches("[a-fA-F0-9]{16}") ? GamePictures.banner(app,id) : null;
            Bitmap local = custom != null && custom.isFile() ? decode(custom,2048) : null;
            Bitmap result = local != null ? local : launch(app,id);
            UI.post(() -> done.accept(result));
        });
    }

    private static Bitmap read(Context c,String url,int max,boolean offline) throws IOException {
        String name = url.substring(url.lastIndexOf('/')+1);
        File file = new File(c.getExternalFilesDir(null),"TitleDB/"+name);
        File dir = new File(c.getCacheDir(),"title-art");
        if (!file.isFile()) file = new File(dir,name);
        if (file.isFile()) {
            Bitmap b = decode(file,max);
            if (b != null) return b;
        }
        if (offline || !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return null;
        File part = File.createTempFile("title-",".part",dir);
        try {
            HttpURLConnection h = TitleMetadata.connect(url);
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[32768];
                int total = 0;
                for (int n; (n=in.read(buf))!=-1;) {
                    total += n;
                    if (paused || total > 12*1024*1024) return null;
                    out.write(buf,0,n);
                }
            } finally { h.disconnect(); }
            Bitmap b = decode(part,max);
            if (b != null) part.renameTo(new File(dir,name));
            return b;
        } finally { part.delete(); }
    }

    static Bitmap decode(File file,int max) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(),opts);
        int size = Math.max(opts.outWidth,opts.outHeight);
        if (size <= 0 || size > 16384) return null;
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = 1;
        while (size/opts.inSampleSize > max) opts.inSampleSize *= 2;
        return BitmapFactory.decodeFile(file.getPath(),opts);
    }
}
