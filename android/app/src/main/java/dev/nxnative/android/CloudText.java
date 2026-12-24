package dev.nxnative.android;

import java.util.Arrays;

/**
 * Resolves cloud UI text by string-resource name, so the pure-Java WebDAV and sync logic can stay on the JVM while
 * the Android app gets every line from AppLanguage (English / Simplified Chinese). See CloudTextAndroid.
 */
final class CloudText {
    private CloudText() {}

    interface Source { String get(String key, Object... args); }

    /** Fallback for the JVM tests: no Android resources here */
    static final Source KEY_ONLY = (key, args) -> args.length == 0 ? key : key + Arrays.toString(args);
}
