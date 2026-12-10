package java.awt;

/** Android shim. */
public class Panel extends Container {
    public Panel() {
    }

    public Panel(LayoutManager layout) {
        setLayout(layout);
    }
}
