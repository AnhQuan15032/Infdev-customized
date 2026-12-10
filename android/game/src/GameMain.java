/**
 * Loaded reflectively by infdev.android.MainActivity through
 * GameClassLoader. Constructs the game and runs it on this thread's
 * successor (aw.run() calls its own init and loop).
 */
public final class GameMain {
    private GameMain() {
    }

    public static void start(int width, int height) {
        AndroidGame game = new AndroidGame(width, height);
        Thread t = new Thread(game, "Infdev");
        t.setPriority(Thread.NORM_PRIORITY);
        t.start();
    }
}
