package dev.peanuts.app;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One queue in the launcher process. A disabled or signed-out session cannot resume after a later sign-in. */
final class CloudTasks {
    private CloudTasks() {}

    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(r -> new Thread(r, "nx-cloud"));
    private static final AtomicInteger generation = new AtomicInteger();
    private static boolean opened;

    static void invalidate() { generation.incrementAndGet(); }

    static void submit(Context c, BooleanSupplier live, Consumer<CloudWebDav> work) {
        Context app = c.getApplicationContext();
        int session = generation.get();
        if (!CloudConfig.enabled(app)) return;
        QUEUE.execute(() -> {
            BooleanSupplier active = () -> session == generation.get() && live.getAsBoolean();
            if (!active.getAsBoolean()) return;
            CloudWebDav dav = CloudConfig.dav(app);
            if (dav != null) dav.guard(active);
            if (active.getAsBoolean()) work.accept(dav);
        });
    }

    static void opened(Context c, boolean returning) {
        if (opened) return;
        opened = true;
        if (!returning) automatic(c, null, 0);
    }

    static void automatic(Context c, String title, int pid) {
        Context app = c.getApplicationContext();
        submit(app, () -> true, dav -> {
            if (dav == null) return;
            // The menu sends its notification just before :game exits and releases the save lock.
            if (pid > 0) {
                for (int n = 0; ExitWatch.alive(app, pid); n++) {
                    if (n >= 50) return;
                    android.os.SystemClock.sleep(100);
                }
            }
            Set<String> seen = new HashSet<>();
            for (Game g : Game.load(app)) {
                if (title != null && !title.equalsIgnoreCase(g.titleId)) continue;
                if (!seen.add(g.titleId)) continue;
                try {
                    dav.checkActive();
                    File save = Folders.save(app, g);
                    try (CloudSync.State s = CloudSync.inspect(app, dav, g.titleId, g.name, save)) {
                        if (s.error == null && CloudDecision.automatic(s.action, title != null))
                            CloudSync.apply(app, dav, g.titleId, save, SaveUi.target(app, g), s, false, null);
                    }
                } catch (java.io.InterruptedIOException cancelled) {
                    if (!(cancelled instanceof java.net.SocketTimeoutException)) return;
                } catch (java.io.IOException | RuntimeException e) {
                    Log.w("peanuts-cloud", "Automatic sync skipped " + g.titleId + " (" + e.getClass().getSimpleName() + ")");
                }
            }
        });
    }
}
