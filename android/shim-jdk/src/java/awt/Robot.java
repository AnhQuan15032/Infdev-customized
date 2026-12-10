package java.awt;

import java.awt.image.BufferedImage;

/** Android shim: input injection is not available; calls are no-ops. */
public class Robot {
    public Robot() throws AWTException {
    }

    public void mouseMove(int x, int y) {
    }

    public void mousePress(int buttons) {
    }

    public void mouseRelease(int buttons) {
    }

    public BufferedImage createScreenCapture(java.awt.Rectangle screenRect) {
        return null;
    }

    public void keyPress(int keycode) {
    }

    public void keyRelease(int keycode) {
    }
}
