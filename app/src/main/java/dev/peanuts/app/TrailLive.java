package dev.peanuts.app;

import android.content.*;
import android.os.*;
import android.util.Log;

import dev.peanuts.Bridge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.zip.CRC32;

/** Only the host's own read-only companion snapshot. Never opens a process or writes game data. */
final class TrailLive implements AutoCloseable {
    static final String TAG = "TrailLive";
    final String build;
    static final String OWNER = "# PeanutStation Trail 190 v1\n";
    static final ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor();
    final Handler ui = new Handler(Looper.getMainLooper());

    final Consumer<TrailNav.Step> callback;
    final File config;
    final TrailNav nav = new TrailNav();
    static final int N = 16;
    private static final int[] SLOT = {
        38278, 32613, 4906, 16837, 41774, 34575, 37648, 23453, 34453, 14723, 14967, 19407, 4215,
        20099, 30907, 29000
    };
    final long[] want = new long[N];
    final ScheduledFuture<?> task;
    volatile boolean closed;
    volatile boolean visible = true;
    int misses;
    long frame = -1;
    boolean installed, live;
    static long nextStamp;

    TrailLive(Context ctx, Consumer<TrailNav.Step> fn) {
        build = ctx.getString(R.string.trail_build_id);
        callback = fn;

        File home = Objects.requireNonNull(ctx.getExternalFilesDir(null));
        config = new File(home, "peanuts/chains.tsv");
        for (int i = 0; i < N; i++) {
            String s =
                    i < 14
                            ? TrailProgress.keys[i]
                            : i == 14 ? "IsGet_Obj_DRStone_Get" : "IsPlayed_Demo103_0";
            CRC32 c = new CRC32();
            c.update(s.getBytes(StandardCharsets.US_ASCII));
            want[i] = c.getValue();
        }
        task = IO.scheduleWithFixedDelay(this::tick, 300, 235, TimeUnit.MILLISECONDS);
    }

    void deliver(TrailNav.Step s) {
        if (s == null && !live) return;
        live = s != null;
        ui.post(
                () -> {
                    if (!closed) callback.accept(s);
                });
    }

    static final String BASE =
            "tx\tf32\tmain+0x1E13ED0,0x88\n"
                    + "ty\tf32\tmain+0x1E13ED0,0x8c\n"
                    + "tz\tf32\tmain+0x1E13ED0,0x90\n"
                    + "ti\tu64\tmain+0x1E13ED0,0\n"
                    + "ta\tu64\tmain+0x1E13ED0,0x60,0\n"
                    + "fx\tf32\tmain+0x1E13ED0,0x60,0x3a0\n"
                    + "fz\tf32\tmain+0x1E13ED0,0x60,0x3c0\n"
                    + "ax\tf32\tmain+0x1E13ED0,0x60,0x3a4\n"
                    + "az\tf32\tmain+0x1E13ED0,0x60,0x3c4\n"
                    + "field\tstr\tmain+0x1E11374\n"
                    + "request\tstr\tmain+0x1E162CC\n"
                    + "maptype\tstr\tmain+0x1DAE3B4\n"
                    + "manager\tu64\tmain+0x1E3B188,0\n"
                    + "amount\tu32\tmain+0x1E3B188,0xbe0,0,8\n";

    // Verified with the 1.9.0 GameData bank. Verify identities again, every sample.
    private static byte[] spec() {
        StringBuilder s = new StringBuilder(OWNER).append(BASE);
        s.append("rev17\tu64\tmain+0x1E13ED0,0\n");
        for (int i = 0; i < N; i++) {
            String r = "\tu64\tmain+0x1E3B188,0xbe0,0,16," + (8 * SLOT[i]) + ",";
            s.append("id" + i + r + "0\nval" + i + r + "8\n");
        }
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static final byte[] PLAN = spec();

    // Never replace a developer's file; remove only an exact byte-for-byte match.
    static synchronized void clear(Context ctx) {
        try {
            File home = ctx.getExternalFilesDir(null);
            if (home != null) remove(new File(home, "peanuts/chains.tsv"));
        } catch (RuntimeException ignored) {
        }
    }

    private static synchronized void remove(File f) {
        try {
            if (!Files.isSymbolicLink(f.getParentFile().toPath())
                    && !Files.isSymbolicLink(f.toPath())
                    && f.isFile()
                    && f.length() == PLAN.length
                    && Arrays.equals(PLAN, Files.readAllBytes(f.toPath()))) f.delete();
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private void publish() throws IOException {
        synchronized (TrailLive.class) {
            if (closed) return;
            File dir = config.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
            if (Files.isSymbolicLink(dir.toPath())
                    || Files.isSymbolicLink(config.toPath())
                    || config.exists()) throw new IOException("companion file already in use");
            File tmp = File.createTempFile(".guide-", ".tmp", dir);
            try {
                try (OutputStream o = Files.newOutputStream(tmp.toPath())) {
                    o.write(PLAN);
                }
                nextStamp = Math.max(nextStamp + 1, System.currentTimeMillis() / 1000);
                if (!tmp.setLastModified(nextStamp * 1000)) throw new IOException("timestamp");
                if (config.exists() || !tmp.renameTo(config))
                    throw new IOException("could not install companion settings");
                installed = true;
            } finally {
                tmp.delete();
            }
        }
    }

    static long number(Map<String, String> m, String k) {
        return Long.parseUnsignedLong(m.get(k));
    }

    static double f(Map<String, String> m, String k) {
        try {
            return Double.parseDouble(m.get(k));
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    int bits(Map<String, String> m, long base) {
        if (number(m, "manager") != base + 0x1D210E0 || number(m, "amount") != 42031) return -1;
        int flags = 0;
        for (int i = 0; i < N; i++) {
            if (number(m, "id" + i) != base + 0x1D21A20) return -1;
            long v = number(m, "val" + i);
            if ((v & 255) != 0 || (v >>> 32) != want[i]) return -1;
            flags |= ((v >>> 24) & 1) << i;
        }
        return flags;
    }

    void tick() {
        if (closed) return;
        try {
            if (!visible) {
                nav.reset();
                deliver(null);
                return;
            }
            Map<String, String> m = Bridge.values();
            if (!build.equalsIgnoreCase(m.get("build"))) {
                deliver(null);
                return;
            }
            if (!installed) {
                publish();
                return;
            }
            long now = number(m, "frames");
            if (now == frame) {
                if (++misses >= 5) deliver(null);
                return;
            }
            frame = now;
            misses = 0;
            if (!m.containsKey("rev17")
                    || !"MainField".equals(m.get("field"))
                    || !"MainField".equals(m.get("request"))
                    || !"MainField".equals(m.get("maptype"))) {
                nav.reset();
                deliver(null);
                return;
            }
            long base = Long.decode(m.get("main"));
            if (base == 0
                    || number(m, "ti") != base + 0x1cd7b90
                    || number(m, "ta") != base + 0x1cd7bb8) {
                deliver(null);
                return;
            }
            double x = f(m, "tx"), y = f(m, "ty"), z = f(m, "tz"), fx = f(m, "fx"), fz = f(m, "fz");
            int flags = bits(m, base);
            if (flags < 0) {
                deliver(null);
                return;
            }
            double heading =
                    Math.hypot(fx, fz) > .2
                                    && Math.hypot(fx, fz) < 1.1
                                    && Math.hypot(f(m, "ax") - x, f(m, "az") - z) < 2
                            ? Math.toDegrees(Math.atan2(fx, -fz))
                            : Double.NaN;
            TrailNav.Step st = nav.at(flags, x, y, z, heading);
            if (st != null && !live) Log.i(TAG, "verified live guide: stage=" + (st.page + 1));
            deliver(st);
        } catch (IOException | LinkageError ex) {
            Log.w(TAG, "Live hints unavailable; keeping save hints");
            close();
        } catch (RuntimeException e) {
            deliver(null);
        }
    }

    public void close() {
        synchronized (TrailLive.class) {
            if (closed) return;
            closed = true;
            task.cancel(false);
            if (installed) remove(config);
        }
    }
}