package dev.peanuts.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;

/**
 * Nutstore's sign-in, encrypted under an Android Keystore key that never leaves the device (the same scheme as
 * NextendoStore): files/cloud/nutstore.cred, AES-GCM with a fresh IV, one record for the device.
 * A record that cannot be decrypted (app data restored on another phone, where the key is not) reads as signed out.
 * The password is never logged or written in the clear.
 *
 * The cloud layout is fixed: /dav/saves/switch/nxnative.android.peanutstation/&lt;title ID&gt;/save.dmsync.
 */
final class CloudConfig {
    private CloudConfig() {}

    static final String ENDPOINT = CloudWebDav.NUTSTORE;
    static final String ROOT = "/saves/switch/nxnative.android.peanutstation";
    private static final String DIR = "cloud", FILE = "nutstore.cred", KEY = "peanuts_nutstore_cloud";

    static boolean signedIn(Context c) { return account(c) != null; }

    static boolean enabled(Context c) { return Prefs.of(c).getBoolean("cloud_enabled", true); }

    static void enabled(Context c, boolean on) {
        Prefs.of(c).edit().putBoolean("cloud_enabled", on).apply();
        CloudTasks.invalidate();
    }

    /** The account's email, or null when signed out */
    static String account(Context c) {
        String[] rec = read(c);
        return rec == null ? null : rec[0];
    }

    static CloudWebDav dav(Context c) {
        if (!enabled(c)) return null;
        String[] rec = read(c);
        if (rec == null) return null;
        try {
            CloudWebDav dav = new CloudWebDav(ENDPOINT, rec[0], rec[1], CloudTextAndroid.of(c), m -> android.util.Log.i("peanuts-cloud", m));
            // Only a credential already present at upgrade may inherit the old, unscoped hashes.
            if (!Prefs.of(c).contains("cloud_legacy_owner"))
                Prefs.of(c).edit().putString("cloud_legacy_owner", dav.accountId).commit();
            return dav;
        }
        catch (IOException e) { return null; }
    }

    /** Checks the account with Nutstore, then stores it */
    static void signIn(Context c, String email, String appPassword) throws IOException {
        String user = email == null ? "" : email.trim();
        CloudText.Source t = CloudTextAndroid.of(c);
        if (!user.contains("@") || user.contains(" ") || user.length() < 5 || user.length() > 128)
            throw new IOException(t.get("cloud_login_bad_email"));
        if (appPassword == null || appPassword.trim().isEmpty())
            throw new IOException(t.get("cloud_login_bad_password"));
        CloudWebDav dav = new CloudWebDav(ENDPOINT, user, appPassword, t);
        dav.check();
        if (!Prefs.of(c).contains("cloud_legacy_owner"))
            Prefs.of(c).edit().putString("cloud_legacy_owner", "").commit();
        write(c, user, appPassword);
    }

    static void signOut(Context c) {
        CloudTasks.invalidate();
        File f = file(c);
        if (f.exists() && !f.delete()) android.util.Log.w("peanuts-cloud", "could not remove the cloud credential");
    }

    private static String[] read(Context c) {
        File f = file(c);
        if (!f.isFile()) return null;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim();
            String[] p = s.split(":");
            if (p.length != 3 || !p[0].equals("1")) return null;
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[1], Base64.NO_WRAP)));
            String plain = new String(ci.doFinal(Base64.decode(p[2], Base64.NO_WRAP)), StandardCharsets.UTF_8);
            int cut = plain.indexOf('\n');
            if (cut < 1) return null;
            return new String[] { plain.substring(0, cut), plain.substring(cut + 1) };
        } catch (Exception e) {
            android.util.Log.w("peanuts-cloud", "a cloud credential does not read (" + e.getClass().getSimpleName() + "): as signed out");
            return null;
        }
    }

    private static void write(Context c, String email, String appPassword) throws IOException {
        File f = file(c), dir = f.getParentFile(), tmp = new File(f.getPath() + ".tmp");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(CloudTextAndroid.of(c).get("cloud_err_make_cloud"));
        try {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, key());
            byte[] ct = ci.doFinal((email + "\n" + appPassword).getBytes(StandardCharsets.UTF_8));
            String out = "1:" + Base64.encodeToString(ci.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
            try (FileOutputStream o = new FileOutputStream(tmp)) {
                o.write(out.getBytes(StandardCharsets.US_ASCII));
                o.getFD().sync();
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(CloudTextAndroid.of(c).get("cloud_err_encrypt", e.getClass().getSimpleName()));
        }
        if (!tmp.renameTo(f)) throw new IOException(CloudTextAndroid.of(c).get("cloud_err_store_cred"));
    }

    private static File file(Context c) { return new File(new File(c.getApplicationContext().getFilesDir(), DIR), FILE); }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        KeyStore.Entry e = ks.getEntry(KEY, null);
        if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }
}
