package infdev.android;

import java.util.ArrayDeque;

/**
 * Touch/keyboard event bridge between the Android UI thread and the game's
 * LWJGL input shims (poll-style: the game drains queues with next()).
 */
public final class InputBridge {
    // ---- mouse event state read by org.lwjgl.input.Mouse ----
    public static volatile int eventButton = -1;
    public static volatile boolean eventButtonState;
    public static volatile int eventX;
    public static volatile int eventY;
    public static volatile int eventDWheel;
    public static volatile int mouseX;
    public static volatile int mouseY;
    public static volatile boolean grabbed;

    // ---- keyboard event state read by org.lwjgl.input.Keyboard ----
    public static volatile int eventKey;
    public static volatile boolean eventKeyState;
    public static volatile char eventKeyChar;

    private static final class MouseEvent {
        int button;
        boolean down;
        int x;
        int y;
        int wheel;
    }

    private static final class KeyEvent {
        int key;
        boolean down;
        char ch;
    }

    private static final ArrayDeque<MouseEvent> MOUSE_EVENTS = new ArrayDeque<MouseEvent>();
    private static final ArrayDeque<KeyEvent> KEY_EVENTS = new ArrayDeque<KeyEvent>();
    private static final boolean[] KEYS_DOWN = new boolean[256];
    private static final boolean[] BUTTONS_DOWN = new boolean[3];

    private static int accDX;
    private static int accDY;

    private InputBridge() {
    }

    // ------------------------------------------------------------------
    // producers (UI thread)
    // ------------------------------------------------------------------
    public static void touchMove(int dx, int dy) {
        synchronized (MOUSE_EVENTS) {
            accDX += dx;
            accDY += dy;
        }
    }

    public static void touchPos(int x, int y) {
        mouseX = x;
        mouseY = y;
    }

    public static void touchButton(int button, boolean down) {
        if (button < 0 || button >= BUTTONS_DOWN.length) {
            return;
        }
        synchronized (MOUSE_EVENTS) {
            if (BUTTONS_DOWN[button] == down) {
                return;
            }
            BUTTONS_DOWN[button] = down;
            MouseEvent e = new MouseEvent();
            e.button = button;
            e.down = down;
            e.x = mouseX;
            e.y = mouseY;
            MOUSE_EVENTS.add(e);
        }
    }

    public static void touchWheel(int amount) {
        synchronized (MOUSE_EVENTS) {
            MouseEvent e = new MouseEvent();
            e.button = -1;
            e.x = mouseX;
            e.y = mouseY;
            e.wheel = amount;
            MOUSE_EVENTS.add(e);
        }
    }

    /** Inject a key (overlay buttons / soft keyboard / movement stick). */
    public static void setKey(int lwjglKey, boolean down) {
        if (lwjglKey < 0 || lwjglKey >= KEYS_DOWN.length) {
            return;
        }
        synchronized (KEY_EVENTS) {
            if (KEYS_DOWN[lwjglKey] == down) {
                return;
            }
            KEYS_DOWN[lwjglKey] = down;
            KeyEvent e = new KeyEvent();
            e.key = lwjglKey;
            e.down = down;
            e.ch = down ? charFor(lwjglKey) : '\0';
            KEY_EVENTS.add(e);
        }
    }

    public static void releaseAllKeys() {
        synchronized (KEY_EVENTS) {
            for (int i = 0; i < KEYS_DOWN.length; i++) {
                if (KEYS_DOWN[i]) {
                    KEYS_DOWN[i] = false;
                    KeyEvent e = new KeyEvent();
                    e.key = i;
                    e.down = false;
                    KEY_EVENTS.add(e);
                }
            }
        }
        synchronized (MOUSE_EVENTS) {
            for (int i = 0; i < BUTTONS_DOWN.length; i++) {
                if (BUTTONS_DOWN[i]) {
                    BUTTONS_DOWN[i] = false;
                    MouseEvent e = new MouseEvent();
                    e.button = i;
                    e.down = false;
                    e.x = mouseX;
                    e.y = mouseY;
                    MOUSE_EVENTS.add(e);
                }
            }
        }
    }

    private static char charFor(int key) {
        if (key >= 30 && key <= 48) {
            // KEY_A(30)..KEY_B(48) are not contiguous alphabetically; use table
        }
        switch (key) {
            case 57:
                return ' ';
            case 28:
                return '\n';
            default:
                if (key >= 2 && key <= 11) {
                    return (char) ('0' + (key - 2) + 1 == '9' + 1 ? '0' : ('1' + (key - 2)));
                }
                int[] letters = {
                        30, 48, 46, 32, 18, 33, 34, 35, 23, 36, 37, 38, 50,
                        49, 24, 25, 16, 19, 31, 20, 22, 47, 17, 45, 21, 44
                };
                for (int i = 0; i < letters.length; i++) {
                    if (letters[i] == key) {
                        return (char) ('a' + i);
                    }
                }
                return '\0';
        }
    }

    // ------------------------------------------------------------------
    // consumers (game thread, via LWJGL shims)
    // ------------------------------------------------------------------
    public static boolean nextMouse() {
        synchronized (MOUSE_EVENTS) {
            MouseEvent e = MOUSE_EVENTS.poll();
            if (e == null) {
                return false;
            }
            eventButton = e.button;
            eventButtonState = e.down;
            eventX = e.x;
            eventY = e.y;
            eventDWheel = e.wheel;
            return true;
        }
    }

    public static int consumeDX() {
        synchronized (MOUSE_EVENTS) {
            int v = accDX;
            accDX = 0;
            return v;
        }
    }

    public static int consumeDY() {
        synchronized (MOUSE_EVENTS) {
            int v = accDY;
            accDY = 0;
            return v;
        }
    }

    public static boolean isButtonDown(int button) {
        synchronized (MOUSE_EVENTS) {
            return button >= 0 && button < BUTTONS_DOWN.length && BUTTONS_DOWN[button];
        }
    }

    public static void setCursor(int x, int y) {
        mouseX = x;
        mouseY = y;
    }

    public static boolean nextKey() {
        synchronized (KEY_EVENTS) {
            KeyEvent e = KEY_EVENTS.poll();
            if (e == null) {
                return false;
            }
            eventKey = e.key;
            eventKeyState = e.down;
            eventKeyChar = e.ch;
            return true;
        }
    }

    public static boolean isKeyDown(int key) {
        synchronized (KEY_EVENTS) {
            return key >= 0 && key < KEYS_DOWN.length && KEYS_DOWN[key];
        }
    }
}
