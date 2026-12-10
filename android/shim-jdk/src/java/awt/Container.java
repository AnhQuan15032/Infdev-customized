package java.awt;

import java.util.ArrayList;
import java.util.List;

/** Android shim. */
public class Container extends Component {
    protected final List<Component> components = new ArrayList<Component>();
    protected LayoutManager layout;

    public Component add(Component comp) {
        if (comp != null) {
            components.add(comp);
        }
        return comp;
    }

    public Component add(Component comp, Object constraints) {
        return add(comp);
    }

    public void add(String name, Component comp) {
        add(comp);
    }

    public void remove(Component comp) {
        components.remove(comp);
    }

    public void removeAll() {
        components.clear();
    }

    public Component[] getComponents() {
        return components.toArray(new Component[components.size()]);
    }

    public void setLayout(LayoutManager mgr) {
        layout = mgr;
    }

    public LayoutManager getLayout() {
        return layout;
    }

    public void doLayout() {
    }

    @Override
    public void validate() {
        super.validate();
        for (Component c : components) {
            c.validate();
        }
    }

    public void setBlocking(boolean b) {
    }
}
