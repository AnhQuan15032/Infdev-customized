package java.awt;

import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;

/**
 * Android shim: minimal 2D graphics bound to a BufferedImage's pixel array.
 * The game only uses setColor/fillRect/drawImage (texture compositing).
 */
public class Graphics {
    private final BufferedImage image;
    private int color = 0xFF000000;
    private int clipX;
    private int clipY;
    private int clipW = Integer.MAX_VALUE;
    private int clipH = Integer.MAX_VALUE;

    public Graphics(BufferedImage image) {
        this.image = image;
    }

    public void setColor(Color c) {
        if (c != null) {
            color = c.getRGB();
        }
    }

    public Color getColor() {
        return new Color(color);
    }

    public void fillRect(int x, int y, int w, int h) {
        if (image == null) {
            return;
        }
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(image.getWidth(), x + w);
        int y1 = Math.min(image.getHeight(), y + h);
        int[] px = image.pixelData();
        int stride = image.getWidth();
        for (int yy = y0; yy < y1; yy++) {
            int row = yy * stride;
            for (int xx = x0; xx < x1; xx++) {
                px[row + xx] = color;
            }
        }
        image.markDirty();
    }

    public boolean drawImage(Image img, int x, int y, ImageObserver observer) {
        if (img == null || image == null) {
            return false;
        }
        if (!(img instanceof BufferedImage)) {
            return false;
        }
        BufferedImage src = (BufferedImage) img;
        int[] sp = src.pixelData();
        int[] dp = image.pixelData();
        int sw = src.getWidth();
        int sh = src.getHeight();
        int dw = image.getWidth();
        int dh = image.getHeight();
        for (int yy = 0; yy < sh; yy++) {
            int dy = y + yy;
            if (dy < 0 || dy >= dh) {
                continue;
            }
            for (int xx = 0; xx < sw; xx++) {
                int dx = x + xx;
                if (dx < 0 || dx >= dw) {
                    continue;
                }
                dp[dy * dw + dx] = sp[yy * sw + xx];
            }
        }
        image.markDirty();
        return true;
    }

    public void dispose() {
    }

    public void setClip(int x, int y, int w, int h) {
        clipX = x;
        clipY = y;
        clipW = w;
        clipH = h;
    }

    public void clearRect(int x, int y, int w, int h) {
        int old = color;
        color = 0;
        fillRect(x, y, w, h);
        color = old;
    }

    public void drawString(String str, int x, int y) {
        // not used by this build (bitmap font rendering)
    }

    public void setFont(Font f) {
    }
}
