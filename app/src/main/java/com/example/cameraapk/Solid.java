package com.example.cameraapk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * أجزاء مجسمة (قرون، آذان، هوائي...) مثبتة على رأس المستخدم. تتبع دوران
 * الرأس ثلاثي الأبعاد، وتظلَّل بإضاءة وبريق، وتُرسم بعمق (z-buffer).
 */
final class Solid {

    private static final int SIDES = 14;

    /** قطعة واحدة بإحداثيات محلية: a يمين، b أعلى، c نحو الكاميرا. */
    static final class Part {
        final float[] vertex;
        final float[] normal;
        final short[] triangle;
        final int color;
        final float gloss;
        final boolean alwaysFront;
        final float anchor;   // موضع الجزء على محور a (للتمييز بين الجانبين)

        Part(float[] vertex, short[] triangle, int color, float gloss,
             boolean alwaysFront, float anchor) {
            this.vertex = vertex;
            this.triangle = triangle;
            this.color = color;
            this.gloss = gloss;
            this.alwaysFront = alwaysFront;
            this.anchor = anchor;
            this.normal = normals(vertex, triangle);
        }
    }

    private final List<Part> parts = new ArrayList<>();
    private float[] depth = new float[0];

    Solid add(Part part) {
        parts.add(part);
        return this;
    }

    /**
     * أنبوب يمر بالنقاط. radius لكل نقطة (الأخيرة 0 لتنتهي بطرف مدبب).
     * sx عرض المقطع على الاتجاه الجانبي، sy سمكه نحو الكاميرا.
     */
    static Part tube(float[][] path, float[] radius, float sx, float sy,
                     int color, float gloss, boolean alwaysFront) {

        int rings = path.length;
        float[] v = new float[(rings * SIDES + 2) * 3];
        short[] t = new short[(rings - 1) * SIDES * 6 + SIDES * 6];

        for (int i = 0; i < rings; i++) {
            float[] a = path[Math.max(0, i - 1)];
            float[] b = path[Math.min(rings - 1, i + 1)];
            float tx = b[0] - a[0], ty = b[1] - a[1], tz = b[2] - a[2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            tx /= tl;
            ty /= tl;
            tz /= tl;

            // N1 = t × (0,0,1) ، وإن توازيا نأخذ (1,0,0)
            float nx = ty, ny = -tx, nz = 0;
            float nl = (float) Math.sqrt(nx * nx + ny * ny);

            if (nl < 0.2f) {
                nx = 0;
                ny = tz;
                nz = -ty;
                nl = (float) Math.sqrt(ny * ny + nz * nz);
            }

            nx /= nl;
            ny /= nl;
            nz /= nl;

            float bx = ty * nz - tz * ny;
            float by = tz * nx - tx * nz;
            float bz = tx * ny - ty * nx;

            for (int k = 0; k < SIDES; k++) {
                double angle = Math.PI * 2 * k / SIDES;
                float c = (float) Math.cos(angle) * sx * radius[i];
                float s = (float) Math.sin(angle) * sy * radius[i];
                int at = (i * SIDES + k) * 3;
                v[at] = path[i][0] + c * nx + s * bx;
                v[at + 1] = path[i][1] + c * ny + s * by;
                v[at + 2] = path[i][2] + c * nz + s * bz;
            }
        }

        int n = 0;

        for (int i = 0; i < rings - 1; i++) {
            for (int k = 0; k < SIDES; k++) {
                int a = i * SIDES + k;
                int b = i * SIDES + (k + 1) % SIDES;
                int c = (i + 1) * SIDES + k;
                int d = (i + 1) * SIDES + (k + 1) % SIDES;
                t[n++] = (short) a;
                t[n++] = (short) b;
                t[n++] = (short) c;
                t[n++] = (short) b;
                t[n++] = (short) d;
                t[n++] = (short) c;
            }
        }

        // غطاء القاعدة
        int center = rings * SIDES;
        int at = center * 3;
        v[at] = path[0][0];
        v[at + 1] = path[0][1];
        v[at + 2] = path[0][2];

        for (int k = 0; k < SIDES; k++) {
            t[n++] = (short) center;
            t[n++] = (short) ((k + 1) % SIDES);
            t[n++] = (short) k;
        }

        return new Part(Arrays.copyOf(v, (rings * SIDES + 1) * 3),
                Arrays.copyOf(t, n), color, gloss, alwaysFront,
                path[0][0]);
    }

    private static float[] normals(float[] v, short[] t) {

        float[] n = new float[v.length];

        for (int i = 0; i < t.length; i += 3) {
            int a = t[i] * 3, b = t[i + 1] * 3, c = t[i + 2] * 3;
            float ux = v[b] - v[a], uy = v[b + 1] - v[a + 1],
                    uz = v[b + 2] - v[a + 2];
            float wx = v[c] - v[a], wy = v[c + 1] - v[a + 1],
                    wz = v[c + 2] - v[a + 2];
            float x = uy * wz - uz * wy;
            float y = uz * wx - ux * wz;
            float z = ux * wy - uy * wx;

            for (int k : new int[]{a, b, c}) {
                n[k] += x;
                n[k + 1] += y;
                n[k + 2] += z;
            }
        }

        for (int i = 0; i < n.length; i += 3) {
            float l = (float) Math.sqrt(n[i] * n[i] + n[i + 1] * n[i + 1]
                    + n[i + 2] * n[i + 2]);

            if (l > 0) {
                n[i] /= l;
                n[i + 1] /= l;
                n[i + 2] /= l;
            }
        }

        return n;
    }

    /** متوسط إضاءة الوجه نسبة إلى 1 تقريبا. */
    static float brightness(int[] px, int w, int h, float[] face) {

        float sum = 0;
        int count = 0;

        for (int i = 0; i < 468; i += 9) {
            int x = Math.max(0, Math.min(w - 1, (int) face[i * 3]));
            int y = Math.max(0, Math.min(h - 1, (int) face[i * 3 + 1]));
            int c = px[y * w + x];
            sum += (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6
                    + (c & 255)) / 10f;
            count++;
        }

        return Math.max(0.6f, Math.min(1.2f, sum / count / 135f));
    }

    /**
     * يرسم الأجزاء. front=false: الأجزاء التي خلف الوجه (قبل رسمه)،
     * front=true: التي أمامه (بعد رسمه).
     */
    void draw(int[] px, int w, int h, float[] face, float brightness,
              boolean front) {

        // محاور الرأس: يمين R وأعلى U ونحو الكاميرا F
        float[] r = sub(face, 454, 234);
        float width = len(r);

        if (width < 20) {
            return;
        }

        scale(r, 1 / width);
        float[] u = sub(face, 10, 152);
        float d = dot(u, r);
        u[0] -= r[0] * d;
        u[1] -= r[1] * d;
        u[2] -= r[2] * d;
        scale(u, 1 / len(u));
        float[] f = {r[1] * u[2] - r[2] * u[1], r[2] * u[0] - r[0] * u[2],
                r[0] * u[1] - r[1] * u[0]};

        if (f[2] > 0) {
            scale(f, -1);
        }

        float ox = 0, oy = 0, oz = 0;

        for (int i : new int[]{10, 152, 234, 454}) {
            ox += face[i * 3] / 4;
            oy += face[i * 3 + 1] / 4;
            oz += face[i * 3 + 2] / 4;
        }

        if (depth.length != w * h) {
            depth = new float[w * h];
        }

        Arrays.fill(depth, Float.MAX_VALUE);

        for (Part part : parts) {
            // الأقرب إلى الكاميرا من وسط الوجه يرسم أمامه
            float anchorZ = oz + width * part.anchor * r[2];
            boolean near = part.alwaysFront
                    || anchorZ < oz - 0.08f * width;

            if (near != front) {
                continue;
            }

            drawPart(px, w, h, part, r, u, f, ox, oy, oz, width, brightness);
        }
    }

    private void drawPart(int[] px, int w, int h, Part part, float[] r,
                          float[] u, float[] f, float ox, float oy, float oz,
                          float width, float brightness) {

        int count = part.vertex.length / 3;
        float[] x = new float[count], y = new float[count],
                z = new float[count], red = new float[count],
                green = new float[count], blue = new float[count];

        float lx = -0.35f, ly = -0.5f, lz = -0.79f;
        float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll;
        ly /= ll;
        lz /= ll;
        // نصف المسافة بين الضوء والعين (0,0,-1)
        float hx = lx, hy = ly, hz = lz - 1;
        float hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        hx /= hl;
        hy /= hl;
        hz /= hl;

        for (int i = 0; i < count; i++) {
            float a = part.vertex[i * 3], b = part.vertex[i * 3 + 1],
                    c = part.vertex[i * 3 + 2];
            x[i] = ox + width * (a * r[0] + b * u[0] + c * f[0]);
            y[i] = oy + width * (a * r[1] + b * u[1] + c * f[1]);
            z[i] = oz + width * (a * r[2] + b * u[2] + c * f[2]);

            float na = part.normal[i * 3], nb = part.normal[i * 3 + 1],
                    nc = part.normal[i * 3 + 2];
            float nx = na * r[0] + nb * u[0] + nc * f[0];
            float ny = na * r[1] + nb * u[1] + nc * f[1];
            float nz = na * r[2] + nb * u[2] + nc * f[2];

            // السطح ذو الوجهين: العمودي يواجه الكاميرا دائما
            if (nz > 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }

            float diffuse = Math.max(0, nx * lx + ny * ly + nz * lz);
            float half = Math.max(0, nx * hx + ny * hy + nz * hz);
            float h2 = half * half;
            float h4 = h2 * h2;
            float spec = h4 * h4 * h4 * part.gloss * 255;
            // حواف أغمق قليلا لإحساس الاستدارة
            float rim = 0.55f + 0.45f * Math.min(1, -nz * 1.4f);
            float lit = (0.3f + 0.8f * diffuse) * rim * brightness;

            red[i] = ((part.color >> 16) & 255) * lit + spec;
            green[i] = ((part.color >> 8) & 255) * lit + spec;
            blue[i] = (part.color & 255) * lit + spec;
        }

        for (int t = 0; t < part.triangle.length; t += 3) {
            int a = part.triangle[t], b = part.triangle[t + 1],
                    c = part.triangle[t + 2];
            float area = (x[b] - x[a]) * (y[c] - y[a])
                    - (y[b] - y[a]) * (x[c] - x[a]);

            if (Math.abs(area) < 0.05f) {
                continue;
            }

            int left = Math.max(0, (int) Math.floor(
                    Math.min(x[a], Math.min(x[b], x[c]))));
            int right = Math.min(w - 1, (int) Math.ceil(
                    Math.max(x[a], Math.max(x[b], x[c]))));
            int top = Math.max(0, (int) Math.floor(
                    Math.min(y[a], Math.min(y[b], y[c]))));
            int bottom = Math.min(h - 1, (int) Math.ceil(
                    Math.max(y[a], Math.max(y[b], y[c]))));

            for (int py = top; py <= bottom; py++) {
                for (int pxl = left; pxl <= right; pxl++) {
                    float qx = pxl + 0.5f, qy = py + 0.5f;
                    float wa = ((x[b] - qx) * (y[c] - qy)
                            - (y[b] - qy) * (x[c] - qx)) / area;
                    float wb = ((x[c] - qx) * (y[a] - qy)
                            - (y[c] - qy) * (x[a] - qx)) / area;
                    float wc = 1 - wa - wb;

                    if (wa < 0 || wb < 0 || wc < 0) {
                        continue;
                    }

                    float zz = wa * z[a] + wb * z[b] + wc * z[c];
                    int at = py * w + pxl;

                    if (zz >= depth[at]) {
                        continue;
                    }

                    depth[at] = zz;
                    int rr = clamp(wa * red[a] + wb * red[b] + wc * red[c]);
                    int gg = clamp(wa * green[a] + wb * green[b]
                            + wc * green[c]);
                    int bb = clamp(wa * blue[a] + wb * blue[b]
                            + wc * blue[c]);

                    px[at] = 0xff000000 | rr << 16 | gg << 8 | bb;
                }
            }
        }
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) v;
    }

    private static float[] sub(float[] p, int a, int b) {
        return new float[]{p[a * 3] - p[b * 3], p[a * 3 + 1] - p[b * 3 + 1],
                p[a * 3 + 2] - p[b * 3 + 2]};
    }

    private static float len(float[] v) {
        return (float) Math.sqrt(dot(v, v));
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static void scale(float[] v, float k) {
        v[0] *= k;
        v[1] *= k;
        v[2] *= k;
    }
}
