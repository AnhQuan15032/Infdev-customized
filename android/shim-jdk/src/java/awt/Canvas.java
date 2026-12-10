package java.awt;

/** Android shim: the game's window/embedding canvas (unused on Android). */
public class Canvas extends Component {
    public Canvas() {
    }

    public Canvas(String name) {
        setName(name);
    }

    @Override
    public void addNotify() {
    }

    @Override
    public void removeNotify() {
    }

    @Override
    public Graphics getGraphics() {
        return null;
    }

    @Override
    public void paint(Graphics g) {
    }

    public void setIgnoreRepaint(boolean ignore) {
    }
}
