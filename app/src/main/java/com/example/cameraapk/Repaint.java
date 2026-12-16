package com.example.cameraapk;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * يعيد رسم بكسلات الوجه لتصبح كالقناع، مع الإبقاء على ضوء الوجه وتفاصيله
 * والعينين وداخل الفم الحقيقيين. كل الإحداثيات بالبكسل.
 */
final class Repaint {

    static final int POINTS = 468;

    private static final int[] OVAL = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};
    private static final int[] TOP = {
            10, 338, 297, 332, 284, 109, 67, 103, 54};
    private static final int[][] HOLES = {
            {33, 7, 163, 144, 145, 153, 154, 155,
                    133, 173, 157, 158, 159, 160, 161, 246},
            {263, 249, 390, 373, 374, 380, 381, 382,
                    362, 398, 384, 385, 386, 387, 388, 466},
            {78, 95, 88, 178, 87, 14, 317, 402, 318, 324,
                    308, 415, 310, 311, 312, 13, 82, 81, 80, 191}};

    private static final int COUNT = POINTS + OVAL.length;
    // مقدار شد شكل الوجه نحو شكل القناع
    private static final float SHAPE = 0.95f;

    private final int[] mask;
    private final int mw;
    private final int mh;
    private final float[] height;   // ارتفاع البروز من صورة القناع
    private final float[] maskPoints;
    private final boolean reshape;
    private final short[] triangles;
    private final boolean[] hole;

    private final HeadPaint head;
    private int[] source = new int[0];
    private int[] under = new int[0];
    private float[] light = new float[0];
    private long[] sums = new long[0];
    private final float[] pos = new float[COUNT * 2];
    private final float[] cam = new float[COUNT * 2];
    private final float[] uv = new float[COUNT * 2];
    private final float[] paint = new float[COUNT];
    private final float[] shade = new float[COUNT];
    private final float[] gloss = new float[COUNT];
    private final float[] normal = new float[COUNT * 3];

    /**
     * maskPoints: مواضع نقاط الوجه الـ468 داخل صورة القناع.
     * reshape: هل هي نقاط حقيقية من القناع (فيشد الشكل نحوها).
     */
    Repaint(int[] mask, int mw, int mh, float[] maskPoints, boolean reshape,
            boolean sprite) {

        this.mask = mask;
        this.mw = mw;
        this.mh = mh;
        this.maskPoints = maskPoints.clone();
        this.reshape = reshape;

        float[] all = withRing(lift(maskPoints), 1.12f);
        System.arraycopy(all, 0, uv, 0, uv.length);
        triangles = Delaunay.triangulate(uv);
        hole = new boolean[triangles.length / 3];

        for (int[] ring : HOLES) {
            boolean[] in = new boolean[COUNT];

            for (int i : ring) {
                in[i] = true;
            }

            for (int t = 0; t < hole.length; t++) {
                hole[t] |= in[triangles[t * 3]] && in[triangles[t * 3 + 1]]
                        && in[triangles[t * 3 + 2]];
            }
        }

        float[] gray = new float[mw * mh];

        for (int i = 0; i < gray.length; i++) {
            gray[i] = (mask[i] >>> 24) < 128 ? 0.5f : luma(mask[i]) / 255f;
        }

        height = new float[gray.length];
        blur(gray, height, mw, mh, Math.max(1, mw / 200));
        head = sprite ? new HeadPaint(mask, mw, mh, this.maskPoints) : null;
    }

    // شبكة الوجه تقف أسفل منبت الشعر، فنرفع أعلى الجبهة قليلا
    private static float[] lift(float[] points) {

        float cy = 0;

        for (int i : OVAL) {
            cy += points[i * 2 + 1] / OVAL.length;
        }

        float[] out = points.clone();

        for (int i : TOP) {
            out[i * 2 + 1] += (points[i * 2 + 1] - cy) * 0.17f;
        }

        return out;
    }

    private static float[] withRing(float[] points, float scale) {

        float cx = 0;
        float cy = 0;

        for (int i : OVAL) {
            cx += points[i * 2] / OVAL.length;
            cy += points[i * 2 + 1] / OVAL.length;
        }

        float[] out = new float[COUNT * 2];
        System.arraycopy(points, 0, out, 0, POINTS * 2);

        for (int i = 0; i < OVAL.length; i++) {
            out[(POINTS + i) * 2] =
                    cx + (points[OVAL[i] * 2] - cx) * scale;
            out[(POINTS + i) * 2 + 1] =
                    cy + (points[OVAL[i] * 2 + 1] - cy) * scale;
        }

        return out;
    }

    /** مركز الوجه وعرضه: {x, y, العرض}. */
    static float[] anchor(float[] face) {

        float x = 0;
        float y = 0;

        for (int i : new int[]{10, 152, 234, 454}) {
            x += face[i * 3] / 4;
            y += face[i * 3 + 1] / 4;
        }

        float width = (float) Math.hypot(face[454 * 3] - face[234 * 3],
                face[454 * 3 + 1] - face[234 * 3 + 1]);

        return new float[]{x, y, width};
    }

    /** face: x,y,z لكل نقطة من الـ468. تعدل pixels مباشرة. */
    void apply(int[] pixels, int w, int h, float[] face) {

        float[] flat = new float[POINTS * 2];

        for (int i = 0; i < POINTS; i++) {
            flat[i * 2] = face[i * 3];
            flat[i * 2 + 1] = face[i * 3 + 1];
        }

        float faceWidth = (float) Math.hypot(
                flat[454 * 2] - flat[234 * 2],
                flat[454 * 2 + 1] - flat[234 * 2 + 1]);

        if (faceWidth < 20) {
            return;
        }

        place(flat, faceWidth);
        lighting(face);

        if (source.length != pixels.length) {
            source = new int[pixels.length];
        }

        System.arraycopy(pixels, 0, source, 0, pixels.length);

        // حدود المنطقة التي سنعيد رسمها
        int x0 = w, y0 = h, x1 = 0, y1 = 0;

        for (int i = 0; i < COUNT; i++) {
            x0 = Math.min(x0, (int) Math.min(pos[i * 2], cam[i * 2]));
            y0 = Math.min(y0, (int) Math.min(pos[i * 2 + 1], cam[i * 2 + 1]));
            x1 = Math.max(x1, (int) Math.max(pos[i * 2], cam[i * 2]) + 2);
            y1 = Math.max(y1, (int) Math.max(pos[i * 2 + 1], cam[i * 2 + 1]) + 2);
        }

        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(w, x1);
        y1 = Math.min(h, y1);

        if (x1 - x0 < 2 || y1 - y0 < 2) {
            return;
        }

        int rw = x1 - x0;
        int rh = y1 - y0;
        float mean = smoothLight(w, x0, y0, rw, rh,
                Math.max(2, (int) (faceWidth * 0.03f)), flat);

        // ما حول الوجه أولا: الرأس ثم أشكال القناع، والوجه فوقهما
        float[] at = anchor(face);
        // أشكال القناع الموجودة خارج الوجه تنقل بكسلاتها كما هي
        if (head != null) {
            head.sprite(pixels, w, h, face, mean / 135f);
        }

        if (under.length != pixels.length) {
            under = new int[pixels.length];
        }

        System.arraycopy(pixels, 0, under, 0, pixels.length);

        // من الأبعد إلى الأقرب (z الأصغر أقرب)
        Integer[] order = new Integer[hole.length];
        final float[] depth = new float[hole.length];

        for (int t = 0; t < hole.length; t++) {
            order[t] = t;

            for (int k = 0; k < 3; k++) {
                int v = triangles[t * 3 + k];
                depth[t] += face[(v < POINTS ? v : OVAL[v - POINTS]) * 3 + 2];
            }
        }

        Arrays.sort(order, (a, b) -> Float.compare(depth[b], depth[a]));

        // كل شريط أفقي يرسم على نواة مستقلة
        final int left = x0;
        final int top = y0;
        final int bands = 4;

        IntStream.range(0, bands).parallel().forEach(band -> {
            int from = top + rh * band / bands;
            int to = top + rh * (band + 1) / bands - 1;

            for (int t : order) {
                triangle(pixels, w, h, t, left, top, rw, rh, mean, from, to);
            }
        });
    }

    // مواضع الرسم: نشد الوجه قليلا نحو نسب القناع
    private void place(float[] flat, float faceWidth) {

        float[] all = withRing(lift(flat), 1.12f);
        System.arraycopy(all, 0, cam, 0, cam.length);
        System.arraycopy(all, 0, pos, 0, pos.length);

        for (int i = 0; i < COUNT; i++) {
            paint[i] = i < POINTS ? 1f : 0f;
        }

        for (int i : OVAL) {
            paint[i] = 0.8f;
        }

        if (!reshape) {
            return;
        }

        // أفضل تكبير ودوران وإزاحة يطابق نقاط القناع على الوجه
        double mx = 0, my = 0, fx = 0, fy = 0;

        for (int i = 0; i < POINTS; i++) {
            mx += maskPoints[i * 2];
            my += maskPoints[i * 2 + 1];
            fx += flat[i * 2];
            fy += flat[i * 2 + 1];
        }

        mx /= POINTS;
        my /= POINTS;
        fx /= POINTS;
        fy /= POINTS;

        double dot = 0, cross = 0, norm = 0;

        for (int i = 0; i < POINTS; i++) {
            double ax = maskPoints[i * 2] - mx;
            double ay = maskPoints[i * 2 + 1] - my;
            double bx = flat[i * 2] - fx;
            double by = flat[i * 2 + 1] - fy;
            dot += ax * bx + ay * by;
            cross += ax * by - ay * bx;
            norm += ax * ax + ay * ay;
        }

        if (norm <= 0) {
            return;
        }

        double a = dot / norm;
        double b = cross / norm;
        float limit = faceWidth * 0.28f;

        for (int i = 0; i < POINTS; i++) {
            double x = maskPoints[i * 2] - mx;
            double y = maskPoints[i * 2 + 1] - my;
            float dx = (float) (fx + a * x - b * y - flat[i * 2]) * SHAPE;
            float dy = (float) (fy + b * x + a * y - flat[i * 2 + 1]) * SHAPE;
            float length = (float) Math.hypot(dx, dy);

            if (length > limit) {
                dx *= limit / length;
                dy *= limit / length;
            }

            pos[i * 2] += dx;
            pos[i * 2 + 1] += dy;
        }

        // العينان والفم يبقيان في مكانهما الحقيقي
        for (int[] ring : HOLES) {
            for (int i : ring) {
                pos[i * 2] = cam[i * 2];
                pos[i * 2 + 1] = cam[i * 2 + 1];
            }
        }
    }

    // تظليل ولمعة لكل نقطة من شكل الوجه ثلاثي الأبعاد
    private void lighting(float[] face) {

        Arrays.fill(normal, 0);

        for (int t = 0; t < hole.length; t++) {
            int a = triangles[t * 3];
            int b = triangles[t * 3 + 1];
            int c = triangles[t * 3 + 2];

            if (a >= POINTS || b >= POINTS || c >= POINTS) {
                continue;
            }

            float ux = face[b * 3] - face[a * 3];
            float uy = face[b * 3 + 1] - face[a * 3 + 1];
            float uz = face[b * 3 + 2] - face[a * 3 + 2];
            float vx = face[c * 3] - face[a * 3];
            float vy = face[c * 3 + 1] - face[a * 3 + 1];
            float vz = face[c * 3 + 2] - face[a * 3 + 2];
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;

            // كل الأسطح تواجه الكاميرا (z سالب)
            if (nz > 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }

            for (int v : new int[]{a, b, c}) {
                normal[v * 3] += nx;
                normal[v * 3 + 1] += ny;
                normal[v * 3 + 2] += nz;
            }
        }

        for (int i = 0; i < COUNT; i++) {
            int v = i < POINTS ? i : OVAL[i - POINTS];
            float nx = normal[v * 3];
            float ny = normal[v * 3 + 1];
            float nz = normal[v * 3 + 2];
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

            if (length == 0) {
                shade[i] = 1;
                gloss[i] = 0;
                continue;
            }

            nx /= length;
            ny /= length;
            nz /= length;

            // ضوء من أعلى اليسار وأمام الوجه
            float diffuse = Math.max(0, -0.35f * nx - 0.45f * ny - 0.82f * nz);
            float half = Math.max(0, -0.18f * nx - 0.24f * ny - 0.954f * nz);
            float h2 = half * half;
            float h8 = h2 * h2 * h2 * h2;

            shade[i] = 0.62f + 0.48f * diffuse;
            gloss[i] = h8 * h8 * h2 * 55f;
        }
    }

    // ضوء الوجه الناعم، ومتوسطه داخل الوجه
    private float smoothLight(int w, int x0, int y0, int rw, int rh,
                              int radius, float[] flat) {

        int sw = rw + 1;

        if (sums.length < sw * (rh + 1)) {
            sums = new long[sw * (rh + 1)];
        }

        if (light.length < rw * rh) {
            light = new float[rw * rh];
        }

        Arrays.fill(sums, 0, sw, 0);

        for (int y = 0; y < rh; y++) {
            long row = 0;
            sums[(y + 1) * sw] = 0;

            for (int x = 0; x < rw; x++) {
                row += luma(source[(y + y0) * w + x + x0]);
                sums[(y + 1) * sw + x + 1] = sums[y * sw + x + 1] + row;
            }
        }

        for (int y = 0; y < rh; y++) {
            int top = Math.max(0, y - radius);
            int bottom = Math.min(rh, y + radius + 1);

            for (int x = 0; x < rw; x++) {
                int left = Math.max(0, x - radius);
                int right = Math.min(rw, x + radius + 1);
                long sum = sums[bottom * sw + right] - sums[top * sw + right]
                        - sums[bottom * sw + left] + sums[top * sw + left];
                light[y * rw + x] =
                        (float) sum / ((bottom - top) * (right - left));
            }
        }

        float total = 0;

        for (int i = 0; i < POINTS; i++) {
            int x = Math.max(0, Math.min(rw - 1, (int) flat[i * 2] - x0));
            int y = Math.max(0, Math.min(rh - 1, (int) flat[i * 2 + 1] - y0));
            total += light[y * rw + x];
        }

        return Math.max(40f, total / POINTS);
    }

    private void triangle(int[] pixels, int w, int h, int t,
                          int x0, int y0, int rw, int rh, float mean,
                          int from, int to) {

        int a = triangles[t * 3];
        int b = triangles[t * 3 + 1];
        int c = triangles[t * 3 + 2];

        float ax = pos[a * 2], ay = pos[a * 2 + 1];
        float bx = pos[b * 2], by = pos[b * 2 + 1];
        float cx = pos[c * 2], cy = pos[c * 2 + 1];
        float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);

        if (Math.abs(area) < 0.01f) {
            return;
        }

        int left = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx))));
        int right = Math.min(w - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int top = Math.max(from, (int) Math.floor(Math.min(ay, Math.min(by, cy))));
        int bottom = Math.min(to, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));

        // داخل العين والفم: بكسلات الوجه الحقيقية فقط
        float pa = hole[t] ? 0 : soft(a);
        float pb = hole[t] ? 0 : soft(b);
        float pc = hole[t] ? 0 : soft(c);

        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {

                float px = x + 0.5f;
                float py = y + 0.5f;
                float wa = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area;
                float wb = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area;
                float wc = 1 - wa - wb;

                if (wa < -0.001f || wb < -0.001f || wc < -0.001f) {
                    continue;
                }

                float sx = wa * cam[a * 2] + wb * cam[b * 2]
                        + wc * cam[c * 2] - 0.5f;
                float sy = wa * cam[a * 2 + 1] + wb * cam[b * 2 + 1]
                        + wc * cam[c * 2 + 1] - 0.5f;
                int skin = sample(source, w, h, sx, sy);
                // خارج حدود الوجه نمزج مع الرأس المرسوم لا مع الكاميرا
                float inner = (a < POINTS ? wa : 0) + (b < POINTS ? wb : 0)
                        + (c < POINTS ? wc : 0);
                int back = mix(under[y * w + x], skin,
                        Math.max(0, Math.min(256, (int) (inner * 256))));
                // ظل ناعم عند التقاء الوجه بالرأس والزوائد
                float edge = Math.max(0, Math.min(1, 1 - inner));
                int dim = 256 - (int) (80 * 4 * edge * (1 - edge));
                back = (((back & 0xff0000) * dim >> 8) & 0xff0000)
                        | (((back & 0xff00) * dim >> 8) & 0xff00)
                        | ((back & 0xff) * dim >> 8);
                float alpha = wa * pa + wb * pb + wc * pc;

                if (alpha <= 0.004f) {
                    pixels[y * w + x] = back | 0xff000000;
                    continue;
                }

                float mx = wa * uv[a * 2] + wb * uv[b * 2] + wc * uv[c * 2];
                float my = wa * uv[a * 2 + 1] + wb * uv[b * 2 + 1]
                        + wc * uv[c * 2 + 1];
                int paintColor = sample(mask, mw, mh, mx - 0.5f, my - 0.5f);
                alpha *= (paintColor >>> 24) / 255f;

                // ضوء الوجه الحقيقي وتفاصيله
                int lx = Math.max(0, Math.min(rw - 1, (int) sx - x0));
                int ly = Math.max(0, Math.min(rh - 1, (int) sy - y0));
                float soft = light[ly * rw + lx];
                float ratio = Math.max(0.35f, Math.min(1.6f, soft / mean));
                float detail = (luma(skin) - soft) * 0.3f;

                // بروز رسومات القناع
                float relief = (heightAt(mx - 3, my - 3)
                        - heightAt(mx + 3, my + 3)) * 110f;

                float lit = (0.3f + 0.7f * ratio)
                        * (wa * shade[a] + wb * shade[b] + wc * shade[c]);
                float shine = wa * gloss[a] + wb * gloss[b] + wc * gloss[c];
                float add = detail + relief + shine * ratio;

                int r = channel(paintColor >> 16, lit, add, back >> 16, alpha);
                int g = channel(paintColor >> 8, lit, add, back >> 8, alpha);
                int blue = channel(paintColor, lit, add, back, alpha);

                pixels[y * w + x] = 0xff000000 | r << 16 | g << 8 | blue;
            }
        }
    }

    // حواف ناعمة حول العينين والفم
    private float soft(int v) {

        for (int[] ring : HOLES) {
            for (int i : ring) {
                if (i == v) {
                    return 0.45f;
                }
            }
        }

        return paint[v];
    }

    private static int channel(int paint, float lit, float add,
                               int skin, float alpha) {

        float painted = (paint & 255) * lit + add;
        float mixed = (skin & 255) + (painted - (skin & 255)) * alpha;

        return mixed < 0 ? 0 : mixed > 255 ? 255 : (int) mixed;
    }

    private float heightAt(float x, float y) {
        int ix = x < 0 ? 0 : x >= mw ? mw - 1 : (int) x;
        int iy = y < 0 ? 0 : y >= mh ? mh - 1 : (int) y;
        return height[iy * mw + ix];
    }

    private static int luma(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
    }

    // قراءة ناعمة بين أربعة بكسلات
    private static int sample(int[] p, int w, int h, float x, float y) {

        x = x < 0 ? 0 : x > w - 1.001f ? w - 1.001f : x;
        y = y < 0 ? 0 : y > h - 1.001f ? h - 1.001f : y;

        int ix = (int) x;
        int iy = (int) y;
        int fx = (int) ((x - ix) * 256);
        int fy = (int) ((y - iy) * 256);
        int i = iy * w + ix;

        return mix(mix(p[i], p[i + 1], fx), mix(p[i + w], p[i + w + 1], fx), fy);
    }

    static int mix(int a, int b, int f) {
        int even = ((a & 0x00ff00ff) * (256 - f) + (b & 0x00ff00ff) * f) >>> 8;
        int odd = ((a >>> 8) & 0x00ff00ff) * (256 - f)
                + ((b >>> 8) & 0x00ff00ff) * f;

        return (even & 0x00ff00ff) | (odd & 0xff00ff00);
    }

    private static void blur(float[] in, float[] out, int w, int h, int radius) {

        float[] row = new float[in.length];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float sum = 0;

                for (int d = -radius; d <= radius; d++) {
                    sum += in[y * w + Math.max(0, Math.min(w - 1, x + d))];
                }

                row[y * w + x] = sum / (radius * 2 + 1);
            }
        }

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float sum = 0;

                for (int d = -radius; d <= radius; d++) {
                    sum += row[Math.max(0, Math.min(h - 1, y + d)) * w + x];
                }

                out[y * w + x] = sum / (radius * 2 + 1);
            }
        }
    }
}
