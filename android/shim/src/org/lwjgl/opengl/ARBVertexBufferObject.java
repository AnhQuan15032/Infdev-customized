package org.lwjgl.opengl;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/** Android shim: VBOs are emulated as Java byte arrays. */
public final class ARBVertexBufferObject {
    private ARBVertexBufferObject() {
    }

    public static void glGenBuffersARB(IntBuffer ids) {
        GL11.fakeGenBuffers(ids);
    }

    public static void glBindBufferARB(int target, int id) {
        GL11.bindBuffer(target, id);
    }

    public static void glBufferDataARB(int target, ByteBuffer data, int usage) {
        GL11.bufferData(target, data);
    }

    public static void glDeleteBuffersARB(IntBuffer ids) {
        GL11.deleteBuffers(ids);
    }
}
