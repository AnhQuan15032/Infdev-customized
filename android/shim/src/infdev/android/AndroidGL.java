package infdev.android;

import android.opengl.GLSurfaceView;
import android.view.Surface;
import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.egl.EGLSurface;

/**
 * EGL bridge. The game thread creates the GL context on first
 * {@code Display.create()} (via ensureContext) against the SurfaceView's
 * surface; the Activity publishes/clears the surface.
 */
public final class AndroidGL {
    private static final Object LOCK = new Object();
    private static Surface surface;
    private static int width;
    private static int height;
    private static boolean surfaceLost;
    private static boolean active;

    private static EGL10 egl;
    private static EGLDisplay display;
    private static EGLContext context;
    private static EGLSurface eglSurface;
    private static EGLConfig config;

    private AndroidGL() {
    }

    /** Called on the UI thread when the surface becomes available. */
    public static void setSurface(Surface s, int w, int h) {
        synchronized (LOCK) {
            surface = s;
            width = w;
            height = h;
            surfaceLost = false;
            LOCK.notifyAll();
        }
    }

    /** Called on the UI thread when the surface is destroyed. */
    public static void clearSurface() {
        synchronized (LOCK) {
            surface = null;
            surfaceLost = true;
            LOCK.notifyAll();
        }
    }

    public static boolean isSurfaceLost() {
        synchronized (LOCK) {
            return surfaceLost;
        }
    }

    public static boolean isActive() {
        return active && !isSurfaceLost();
    }

    public static void requestClose() {
        synchronized (LOCK) {
            surfaceLost = true;
            LOCK.notifyAll();
        }
    }

    public static int[] getSize() {
        synchronized (LOCK) {
            return new int[]{width, height};
        }
    }

    /** Called from the game thread by Display.create(). */
    public static void ensureContext() throws org.lwjgl.LWJGLException {
        CrashLog.stage("Display.create: waiting for surface");
        synchronized (LOCK) {
            long deadline = System.currentTimeMillis() + 15000L;
            while (surface == null && !surfaceLost) {
                long wait = deadline - System.currentTimeMillis();
                if (wait <= 0) {
                    throw new org.lwjgl.LWJGLException("no rendering surface");
                }
                try {
                    LOCK.wait(wait);
                } catch (InterruptedException e) {
                    throw new org.lwjgl.LWJGLException("interrupted");
                }
            }
            if (surface == null) {
                throw new org.lwjgl.LWJGLException("surface lost");
            }
        }
        try {
            initEgl();
            active = true;
            CrashLog.stage("GL context ready");
        } catch (Throwable t) {
            active = false;
            throw new org.lwjgl.LWJGLException("EGL init failed: " + t, t);
        }
    }

    private static void initEgl() throws Exception {
        egl = (EGL10) EGLContext.getEGL();
        display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);
        if (display == null || !egl.eglInitialize(display, new int[2])) {
            throw new IllegalStateException("eglInitialize failed");
        }
        int[] attribs = {
                EGL10.EGL_RENDERABLE_TYPE, 1 /* EGL_OPENGL_ES_BIT */,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] num = new int[1];
        if (!egl.eglChooseConfig(display, attribs, configs, 1, num) || num[0] < 1) {
            throw new IllegalStateException("eglChooseConfig failed");
        }
        config = configs[0];
        Surface s;
        int w, h;
        synchronized (LOCK) {
            s = surface;
            w = width;
            h = height;
        }
        eglSurface = egl.eglCreateWindowSurface(display, config, s, null);
        if (eglSurface == null) {
            throw new IllegalStateException("eglCreateWindowSurface failed");
        }
        int[] ctxAttrs = {0x3098 /* EGL_CONTEXT_CLIENT_VERSION */, 1, EGL10.EGL_NONE};
        context = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttrs);
        if (context == null) {
            throw new IllegalStateException("eglCreateContext failed");
        }
        if (!egl.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
            throw new IllegalStateException("eglMakeCurrent failed: 0x"
                    + Integer.toHexString(egl.eglGetError()));
        }
        CrashLog.stage("makeCurrent ok");
        // (no eglSwapInterval in the EGL10 Java binding; the window
        // surface swaps are vsync'd by default on Android)
    }

    private static boolean firstSwapDone;

    /** Called from the game thread by Display.swapBuffers(). */
    public static void swap() {
        if (egl == null || eglSurface == null) {
            return;
        }
        if (!firstSwapDone) {
            firstSwapDone = true;
            CrashLog.stage("first frame");
        }
        synchronized (LOCK) {
            if (surface == null) {
                surfaceLost = true;
                return;
            }
        }
        if (!egl.eglSwapBuffers(display, eglSurface)) {
            int err = egl.eglGetError();
            // 0x3000 = EGL_SUCCESS; surface-related errors end the session
            if (err == 0x300D /* EGL_BAD_SURFACE */
                    || err == 0x300E /* EGL_BAD_CONTEXT */
                    || err == 0x3002 /* EGL_BAD_ACCESS? */) {
                synchronized (LOCK) {
                    surfaceLost = true;
                }
            }
        }
    }

    public static void destroy() {
        active = false;
        try {
            if (egl != null && display != null) {
                egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE,
                        EGL10.EGL_NO_CONTEXT);
                if (eglSurface != null) {
                    egl.eglDestroySurface(display, eglSurface);
                    eglSurface = null;
                }
                if (context != null) {
                    egl.eglDestroyContext(display, context);
                    context = null;
                }
                egl.eglTerminate(display);
            }
        } catch (Throwable ignored) {
        }
        egl = null;
        display = null;
    }
}
