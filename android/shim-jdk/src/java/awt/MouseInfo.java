package java.awt;

/** Android shim. */
public final class MouseInfo {
    private MouseInfo() {
    }

    public static PointerInfo getPointerInfo() {
        return new PointerInfo(new Point(0, 0));
    }

    public static Point getMousePosition() {
        return new Point(0, 0);
    }
}
