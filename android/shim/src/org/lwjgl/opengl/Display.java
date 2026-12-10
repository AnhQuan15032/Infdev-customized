package org.lwjgl.opengl;

import infdev.android.AndroidGL;
import infdev.android.InputBridge;
import org.lwjgl.LWJGLException;

/**
 * Android shim: windowing backed by an Android Surface + EGL (see
 * infdev.android.AndroidGL). All display state lives in AndroidGL so the
 * Activity can drive it.
 */
public final class Display {
    private static DisplayMode mode = new DisplayMode(854, 480);
    private static String title = "";

    private Display() {
    }

    public static void create() throws LWJGLException {
        AndroidGL.ensureContext();
    }

    public static void create(DisplayMode m) throws LWJGLException {
        if (m != null) {
            mode = m;
        }
        AndroidGL.ensureContext();
    }

    public static void destroy() {
        AndroidGL.destroy();
    }

    public static void update() {
        // vsync handled by eglSwapBuffers
    }

    public static void swapBuffers() {
        AndroidGL.swap();
    }

    public static boolean isCloseRequested() {
        return AndroidGL.isSurfaceLost();
    }

    public static boolean isActive() {
        return AndroidGL.isActive();
    }

    public static boolean isDirty() {
        return false;
    }

    public static void setDisplayMode(DisplayMode m) throws LWJGLException {
        if (m != null) {
            mode = m;
        }
    }

    public static DisplayMode getDisplayMode() {
        int[] sz = AndroidGL.getSize();
        if (sz[0] > 0 && sz[1] > 0) {
            mode = new DisplayMode(sz[0], sz[1]);
        }
        return mode;
    }

    public static DisplayMode getDesktopDisplayMode() {
        return getDisplayMode();
    }

    public static void setFullscreen(boolean fullscreen) throws LWJGLException {
        // the Android activity is always fullscreen
    }

    public static void setTitle(String t) {
        title = t == null ? "" : t;
    }

    public static String getTitle() {
        return title;
    }

    public static void setParent(java.awt.Canvas parent) throws LWJGLException {
        // not used on Android (the game passes a null canvas)
    }

    public static void setVSyncEnabled(boolean vsync) {
    }

    public static void setResizable(boolean resizable) {
    }

    public static boolean isFullscreen() {
        return true;
    }

    public static int getWidth() {
        return getDisplayMode().getWidth();
    }

    public static int getHeight() {
        return getDisplayMode().getHeight();
    }

    /** Android bridge: called by InputBridge/MainActivity. */
    public static void setCloseRequested() {
        AndroidGL.requestClose();
    }
}
