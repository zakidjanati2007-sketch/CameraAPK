package com.example.cameraapk;

import java.util.HashSet;

/**
 * يتعرف على أعضاء بشرية حقيقية في الصورة (بشرة، جفون، شفاه، تفاصيل
 * فوتوغرافية). إذا وجدها فالصورة وجه إنسان وليست قناعا، فتمنع.
 */
final class RealFace {

    private RealFace() {
    }

    private static final int[] OVAL = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};
    private static final int[] EYE_A = {33, 133, 159, 145, 46, 105};
    private static final int[] EYE_B = {362, 263, 386, 374, 276, 334};
    private static final int[] MOUTH = {61, 291, 0, 17, 13, 14};

    /** points: 468 نقطة (x,y) بالبكسل، أو null إن لم توجد ملامح. */
    static boolean looksReal(int[] p, int w, int h, float[] points) {

        float[] face = points == null ? null : pick(points, OVAL);

        // 1) بشرة في الوجه كله
        float[] skin = share(p, w, h, face, Kind.SKIN);

        if (skin[1] > 0 && skin[0] > 0.12f * skin[1]) {
            return true;
        }

        // 2) تفاصيل فوتوغرافية: ألوان كثيرة موزعة في كل الاتجاهات
        if (face != null || skin[1] > 0) {
            if (colourCells(p, w, h, face) > 420) {
                return true;
            }
        }

        if (points == null) {
            return false;
        }

        // 3) جفون وبشرة حول العينين
        for (int[] eye : new int[][]{EYE_A, EYE_B}) {
            float[] box = box(points, eye, 0.6f);
            float[] around = share(p, w, h, box, Kind.SKIN);

            if (around[1] > 0 && around[0] > 0.2f * around[1]) {
                return true;
            }
        }

        // 4) شفاه حقيقية
        float[] lips = share(p, w, h, box(points, MOUTH, 0.25f), Kind.LIPS);

        return lips[1] > 0 && lips[0] > 0.3f * lips[1];
    }

    private enum Kind {SKIN, LIPS}

    // {عدد المطابق، عدد المنظور} داخل مضلع أو كامل الصورة
    private static float[] share(int[] p, int w, int h, float[] area, Kind kind) {

        int count = 0;
        int total = 0;

        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {
                int c = p[y * w + x];

                if ((c >>> 24) < 128 || (area != null && !inside(area, x, y))) {
                    continue;
                }

                total++;

                if (kind == Kind.SKIN ? isSkin(c) : isLip(c)) {
                    count++;
                }
            }
        }

        return new float[]{count, total};
    }

    // مستطيل حول النقاط، مكبر بنسبة من أبعاده، كمضلع
    private static float[] box(float[] points, int[] ids, float grow) {

        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -1, y1 = -1;

        for (int i : ids) {
            x0 = Math.min(x0, points[i * 2]);
            x1 = Math.max(x1, points[i * 2]);
            y0 = Math.min(y0, points[i * 2 + 1]);
            y1 = Math.max(y1, points[i * 2 + 1]);
        }

        float gx = (x1 - x0) * grow;
        float gy = (y1 - y0) * grow;

        return new float[]{x0 - gx, y0 - gy, x1 + gx, y0 - gy,
                x1 + gx, y1 + gy, x0 - gx, y1 + gy};
    }

    private static float[] pick(float[] points, int[] ids) {
        float[] out = new float[ids.length * 2];

        for (int i = 0; i < ids.length; i++) {
            out[i * 2] = points[ids[i] * 2];
            out[i * 2 + 1] = points[ids[i] * 2 + 1];
        }

        return out;
    }

    // عدد خلايا الألوان المميزة: الرسم له قليل، والصورة آلاف
    private static int colourCells(int[] p, int w, int h, float[] area) {

        HashSet<Integer> cells = new HashSet<>();

        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {
                int c = p[y * w + x];

                if ((c >>> 24) < 128 || (area != null && !inside(area, x, y))) {
                    continue;
                }

                cells.add(((c >> 19) & 31) << 10 | ((c >> 11) & 31) << 5
                        | ((c >> 3) & 31));
            }
        }

        return cells.size();
    }

    // نموذج YCbCr الشائع للبشرة، يشمل الدرجات الفاتحة والداكنة
    static boolean isSkin(int c) {

        float r = (c >> 16) & 255;
        float g = (c >> 8) & 255;
        float b = c & 255;
        float y = 0.299f * r + 0.587f * g + 0.114f * b;
        float cb = 128 - 0.169f * r - 0.331f * g + 0.5f * b;
        float cr = 128 + 0.5f * r - 0.419f * g - 0.081f * b;

        return y > 35 && cb >= 77 && cb <= 127 && cr >= 135 && cr <= 173
                && r > g && r > b;
    }

    private static boolean isLip(int c) {

        float r = (c >> 16) & 255;
        float g = (c >> 8) & 255;
        float b = c & 255;

        return r > 70 && r > g * 1.35f && r > b * 1.15f
                && (r - Math.min(g, b)) / r > 0.3f;
    }

    private static boolean inside(float[] p, float x, float y) {

        boolean in = false;

        for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
            if ((p[i + 1] > y) != (p[j + 1] > y)
                    && x < (p[j] - p[i]) * (y - p[i + 1])
                    / (p[j + 1] - p[i + 1]) + p[i]) {
                in = !in;
            }
        }

        return in;
    }
}

