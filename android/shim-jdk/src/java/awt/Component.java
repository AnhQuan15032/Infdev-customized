package java.awt;

/**
 * Android shim: enough of Component for the game's AWT code paths
 * (all of which are guarded/null on Android; these exist so classes link).
 */
public class Component {
    protected int width;
    protected int height;
    protected int x;
    protected int y;
    protected Color background;
    protected Color foreground;
    protected Font font;
    protected boolean visible = true;
    protected boolean valid = true;

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public void setSize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public void setSize(Dimension d) {
        if (d != null) {
            setSize(d.width, d.height);
        }
    }

    public void setLocation(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public Dimension getSize() {
        return new Dimension(width, height);
    }

    public Point getLocation() {
        return new Point(x, y);
    }

    public Point getLocationOnScreen() {
        return new Point(x, y);
    }

    public void setMinimumSize(Dimension d) {
    }

    public void setPreferredSize(Dimension d) {
    }

    public Dimension getMinimumSize() {
        return new Dimension(width, height);
    }

    public Dimension getPreferredSize() {
        return new Dimension(width, height);
    }

    public void setBackground(Color c) {
        background = c;
    }

    public Color getBackground() {
        return background;
    }

    public void setForeground(Color c) {
        foreground = c;
    }

    public void setFont(Font f) {
        font = f;
    }

    public Font getFont() {
        return font;
    }

    public void setVisible(boolean v) {
        visible = v;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setEnabled(boolean e) {
    }

    public boolean isEnabled() {
        return true;
    }

    public void setFocusable(boolean f) {
    }

    public boolean isFocusable() {
        return false;
    }

    public void requestFocus() {
    }

    public void addNotify() {
    }

    public void removeNotify() {
    }

    public Graphics getGraphics() {
        return null;
    }

    public void paint(Graphics g) {
    }

    public void update(Graphics g) {
        paint(g);
    }

    public void invalidate() {
        valid = false;
    }

    public void validate() {
        valid = true;
    }

    public void repaint() {
    }

    public void repaint(long tm) {
    }

    public String getName() {
        return "";
    }

    public void setName(String name) {
    }
}
