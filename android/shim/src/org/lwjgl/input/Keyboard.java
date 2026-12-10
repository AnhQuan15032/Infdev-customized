package org.lwjgl.input;

/**
 * Android shim: keyboard events are fed from Android key events and from the
 * on-screen overlay buttons (see infdev.android.InputBridge).
 */
public final class Keyboard {
    // LWJGL 2 / DIK key codes used by the game's key bindings
    public static final int KEY_ESCAPE = 1;
    public static final int KEY_1 = 2;
    public static final int KEY_2 = 3;
    public static final int KEY_3 = 4;
    public static final int KEY_4 = 5;
    public static final int KEY_5 = 6;
    public static final int KEY_6 = 7;
    public static final int KEY_7 = 8;
    public static final int KEY_8 = 9;
    public static final int KEY_9 = 10;
    public static final int KEY_0 = 11;
    public static final int KEY_MINUS = 12;
    public static final int KEY_EQUALS = 13;
    public static final int KEY_BACK = 14;
    public static final int KEY_TAB = 15;
    public static final int KEY_Q = 16;
    public static final int KEY_W = 17;
    public static final int KEY_E = 18;
    public static final int KEY_R = 19;
    public static final int KEY_T = 20;
    public static final int KEY_Y = 21;
    public static final int KEY_U = 22;
    public static final int KEY_I = 23;
    public static final int KEY_O = 24;
    public static final int KEY_P = 25;
    public static final int KEY_LBRACKET = 26;
    public static final int KEY_RBRACKET = 27;
    public static final int KEY_RETURN = 28;
    public static final int KEY_LCONTROL = 29;
    public static final int KEY_A = 30;
    public static final int KEY_S = 31;
    public static final int KEY_D = 32;
    public static final int KEY_F = 33;
    public static final int KEY_G = 34;
    public static final int KEY_H = 35;
    public static final int KEY_J = 36;
    public static final int KEY_K = 37;
    public static final int KEY_L = 38;
    public static final int KEY_SEMICOLON = 39;
    public static final int KEY_APOSTROPHE = 40;
    public static final int KEY_GRAVE = 41;
    public static final int KEY_LSHIFT = 42;
    public static final int KEY_BACKSLASH = 43;
    public static final int KEY_Z = 44;
    public static final int KEY_X = 45;
    public static final int KEY_C = 46;
    public static final int KEY_V = 47;
    public static final int KEY_B = 48;
    public static final int KEY_N = 49;
    public static final int KEY_M = 50;
    public static final int KEY_COMMA = 51;
    public static final int KEY_PERIOD = 52;
    public static final int KEY_SLASH = 53;
    public static final int KEY_RSHIFT = 54;
    public static final int KEY_MULTIPLY = 55;
    public static final int KEY_LMENU = 56;
    public static final int KEY_SPACE = 57;
    public static final int KEY_CAPITAL = 58;
    public static final int KEY_F1 = 59;
    public static final int KEY_F2 = 60;
    public static final int KEY_F3 = 61;
    public static final int KEY_F4 = 62;
    public static final int KEY_F5 = 63;
    public static final int KEY_F6 = 64;
    public static final int KEY_F7 = 65;
    public static final int KEY_F8 = 66;
    public static final int KEY_F9 = 67;
    public static final int KEY_F10 = 68;
    public static final int KEY_NUMLOCK = 69;
    public static final int KEY_SCROLL = 70;
    public static final int KEY_SUBTRACT = 74;
    public static final int KEY_ADD = 78;
    public static final int KEY_DECIMAL = 83;
    public static final int KEY_F11 = 87;
    public static final int KEY_F12 = 88;
    public static final int KEY_RCONTROL = 157;
    public static final int KEY_RMENU = 184;

    private Keyboard() {
    }

    public static void create() {
    }

    public static void destroy() {
    }

    public static void enableRepeatEvents(boolean enable) {
    }

    public static boolean next() {
        return infdev.android.InputBridge.nextKey();
    }

    public static int getEventKey() {
        return infdev.android.InputBridge.eventKey;
    }

    public static boolean getEventKeyState() {
        return infdev.android.InputBridge.eventKeyState;
    }

    public static char getEventCharacter() {
        return infdev.android.InputBridge.eventKeyChar;
    }

    public static boolean isKeyDown(int key) {
        return infdev.android.InputBridge.isKeyDown(key);
    }

    public static String getKeyName(int key) {
        switch (key) {
            case KEY_ESCAPE:
                return "Escape";
            case KEY_RETURN:
                return "Return";
            case KEY_SPACE:
                return "Space";
            case KEY_TAB:
                return "Tab";
            case KEY_LSHIFT:
                return "LShift";
            case KEY_RSHIFT:
                return "RShift";
            case KEY_LCONTROL:
                return "LControl";
            case KEY_RCONTROL:
                return "RControl";
            case KEY_BACK:
                return "Back";
            default:
                if (key >= KEY_1 && key <= KEY_9) {
                    return String.valueOf((char) ('1' + (key - KEY_1)));
                }
                if (key == KEY_0) {
                    return "0";
                }
                if (key >= KEY_A && key <= KEY_Z) {
                    return String.valueOf((char) ('A' + (key - KEY_A)));
                }
                if (key >= KEY_F1 && key <= KEY_F12) {
                    return "F" + (key - KEY_F1 + 1);
                }
                return "Unknown";
        }
    }

    public static int getKeyCount() {
        return 256;
    }
}
