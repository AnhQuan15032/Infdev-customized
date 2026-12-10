package org.lwjgl.util.glu;

import org.lwjgl.opengl.GL11;

/** Android shim: the two GLU entry points the game references. */
public final class GLU {
    private GLU() {
    }

    public static String gluErrorString(int error) {
        switch (error) {
            case 0:
                return "no error";
            case 1280:
                return "invalid enum";
            case 1281:
                return "invalid value";
            case 1282:
                return "invalid operation";
            case 1285:
                return "out of memory";
            default:
                return "unknown error";
        }
    }

    public static void gluPerspective(float fovy, float aspect, float zNear, float zFar) {
        float top = (float) (zNear * Math.tan(Math.toRadians(fovy) / 2.0));
        float bottom = -top;
        float left = bottom * aspect;
        float right = top * aspect;
        GL11.glFrustum(left, right, bottom, top, zNear, zFar);
    }

    public static void gluOrtho2D(float left, float right, float bottom, float top) {
        GL11.glOrtho(left, right, bottom, top, -1.0, 1.0);
    }

    public static void gluLookAt(float eyex, float eyey, float eyez,
                                 float centerx, float centery, float centerz,
                                 float upx, float upy, float upz) {
        float[] f = new float[16];
        float[] up = new float[]{upx, upy, upz};
        float[] eye = new float[]{eyex, eyey, eyez};
        float[] center = new float[]{centerx, centery, centerz};
        float[] zc = new float[3];
        float[] xc = new float[3];
        float[] yc = new float[3];
        for (int i = 0; i < 3; i++) {
            zc[i] = eye[i] - center[i];
        }
        float len = (float) Math.sqrt(zc[0] * zc[0] + zc[1] * zc[1] + zc[2] * zc[2]);
        if (len != 0.0f) {
            zc[0] /= len;
            zc[1] /= len;
            zc[2] /= len;
        }
        xc[0] = up[1] * zc[2] - up[2] * zc[1];
        xc[1] = up[2] * zc[0] - up[0] * zc[2];
        xc[2] = up[0] * zc[1] - up[1] * zc[0];
        len = (float) Math.sqrt(xc[0] * xc[0] + xc[1] * xc[1] + xc[2] * xc[2]);
        if (len != 0.0f) {
            xc[0] /= len;
            xc[1] /= len;
            xc[2] /= len;
        }
        yc[0] = zc[1] * xc[2] - zc[2] * xc[1];
        yc[1] = zc[2] * xc[0] - zc[0] * xc[2];
        yc[2] = zc[0] * xc[1] - zc[1] * xc[0];
        f[0] = xc[0];
        f[4] = xc[1];
        f[8] = xc[2];
        f[12] = -(xc[0] * eye[0] + xc[1] * eye[1] + xc[2] * eye[2]);
        f[1] = yc[0];
        f[5] = yc[1];
        f[9] = yc[2];
        f[13] = -(yc[0] * eye[0] + yc[1] * eye[1] + yc[2] * eye[2]);
        f[2] = zc[0];
        f[6] = zc[1];
        f[10] = zc[2];
        f[14] = -(zc[0] * eye[0] + zc[1] * eye[1] + zc[2] * eye[2]);
        f[3] = 0.0f;
        f[7] = 0.0f;
        f[11] = 0.0f;
        f[15] = 1.0f;
        GL11.glMultMatrix(f);
    }
}
