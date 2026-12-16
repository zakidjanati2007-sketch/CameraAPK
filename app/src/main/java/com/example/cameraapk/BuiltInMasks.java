package com.example.cameraapk;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** أقنعة من تصميمنا: نسيج مرسوم على شكل وجه محايد، وأجزاء مجسمة. */
final class BuiltInMasks {

    private BuiltInMasks() {
    }

    static final String[] NAMES = {"شيطان أخضر", "أرنب", "روبوت"};

    private static final int W = 512;
    private static final int H = 680;
    private static final float SCALE = 300f;

    private static final int[] OVAL = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};
    private static final int[] EYE_R = {
            33, 7, 163, 144, 145, 153, 154, 155,
            133, 173, 157, 158, 159, 160, 161, 246};
    private static final int[] EYE_L = {
            263, 249, 390, 373, 374, 380, 381, 382,
            362, 398, 384, 385, 386, 387, 388, 466};
    private static final int[] LIPS = {
            61, 146, 91, 181, 84, 17, 314, 405, 321, 375,
            291, 409, 270, 269, 267, 0, 37, 39, 40, 185};
    private static final int[] BROW_R_UP = {70, 63, 105, 66, 107};
    private static final int[] BROW_R_LOW = {46, 53, 52, 65, 55};
    private static final int[] BROW_L_UP = {300, 293, 334, 296, 336};
    private static final int[] BROW_L_LOW = {276, 283, 282, 295, 285};

    static Mask create(int id) {

        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float[] c = Canon.points(SCALE, W / 2f, 340f);
        Solid solid = new Solid();

        if (id == 0) {
            devil(canvas, c, solid);
        } else if (id == 1) {
            rabbit(canvas, c, solid);
        } else {
            robot(canvas, c, solid);
        }

        return new Mask(bitmap, c, solid);
    }

    // ---------- شيطان أخضر ----------

    private static void devil(Canvas g, float[] c, Solid solid) {

        base(g, c, new int[]{0xFF86E896, 0xFF3AAE5E, 0xFF1F7D44});

        Paint shade = blurred(0x77073A1B, 16);
        g.drawPath(loop(c, EYE_R, 2f), shade);
        g.drawPath(loop(c, EYE_L, 2f), shade);

        Paint dark = fill(0xFF0B3D1E);
        g.drawPath(brow(c, BROW_R_UP, BROW_R_LOW), dark);
        g.drawPath(brow(c, BROW_L_UP, BROW_L_LOW), dark);

        Paint ring = stroke(0xFF0B3D1E, 11);
        g.drawPath(loop(c, EYE_R, 1.3f), ring);
        g.drawPath(loop(c, EYE_L, 1.3f), ring);

        // جوهرة على الجبهة
        float gx = (c[10 * 2] + c[9 * 2]) / 2;
        float gy = (c[10 * 2 + 1] + c[9 * 2 + 1]) / 2 + 4;
        Path gem = new Path();
        gem.moveTo(gx, gy - 30);
        gem.lineTo(gx + 14, gy);
        gem.lineTo(gx, gy + 30);
        gem.lineTo(gx - 14, gy);
        gem.close();
        g.drawPath(gem, fill(0xFF1B7F46));
        g.drawPath(gem, stroke(0xFF0B3D1E, 3));

        // خطوط الخدين
        Paint stripe = stroke(0xFF0E5A2C, 9);

        for (int cheek : new int[]{205, 425}) {
            float dir = c[cheek * 2] < W / 2f ? -1 : 1;

            for (int k = 0; k < 3; k++) {
                float y = c[cheek * 2 + 1] - 6 + k * 24;
                g.drawLine(c[cheek * 2] + dir * 4, y,
                        c[cheek * 2] + dir * 74, y - 14, stripe);
            }
        }

        g.drawPath(loop(c, LIPS, 1f), fill(0xFF1E8A4A));
        g.drawPath(loop(c, LIPS, 1f), stroke(0xFF0B3D1E, 4));

        // قرنان وأذنان مدببتان
        for (int side = -1; side <= 1; side += 2) {
            solid.add(Solid.tube(new float[][]{
                            {side * 0.26f, 0.58f, 0.02f},
                            {side * 0.34f, 0.80f, 0.05f},
                            {side * 0.33f, 1.04f, 0.10f},
                            {side * 0.24f, 1.22f, 0.16f}},
                    new float[]{0.11f, 0.09f, 0.055f, 0f}, 1f, 1f,
                    0xFF1C7A3C, 0.5f, false));
            solid.add(Solid.tube(new float[][]{
                            {side * 0.50f, 0.04f, -0.06f},
                            {side * 0.66f, 0.20f, -0.09f},
                            {side * 0.82f, 0.44f, -0.11f}},
                    new float[]{0.11f, 0.085f, 0f}, 1f, 0.3f,
                    0xFF2FA354, 0.25f, false));
        }
    }

    // ---------- أرنب ----------

    private static void rabbit(Canvas g, float[] c, Solid solid) {

        base(g, c, new int[]{0xFFB4F2BA, 0xFF63C97C, 0xFF3FA862});

        // الخطم الفاتح
        float mx = (c[4 * 2] + c[17 * 2]) / 2;
        float my = (c[4 * 2 + 1] + c[17 * 2 + 1]) / 2 + 6;
        g.drawOval(new RectF(mx - 92, my - 70, mx + 92, my + 78),
                blurred(0xFFD6FADB, 8));

        Paint dark = stroke(0xFF0E4A22, 7);
        g.drawPath(loop(c, EYE_R, 1.25f), dark);
        g.drawPath(loop(c, EYE_L, 1.25f), dark);
        g.drawPath(brow(c, BROW_R_UP, BROW_R_LOW), fill(0xFF1D6E3A));
        g.drawPath(brow(c, BROW_L_UP, BROW_L_LOW), fill(0xFF1D6E3A));

        // أنف
        float nx = c[4 * 2];
        float ny = c[4 * 2 + 1] + 4;
        Path nose = new Path();
        nose.moveTo(nx - 20, ny - 14);
        nose.lineTo(nx + 20, ny - 14);
        nose.lineTo(nx, ny + 12);
        nose.close();
        g.drawPath(nose, fill(0xFF0E4A22));

        // شوارب
        Paint whisker = stroke(0xFF0E4A22, 4);

        for (int cheek : new int[]{205, 425}) {
            float dir = c[cheek * 2] < W / 2f ? -1 : 1;

            for (int k = 0; k < 3; k++) {
                float x = c[cheek * 2] + dir * 8;
                float y = c[cheek * 2 + 1] - 14 + k * 14;
                g.drawLine(x, y, x + dir * 105, y + (k - 1) * 24, whisker);
            }
        }

        // أسنان أمامية
        float tx = (c[14 * 2] + c[17 * 2]) / 2;
        float ty = c[14 * 2 + 1] + 6;
        Paint teeth = fill(0xFFF6FFF6);
        RectF a = new RectF(tx - 22, ty, tx - 2, ty + 40);
        RectF b = new RectF(tx + 2, ty, tx + 22, ty + 40);
        g.drawRoundRect(a, 5, 5, teeth);
        g.drawRoundRect(b, 5, 5, teeth);
        g.drawRoundRect(a, 5, 5, stroke(0xFF0E4A22, 3));
        g.drawRoundRect(b, 5, 5, stroke(0xFF0E4A22, 3));

        // أذنان طويلتان
        for (int side = -1; side <= 1; side += 2) {
            solid.add(Solid.tube(new float[][]{
                            {side * 0.24f, 0.60f, -0.03f},
                            {side * 0.27f, 0.90f, -0.06f},
                            {side * 0.31f, 1.22f, -0.08f},
                            {side * 0.35f, 1.52f, -0.06f},
                            {side * 0.37f, 1.72f, -0.02f}},
                    new float[]{0.10f, 0.14f, 0.15f, 0.12f, 0f}, 1f, 0.32f,
                    0xFF7ADB8F, 0.35f, false));
            solid.add(Solid.tube(new float[][]{
                            {side * 0.24f, 0.62f, 0.0f},
                            {side * 0.27f, 0.92f, -0.03f},
                            {side * 0.31f, 1.22f, -0.05f},
                            {side * 0.35f, 1.50f, -0.03f},
                            {side * 0.37f, 1.64f, 0.0f}},
                    new float[]{0.05f, 0.085f, 0.09f, 0.07f, 0f}, 1f, 0.3f,
                    0xFF3E9F5E, 0.2f, false));
        }
    }

    // ---------- روبوت ----------

    private static void robot(Canvas g, float[] c, Solid solid) {

        Path face = loop(c, OVAL, 1.25f);
        Paint metal = new Paint(Paint.ANTI_ALIAS_FLAG);
        metal.setShader(new LinearGradient(0, 120, 0, 580,
                0xFFC3CDD8, 0xFF566475, Shader.TileMode.CLAMP));
        g.drawPath(face, metal);

        Paint seam = stroke(0x99283340, 3);
        g.drawLine(c[21 * 2], c[10 * 2 + 1] + 70, c[251 * 2],
                c[10 * 2 + 1] + 70, seam);
        g.drawLine(c[10 * 2], c[10 * 2 + 1], c[168 * 2], c[168 * 2 + 1], seam);
        g.drawLine(c[205 * 2], c[205 * 2 + 1] + 30, c[50 * 2],
                c[50 * 2 + 1] - 20, seam);
        g.drawLine(c[425 * 2], c[425 * 2 + 1] + 30, c[280 * 2],
                c[280 * 2 + 1] - 20, seam);

        // مسامير
        Paint bolt = fill(0xFF2A3440);
        Paint shine = fill(0xFFE6EDF5);

        for (int i : new int[]{21, 251, 127, 356, 205, 425}) {
            g.drawCircle(c[i * 2], c[i * 2 + 1], 8, bolt);
            g.drawCircle(c[i * 2] - 2, c[i * 2 + 1] - 2, 3, shine);
        }

        // لوحة المؤشرات في الجبهة
        float px = c[10 * 2];
        float py = c[10 * 2 + 1] + 40;
        g.drawRoundRect(new RectF(px - 60, py - 16, px + 60, py + 16), 8, 8,
                fill(0xFF1D2630));
        int[] leds = {0xFFFF5A4E, 0xFFFFC94A, 0xFF5AE08A};

        for (int k = 0; k < 3; k++) {
            g.drawCircle(px - 32 + k * 32, py, 8, fill(leds[k]));
        }

        // عينان متوهجتان
        g.drawPath(loop(c, EYE_R, 1.45f), blurred(0xFF35D8FF, 10));
        g.drawPath(loop(c, EYE_L, 1.45f), blurred(0xFF35D8FF, 10));
        Paint ring = stroke(0xFF35D8FF, 9);
        g.drawPath(loop(c, EYE_R, 1.4f), ring);
        g.drawPath(loop(c, EYE_L, 1.4f), ring);

        // شبكة الفم
        float y0 = c[17 * 2 + 1] + 16;
        float x0 = c[61 * 2] + 8;
        float x1 = c[291 * 2] - 8;

        for (int k = 0; k < 4; k++) {
            g.drawLine(x0, y0 + k * 14, x1, y0 + k * 14, stroke(0xFF2A3440, 5));
        }

        g.drawPath(loop(c, LIPS, 1.25f), stroke(0xFF2A3440, 5));

        // هوائي وكرة، ولوحتان جانبيتان
        solid.add(Solid.tube(new float[][]{
                        {0f, 0.60f, 0.02f}, {0f, 0.78f, 0.02f},
                        {0f, 0.96f, 0.02f}},
                new float[]{0.025f, 0.025f, 0f}, 1f, 1f,
                0xFF8A96A6, 0.7f, true));
        solid.add(Solid.tube(new float[][]{
                        {0f, 0.93f, 0.02f}, {0f, 1.00f, 0.02f},
                        {0f, 1.08f, 0.02f}, {0f, 1.16f, 0.02f},
                        {0f, 1.22f, 0.02f}},
                new float[]{0.0f, 0.075f, 0.085f, 0.07f, 0f}, 1f, 1f,
                0xFFFF5A4E, 0.9f, true));

        for (int side = -1; side <= 1; side += 2) {
            solid.add(Solid.tube(new float[][]{
                            {side * 0.50f, 0.02f, -0.06f},
                            {side * 0.52f, 0.02f, -0.06f},
                            {side * 0.64f, 0.02f, -0.06f},
                            {side * 0.66f, 0.02f, -0.06f}},
                    new float[]{0f, 0.19f, 0.19f, 0f}, 1f, 1f,
                    0xFF8793A3, 0.8f, false));
        }
    }

    // ---------- أدوات الرسم ----------

    private static void base(Canvas g, float[] c, int[] colors) {

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(W / 2f, 330, 260, colors,
                new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        g.drawPath(loop(c, OVAL, 1.25f), paint);
    }

    // مضلع من نقاط الوجه، مكبر حول مركزه
    private static Path loop(float[] c, int[] ids, float scale) {

        float cx = 0;
        float cy = 0;

        for (int i : ids) {
            cx += c[i * 2] / ids.length;
            cy += c[i * 2 + 1] / ids.length;
        }

        Path path = new Path();

        for (int k = 0; k < ids.length; k++) {
            float x = cx + (c[ids[k] * 2] - cx) * scale;
            float y = cy + (c[ids[k] * 2 + 1] - cy) * scale;

            if (k == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }

        path.close();
        return path;
    }

    // حاجب: خط علوي ثم السفلي بالعكس
    private static Path brow(float[] c, int[] up, int[] low) {

        Path path = new Path();

        for (int k = 0; k < up.length; k++) {
            if (k == 0) {
                path.moveTo(c[up[k] * 2], c[up[k] * 2 + 1] - 6);
            } else {
                path.lineTo(c[up[k] * 2], c[up[k] * 2 + 1] - 6);
            }
        }

        for (int k = low.length - 1; k >= 0; k--) {
            path.lineTo(c[low[k] * 2], c[low[k] * 2 + 1] + 3);
        }

        path.close();
        return path;
    }

    private static Paint fill(int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        return paint;
    }

    private static Paint stroke(int color, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        return paint;
    }

    private static Paint blurred(int color, float radius) {
        Paint paint = fill(color);
        paint.setMaskFilter(new BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL));
        return paint;
    }
}
