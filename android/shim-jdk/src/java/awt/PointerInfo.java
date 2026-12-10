package java.awt;

/** Android shim. */
public class PointerInfo {
    private final Point location;

    public PointerInfo(Point location) {
        this.location = location;
    }

    public Point getLocation() {
        return location;
    }
}
