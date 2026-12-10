package org.lwjgl.input;

import java.nio.IntBuffer;

/** Android shim: no game controllers; create() is a no-op. */
public final class Controllers {
    private Controllers() {
    }

    public static void create() {
    }

    public static void destroy() {
    }

    public static void poll() {
    }

    public static int getControllerCount() {
        return 0;
    }

    public static Object getController(int index) {
        return null;
    }

    public static void clearControllers() {
    }

    public static void readBuffer(IntBuffer buffer) {
    }
}
