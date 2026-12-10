package org.lwjgl.input;

import java.nio.IntBuffer;

/** Android shim: cursor object (custom cursors are not used on Android). */
public class Cursor {
    public Cursor(int width, int height, int xHotspot, int yHotspot,
                  int numImages, IntBuffer imageData, IntBuffer intCursor) {
    }
}
