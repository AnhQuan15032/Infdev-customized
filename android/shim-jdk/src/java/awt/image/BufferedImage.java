package java.awt.image;

import java.awt.Graphics;
import java.awt.Image;

/**
 * Android shim: int[]-backed image. Enough of the surface for texture
 * loading (ImageIO), pixel read-back (getRGB) and raster access.
 */
public class BufferedImage extends Image {
    public static final int TYPE_INT_RGB = 1;
    public static final int TYPE_INT_ARGB = 2;
    public static final int TYPE_INT_BGR = 3;
    public static final int TYPE_3BYTE_BGR = 4;
    public static final int TYPE_4BYTE_ABGR = 5;
    public static final int TYPE_4BYTE_ABGR_PRE = 6;
    public static final int TYPE_USHORT_565_RGB = 7;
    public static final int TYPE_USHORT_555_RGB = 8;
    public static final int TYPE_BYTE_INDEXED = 10;
    public static final int TYPE_BYTE_GRAY = 11;
    public static final int TYPE_BYTE_BINARY = 12;

    private final int[] pixels;
    private final int type;
    private final WritableRaster raster;
    private boolean rgbOpaque;

    public BufferedImage(int width, int height, int type) {
        this.width = width;
        this.height = height;
        this.type = type;
        this.pixels = new int[Math.max(1, width * height)];
        this.raster = new WritableRaster(new DataBufferInt(pixels));
        this.rgbOpaque = type == TYPE_INT_RGB;
    }

    public BufferedImage(int width, int height, int type, WritableRaster raster) {
        this(width, height, type);
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getType() {
        return type;
    }

    public Graphics getGraphics() {
        return new Graphics(this);
    }

    public WritableRaster getRaster() {
        return raster;
    }

    /** shim helper: direct pixel access */
    public int[] pixelData() {
        return pixels;
    }

    /** shim helper */
    public void markDirty() {
    }

    public int getRGB(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return 0;
        }
        int p = pixels[y * width + x];
        if (rgbOpaque) {
            return 0xFF000000 | (p & 0xFFFFFF);
        }
        return p;
    }

    public int[] getRGB(int startX, int startY, int w, int h, int[] rgbArray,
                      int offset, int scansize) {
        if (rgbArray == null) {
            rgbArray = new int[w * h];
        }
        for (int y = 0; y < h; y++) {
            int src = (startY + y) * width + startX;
            int dst = offset + y * scansize;
            for (int x = 0; x < w; x++) {
                int p = pixels[src + x];
                if (rgbOpaque) {
                    p = 0xFF000000 | (p & 0xFFFFFF);
                }
                rgbArray[dst + x] = p;
            }
        }
        return rgbArray;
    }

    public void setRGB(int x, int y, int rgb) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return;
        }
        pixels[y * width + x] = rgb;
    }

    public void setRGB(int startX, int startY, int w, int h, int[] rgbArray,
                       int offset, int scansize) {
        if (rgbArray == null) {
            return;
        }
        for (int y = 0; y < h; y++) {
            int dst = (startY + y) * width + startX;
            int src = offset + y * scansize;
            for (int x = 0; x < w; x++) {
                pixels[dst + x] = rgbArray[src + x];
            }
        }
    }
}
