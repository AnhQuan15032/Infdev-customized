package infdev.android;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Host activity: publishes the render surface, feeds touch input into
 * InputBridge, and boots the game (GameMain) on its own thread through
 * GameClassLoader.
 */
public class MainActivity extends Activity {
    private static final String GAME_JAR = "game.jar";
    private static final String GAME_DEX = "game-classes.dex";

    private SurfaceView surfaceView;
    private volatile boolean gameStarted = false;
    private TextView overlay;
    private final Handler uiHandler = new Handler();
    private long gameBootAt;
    private boolean overlayActive;

    // movement stick state (bottom-left zone)
    private static final int MOVE_NONE = 0;
    private static final int MOVE_LOOK = 1;
    private static final int MOVE_STICK = 2;
    private int moveMode = MOVE_NONE;
    private float stickBaseX;
    private float stickBaseY;
    private boolean movedFar;
    private long downTime;
    private float downX;
    private float downY;
    private boolean rightPending;
    private int pointerCount;

    // synthesized movement keys
    private boolean keyW, keyA, keyS, keyD;

    // previous touch positions per pointer index (look deltas)
    private final float[] prevX = new float[32];
    private final float[] prevY = new float[32];
    private final boolean[] prevValid = new boolean[32];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // game directory: filesDir behaves like user.home/.minecraft
        System.setProperty("user.home", getFilesDir().getAbsolutePath());

        CrashLog.install(this);
        CrashLog.clearCrash();
        CrashLog.stage("onCreate");

        try {
            prepareGameFiles();
            CrashLog.stage("assets ready");
        } catch (Throwable t) {
            TextView err = new TextView(this);
            err.setText("Failed to extract game: " + t);
            err.setTextColor(Color.WHITE);
            err.setBackgroundColor(Color.BLACK);
            setContentView(err);
            return;
        }

        surfaceView = new SurfaceView(this);
        surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder holder) {
                int w = holder.getSurfaceFrame().width();
                int h = holder.getSurfaceFrame().height();
                CrashLog.stage("surface " + w + "x" + h);
                AndroidGL.setSurface(holder.getSurface(), w, h);
            }

            public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                AndroidGL.setSurface(holder.getSurface(), w, h);
            }

            public void surfaceDestroyed(SurfaceHolder holder) {
                AndroidGL.clearSurface();
                InputBridge.releaseAllKeys();
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(surfaceView);
        root.addView(buildHud());
        overlay = new TextView(this);
        overlay.setTextColor(Color.RED);
        overlay.setBackgroundColor(Color.BLACK);
        overlay.setTextSize(11);
        overlay.setPadding(16, 16, 16, 16);
        overlay.setVisibility(View.GONE);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        overlay.setLayoutParams(olp);
        root.addView(overlay);
        setContentView(root);

        startGame();
        uiHandler.postDelayed(poll, 500);
    }

    private final Runnable poll = new Runnable() {
        public void run() {
            String crash = CrashLog.readCrash();
            if (crash != null) {
                showOverlay(crash);
                return;
            }
            String boot = CrashLog.readBoot();
            if (boot != null && !boot.contains("first frame")
                    && System.currentTimeMillis() - gameBootAt > 10000L) {
                showOverlay("stalled before first frame:\n\n" + boot);
                uiHandler.postDelayed(this, 500);
                return;
            }
            if (overlayActive && boot != null && boot.contains("first frame")) {
                overlay.setVisibility(View.GONE);
                overlayActive = false;
            }
            uiHandler.postDelayed(this, 500);
        }
    };

    private void showOverlay(String text) {
        if (overlay == null) {
            return;
        }
        overlayActive = true;
        overlay.setText(text);
        overlay.setVisibility(View.VISIBLE);
        overlay.bringToFront();
    }

    private View buildHud() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        bar.setPadding(8, 8, 8, 8);
        bar.setLayoutParams(lp);

        bar.addView(hudButton("Inv", new View.OnClickListener() {
            public void onClick(View v) {
                InputBridge.setKey(18 /* KEY_E */, true);
                InputBridge.setKey(18, false);
            }
        }));
        bar.addView(hudButton("Esc", new View.OnClickListener() {
            public void onClick(View v) {
                InputBridge.setKey(1 /* KEY_ESCAPE */, true);
                InputBridge.setKey(1, false);
            }
        }));
        bar.addView(hudButton("Kbd", new View.OnClickListener() {
            public void onClick(View v) {
                toggleKeyboard();
            }
        }));
        bar.addView(hudButton("Quit", new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }));
        return bar;
    }

    private Button hudButton(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAlpha(0.6f);
        b.setTextSize(12);
        b.setOnClickListener(l);
        return b;
    }

    private void toggleKeyboard() {
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.toggleSoftInput(0, 0);
        }
    }

    private void prepareGameFiles() throws Exception {
        File jar = new File(getFilesDir(), GAME_JAR);
        File dex = new File(getFilesDir(), GAME_DEX);
        if (!jar.exists() || jar.length() == 0 || !dex.exists() || dex.length() == 0) {
            copyAsset(GAME_JAR, jar);
            copyAsset(GAME_DEX, dex);
        }
    }

    private void copyAsset(String name, File dest) throws Exception {
        AssetManager am = getAssets();
        InputStream in = am.open(name);
        OutputStream out = new FileOutputStream(dest);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        out.close();
        in.close();
    }

    private void startGame() {
        if (gameStarted) {
            return;
        }
        gameStarted = true;
        gameBootAt = System.currentTimeMillis();
        CrashLog.stage("boot thread");
        final File jar = new File(getFilesDir(), GAME_JAR);
        final File dex = new File(getFilesDir(), GAME_DEX);
        final File opt = getDir("odex", MODE_PRIVATE);
        new Thread(new Runnable() {
            public void run() {
                try {
                    GameClassLoader gcl = new GameClassLoader(
                            dex.getAbsolutePath(), opt.getAbsolutePath(), null,
                            MainActivity.class.getClassLoader(), jar);
                    CrashLog.stage("class loader ready");
                    Class<?> main = gcl.loadClass("GameMain");
                    java.lang.reflect.Method m =
                            main.getMethod("start", int.class, int.class);
                    CrashLog.stage("GameMain resolved");
                    int w = surfaceView.getWidth();
                    int h = surfaceView.getHeight();
                    if (w <= 0 || h <= 0) {
                        w = 854;
                        h = 480;
                    }
                    CrashLog.stage("calling GameMain.start " + w + "x" + h);
                    m.invoke(null, Integer.valueOf(w), Integer.valueOf(h));
                } catch (Throwable t) {
                    CrashLog.record("game boot failed", t);
                }
            }
        }, "Infdev-Boot").start();
    }

    // ------------------------------------------------------------------
    // touch input
    // ------------------------------------------------------------------
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                pointerCount++;
                float x = event.getX(index);
                float y = event.getY(index);
                int vw = surfaceView.getWidth();
                int vh = surfaceView.getHeight();
                int idx = event.getActionIndex();
                if (idx >= 0 && idx < prevX.length) {
                    prevX[idx] = x;
                    prevY[idx] = y;
                    prevValid[idx] = true;
                }
                if (pointerCount == 1) {
                    downTime = System.currentTimeMillis();
                    downX = x;
                    downY = y;
                    movedFar = false;
                    rightPending = false;
                    // bottom-left quadrant = movement stick
                    if (x < vw * 0.45f && y > vh * 0.55f) {
                        moveMode = MOVE_STICK;
                        stickBaseX = x;
                        stickBaseY = y;
                    } else {
                        moveMode = MOVE_LOOK;
                    }
                } else if (pointerCount == 2 && moveMode == MOVE_LOOK) {
                    // second finger: prepare right-click / wheel
                    rightPending = true;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < event.getPointerCount() && i < prevX.length; i++) {
                    float x = event.getX(i);
                    float y = event.getY(i);
                    float px = prevValid[i] ? prevX[i] : x;
                    float py = prevValid[i] ? prevY[i] : y;
                    prevX[i] = x;
                    prevY[i] = y;
                    prevValid[i] = true;
                    int dx = Math.round(x - px);
                    int dy = Math.round(y - py);
                    if (moveMode == MOVE_STICK && i == 0) {
                        updateStick(x, y);
                    } else if (moveMode != MOVE_NONE) {
                        InputBridge.touchMove(dx, dy);
                        InputBridge.touchPos(Math.round(x), Math.round(y));
                    }
                    if (Math.abs(x - downX) > 24 || Math.abs(y - downY) > 24) {
                        movedFar = true;
                    }
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                pointerCount = Math.max(0, pointerCount - 1);
                float x = event.getX(index);
                float y = event.getY(index);
                long held = System.currentTimeMillis() - downTime;
                if (moveMode == MOVE_STICK) {
                    if (pointerCount == 0) {
                        clearStick();
                        moveMode = MOVE_NONE;
                    }
                } else if (pointerCount == 0) {
                    InputBridge.touchPos(Math.round(x), Math.round(y));
                    if (!movedFar && held < 350) {
                        // tap = left click
                        InputBridge.touchButton(0, true);
                        InputBridge.touchButton(0, false);
                    } else if (!movedFar) {
                        // long press = right click
                        InputBridge.touchButton(2, true);
                        InputBridge.touchButton(2, false);
                    }
                    moveMode = MOVE_NONE;
                } else if (pointerCount == 1 && rightPending && !movedFar) {
                    // two-finger tap = right click
                    InputBridge.touchButton(2, true);
                    InputBridge.touchButton(2, false);
                    rightPending = false;
                }
                break;
            }
            case MotionEvent.ACTION_CANCEL: {
                clearStick();
                InputBridge.releaseAllKeys();
                moveMode = MOVE_NONE;
                pointerCount = 0;
                break;
            }
            default:
                break;
        }
        return true;
    }

    private void updateStick(float x, float y) {
        float dx = x - stickBaseX;
        float dy = y - stickBaseY;
        float dead = 24f;
        boolean w = dy < -dead;
        boolean s = dy > dead;
        boolean a = dx < -dead;
        boolean d = dx > dead;
        setMoveKey(17 /* KEY_W */, w);
        setMoveKey(31 /* KEY_S */, s);
        setMoveKey(30 /* KEY_A */, a);
        setMoveKey(32 /* KEY_D */, d);
    }

    private void clearStick() {
        setMoveKey(17, false);
        setMoveKey(31, false);
        setMoveKey(30, false);
        setMoveKey(32, false);
    }

    private void setMoveKey(int key, boolean down) {
        switch (key) {
            case 17:
                if (keyW != down) {
                    keyW = down;
                    InputBridge.setKey(key, down);
                }
                break;
            case 30:
                if (keyA != down) {
                    keyA = down;
                    InputBridge.setKey(key, down);
                }
                break;
            case 31:
                if (keyS != down) {
                    keyS = down;
                    InputBridge.setKey(key, down);
                }
                break;
            case 32:
                if (keyD != down) {
                    keyD = down;
                    InputBridge.setKey(key, down);
                }
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------------
    // keys / lifecycle
    // ------------------------------------------------------------------
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            InputBridge.setKey(1 /* KEY_ESCAPE */, true);
            return true;
        }
        int lwjgl = mapAndroidKey(keyCode);
        if (lwjgl >= 0) {
            InputBridge.setKey(lwjgl, true);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            InputBridge.setKey(1 /* KEY_ESCAPE */, false);
            return true;
        }
        int lwjgl = mapAndroidKey(keyCode);
        if (lwjgl >= 0) {
            InputBridge.setKey(lwjgl, false);
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private static int mapAndroidKey(int androidKey) {
        switch (androidKey) {
            case KeyEvent.KEYCODE_A: return 30;
            case KeyEvent.KEYCODE_B: return 48;
            case KeyEvent.KEYCODE_C: return 46;
            case KeyEvent.KEYCODE_D: return 32;
            case KeyEvent.KEYCODE_E: return 18;
            case KeyEvent.KEYCODE_F: return 33;
            case KeyEvent.KEYCODE_G: return 34;
            case KeyEvent.KEYCODE_H: return 35;
            case KeyEvent.KEYCODE_I: return 23;
            case KeyEvent.KEYCODE_J: return 36;
            case KeyEvent.KEYCODE_K: return 37;
            case KeyEvent.KEYCODE_L: return 38;
            case KeyEvent.KEYCODE_M: return 50;
            case KeyEvent.KEYCODE_N: return 49;
            case KeyEvent.KEYCODE_O: return 24;
            case KeyEvent.KEYCODE_P: return 25;
            case KeyEvent.KEYCODE_Q: return 16;
            case KeyEvent.KEYCODE_R: return 19;
            case KeyEvent.KEYCODE_S: return 31;
            case KeyEvent.KEYCODE_T: return 20;
            case KeyEvent.KEYCODE_U: return 22;
            case KeyEvent.KEYCODE_V: return 47;
            case KeyEvent.KEYCODE_W: return 17;
            case KeyEvent.KEYCODE_X: return 45;
            case KeyEvent.KEYCODE_Y: return 21;
            case KeyEvent.KEYCODE_Z: return 44;
            case KeyEvent.KEYCODE_0: return 11;
            case KeyEvent.KEYCODE_1: return 2;
            case KeyEvent.KEYCODE_2: return 3;
            case KeyEvent.KEYCODE_3: return 4;
            case KeyEvent.KEYCODE_4: return 5;
            case KeyEvent.KEYCODE_5: return 6;
            case KeyEvent.KEYCODE_6: return 7;
            case KeyEvent.KEYCODE_7: return 8;
            case KeyEvent.KEYCODE_8: return 9;
            case KeyEvent.KEYCODE_9: return 10;
            case KeyEvent.KEYCODE_SPACE: return 57;
            case KeyEvent.KEYCODE_ENTER: return 28;
            case KeyEvent.KEYCODE_DEL: return 14;
            case KeyEvent.KEYCODE_TAB: return 15;
            case KeyEvent.KEYCODE_SHIFT_LEFT: return 42;
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 54;
            case KeyEvent.KEYCODE_CTRL_LEFT: return 29;
            case KeyEvent.KEYCODE_CTRL_RIGHT: return 157;
            case KeyEvent.KEYCODE_DPAD_UP: return 200;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 208;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 203;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 205;
            case KeyEvent.KEYCODE_F1: return 59;
            case KeyEvent.KEYCODE_F2: return 60;
            case KeyEvent.KEYCODE_F3: return 61;
            case KeyEvent.KEYCODE_F4: return 62;
            case KeyEvent.KEYCODE_F5: return 63;
            default: return -1;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        InputBridge.releaseAllKeys();
    }

    @Override
    protected void onDestroy() {
        AndroidGL.clearSurface();
        AndroidGL.destroy();
        super.onDestroy();
    }
}
