package org.lwjgl.opengl;

/** Android shim: returns the static capability flags. */
public final class GLContext {
    private static final ContextCapabilities CAPS = new ContextCapabilities();

    private GLContext() {
    }

    public static ContextCapabilities getCapabilities() {
        return CAPS;
    }

    public static boolean useContext(Object context) {
        return true;
    }

    public static void releaseContext(Object context) {
    }
}
