// PEANUTS: WebDAV path and date rules on the JVM (peanuts/tests/test_cloud_sync.py)
package dev.nxnative.android;

public final class CloudWebDavJvmTest {
    private static int n;

    private static void yes(boolean b, String what) { n++; if (!b) throw new AssertionError(what); }

    private static void bad(String path) {
        try { CloudWebDav.checkPath(path); throw new AssertionError("accepted " + path); }
        catch (java.io.IOException expected) { n++; }
    }

    private static void good(String path) throws Exception { CloudWebDav.checkPath(path); n++; }

    public static void main(String[] a) throws Exception {
        good("/");
        good("/saves/switch/nxnative.android.peanutstation/01007EF00011E000/save.dmsync");
        good("/saves/switch/nxnative.android.peanutstation/01007EF00011E000");
        good("/saves/switch/nxnative.android.peanutstation/01007EF00011E000-塞尔达传说 旷野之息");
        bad(null);
        bad("");
        bad("saves/switch");
        bad("/saves//switch");
        bad("/saves/switch/");
        bad("/saves/..");
        bad("/saves/%2e%2e");
        bad("/saves/../secret");
        good("/saves/a b");
        good("/saves/中文");
        bad("/saves/a\\b");
        bad("/saves/a:b");

        // RFC 1123 and ISO-8601
        yes(CloudWebDav.date("Thu, 24 Dec 2026 10:00:00 GMT") == CloudWebDav.date("2026-12-24T10:00:00Z"), "date formats agree");
        yes(CloudWebDav.date("2026-12-24T10:00:00Z") > CloudWebDav.date("2026-12-23T10:00:00Z"), "dates ordered");
        yes(CloudWebDav.date("nonsense") == 0, "bad date is 0");
        yes(CloudWebDav.date(null) == 0, "null date is 0");

        // https only, credentials required
        try { new CloudWebDav("http://dav.jianguoyun.com/dav/", "a@b.c", "pw"); throw new AssertionError("accepted http"); }
        catch (java.io.IOException expected) { n++; }
        try { new CloudWebDav("https://dav.jianguoyun.com/dav", "a@b.c", "pw"); throw new AssertionError("accepted no trailing slash"); }
        catch (java.io.IOException expected) { n++; }
        try { new CloudWebDav(CloudWebDav.NUTSTORE, "a@b.c", ""); throw new AssertionError("accepted empty password"); }
        catch (java.io.IOException expected) { n++; }
        new CloudWebDav(CloudWebDav.NUTSTORE, "a@b.c", "app-password");
        n++;
    }
}
