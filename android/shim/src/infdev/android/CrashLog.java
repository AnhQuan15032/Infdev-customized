package infdev.android;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * On-screen crash/stage reporting. The sandbox cannot read logcat, so every
 * fatal error is also written to filesDir/crash.txt and shown by the
 * activity's overlay; boot milestones go to filesDir/boot.log.
 */
public final class CrashLog {
    private static final String TAG = "Infdev";
    private static File dir;
    private static long bootStarted;

    private CrashLog() {
    }

    public static void install(Context ctx) {
        dir = ctx.getFilesDir();
        bootStarted = System.currentTimeMillis();
        final Thread.UncaughtExceptionHandler prev =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(
                new Thread.UncaughtExceptionHandler() {
                    public void uncaughtException(Thread t, Throwable e) {
                        record("uncaught in thread '" + t.getName() + "'", e);
                        if (prev != null) {
                            prev.uncaughtException(t, e);
                        }
                    }
                });
    }

    public static void stage(String msg) {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = rt.maxMemory() / (1024L * 1024L);
        String line = String.format("[%5.1fs] %s (heap %d/%dMB)",
                (System.currentTimeMillis() - bootStarted) / 1000.0, msg,
                usedMb, maxMb);
        Log.i(TAG, line);
        append("boot.log", line + "\n");
    }

    public static void record(String head, Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String text = head + "\n" + sw.toString();
        Log.e(TAG, text);
        append("crash.txt", text + "\n");
    }

    /** Record without a throwable (e.g. the game's `g` error screen). */
    public static void record(String head) {
        Log.e(TAG, head);
        append("crash.txt", head + "\n");
    }

    public static String readCrash() {
        return read("crash.txt");
    }

    public static String readBoot() {
        return read("boot.log");
    }

    public static void clearCrash() {
        if (dir != null) {
            File f = new File(dir, "crash.txt");
            if (f.exists()) {
                f.delete();
            }
        }
    }

    private static void append(String name, String text) {
        if (dir == null) {
            return;
        }
        try {
            FileOutputStream out = new FileOutputStream(new File(dir, name), true);
            out.write(text.getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    private static String read(String name) {
        if (dir == null) {
            return null;
        }
        try {
            File f = new File(dir, name);
            if (!f.exists() || f.length() == 0) {
                return null;
            }
            byte[] buf = new byte[(int) Math.min(f.length(), 16384)];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(buf);
            in.close();
            return n <= 0 ? null : new String(buf, 0, n, "UTF-8");
        } catch (Throwable ignored) {
            return null;
        }
    }
}
