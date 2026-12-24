package dev.nxnative.android;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Cloud save sync over Nutstore WebDAV. The remote layout is
 * /dav/saves/switch/nxnative.android.peanutstation/&lt;title ID&gt;/save.dmsync, one zip per game in SaveZip's
 * verified backup format (manifest + main/ and device/), written from a consistent snapshot by SaveStore.backup and
 * restored with SaveStore.restore (which backs up the current save before overwriting, under the save's lock).
 *
 * The decision uses the content hash of the save's canonical manifest (relative path, SHA-256, size), never a zip's
 * bytes or a backup's name, so local and remote hashes are comparable. The last synced hash and the remote time are
 * kept per title in files/cloud/base/&lt;title ID&gt;.hash. A real conflict is returned for the player to resolve.
 */
final class CloudSync {
    private CloudSync() {}

    static final String FILE = "save.dmsync";
    private static final Pattern TITLE = Pattern.compile("[0-9A-Fa-f]{16}");
    private static final String BASE = "cloud/base", TMP = "cloud/tmp";

    static final class State {
        final String titleId;
        final String name;
        String localHash, baseHash, remoteHash;
        long localSaved, remoteSaved, remoteBytes;
        long localBytes;
        int localFiles;
        boolean hasLocal, hasRemote, checkPending;
        CloudDecision.Action action = CloudDecision.Action.KEEP;
        String error, doneStatus, remoteDir;
        CloudDecision.StateKind kindOverride;
        final CloudText.Source text;
        File cachedRemote;   // downloaded during inspect, reused by pull

        State(String titleId, String name, CloudText.Source text) { this.titleId = titleId; this.name = name; this.text = text; }

        CloudDecision.StateKind kind() {
            if (kindOverride != null) return CloudDecision.StateKind.SYNCED;
            return CloudDecision.state(error != null, checkPending,
                    localHash != null, remoteHash != null, baseHash != null, action);
        }

        /** The state's label, plus the direction or error detail when there is one */
        String label() {
            switch (kind()) {
                case FAILED: return text.get("cloud_state_failed");
                case CONFLICT: return text.get("cloud_state_conflict");
                case UPDATED: return checkPending ? text.get("cloud_state_updated")
                        : text.get("cloud_state_updated") + " · " + text.get(action == CloudDecision.Action.PULL ? "cloud_state_pull" : "cloud_state_push");
                case SYNCED: return text.get("cloud_state_synced");
                default: return text.get("cloud_state_not_synced");
            }
        }

        String detail() {
            if (error != null) return error;
            if (doneStatus != null) return doneStatus;
            return null;
        }
    }

    static String titleDir(String titleId, String name) throws IOException {
        if (titleId == null || !TITLE.matcher(titleId).matches()) throw new IOException(CloudText.KEY_ONLY.get("cloud_err_bad_title", titleId));
        String id = titleId.toUpperCase(java.util.Locale.ROOT);
        String safe = safeName(name);
        return CloudConfig.ROOT + "/" + (safe.isEmpty() ? id : id + "-" + safe);
    }

    /** A folder name usable on WebDAV: keeps Chinese and letters, drops characters servers reject */
    static String safeName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ").replaceAll("\\s+", " ").trim();
        while (s.endsWith(".") || s.endsWith(" ")) s = s.substring(0, s.length() - 1);
        if (s.length() > 80) s = s.substring(0, 80).trim();
        return s;
    }


    /** Checks one game without changing anything: local snapshot hash, base, remote hash, and the decision */
    static State inspect(Context c, CloudWebDav dav, String titleId, String name, File save) {
        return inspect(c, dav, titleId, name, save, true);
    }

    /**
     * fetchRemote=false is a read-only overview (HEAD only, no download, no decision): entering the cloud page
     * never transfers or changes a save. fetchRemote=true is used when the player taps Sync, to decide three-way.
     */
    static State inspect(Context c, CloudWebDav dav, String titleId, String name, File save, boolean fetchRemote) {
        State s = new State(titleId, name, CloudTextAndroid.of(c));
        try {
            String dir = titleDir(titleId, name);
            CloudWebDav.Info info = dav.head(dir + "/" + FILE);
            if (info == null) {
                // Older saves used <title ID> alone: keep matching them so existing cloud saves are not duplicated
                String legacy = CloudConfig.ROOT + "/" + titleId.toUpperCase(java.util.Locale.ROOT);
                if (!legacy.equals(dir)) {
                    info = dav.head(legacy + "/" + FILE);
                    if (info != null) dir = legacy;
                }
            }
            s.remoteDir = info != null ? dir : null;
            String path = info != null ? dir + "/" + FILE : null;
            s.baseHash = readBase(c, titleId);
            long baseModified = readBaseModified(c, titleId);
            if (save != null && save.isDirectory()) {
                Map<String, File> parts = SaveStore.parts(save);
                SaveStore.Manifest local = SaveStore.scanParts(parts);
                s.hasLocal = local.files > 0;
                s.localBytes = local.bytes;
                s.localFiles = local.files;
                s.localSaved = newest(parts);
                if (s.hasLocal) s.localHash = hash(local);
            }
            if (info != null) {
                s.hasRemote = info.length > 0;
                s.remoteSaved = info.modified;
                s.remoteBytes = info.length;
                // Nothing changed on either side since the last sync: no need to download the remote zip
                if (s.hasLocal && s.hasRemote && s.localHash.equals(s.baseHash) && baseModified == info.modified) {
                    s.remoteHash = s.baseHash;
                    s.action = CloudDecision.Action.KEEP;
                    return s;
                }
                if (!fetchRemote) {
                    if (s.hasLocal && s.hasRemote) s.checkPending = true;
                    return s;
                }
                if (s.hasRemote) {
                    File tmp = new File(tmpDir(c), "remote-" + titleId + "-" + tag() + ".dmsync");
                    dav.get(path, new FileOutputStream(tmp), null);
                    s.cachedRemote = tmp;
                    s.remoteHash = hashOfZip(c, tmp);
                    s.remoteBytes = tmp.length();
                }
            }
            s.action = CloudDecision.decide(s.localHash, s.baseHash, s.remoteHash);
        } catch (IOException | RuntimeException e) {
            s.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        return s;
    }

    /** Applies a decision; for CONFLICT the caller passes useLocal (true: upload local, false: restore cloud) */
    static void apply(Context c, CloudWebDav dav, String titleId, File save, File backups, State s, boolean useLocal,
                      CloudWebDav.Progress progress) throws IOException {
        if (s.action == CloudDecision.Action.KEEP) return;
        boolean upload = s.action == CloudDecision.Action.PUSH || (s.action == CloudDecision.Action.CONFLICT && useLocal);
        if (upload) push(c, dav, s, save, backups, progress);
        else pull(c, dav, s, save, backups, progress);
    }

    private static String targetDir(State s) throws IOException {
        return s.remoteDir != null ? s.remoteDir : titleDir(s.titleId, s.name);
    }

    private static void push(Context c, CloudWebDav dav, State s, File save, File backups,
                             CloudWebDav.Progress progress) throws IOException {
        String titleId = s.titleId;
        String stamp = SaveUi.stamp() + "-cloud";
        SaveStore.Backup b = SaveStore.backup(save, backups, stamp);
        File dir = tmpDir(c);
        File zip = new File(dir, "push-" + titleId + "-" + tag() + ".dmsync");
        try {
            try (OutputStream out = new FileOutputStream(zip)) { SaveZip.write(b.dir, out); }
            String path = targetDir(s) + "/" + FILE;
            dav.mkdirs(targetDir(s));
            try (InputStream in = new FileInputStream(zip)) {
                dav.put(path, in, zip.length(), progress);
            }
            CloudWebDav.Info info = dav.head(path);
            writeBase(c, titleId, hash(SaveStore.scan(b.dir)), info == null ? 0 : info.modified);
        } finally {
            if (!zip.delete()) zip.deleteOnExit();
        }
    }

    private static void pull(Context c, CloudWebDav dav, State s, File save, File backups,
                             CloudWebDav.Progress progress) throws IOException {
        String titleId = s.titleId;
        File dir = tmpDir(c);
        File zip = s.cachedRemote;
        if (zip == null || !zip.isFile()) {
            zip = new File(dir, "pull-" + titleId + "-" + tag() + ".dmsync");
            try (OutputStream out = new FileOutputStream(zip)) { dav.get(targetDir(s) + "/" + FILE, out, progress); }
        }
        File stage = new File(dir, "stage-" + titleId + "-" + tag());
        if (stage.exists()) SaveStore.deleteTree(stage);
        try {
            SaveZip.unpack(new FileInputStream(zip), stage);
            File from = SaveZip.importRoot(stage);
            String hash = hash(SaveStore.scan(from));
            SaveStore.restore(from, save, backups, SaveUi.stamp() + "-cloud");
            writeBase(c, titleId, hash, s.remoteSaved);
        } finally {
            SaveStore.deleteTree(stage);
            if (s.cachedRemote == null && zip.exists() && !zip.delete()) zip.deleteOnExit();
        }
    }

    /** The canonical content hash of a save's manifest: relative path, type, SHA-256 and size */
    static String hash(SaveStore.Manifest m) throws IOException {
        try {
            MessageDigest h = MessageDigest.getInstance("SHA-256");
            for (Map.Entry<String, String> e : m.entries.entrySet()) {
                h.update(e.getKey().getBytes(StandardCharsets.UTF_8));
                h.update((byte) '\t');
                h.update(e.getValue().getBytes(StandardCharsets.UTF_8));
                h.update((byte) '\n');
            }
            return SaveZip.hex(h.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** The content hash of a downloaded save.dmsync zip (SaveZip's verified backup layout) */
    private static String hashOfZip(Context c, File zip) throws IOException {
        File stage = new File(tmpDir(c), "inspect-" + tag());
        if (stage.exists()) SaveStore.deleteTree(stage);
        try {
            SaveZip.unpack(new FileInputStream(zip), stage);
            return hash(SaveStore.scan(SaveZip.importRoot(stage)));
        } finally {
            SaveStore.deleteTree(stage);
        }
    }

    private static long newest(Map<String, File> parts) {
        long t = 0;
        for (File p : parts.values()) {
            File[] all = p.listFiles();
            if (all != null) for (File f : all) if (f.lastModified() > t) t = f.lastModified();
        }
        return t;
    }

    private static String tag() { return Long.toString(System.nanoTime(), 36); }

    private static File baseFile(Context c, String titleId) { return new File(new File(c.getApplicationContext().getFilesDir(), BASE), titleId + ".hash"); }
    private static File tmpDir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), TMP);
        if (!d.isDirectory() && !d.mkdirs()) throw new IllegalStateException(CloudTextAndroid.of(c).get("cloud_err_make_cloud"));
        return d;
    }

    private static String readBase(Context c, String titleId) {
        String[] rec = base(c, titleId);
        return rec == null ? null : rec[0];
    }

    private static long readBaseModified(Context c, String titleId) {
        String[] rec = base(c, titleId);
        if (rec == null || rec.length < 2) return 0;
        try { return Long.parseLong(rec[1]); } catch (NumberFormatException e) { return 0; }
    }

    private static String[] base(Context c, String titleId) {
        File f = baseFile(c, titleId);
        if (!f.isFile()) return null;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim();
            String[] p = s.split(":");
            return p.length == 2 && p[0].matches("[0-9a-f]{64}") ? p : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeBase(Context c, String titleId, String hash, long remoteModified) throws IOException {
        File f = baseFile(c, titleId), dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make the cloud base folder");
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write((hash + ":" + remoteModified).getBytes(StandardCharsets.US_ASCII));
            o.getFD().sync();
        }
        if (!tmp.renameTo(f)) throw new IOException(CloudTextAndroid.of(c).get("cloud_err_store_base"));
    }
}
