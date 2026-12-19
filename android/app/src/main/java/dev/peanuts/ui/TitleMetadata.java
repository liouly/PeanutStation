package dev.peanuts.ui;

import dev.nxnative.android.R;

import android.app.Activity;
import android.content.Context;
import android.icu.text.Transliterator;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.JsonReader;
import android.util.JsonToken;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Offline, locale-specific display metadata. Never changes the scanner's identity or the build profile. */
final class TitleMetadata {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final String ROOT = "https://raw.githubusercontent.com/blawar/titledb/master/";
    private static final Set<String> TEXT = Set.of("name","intro","description","publisher","developer","category");
    private static final Set<String> OTHER = Set.of("id","isDemo","iconUrl","bannerUrl","releaseDate","numberOfPlayers","languages","screenshots");
    private static volatile Map<String,JSONObject> data = Collections.emptyMap();
    private static final Set<String> requested = new HashSet<>();
    private static String locale = "", busy = "", progress = "";
    private static long synced;
    private static WeakReference<android.widget.TextView> row = new WeakReference<>(null);

    static JSONObject get(String id) { return id == null ? null : data.get(id.toUpperCase(Locale.ROOT)); }
    // The game process has no launcher catalog in memory. Only called on the artwork worker.
    static String launchBanner(Context c, String id) {
        if (id == null) return "";
        id = id.toUpperCase(Locale.ROOT);
        JSONObject item = get(id);
        if (item == null) {
            String key = region(c);
            try {
                byte[] saved = new AtomicFile(catalog(c, key)).readFully();
                item = new JSONObject(new String(saved, StandardCharsets.UTF_8)).optJSONObject(id);
            } catch (IOException | org.json.JSONException missing) { /* Try the APK below. */ }
            if (item == null) item = bundled(c,key,Collections.singleton(id)).get(id);
        }
        return item == null ? "" : item.optString("bannerUrl");
    }
    static String name(String id, String fallback) {
        JSONObject item = get(id);
        return item == null ? fallback : item.optString("name",fallback);
    }

    private static String region(Context c) { return AppLanguage.chinese(c) ? "HK.zh" : "US.en"; }
    private static File catalog(Context c, String key) { return new File(c.getFilesDir(),"titles-"+key+".json"); }
    private static File local(Context c, String key) { return new File(c.getExternalFilesDir(null),"TitleDB/"+key+".json"); }

    static void load(Activity a) {
        String key = region(a);
        if (key.equals(locale)) return;
        locale = key;
        requested.clear();
        data = Collections.emptyMap();
        synced = 0;
        Context c = a.getApplicationContext();
        IO.execute(() -> {
            try {
                JSONObject saved = new JSONObject(new String(new AtomicFile(catalog(c,key)).readFully(),StandardCharsets.UTF_8));
                Map<String,JSONObject> items = new HashMap<>();
                for (Iterator<String> it = saved.keys(); it.hasNext();) {
                    String id = it.next();
                    items.put(id, saved.getJSONObject(id));
                }
                publish(key, items, catalog(c,key).lastModified());
            } catch (Exception missing) {
                if (local(c,key).isFile()) UI.post(() -> {
                    if (key.equals(locale) && busy.isEmpty()) sync(c,key,true);
                });
            }
        });
    }

    // Called with the complete scan, before sorting, search or the active home filter.
    static void include(Context context, Set<String> ids) {
        Set<String> missing = new HashSet<>();
        for (String id : ids) {
            if (id == null) continue;
            id = id.toUpperCase(Locale.ROOT);
            if (!data.containsKey(id) && requested.add(id)) missing.add(id);
        }
        if (missing.isEmpty()) return;
        Context c = context.getApplicationContext();
        String key = locale;
        IO.execute(() -> {
            Map<String,JSONObject> found = bundled(c,key,missing);
            android.util.Log.i("TitleDB", "APK " + key + " matched " + found.size() + "/" + missing.size());
            UI.post(() -> {
                if (!key.equals(locale)) return;
                Map<String,JSONObject> merged = new HashMap<>(data);
                found.forEach(merged::putIfAbsent);
                if (merged.size() != data.size()) {
                    data = merged;
                    Library.metadataChanged();
                }
                updateRow();
            });
        });
    }

    private static Map<String,JSONObject> bundled(Context c, String key, Set<String> ids) {
        Map<String,JSONObject> result = new HashMap<>();
        Map<String,Set<String>> buckets = new HashMap<>();
        for (String id : ids) if (id.matches("[0-9A-F]{16}"))
            buckets.computeIfAbsent(id.substring(4,6), k -> new HashSet<>()).add(id);
        for (String bucket : buckets.keySet()) {
            Set<String> wanted = buckets.get(bucket);
            for (String region : new String[]{key, key.equals("HK.zh") ? "US.en" : "HK.zh"}) {
                if (wanted.isEmpty()) break;
                String path = "TitleDB/" + region + "/" + bucket + ".json";
                try (InputStream in = c.getAssets().open(path)) {
                    Map<String,JSONObject> found = parse(in,wanted,region.equals("HK.zh"));
                    result.putAll(found);
                    wanted.removeAll(found.keySet());
                } catch (Exception e) {
                    android.util.Log.w("TitleDB","Cannot read " + path,e);
                }
            }
        }
        return result;
    }

    private static void publish(String key, Map<String,JSONObject> items, long stamp) {
        UI.post(() -> {
            if (!key.equals(locale)) return;
            // A local import or online sync may cover only part of the current scan.
            Map<String,JSONObject> merged = new HashMap<>(data);
            merged.putAll(items);
            data = merged;
            synced = stamp;
            Library.metadataChanged();
            updateRow();
        });
    }

    static PUi.Setting setting(Activity a) {
        load(a);
        PUi.Setting s = new PUi.Setting(a,"","Sync game info",Haptics.on(Haptics.Word.CLICK,v -> {
            String key = region(a);
            if (!busy.isEmpty()) {
                Toasts.makeText(a,progress,Toast.LENGTH_SHORT).show();
                return;
            }
            Sheet dialog = new Sheet(a).setTitle("Sync game info")
                    .setMessage(AppLanguage.get(a, R.string.sync_info)
                            + "\n\n" + AppLanguage.get(a, R.string.dialog_catalog, key))
                    .setPositiveButton(AppLanguage.get(a, R.string.sync_now),(d,i) -> sync(a.getApplicationContext(),key,false))
                    .setNegativeButton("Cancel",null);
            if (local(a,key).isFile()) dialog.setNeutralButton(AppLanguage.get(a, R.string.sync_local), (d,i) -> sync(a.getApplicationContext(),key,true));
            dialog.show();
        })).chevron(a);
        s.value("TitleDB");
        row = new WeakReference<>(s.value);
        updateRow();
        return s;
    }

    private static void updateRow() {
        android.widget.TextView s = row.get();
        if (s == null) return;
        Context c = s.getContext();
        if (busy.equals(locale)) { s.setText(progress); return; }
        String base = AppLanguage.get(c, R.string.sync_region);
        if (synced != 0) base += "  ·  " + matches(c) + "  ·  " +
                android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",synced);
        else base += AppLanguage.get(c, R.string.sync_pending) + "  ·  " + matches(c);
        s.setText(base);
    }

    private static String matches(Context c) {
        Set<String> ids = Library.libraryIds();
        if (ids.isEmpty()) return AppLanguage.get(c, R.string.sync_records, data.size());
        int n = 0;
        for (String id : ids) if (data.containsKey(id)) n++;
        return AppLanguage.get(c, R.string.sync_matches, n, ids.size());
    }

    private static void sync(Context c, String key, boolean offline) {
        if (!busy.isEmpty()) return;
        busy = key;
        boolean zh = key.equals("HK.zh");
        progress = AppLanguage.get(c, R.string.sync_start);
        updateRow();
        Set<String> wanted = Library.libraryIds();
        IO.execute(() -> {
            HttpURLConnection http = null;
            boolean success = false;
            try {
                wanted.addAll(Upstream.profiles().keySet());
                if (!offline) {
                    http = connect(ROOT+key+".json");
                }
                Map<String,JSONObject> items;
                try (InputStream in = offline ? new FileInputStream(local(c,key)) : http.getInputStream()) {
                    items = parse(new FilterInputStream(in) {
                        long bytes, next;
                        @Override public int read(byte[] b,int off,int len) throws IOException {
                            int n = super.read(b,off,len);
                            if (n > 0) bytes += n;
                            if (bytes > 200_000_000L) throw new IOException("Catalog too large");
                            if (bytes >= next) {
                                next = bytes + 500_000;
                                String value = AppLanguage.get(c, R.string.sync_progress, String.format(Locale.ROOT,"%.1f MB",bytes / 1e6));
                                UI.post(() -> { progress = value; updateRow(); });
                            }
                            return n;
                        }
                    },wanted,zh);
                }
                if (items.isEmpty()) throw new IOException("No matching titles");
                AtomicFile out = new AtomicFile(catalog(c,key));
                FileOutputStream file = out.startWrite();
                try {
                    file.write(new JSONObject(items).toString().getBytes(StandardCharsets.UTF_8));
                    out.finishWrite(file);
                } catch (Exception e) { out.failWrite(file); throw e; }
                publish(key,items,catalog(c,key).lastModified());
                success = true;
            } catch (Exception e) {
                android.util.Log.w("TitleDB","Sync failed for "+key,e);
            } finally {
                if (http != null) http.disconnect();
                boolean ok = success;
                UI.post(() -> {
                    busy = "";
                    updateRow();
                    if (!locale.equals(key)) { locale = ""; Library.reloadMetadata(); return; }
                    String message = ok ? AppLanguage.get(c, R.string.sync_complete, matches(c))
                            : AppLanguage.get(c, R.string.sync_failure);
                    Toasts.makeText(c,message,Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    static HttpURLConnection connect(String address) throws IOException {
        HttpURLConnection h = (HttpURLConnection)new URL(address).openConnection();
        h.setConnectTimeout(12000);
        h.setReadTimeout(24000);
        h.setInstanceFollowRedirects(false);
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP "+h.getResponseCode());
            return h;
        } catch (IOException e) { h.disconnect(); throw e; }
    }

    // TitleDB is keyed by eShop product, so several editions can share one Switch title ID.
    private static Map<String,JSONObject> parse(InputStream in, Set<String> wanted, boolean zh) throws Exception {
        Map<String,JSONObject> items = new HashMap<>();
        try (JsonReader r = new JsonReader(new InputStreamReader(new BufferedInputStream(in,65536),StandardCharsets.UTF_8))) {
            r.beginObject();
            while (r.hasNext()) {
                r.nextName();
                if (r.peek()!=JsonToken.BEGIN_OBJECT) { r.skipValue(); continue; }
                r.beginObject();
                JSONObject o = new JSONObject();
                boolean skip = false;
                while (r.hasNext()) {
                    String k = r.nextName();
                    if (skip || !(TEXT.contains(k) || OTHER.contains(k))) { r.skipValue(); continue; }
                    JsonToken t = r.peek();
                    if (t==JsonToken.STRING || t==JsonToken.NUMBER) {
                        String value = r.nextString().trim();
                        if (k.equals("id")) {
                            value = value.toUpperCase(Locale.ROOT);
                            skip = !wanted.contains(value);
                        }
                        if (!value.isEmpty()) o.put(k,value);
                    } else if (t==JsonToken.BEGIN_ARRAY) {
                        JSONArray values = new JSONArray();
                        r.beginArray();
                        while (r.hasNext()) {
                            if (r.peek()==JsonToken.STRING && values.length()<32) values.put(r.nextString());
                            else r.skipValue();
                        }
                        r.endArray();
                        if (values.length()>0) o.put(k, k.equals("screenshots") ? values : join(values));
                    } else if (t==JsonToken.BOOLEAN) o.put(k,r.nextBoolean());
                    else r.skipValue();
                }
                r.endObject();
                String id = o.optString("id"), name = o.optString("name");
                if (skip || !wanted.contains(id) || name.isEmpty() || o.optBoolean("isDemo")
                        || name.matches("(?is).*(switch[™® ]*2|擴充票|套裝版|組合（|GP付与用|\\+.*(pass|dlc)).*")) continue;
                if (!items.containsKey(id) || score(o)>score(items.get(id))) items.put(id,o);
            }
            r.endObject();
            if (r.peek()!=JsonToken.END_DOCUMENT) throw new IOException("Trailing JSON");
        }
        if (zh && !items.isEmpty()) {
            try {
                Transliterator convert = Transliterator.getInstance("Traditional-Simplified");
                for (JSONObject o : items.values()) for (String k : TEXT)
                    if (o.has(k)) o.put(k,convert.transliterate(o.getString(k)));
            } catch (RuntimeException unavailable) { /* Keep original HK text on devices missing ICU data. */ }
        }
        return items;
    }

    private static String join(JSONArray values) {
        Set<String> parts = new LinkedHashSet<>();
        for (int i=0;i<values.length();i++) parts.add(values.optString(i));
        return String.join(" · ",parts);
    }

    private static int score(JSONObject o) {
        return (o.has("screenshots") ? 8 : 0) + (o.has("publisher") ? 4 : 0) +
                (o.has("intro") ? 2 : 0) + (o.has("bannerUrl") ? 1 : 0);
    }
}
