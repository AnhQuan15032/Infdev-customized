package org.lwjgl.openal;

/**
 * Android shim: device/context lifecycle. Audio playback is implemented by
 * AL10 (mixer thread writing to android.media.AudioTrack).
 */
public final class AL {
    private static boolean created = false;

    private AL() {
    }

    public static void create() {
        created = true;
    }

    public static void destroy() {
        created = false;
        AL10.reset();
    }

    public static boolean isCreated() {
        return created;
    }
}
