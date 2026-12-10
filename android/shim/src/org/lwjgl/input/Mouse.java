package org.lwjgl.input;

/**
 * Android shim: mouse state is fed from touch input by
 * infdev.android.InputBridge (drag = pointer deltas, tap = button).
 */
public final class Mouse {
    private Mouse() {
    }

    public static void create() {
    }

    public static void destroy() {
    }

    public static boolean next() {
        return infdev.android.InputBridge.nextMouse();
    }

    public static int getEventButton() {
        return infdev.android.InputBridge.eventButton;
    }

    public static boolean getEventButtonState() {
        return infdev.android.InputBridge.eventButtonState;
    }

    public static int getEventX() {
        return infdev.android.InputBridge.eventX;
    }

    public static int getEventY() {
        return infdev.android.InputBridge.eventY;
    }

    public static int getEventDWheel() {
        return infdev.android.InputBridge.eventDWheel;
    }

    public static int getX() {
        return infdev.android.InputBridge.mouseX;
    }

    public static int getY() {
        return infdev.android.InputBridge.mouseY;
    }

    public static int getDX() {
        return infdev.android.InputBridge.consumeDX();
    }

    public static int getDY() {
        return infdev.android.InputBridge.consumeDY();
    }

    public static boolean isButtonDown(int button) {
        return infdev.android.InputBridge.isButtonDown(button);
    }

    public static void setCursorPosition(int x, int y) {
        infdev.android.InputBridge.setCursor(x, y);
    }

    public static void setGrabbed(boolean grabbed) {
        infdev.android.InputBridge.grabbed = grabbed;
    }

    public static boolean isGrabbed() {
        return infdev.android.InputBridge.grabbed;
    }

    public static int getButtonCount() {
        return 3;
    }

    public static Cursor setNativeCursor(Cursor cursor) {
        return cursor;
    }

    public static boolean isCreated() {
        return true;
    }
}
