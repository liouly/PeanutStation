package dev.peanuts.app;

import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/** Only the six normal slots in the game's own active save folder. No polling. */
final class TrailWatch implements AutoCloseable {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final File root;
    private final IntConsumer callback;
    private volatile boolean closed;
    private FileObserver observer;
    private final Runnable refresh =
            () -> {
                if (!closed) worker.execute(this::read);
            };

    TrailWatch(File dir, IntConsumer callback) {
        this.root = dir;
        this.callback = callback;
        observe();
        ui.post(refresh);
    }

    private final Runnable rebind =
            () -> {
                try {
                    observe();
                } catch (RuntimeException ignored) {
                    /* manual mode */
                }
            };

    private void observe() {
        if (closed) return;
        // SaveStore commits a directory swap. Watch its parent too and rebind after the swap.
        List<File> dirs = new ArrayList<>();
        if (root.getParentFile() != null) dirs.add(root.getParentFile());
        if (root.isDirectory()) dirs.add(root);
        for (int i = 0; i < 6; i++) {
            File dir = new File(root, String.valueOf(i));
            if (dir.isDirectory()) dirs.add(dir);
        }
        FileObserver old = observer;
        observer =
                new FileObserver(
                        dirs,
                        FileObserver.CLOSE_WRITE
                                | FileObserver.MOVED_TO
                                | FileObserver.CREATE
                                | FileObserver.DELETE_SELF) {
                    @Override
                    public void onEvent(int kind, String path) {
                        if (closed) return;
                        if (path == null
                                || path.startsWith(root.getName())
                                || path.matches("[0-5]")
                                || path.equals("game_data.sav")) {
                            ui.post(
                                    () -> {
                                        if (closed) return;
                                        if (path == null
                                                || path.length() == 1
                                                || path.startsWith(root.getName())) {
                                            ui.removeCallbacks(rebind);
                                            ui.postDelayed(rebind, 350);
                                        }
                                        ui.removeCallbacks(refresh);
                                        ui.postDelayed(refresh, 800);
                                    });
                        }
                    }
                };
        observer.startWatching();
        if (old != null) old.stopWatching();
    }

    private void read() {
        try {
            File latest = null;
            long when = 0;
            for (int i = 0; i < 6; i++) {
                File f = new File(root, i + "/game_data.sav");
                if (f.isFile() && f.lastModified() > when) {
                    latest = f;
                    when = f.lastModified();
                }
            }
            if (latest == null
                    || latest.length() != TrailProgress.SIZE
                    || !latest.getCanonicalPath()
                            .startsWith(root.getCanonicalPath() + File.separator)) return;
            byte[] bytes = new byte[TrailProgress.SIZE];
            try (DataInputStream in = new DataInputStream(new FileInputStream(latest))) {
                in.readFully(bytes);
            }
            if (closed || when != latest.lastModified()) return;
            int stage = TrailProgress.decode(bytes);
            if (stage >= 0)
                ui.post(
                        () -> {
                            if (!closed) callback.accept(stage);
                        });
        } catch (IOException | SecurityException ignored) {
            /* manual hints remain available */
        }
    }

    public void close() {
        closed = true;
        ui.removeCallbacksAndMessages(null);
        if (observer != null) observer.stopWatching();
        worker.shutdownNow();
    }
}
