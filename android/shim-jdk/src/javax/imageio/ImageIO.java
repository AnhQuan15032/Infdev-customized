package javax.imageio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

/**
 * Android shim: PNG/JPEG decoding via android.graphics.BitmapFactory.
 * The game only reads textures.
 */
public final class ImageIO {
    private ImageIO() {
    }

    public static BufferedImage read(InputStream in) throws IOException {
        if (in == null) {
            return null;
        }
        Bitmap bmp = BitmapFactory.decodeStream(in);
        return fromBitmap(bmp);
    }

    public static BufferedImage read(URL url) throws IOException {
        if (url == null) {
            return null;
        }
        InputStream in = url.openStream();
        try {
            return read(in);
        } finally {
            in.close();
        }
    }

    private static BufferedImage fromBitmap(Bitmap bmp) {
        if (bmp == null) {
            return null;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = img.pixelData();
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        bmp.recycle();
        return img;
    }
}
