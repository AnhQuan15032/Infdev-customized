package org.lwjgl;

/** Android shim: timer/status helpers (nanoTime based). */
public final class Sys {
    private Sys() {
    }

    public static long getTime() {
        return System.nanoTime() / 1000000L;
    }

    public static long getTimerResolution() {
        return 1000L;
    }

    public static long getTimeMillis() {
        return System.currentTimeMillis();
    }

    public static String getVersion() {
        return "2.9.3-android-shim";
    }

    public static void alert(String title, String message) {
        System.err.println("[alert] " + title + ": " + message);
    }

    public static void putInClipboard(String content) {
    }

    public static String getClipboard() {
        return "";
    }
}
