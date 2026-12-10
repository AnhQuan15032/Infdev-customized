/**
 * Android entry point: the concrete aw (game) subclass. The only abstract
 * member of aw is the fatal-error screen callback, which on Android just
 * logs (there is no desktop error dialog).
 */
public class AndroidGame extends aw {
    public AndroidGame(int width, int height) {
        super(null, null, null, width, height, false);
    }

    public void a(g screen) {
        System.err.println("[Infdev] fatal error screen shown");
    }
}
