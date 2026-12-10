package org.lwjgl.opengl;

/** Android shim: capability flags read by the game. */
public class ContextCapabilities {
    /** Occlusion queries are faked as "always visible" by the shim. */
    public boolean GL_ARB_occlusion_query = true;
    /** Vertex buffer objects are emulated in Java by the shim. */
    public boolean GL_ARB_vertex_buffer_object = true;
    /** NV fog distance is not available; the game uses standard fog. */
    public boolean GL_NV_fog_distance = false;

    public boolean GL_EXT_bgra = false;
    public boolean GL_ARB_texture_non_power_of_two = false;
    public boolean GL_ARB_texture_rectangle = false;
}
