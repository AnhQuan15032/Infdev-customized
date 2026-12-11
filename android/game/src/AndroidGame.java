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
        try {
            StringBuilder sb = new StringBuilder("fatal error screen (g)");
            java.lang.reflect.Field[] fields = screen.getClass().getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                fields[i].setAccessible(true);
                Object v = fields[i].get(screen);
                if (v instanceof Throwable) {
                    infdev.android.CrashLog.record("aw reported:", (Throwable) v);
                    return;
                }
                if (v instanceof String && v != null && ((String) v).length() > 0) {
                    sb.append(": ").append(v);
                }
            }
            infdev.android.CrashLog.record(sb.toString());
        } catch (Throwable t) {
            infdev.android.CrashLog.record("error screen (unreadable)", t);
        }
    }
}
