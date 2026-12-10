package java.awt;

import java.awt.image.ImageObserver;

/** Android shim: base image type (only what drawImage/getSize need). */
public abstract class Image {
    protected int width;
    protected int height;

    public int getWidth(ImageObserver observer) {
        return width;
    }

    public int getHeight(ImageObserver observer) {
        return height;
    }

    public Object getProperty(String name, ImageObserver observer) {
        return null;
    }
}
