package dev.peanuts.app;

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
 * kept per account and title. A real conflict is returned for the player to resolve.
 */
final class CloudSync {
    private CloudSync() {}

    static final String FILE = "save.dmsync";
    private static final Pattern TITLE = Pattern.compile("[0-9A-Fa-f]{16}");
    private static final String BASE = "cloud/base", TMP = "cloud/tmp";

    static final class State implements AutoCloseable {
        final String titleId;
        final String name;
        String localHash, baseHash, remoteHash;
        long localSaved, remoteSaved, remoteBytes;
        long localBytes;
        int localFiles;
        boolean hasLocal, hasRemote, checkPending;
        CloudDecision.Action action = CloudDecision.Action.KEEP;
        String error, doneStatus, remoteDir;
        CloudWebDav.Info remote;
        final CloudText.Source text;
        File cachedRemote;   // downloaded during inspect, reused by pull

        State(String titleId, String name, CloudText.Source text) { this.titleId = titleId; this.name = name; this.text = text; }

        CloudDecision.StateKind kind() {
            return CloudDecision.state(error != null, checkPending,
                    localHash != null, remoteHash != null, baseHash != null, action);
        }

        @Override public void close() {
            if (cachedRemote != null) {
                cachedRemote.delete();
                cachedRemote = null;
            }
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


    /** Checks one game without replacing either save. Matching copies establish a common base. */
    static State inspect(Context c, CloudWebDav dav, String titleId, String name, File save) {
        State s = new State(titleId, name, CloudTextAndroid.of(c));
        try {
            dav.checkActive();
            if (SaveStore.inUse(save) || SaveStore.pending(save))
                throw new IOException(s.text.get("cloud_busy"));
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
            s.remote = info;
            s.remoteDir = info != null ? dir : null;
            String path = info != null ? dir + "/" + FILE : null;
            String[] base = base(c, dav, titleId);
            s.baseHash = base == null ? null : base[0];
            if (save.isDirectory() || SaveStore.device(save).isDirectory()) {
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
                if (s.hasLocal && s.hasRemote && s.localHash.equals(s.baseHash) && info.etag != null
                        && base.length == 3 && info.etag.equals(base[2])) {
                    s.remoteHash = s.baseHash;
                    s.action = CloudDecision.Action.KEEP;
                    return s;
                }
                if (s.hasRemote) {
                    File tmp = new File(tmpDir(c), "remote-" + titleId + "-" + tag() + ".dmsync");
                    s.cachedRemote = tmp;
                    try (OutputStream out = new FileOutputStream(tmp)) { dav.get(path, out, null); }
                    if (tmp.length() != info.length) throw new IOException(s.text.get("cloud_err_truncated"));
                    s.remoteHash = hashOfZip(c, tmp);
                    s.remoteBytes = tmp.length();
                }
            }
            s.action = CloudDecision.decide(s.localHash, s.baseHash, s.remoteHash);
            if (s.action == CloudDecision.Action.KEEP && s.hasLocal && s.hasRemote) {
                dav.checkActive();
                if (base == null || !s.localHash.equals(s.baseHash) || !base[1].equals(Long.toString(s.remoteSaved))
                        || (info.etag != null && (base.length < 3 || !info.etag.equals(base[2]))))
                    writeBase(c, dav, titleId, s.localHash, info);
            }
        } catch (IOException | RuntimeException e) {
            s.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        return s;
    }

    /** Applies a decision; for CONFLICT the caller passes useLocal (true: upload local, false: restore cloud) */
    static void apply(Context c, CloudWebDav dav, String titleId, File save, File backups, State s, boolean useLocal,
                      CloudWebDav.Progress progress) throws IOException {
        dav.checkActive();
        if (s.error != null) throw new IOException(s.error);
        if (s.action == CloudDecision.Action.KEEP) return;
        boolean upload = s.action == CloudDecision.Action.PUSH || (s.action == CloudDecision.Action.CONFLICT && useLocal);
        if (upload) push(c, dav, s, save, backups, progress);
        else pull(c, dav, s, save, backups, progress);
    }

    private static String targetDir(State s) throws IOException {
        return s.remoteDir != null ? s.remoteDir : titleDir(s.titleId, s.name);
    }

    private static void checkVersion(CloudWebDav dav, State s) throws IOException {
        CloudWebDav.Info now = dav.head(targetDir(s) + "/" + FILE);
        if (s.remote == null && now == null) return;
        if (s.remote == null || now == null || now.length != s.remote.length ||
                now.modified != s.remote.modified || !java.util.Objects.equals(now.etag, s.remote.etag)
                || (now.etag == null && now.modified <= 0))
            throw new IOException(s.text.get("cloud_changed"));
    }

    private static void push(Context c, CloudWebDav dav, State s, File save, File backups,
                             CloudWebDav.Progress progress) throws IOException {
        String titleId = s.titleId;
        String stamp = SaveUi.stamp() + "-cloud";
        SaveStore.Backup b = SaveStore.backup(save, backups, stamp);
        if (!s.localHash.equals(hash(SaveStore.scan(b.dir)))) throw new IOException(s.text.get("cloud_changed"));
        File dir = tmpDir(c);
        File zip = new File(dir, "push-" + titleId + "-" + tag() + ".dmsync");
        try {
            try (OutputStream out = new FileOutputStream(zip)) { SaveZip.write(b.dir, out); }
            String path = targetDir(s) + "/" + FILE;
            if (s.remote == null) dav.mkdirs(targetDir(s));
            checkVersion(dav, s);
            try (InputStream in = new FileInputStream(zip)) {
                dav.put(path, in, zip.length(), progress, s.remote);
            }
            CloudWebDav.Info info = dav.head(path);
            if (info == null || info.length != zip.length()) throw new IOException(s.text.get("cloud_changed"));
            dav.checkActive();
            writeBase(c, dav, titleId, s.localHash, info);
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
            try (InputStream in = new FileInputStream(zip)) { SaveZip.unpack(in, stage); }
            File from = SaveZip.importRoot(stage);
            String hash = hash(SaveStore.scan(from));
            if (!hash.equals(s.remoteHash)) throw new IOException(s.text.get("cloud_changed"));
            checkVersion(dav, s);
            SaveStore.restore(from, save, backups, SaveUi.stamp() + "-cloud", () -> {
                dav.checkActive();
                SaveStore.Manifest current = SaveStore.scanParts(SaveStore.parts(save));
                if (!java.util.Objects.equals(s.localHash, current.files == 0 ? null : hash(current)))
                    throw new IOException(s.text.get("cloud_changed"));
            });
            dav.checkActive();
            writeBase(c, dav, titleId, hash, s.remote);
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
            try (InputStream in = new FileInputStream(zip)) { SaveZip.unpack(in, stage); }
            File from = SaveZip.importRoot(stage);
            if (!new File(from.getParentFile(), from.getName() + SaveStore.MANIFEST).isFile())
                throw new IOException(CloudTextAndroid.of(c).get("cloud_err_metadata"));
            SaveStore.Source src = SaveStore.source(from);
            if (src.manifest.files == 0) throw new IOException(CloudTextAndroid.of(c).get("cloud_err_metadata"));
            return hash(src.manifest);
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

    private static String[] base(Context c, CloudWebDav dav, String titleId) {
        File f = baseFile(c, dav.accountId + "/" + titleId);
        if (!f.isFile() && dav.accountId.equals(Prefs.of(c).getString("cloud_legacy_owner", "")))
            f = baseFile(c, titleId);
        if (!f.isFile()) return null;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim();
            String[] p = s.split(":", 3);
            return p.length >= 2 && p[0].matches("[0-9a-f]{64}") ? p : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeBase(Context c, CloudWebDav dav, String titleId, String hash, CloudWebDav.Info info) throws IOException {
        File f = baseFile(c, dav.accountId + "/" + titleId), dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make the cloud base folder");
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write((hash + ":" + info.modified + ":" + (info.etag == null ? "" : info.etag)).getBytes(StandardCharsets.US_ASCII));
            o.getFD().sync();
        }
        if (!tmp.renameTo(f)) throw new IOException(CloudTextAndroid.of(c).get("cloud_err_store_base"));
    }
}
