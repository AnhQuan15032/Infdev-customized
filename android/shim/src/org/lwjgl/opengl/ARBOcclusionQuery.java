package org.lwjgl.opengl;

import java.nio.IntBuffer;

/**
 * Android shim: occlusion queries are answered as "result available, some
 * pixels passed" so every chunk stays visible (no false culling).
 */
public final class ARBOcclusionQuery {
    private ARBOcclusionQuery() {
    }

    public static void glGenQueriesARB(IntBuffer ids) {
        GL11.fakeGenQueries(ids);
    }

    public static void glBeginQueryARB(int target, int id) {
        // no-op: queries always complete instantly with a visible result
    }

    public static void glEndQueryARB(int target) {
    }

    public static void glGetQueryObjectuARB(int id, int pname, IntBuffer params) {
        if (params == null) {
            return;
        }
        params.put(0, pname == 34919 ? 1 : 0x7fffffff);
    }

    public static void glDeleteQueriesARB(IntBuffer ids) {
    }
}
