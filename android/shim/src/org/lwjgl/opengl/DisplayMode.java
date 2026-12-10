package org.lwjgl.opengl;

/** Android shim: simple display mode holder. */
public class DisplayMode {
    public final int width;
    public final int height;

    public DisplayMode(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public int getBitsPerPixel() {
        return 32;
    }

    public int getFrequency() {
        return 60;
    }

    public boolean isFullscreenCapable() {
        return true;
    }
}
