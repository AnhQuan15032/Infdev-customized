package org.lwjgl.opengl;

import android.opengl.GLES10;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Android shim for LWJGL's GL11.
 *
 * Every game GL call funnels through this class:
 * - plain calls delegate to android.opengl.GLES10 (OpenGL ES 1.1 surface);
 * - display lists (glNewList/glEndList/glCallList) are recorded as Java op
 *   records and replayed (vertex data is snapshotted at record time because
 *   the tessellator reuses its buffers);
 * - GL_QUADS-style desktop quirks are unnecessary: the game only draws with
 *   client arrays + glDrawArrays;
 * - VBOs are emulated as Java byte arrays (ARBVertexBufferObject entry
 *   points), pointer offsets resolve to slices at draw time;
 * - occlusion queries are faked as "visible" by ARBOcclusionQuery.
 */
public final class GL11 {

    // display list modes (desktop GL values)
    private static final int COMPILE = 0x1300;
    private static final int ARRAY_BUFFER_ARB = 34962;
    private static final int FLOAT_TYPE = 0x1406;
    private static final int UNSIGNED_BYTE = 0x1401;

    // op ids for recorded display-list operations
    private static final int OP_ENABLE = 1;
    private static final int OP_DISABLE = 2;
    private static final int OP_BIND_TEXTURE = 3;
    private static final int OP_CLEAR = 4;
    private static final int OP_CLEAR_COLOR = 5;
    private static final int OP_CLEAR_DEPTH = 6;
    private static final int OP_COLOR3 = 7;
    private static final int OP_COLOR4 = 8;
    private static final int OP_COLOR_MASK = 9;
    private static final int OP_COLOR_MATERIAL = 10;
    private static final int OP_CULL_FACE = 11;
    private static final int OP_DEPTH_FUNC = 12;
    private static final int OP_DEPTH_MASK = 13;
    private static final int OP_BLEND_FUNC = 14;
    private static final int OP_ALPHA_FUNC = 15;
    private static final int OP_LINE_WIDTH = 16;
    private static final int OP_LOAD_IDENTITY = 17;
    private static final int OP_MATRIX_MODE = 18;
    private static final int OP_ORTHO = 19;
    private static final int OP_FRUSTUM = 20;
    private static final int OP_MULT_MATRIX = 21;
    private static final int OP_PUSH = 22;
    private static final int OP_POP = 23;
    private static final int OP_ROTATE = 24;
    private static final int OP_SCALE = 25;
    private static final int OP_TRANSLATE = 26;
    private static final int OP_SHADE_MODEL = 27;
    private static final int OP_POLYGON_OFFSET = 28;
    private static final int OP_NORMAL3 = 29;
    private static final int OP_FOG_I = 30;
    private static final int OP_FOG_F = 31;
    private static final int OP_FOG_BUF = 32;
    private static final int OP_LIGHT = 33;
    private static final int OP_LIGHT_MODEL = 34;
    private static final int OP_ENABLE_CLIENT = 35;
    private static final int OP_DISABLE_CLIENT = 36;
    private static final int OP_VP_BUF = 37;
    private static final int OP_VP_OFF = 38;
    private static final int OP_CP_BUF = 39;
    private static final int OP_CP_OFF = 40;
    private static final int OP_NP_BUF = 41;
    private static final int OP_NP_OFF = 42;
    private static final int OP_TP_BUF = 43;
    private static final int OP_TP_OFF = 44;
    private static final int OP_DRAW = 45;
    private static final int OP_TEX_PARAM = 46;
    private static final int OP_CALL_LIST = 47;
    private static final int OP_CALL_LISTS = 48;

    // ---- display list store ----
    private static final HashMap<Integer, ArrayList<Object[]>> LISTS = new HashMap<Integer, ArrayList<Object[]>>();
    private static ArrayList<Object[]> building;
    private static int buildingId;
    private static int buildingMode;
    private static int nextList = 1;
    private static int replayDepth = 0;

    // Lazily-materialized pointer records: when a client-array pointer is set
    // inside a display list we keep the live Buffer reference instead of an
    // eager snapshot, then copy exactly the drawn region at the next
    // glDrawArrays. The tessellator's buffer never flips its limit, so an
    // eager snapshot copies its full ~8 MB capacity per glyph list and fills
    // the 256 MB Android heap after ~30 lists (the font builds one list per
    // glyph). Stragglers (pointer set but never drawn in the list) are
    // materialized at glEndList with a hard cap.
    private static final ArrayList<LazyPtr> LAZY = new ArrayList<LazyPtr>();
    private static final int STRAGGLER_CAP = 2 * 1024 * 1024;
    private static final int REGION_CAP = 4 * 1024 * 1024;

    private static final class LazyPtr {
        final Object[] rec;
        final int slot;
        final Buffer src;
        final int elemBytes;
        long needed;

        LazyPtr(Object[] rec, int slot, Buffer src, int elemBytes) {
            this.rec = rec;
            this.slot = slot;
            this.src = src;
            this.elemBytes = elemBytes;
            this.needed = 0L;
        }
    }

    // ---- client array / VBO state ----
    private static int vpSize, vpType, vpStride;
    private static int vpBufferId;
    private static long vpOffset;
    private static Buffer vpClient;
    private static int cpSize, cpType, cpStride;
    private static int cpBufferId;
    private static long cpOffset;
    private static Buffer cpClient;
    private static int npType, npStride;
    private static int npBufferId;
    private static long npOffset;
    private static Buffer npClient;
    private static int tpSize, tpStride;
    private static int tpBufferId;
    private static long tpOffset;
    private static Buffer tpClient;

    private static int arrayBufferBound;
    // client-array enable tracking (GLES10 has no glIsEnabled binding);
    // all three arrays default to disabled in GL
    private static boolean csVertex;
    private static boolean csTexCoord;
    private static boolean csColor;
    private static final HashMap<Integer, byte[]> VBO_STORE = new HashMap<Integer, byte[]>();
    private static int nextBufferId = 1;
    private static int nextQueryId = 1;

    private GL11() {
    }

    // ------------------------------------------------------------------
    // recording helpers
    // ------------------------------------------------------------------
    private static boolean rec(int op, Object... args) {
        if (replayDepth > 0) {
            return false;
        }
        if (building == null) {
            return false;
        }
        Object[] a = new Object[args.length + 1];
        a[0] = Integer.valueOf(op);
        System.arraycopy(args, 0, a, 1, args.length);
        building.add(a);
        return buildingMode == COMPILE;
    }

    private static byte[] snapshot(Buffer buf) {
        if (buf == null) {
            return null;
        }
        Buffer dup = buf.duplicate();
        if (dup instanceof FloatBuffer) {
            FloatBuffer fb = (FloatBuffer) dup;
            ByteBuffer bb = ByteBuffer.allocate(fb.remaining() * 4)
                    .order(ByteOrder.nativeOrder());
            for (int i = fb.position(); i < fb.limit(); i++) {
                bb.putFloat(fb.get(i));
            }
            return bb.array();
        }
        if (dup instanceof IntBuffer) {
            IntBuffer ib = (IntBuffer) dup;
            ByteBuffer bb = ByteBuffer.allocate(ib.remaining() * 4)
                    .order(ByteOrder.nativeOrder());
            for (int i = ib.position(); i < ib.limit(); i++) {
                bb.putInt(ib.get(i));
            }
            return bb.array();
        }
        ByteBuffer bb = (ByteBuffer) dup;
        byte[] data = new byte[bb.remaining()];
        bb.get(data);
        return data;
    }

    // Like snapshot(), but copies at most maxBytes from the buffer's current
    // position (REGION_CAP as a final backstop). Used to materialize lazy
    // pointer records with exactly the region a glDrawArrays will consume.
    private static byte[] snapshotRegion(Buffer buf, long maxBytes) {
        if (buf == null) {
            return null;
        }
        if (maxBytes < 0L) {
            maxBytes = 0L;
        }
        Buffer dup = buf.duplicate();
        if (dup instanceof FloatBuffer) {
            FloatBuffer fb = (FloatBuffer) dup;
            long avail = (long) fb.remaining() * 4L;
            int n = (int) Math.min(Math.min(avail, maxBytes), REGION_CAP) & ~3;
            ByteBuffer bb = ByteBuffer.allocate(n).order(ByteOrder.nativeOrder());
            int end = fb.position() + (n >>> 2);
            for (int i = fb.position(); i < end; i++) {
                bb.putFloat(fb.get(i));
            }
            return bb.array();
        }
        if (dup instanceof IntBuffer) {
            IntBuffer ib = (IntBuffer) dup;
            long avail = (long) ib.remaining() * 4L;
            int n = (int) Math.min(Math.min(avail, maxBytes), REGION_CAP) & ~3;
            ByteBuffer bb = ByteBuffer.allocate(n).order(ByteOrder.nativeOrder());
            int end = ib.position() + (n >>> 2);
            for (int i = ib.position(); i < end; i++) {
                bb.putInt(ib.get(i));
            }
            return bb.array();
        }
        ByteBuffer bb = (ByteBuffer) dup;
        int n = (int) Math.min(Math.min((long) bb.remaining(), maxBytes), REGION_CAP);
        byte[] data = new byte[n];
        bb.get(data);
        return data;
    }

    private static int typeBytes(int type) {
        if (type == UNSIGNED_BYTE || type == 0x1400 /* GL_BYTE */) {
            return 1;
        }
        if (type == 0x1402 /* GL_SHORT */) {
            return 2;
        }
        return 4;
    }

    private static void registerLazy(Object[] rec, int slot, Buffer src, int elemBytes) {
        if (src == null) {
            // null pointer: the record keeps the null, wrap(null) replays safely
            return;
        }
        LAZY.add(new LazyPtr(rec, slot, src, elemBytes > 0 ? elemBytes : 1));
    }

    private static void materialize(LazyPtr p, long bytes) {
        if (bytes > p.needed) {
            p.needed = bytes;
            p.rec[p.slot] = snapshotRegion(p.src, bytes);
        }
    }

    private static void materializeDraw(int first, int count) {
        long verts = (long) first + (long) count;
        if (verts < 0L) {
            return;
        }
        for (int i = 0; i < LAZY.size(); i++) {
            LazyPtr p = LAZY.get(i);
            materialize(p, p.elemBytes * verts);
        }
    }

    private static void materializeStragglers() {
        for (int i = 0; i < LAZY.size(); i++) {
            LazyPtr p = LAZY.get(i);
            // Only pointers never consumed by a glDrawArrays need a fallback
            // copy here — records already materialized with their exact drawn
            // region must NOT be re-copied up to the cap (that re-introduced
            // ~2MB per glyph list and refilled the heap).
            if (p.needed == 0L) {
                materialize(p, STRAGGLER_CAP);
            }
        }
        LAZY.clear();
    }

    private static Buffer wrap(byte[] data, int type) {
        if (data == null) {
            return null;
        }
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length).order(ByteOrder.nativeOrder());
        bb.put(data);
        ((Buffer) bb).flip();
        if (type == FLOAT_TYPE) {
            return bb.asFloatBuffer();
        }
        return bb;
    }

    private static Buffer resolve(int bufferId, long offset, Buffer client, int type) {
        if (client != null) {
            return client;
        }
        if (bufferId != 0) {
            byte[] data = VBO_STORE.get(Integer.valueOf(bufferId));
            if (data == null) {
                return null;
            }
            int off = (int) offset;
            if (off < 0 || off > data.length) {
                return null;
            }
            // slice() first: position 0, limit = remaining bytes, so the
            // float view and the native pointer arithmetic always agree
            ByteBuffer bb = ByteBuffer.wrap(data, off, data.length - off)
                    .order(ByteOrder.nativeOrder())
                    .slice()
                    .order(ByteOrder.nativeOrder());
            return type == FLOAT_TYPE ? bb.asFloatBuffer() : bb;
        }
        return null;
    }

    // package-private hooks used by the ARB shims
    static void fakeGenQueries(IntBuffer ids) {
        if (ids == null) {
            return;
        }
        while (ids.remaining() > 0) {
            ids.put(nextQueryId++);
        }
    }

    static void fakeGenBuffers(IntBuffer ids) {
        if (ids == null) {
            return;
        }
        while (ids.remaining() > 0) {
            ids.put(nextBufferId++);
        }
    }

    static void bindBuffer(int target, int id) {
        if (target == ARRAY_BUFFER_ARB) {
            arrayBufferBound = id;
        }
    }

    static void bufferData(int target, ByteBuffer data) {
        if (target != ARRAY_BUFFER_ARB || arrayBufferBound == 0) {
            return;
        }
        byte[] copy = snapshot(data);
        VBO_STORE.put(Integer.valueOf(arrayBufferBound),
                copy == null ? new byte[0] : copy);
    }

    static void deleteBuffers(IntBuffer ids) {
        if (ids == null) {
            return;
        }
        IntBuffer dup = ids.duplicate();
        while (dup.remaining() > 0) {
            VBO_STORE.remove(Integer.valueOf(dup.get()));
        }
    }

    // ------------------------------------------------------------------
    // display lists
    // ------------------------------------------------------------------
    public static void glNewList(int list, int mode) {
        LAZY.clear();
        building = new ArrayList<Object[]>();
        buildingId = list;
        buildingMode = mode;
    }

    public static void glEndList() {
        if (building != null) {
            materializeStragglers();
            LISTS.put(Integer.valueOf(buildingId), building);
            building = null;
        }
    }

    public static int glGenLists(int range) {
        int id = nextList;
        nextList += Math.max(1, range);
        return id;
    }

    public static void glDeleteLists(int list, int range) {
        for (int i = 0; i < Math.max(1, range); i++) {
            LISTS.remove(Integer.valueOf(list + i));
        }
    }

    public static void glCallList(int list) {
        if (rec(OP_CALL_LIST, Integer.valueOf(list))) {
            return;
        }
        doCallList(list);
    }

    public static void glCallLists(IntBuffer lists) {
        if (lists == null) {
            return;
        }
        int[] arr = new int[lists.remaining()];
        IntBuffer dup = lists.duplicate();
        dup.get(arr);
        if (rec(OP_CALL_LISTS, arr)) {
            return;
        }
        for (int id : arr) {
            doCallList(id);
        }
    }

    private static void doCallList(int list) {
        ArrayList<Object[]> ops = LISTS.get(Integer.valueOf(list));
        if (ops == null) {
            return;
        }
        replayDepth++;
        try {
            for (Object[] a : ops) {
                exec(a);
            }
        } finally {
            replayDepth--;
        }
    }

    private static void exec(Object[] a) {
        int op = ((Integer) a[0]).intValue();
        switch (op) {
            case OP_ENABLE:
                glEnable(((Integer) a[1]).intValue());
                break;
            case OP_DISABLE:
                glDisable(((Integer) a[1]).intValue());
                break;
            case OP_BIND_TEXTURE:
                glBindTexture(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue());
                break;
            case OP_CLEAR:
                glClear(((Integer) a[1]).intValue());
                break;
            case OP_CLEAR_COLOR:
                glClearColor(f(a, 1), f(a, 2), f(a, 3), f(a, 4));
                break;
            case OP_CLEAR_DEPTH:
                glClearDepth(d(a, 1));
                break;
            case OP_COLOR3:
                glColor3f(f(a, 1), f(a, 2), f(a, 3));
                break;
            case OP_COLOR4:
                glColor4f(f(a, 1), f(a, 2), f(a, 3), f(a, 4));
                break;
            case OP_COLOR_MASK:
                glColorMask(b(a, 1), b(a, 2), b(a, 3), b(a, 4));
                break;
            case OP_COLOR_MATERIAL:
                glColorMaterial(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue());
                break;
            case OP_CULL_FACE:
                glCullFace(((Integer) a[1]).intValue());
                break;
            case OP_DEPTH_FUNC:
                glDepthFunc(((Integer) a[1]).intValue());
                break;
            case OP_DEPTH_MASK:
                glDepthMask(b(a, 1));
                break;
            case OP_BLEND_FUNC:
                glBlendFunc(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue());
                break;
            case OP_ALPHA_FUNC:
                glAlphaFunc(((Integer) a[1]).intValue(), f(a, 2));
                break;
            case OP_LINE_WIDTH:
                glLineWidth(f(a, 1));
                break;
            case OP_LOAD_IDENTITY:
                glLoadIdentity();
                break;
            case OP_MATRIX_MODE:
                glMatrixMode(((Integer) a[1]).intValue());
                break;
            case OP_ORTHO:
                glOrtho(d(a, 1), d(a, 2), d(a, 3), d(a, 4), d(a, 5), d(a, 6));
                break;
            case OP_FRUSTUM:
                glFrustum(d(a, 1), d(a, 2), d(a, 3), d(a, 4), d(a, 5), d(a, 6));
                break;
            case OP_MULT_MATRIX:
                glMultMatrix((float[]) a[1]);
                break;
            case OP_PUSH:
                glPushMatrix();
                break;
            case OP_POP:
                glPopMatrix();
                break;
            case OP_ROTATE:
                glRotatef(f(a, 1), f(a, 2), f(a, 3), f(a, 4));
                break;
            case OP_SCALE:
                glScalef(f(a, 1), f(a, 2), f(a, 3));
                break;
            case OP_TRANSLATE:
                glTranslatef(f(a, 1), f(a, 2), f(a, 3));
                break;
            case OP_SHADE_MODEL:
                glShadeModel(((Integer) a[1]).intValue());
                break;
            case OP_POLYGON_OFFSET:
                glPolygonOffset(f(a, 1), f(a, 2));
                break;
            case OP_NORMAL3:
                glNormal3f(f(a, 1), f(a, 2), f(a, 3));
                break;
            case OP_FOG_I:
                glFogi(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue());
                break;
            case OP_FOG_F:
                glFogf(((Integer) a[1]).intValue(), f(a, 2));
                break;
            case OP_FOG_BUF:
                glFog(((Integer) a[1]).intValue(), (FloatBuffer) a[2]);
                break;
            case OP_LIGHT:
                glLight(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        (FloatBuffer) a[3]);
                break;
            case OP_LIGHT_MODEL:
                glLightModel(((Integer) a[1]).intValue(), (FloatBuffer) a[2]);
                break;
            case OP_ENABLE_CLIENT:
                glEnableClientState(((Integer) a[1]).intValue());
                break;
            case OP_DISABLE_CLIENT:
                glDisableClientState(((Integer) a[1]).intValue());
                break;
            case OP_VP_BUF:
                applyVp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue(),
                        wrap((byte[]) a[4], ((Integer) a[2]).intValue()), 0, 0);
                break;
            case OP_VP_OFF:
                applyVp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue(), null,
                        ((Integer) a[4]).intValue(), ((Long) a[5]).longValue());
                break;
            case OP_CP_BUF:
                applyCp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue(),
                        wrap((byte[]) a[4], ((Integer) a[2]).intValue()), 0, 0);
                break;
            case OP_CP_OFF:
                applyCp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue(), null,
                        ((Integer) a[4]).intValue(), ((Long) a[5]).longValue());
                break;
            case OP_NP_BUF:
                applyNp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        wrap((byte[]) a[3], ((Integer) a[1]).intValue()), 0, 0);
                break;
            case OP_NP_OFF:
                applyNp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        null, ((Integer) a[3]).intValue(), ((Long) a[4]).longValue());
                break;
            case OP_TP_BUF:
                applyTp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        wrap((byte[]) a[3], FLOAT_TYPE), 0, 0);
                break;
            case OP_TP_OFF:
                applyTp(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        null, ((Integer) a[3]).intValue(), ((Long) a[4]).longValue());
                break;
            case OP_DRAW:
                glDrawArrays(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue());
                break;
            case OP_TEX_PARAM:
                glTexParameteri(((Integer) a[1]).intValue(), ((Integer) a[2]).intValue(),
                        ((Integer) a[3]).intValue());
                break;
            case OP_CALL_LIST:
                doCallList(((Integer) a[1]).intValue());
                break;
            case OP_CALL_LISTS:
                for (int id : (int[]) a[1]) {
                    doCallList(id);
                }
                break;
            default:
                break;
        }
    }

    private static float f(Object[] a, int i) {
        return ((Float) a[i]).floatValue();
    }

    private static double d(Object[] a, int i) {
        return ((Double) a[i]).doubleValue();
    }

    private static boolean b(Object[] a, int i) {
        return ((Boolean) a[i]).booleanValue();
    }

    // ------------------------------------------------------------------
    // state-setting entry points
    // ------------------------------------------------------------------
    public static void glEnable(int cap) {
        if (rec(OP_ENABLE, Integer.valueOf(cap))) {
            return;
        }
        GLES10.glEnable(cap);
    }

    public static void glDisable(int cap) {
        if (rec(OP_DISABLE, Integer.valueOf(cap))) {
            return;
        }
        GLES10.glDisable(cap);
    }

    public static void glBindTexture(int target, int texture) {
        if (rec(OP_BIND_TEXTURE, Integer.valueOf(target), Integer.valueOf(texture))) {
            return;
        }
        GLES10.glBindTexture(target, texture);
    }

    public static void glClear(int mask) {
        if (rec(OP_CLEAR, Integer.valueOf(mask))) {
            return;
        }
        GLES10.glClear(mask);
    }

    public static void glClearColor(float r, float g, float b, float a) {
        if (rec(OP_CLEAR_COLOR, Float.valueOf(r), Float.valueOf(g), Float.valueOf(b),
                Float.valueOf(a))) {
            return;
        }
        GLES10.glClearColor(r, g, b, a);
    }

    public static void glClearDepth(double depth) {
        if (rec(OP_CLEAR_DEPTH, Double.valueOf(depth))) {
            return;
        }
        GLES10.glClearDepthf((float) depth);
    }

    public static void glColor3f(float r, float g, float b) {
        curR = r;
        curG = g;
        curB = b;
        curA = 1.0f;
        if (rec(OP_COLOR3, Float.valueOf(r), Float.valueOf(g), Float.valueOf(b))) {
            return;
        }
        GLES10.glColor4f(r, g, b, 1.0f);
    }

    public static void glColor4f(float r, float g, float b, float a) {
        curR = r;
        curG = g;
        curB = b;
        curA = a;
        if (rec(OP_COLOR4, Float.valueOf(r), Float.valueOf(g), Float.valueOf(b),
                Float.valueOf(a))) {
            return;
        }
        GLES10.glColor4f(r, g, b, a);
    }

    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) {
        if (rec(OP_COLOR_MASK, Boolean.valueOf(r), Boolean.valueOf(g), Boolean.valueOf(b),
                Boolean.valueOf(a))) {
            return;
        }
        GLES10.glColorMask(r, g, b, a);
    }

    public static void glColorMaterial(int face, int mode) {
        if (rec(OP_COLOR_MATERIAL, Integer.valueOf(face), Integer.valueOf(mode))) {
            return;
        }
        // GLES1 has no glColorMaterial binding; MC's use is cosmetic here
    }

    public static void glCullFace(int mode) {
        if (rec(OP_CULL_FACE, Integer.valueOf(mode))) {
            return;
        }
        GLES10.glCullFace(mode);
    }

    public static void glDepthFunc(int func) {
        if (rec(OP_DEPTH_FUNC, Integer.valueOf(func))) {
            return;
        }
        GLES10.glDepthFunc(func);
    }

    public static void glDepthMask(boolean flag) {
        if (rec(OP_DEPTH_MASK, Boolean.valueOf(flag))) {
            return;
        }
        GLES10.glDepthMask(flag);
    }

    public static void glBlendFunc(int src, int dst) {
        if (rec(OP_BLEND_FUNC, Integer.valueOf(src), Integer.valueOf(dst))) {
            return;
        }
        GLES10.glBlendFunc(src, dst);
    }

    public static void glAlphaFunc(int func, float ref) {
        if (rec(OP_ALPHA_FUNC, Integer.valueOf(func), Float.valueOf(ref))) {
            return;
        }
        GLES10.glAlphaFunc(func, ref);
    }

    public static void glLineWidth(float width) {
        if (rec(OP_LINE_WIDTH, Float.valueOf(width))) {
            return;
        }
        GLES10.glLineWidth(width);
    }

    public static void glLoadIdentity() {
        if (rec(OP_LOAD_IDENTITY)) {
            return;
        }
        GLES10.glLoadIdentity();
    }

    public static void glMatrixMode(int mode) {
        if (rec(OP_MATRIX_MODE, Integer.valueOf(mode))) {
            return;
        }
        GLES10.glMatrixMode(mode);
    }

    public static void glOrtho(double l, double r, double b, double t, double n, double f) {
        if (rec(OP_ORTHO, Double.valueOf(l), Double.valueOf(r), Double.valueOf(b),
                Double.valueOf(t), Double.valueOf(n), Double.valueOf(f))) {
            return;
        }
        GLES10.glOrthof((float) l, (float) r, (float) b, (float) t, (float) n, (float) f);
    }

    public static void glFrustum(double l, double r, double b, double t, double n, double f) {
        if (rec(OP_FRUSTUM, Double.valueOf(l), Double.valueOf(r), Double.valueOf(b),
                Double.valueOf(t), Double.valueOf(n), Double.valueOf(f))) {
            return;
        }
        GLES10.glFrustumf((float) l, (float) r, (float) b, (float) t, (float) n, (float) f);
    }

    public static void glMultMatrix(float[] m) {
        if (rec(OP_MULT_MATRIX, m)) {
            return;
        }
        FloatBuffer fb = org.lwjgl.BufferUtils.createFloatBuffer(16);
        fb.put(m);
        ((Buffer) fb).flip();
        GLES10.glMultMatrixf(fb);
    }

    public static void glPushMatrix() {
        if (rec(OP_PUSH)) {
            return;
        }
        GLES10.glPushMatrix();
    }

    public static void glPopMatrix() {
        if (rec(OP_POP)) {
            return;
        }
        GLES10.glPopMatrix();
    }

    public static void glRotatef(float ang, float x, float y, float z) {
        if (rec(OP_ROTATE, Float.valueOf(ang), Float.valueOf(x), Float.valueOf(y),
                Float.valueOf(z))) {
            return;
        }
        GLES10.glRotatef(ang, x, y, z);
    }

    public static void glScalef(float x, float y, float z) {
        if (rec(OP_SCALE, Float.valueOf(x), Float.valueOf(y), Float.valueOf(z))) {
            return;
        }
        GLES10.glScalef(x, y, z);
    }

    public static void glTranslatef(float x, float y, float z) {
        if (rec(OP_TRANSLATE, Float.valueOf(x), Float.valueOf(y), Float.valueOf(z))) {
            return;
        }
        GLES10.glTranslatef(x, y, z);
    }

    public static void glShadeModel(int mode) {
        if (rec(OP_SHADE_MODEL, Integer.valueOf(mode))) {
            return;
        }
        GLES10.glShadeModel(mode);
    }

    public static void glPolygonOffset(float factor, float units) {
        if (rec(OP_POLYGON_OFFSET, Float.valueOf(factor), Float.valueOf(units))) {
            return;
        }
        GLES10.glPolygonOffset(factor, units);
    }

    public static void glNormal3f(float x, float y, float z) {
        if (rec(OP_NORMAL3, Float.valueOf(x), Float.valueOf(y), Float.valueOf(z))) {
            return;
        }
        GLES10.glNormal3f(x, y, z);
    }

    public static void glFogi(int pname, int param) {
        if (rec(OP_FOG_I, Integer.valueOf(pname), Integer.valueOf(param))) {
            return;
        }
        GLES10.glFogx(pname, param);
    }

    public static void glFogf(int pname, float param) {
        if (rec(OP_FOG_F, Integer.valueOf(pname), Float.valueOf(param))) {
            return;
        }
        GLES10.glFogf(pname, param);
    }

    public static void glFog(int pname, FloatBuffer params) {
        if (rec(OP_FOG_BUF, Integer.valueOf(pname), params)) {
            return;
        }
        GLES10.glFogfv(pname, params);
    }

    public static void glLight(int light, int pname, FloatBuffer params) {
        if (rec(OP_LIGHT, Integer.valueOf(light), Integer.valueOf(pname), params)) {
            return;
        }
        GLES10.glLightfv(light, pname, params);
    }

    public static void glLightModel(int pname, FloatBuffer params) {
        if (rec(OP_LIGHT_MODEL, Integer.valueOf(pname), params)) {
            return;
        }
        GLES10.glLightModelfv(pname, params);
    }

    public static void glEnableClientState(int array) {
        if (rec(OP_ENABLE_CLIENT, Integer.valueOf(array))) {
            return;
        }
        GLES10.glEnableClientState(array);
        if (array == 0x8074) {
            csVertex = true;
        } else if (array == 0x8078) {
            csTexCoord = true;
        } else if (array == 0x8076) {
            csColor = true;
        }
    }

    public static void glDisableClientState(int array) {
        if (rec(OP_DISABLE_CLIENT, Integer.valueOf(array))) {
            return;
        }
        GLES10.glDisableClientState(array);
        if (array == 0x8074) {
            csVertex = false;
        } else if (array == 0x8078) {
            csTexCoord = false;
        } else if (array == 0x8076) {
            csColor = false;
        }
    }

    public static void glTexParameteri(int target, int pname, int param) {
        if (rec(OP_TEX_PARAM, Integer.valueOf(target), Integer.valueOf(pname),
                Integer.valueOf(param))) {
            return;
        }
        GLES10.glTexParameterf(target, pname, param);
    }

    // ------------------------------------------------------------------
    // vertex arrays / drawing
    // ------------------------------------------------------------------
    private static void applyVp(int size, int type, int stride, Buffer client,
                                int bufferId, long offset) {
        vpSize = size;
        vpType = type;
        vpStride = stride;
        vpClient = client;
        vpBufferId = bufferId;
        vpOffset = offset;
    }

    private static void applyCp(int size, int type, int stride, Buffer client,
                                int bufferId, long offset) {
        cpSize = size;
        cpType = type;
        cpStride = stride;
        cpClient = client;
        cpBufferId = bufferId;
        cpOffset = offset;
    }

    private static void applyNp(int type, int stride, Buffer client, int bufferId,
                                long offset) {
        npType = type;
        npStride = stride;
        npClient = client;
        npBufferId = bufferId;
        npOffset = offset;
    }

    private static void applyTp(int size, int stride, Buffer client, int bufferId,
                                long offset) {
        tpSize = size;
        tpStride = stride;
        tpClient = client;
        tpBufferId = bufferId;
        tpOffset = offset;
    }

    public static void glVertexPointer(int size, int type, int stride, long pointer) {
        int vbo = arrayBufferBound;
        if (building != null && replayDepth == 0) {
            if (rec(OP_VP_OFF, Integer.valueOf(size), Integer.valueOf(type),
                    Integer.valueOf(stride), Integer.valueOf(vbo), Long.valueOf(pointer))) {
                return;
            }
        }
        applyVp(size, type, stride, null, vbo, pointer);
    }

    public static void glVertexPointer(int size, int type, int stride, FloatBuffer pointer) {
        if (building != null && replayDepth == 0) {
            int elem = stride > 0 ? stride : size * typeBytes(type);
            boolean compile = rec(OP_VP_BUF, Integer.valueOf(size), Integer.valueOf(type),
                    Integer.valueOf(stride), pointer);
            registerLazy(building.get(building.size() - 1), 4, pointer, elem);
            if (compile) {
                return;
            }
        }
        applyVp(size, type, stride, pointer, 0, 0);
    }

    public static void glVertexPointer(int size, int type, FloatBuffer pointer) {
        glVertexPointer(size, type, 0, pointer);
    }

    public static void glColorPointer(int size, int type, int stride, long pointer) {
        int vbo = arrayBufferBound;
        if (building != null && replayDepth == 0) {
            if (rec(OP_CP_OFF, Integer.valueOf(size), Integer.valueOf(type),
                    Integer.valueOf(stride), Integer.valueOf(vbo), Long.valueOf(pointer))) {
                return;
            }
        }
        applyCp(size, type, stride, null, vbo, pointer);
    }

    public static void glColorPointer(int size, boolean normalized, int stride,
                                     ByteBuffer pointer) {
        if (building != null && replayDepth == 0) {
            int elem = stride > 0 ? stride : size * typeBytes(UNSIGNED_BYTE);
            boolean compile = rec(OP_CP_BUF, Integer.valueOf(size), Integer.valueOf(UNSIGNED_BYTE),
                    Integer.valueOf(stride), pointer);
            registerLazy(building.get(building.size() - 1), 4, pointer, elem);
            if (compile) {
                return;
            }
        }
        applyCp(size, UNSIGNED_BYTE, stride, pointer, 0, 0);
    }

    public static void glNormalPointer(int type, int stride, long pointer) {
        int vbo = arrayBufferBound;
        if (building != null && replayDepth == 0) {
            if (rec(OP_NP_OFF, Integer.valueOf(type), Integer.valueOf(stride),
                    Integer.valueOf(vbo), Long.valueOf(pointer))) {
                return;
            }
        }
        applyNp(type, stride, null, vbo, pointer);
    }

    public static void glNormalPointer(int type, ByteBuffer pointer) {
        if (building != null && replayDepth == 0) {
            int elem = 3 * typeBytes(type);
            boolean compile = rec(OP_NP_BUF, Integer.valueOf(type), Integer.valueOf(0),
                    pointer);
            registerLazy(building.get(building.size() - 1), 3, pointer, elem);
            if (compile) {
                return;
            }
        }
        applyNp(type, 0, pointer, 0, 0);
    }

    public static void glTexCoordPointer(int size, int type, int stride, long pointer) {
        int vbo = arrayBufferBound;
        if (building != null && replayDepth == 0) {
            if (rec(OP_TP_OFF, Integer.valueOf(size), Integer.valueOf(type),
                    Integer.valueOf(stride), Integer.valueOf(vbo), Long.valueOf(pointer))) {
                return;
            }
        }
        applyTp(size, stride, null, vbo, pointer);
    }

    public static void glTexCoordPointer(int size, int stride, FloatBuffer pointer) {
        if (building != null && replayDepth == 0) {
            int elem = stride > 0 ? stride : size * typeBytes(FLOAT_TYPE);
            // Record layout must match exec()'s OP_TP_BUF case:
            // [op, size, stride, data] — data at index 3.
            boolean compile = rec(OP_TP_BUF, Integer.valueOf(size),
                    Integer.valueOf(stride), pointer);
            registerLazy(building.get(building.size() - 1), 3, pointer, elem);
            if (compile) {
                return;
            }
        }
        applyTp(size, stride, pointer, 0, 0);
    }

    public static void glDrawArrays(int mode, int first, int count) {
        if (building != null && replayDepth == 0 && !LAZY.isEmpty()) {
            materializeDraw(first, count);
        }
        if (rec(OP_DRAW, Integer.valueOf(mode), Integer.valueOf(first),
                Integer.valueOf(count))) {
            return;
        }
        doDrawArrays(mode, first, count);
    }

    private static void doDrawArrays(int mode, int first, int count) {
        Buffer vb = resolve(vpBufferId, vpOffset, vpClient, vpType);
        if (vb != null) {
            GLES10.glVertexPointer(vpSize, vpType, vpStride, vb);
        }
        Buffer cb2 = resolve(cpBufferId, cpOffset, cpClient, cpType);
        if (cb2 != null) {
            GLES10.glColorPointer(cpSize, cpType, cpStride, cb2);
        }
        Buffer nb = resolve(npBufferId, npOffset, npClient, npType);
        if (nb != null) {
            GLES10.glNormalPointer(npType, npStride, nb);
        }
        Buffer tb = resolve(tpBufferId, tpOffset, tpClient, FLOAT_TYPE);
        if (tb != null) {
            GLES10.glTexCoordPointer(tpSize, FLOAT_TYPE, tpStride, tb);
        }
        GLES10.glDrawArrays(mode, first, count);
    }

    // ------------------------------------------------------------------
    // textures / queries / gets
    // ------------------------------------------------------------------
    public static void glTexImage2D(int target, int level, int internalformat,
                                    int width, int height, int border, int format,
                                    int type, ByteBuffer pixels) {
        GLES10.glTexImage2D(target, level, internalformat, width, height, border,
                format, type, pixels);
    }

    public static void glTexSubImage2D(int target, int level, int xoffset, int yoffset,
                                       int width, int height, int format, int type,
                                       ByteBuffer pixels) {
        GLES10.glTexSubImage2D(target, level, xoffset, yoffset, width, height,
                format, type, pixels);
    }

    public static void glGenTextures(IntBuffer textures) {
        if (textures == null) {
            return;
        }
        int n = textures.remaining();
        int[] tmp = new int[n];
        GLES10.glGenTextures(n, tmp, 0);
        for (int i = 0; i < n; i++) {
            textures.put(tmp[i]);
        }
    }

    public static void glDeleteTextures(IntBuffer textures) {
        if (textures == null) {
            return;
        }
        IntBuffer dup = textures.duplicate();
        int n = dup.remaining();
        int[] tmp = new int[n];
        dup.get(tmp);
        GLES10.glDeleteTextures(n, tmp, 0);
    }

    public static int glGenTextures() {
        int[] a = new int[1];
        GLES10.glGenTextures(1, a, 0);
        return a[0];
    }

    public static void glDeleteTextures(int id) {
        int[] a = new int[]{id};
        GLES10.glDeleteTextures(1, a, 0);
    }

    // ------------------------------------------------------------------
    // immediate mode (glBegin/glEnd) -- GLES1 has none, so vertices are
    // accumulated and drawn with client arrays at glEnd. Used by the
    // RenderScale blit quad (GL_QUADS -> triangles).
    // ------------------------------------------------------------------
    private static final int MAX_IMM = 4096;
    private static final float[] IMM_V = new float[MAX_IMM * 3];
    private static final float[] IMM_T = new float[MAX_IMM * 2];
    private static final float[] IMM_C = new float[MAX_IMM * 4];
    private static int immCount;
    private static int immMode;
    private static float curS;
    private static float curT;
    private static float curR = 1.0f;
    private static float curG = 1.0f;
    private static float curB = 1.0f;
    private static float curA = 1.0f;

    public static void glBegin(int mode) {
        immCount = 0;
        immMode = mode;
    }

    public static void glEnd() {
        flushImmediate();
    }

    public static void glTexCoord2f(float s, float t) {
        curS = s;
        curT = t;
    }

    public static void glVertex2f(float x, float y) {
        if (immCount >= MAX_IMM) {
            return;
        }
        int v = immCount * 3;
        IMM_V[v] = x;
        IMM_V[v + 1] = y;
        IMM_V[v + 2] = 0.0f;
        int tc = immCount * 2;
        IMM_T[tc] = curS;
        IMM_T[tc + 1] = curT;
        int c = immCount * 4;
        IMM_C[c] = curR;
        IMM_C[c + 1] = curG;
        IMM_C[c + 2] = curB;
        IMM_C[c + 3] = curA;
        immCount++;
    }

    public static void glVertex3f(float x, float y, float z) {
        if (immCount >= MAX_IMM) {
            return;
        }
        int v = immCount * 3;
        IMM_V[v] = x;
        IMM_V[v + 1] = y;
        IMM_V[v + 2] = z;
        int tc = immCount * 2;
        IMM_T[tc] = curS;
        IMM_T[tc + 1] = curT;
        int c = immCount * 4;
        IMM_C[c] = curR;
        IMM_C[c + 1] = curG;
        IMM_C[c + 2] = curB;
        IMM_C[c + 3] = curA;
        immCount++;
    }

    private static void flushImmediate() {
        int n = immCount;
        immCount = 0;
        if (n == 0) {
            return;
        }
        int[] idx;
        int drawMode;
        if (immMode == 7 /* GL_QUADS */) {
            int quads = n / 4;
            if (quads == 0) {
                return;
            }
            idx = new int[quads * 6];
            int w = 0;
            for (int q = 0; q < quads; q++) {
                int b = q * 4;
                idx[w++] = b;
                idx[w++] = b + 1;
                idx[w++] = b + 2;
                idx[w++] = b;
                idx[w++] = b + 2;
                idx[w++] = b + 3;
            }
            drawMode = 4; /* GL_TRIANGLES */
        } else {
            idx = new int[n];
            for (int i = 0; i < n; i++) {
                idx[i] = i;
            }
            drawMode = immMode;
        }
        float[] verts = new float[idx.length * 3];
        float[] texs = new float[idx.length * 2];
        float[] cols = new float[idx.length * 4];
        for (int i = 0; i < idx.length; i++) {
            int s = idx[i];
            verts[i * 3] = IMM_V[s * 3];
            verts[i * 3 + 1] = IMM_V[s * 3 + 1];
            verts[i * 3 + 2] = IMM_V[s * 3 + 2];
            texs[i * 2] = IMM_T[s * 2];
            texs[i * 2 + 1] = IMM_T[s * 2 + 1];
            cols[i * 4] = IMM_C[s * 4];
            cols[i * 4 + 1] = IMM_C[s * 4 + 1];
            cols[i * 4 + 2] = IMM_C[s * 4 + 2];
            cols[i * 4 + 3] = IMM_C[s * 4 + 3];
        }
        FloatBuffer vb = directFloat(verts);
        FloatBuffer tb = directFloat(texs);
        FloatBuffer cb = directFloat(cols);
        boolean hadV = csVertex;
        boolean hadT = csTexCoord;
        boolean hadC = csColor;
        int prevBuffer = arrayBufferBound;
        if (prevBuffer != 0) {
            bindBuffer(ARRAY_BUFFER_ARB, 0);
        }
        GLES10.glEnableClientState(0x8074);
        GLES10.glEnableClientState(0x8078);
        GLES10.glEnableClientState(0x8076);
        GLES10.glVertexPointer(3, FLOAT_TYPE, 0, vb);
        GLES10.glTexCoordPointer(2, FLOAT_TYPE, 0, tb);
        GLES10.glColorPointer(4, FLOAT_TYPE, 0, cb);
        GLES10.glDrawArrays(drawMode, 0, idx.length);
        if (!hadV) {
            GLES10.glDisableClientState(0x8074);
        }
        if (!hadT) {
            GLES10.glDisableClientState(0x8078);
        }
        if (!hadC) {
            GLES10.glDisableClientState(0x8076);
        }
        csVertex = hadV;
        csTexCoord = hadT;
        csColor = hadC;
        if (prevBuffer != 0) {
            bindBuffer(ARRAY_BUFFER_ARB, prevBuffer);
        }
    }

    private static FloatBuffer directFloat(float[] data) {
        FloatBuffer fb = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(data);
        ((Buffer) fb).flip();
        return fb;
    }

    public static int glGetError() {
        return GLES10.glGetError();
    }

    public static String glGetString(int name) {
        return GLES10.glGetString(name);
    }

    public static void glGetFloat(int pname, FloatBuffer params) {
        android.opengl.GLES11.glGetFloatv(pname, params);
    }

    public static void glGetInteger(int pname, IntBuffer params) {
        if (params == null) {
            return;
        }
        int n = params.remaining();
        int[] tmp = new int[n];
        GLES10.glGetIntegerv(pname, tmp, 0);
        for (int i = 0; i < n; i++) {
            params.put(tmp[i]);
        }
    }

    public static void glViewport(int x, int y, int width, int height) {
        GLES10.glViewport(x, y, width, height);
    }

    public static void glFlush() {
        GLES10.glFlush();
    }

    public static void glFinish() {
        GLES10.glFinish();
    }

    public static void glPixelStorei(int pname, int param) {
        GLES10.glPixelStorei(pname, param);
    }

    public static void glReadPixels(int x, int y, int width, int height, int format,
                                    int type, ByteBuffer pixels) {
        GLES10.glReadPixels(x, y, width, height, format, type, pixels);
    }

    public static void glCopyTexSubImage2D(int target, int level, int xoffset, int yoffset,
                                           int x, int y, int width, int height) {
        GLES10.glCopyTexSubImage2D(target, level, xoffset, yoffset, x, y, width, height);
    }

    public static void glHint(int target, int mode) {
        GLES10.glHint(target, mode);
    }

    public static void glDepthRange(double nearVal, double farVal) {
        GLES10.glDepthRangef((float) nearVal, (float) farVal);
    }

    public static void glDrawElements(int mode, int count, int type, long indices) {
        // not used by the game; kept for completeness
        GLES10.glDrawElements(mode, count, type, null);
    }
}
