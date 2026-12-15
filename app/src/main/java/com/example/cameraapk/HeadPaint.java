package com.example.cameraapk;

import java.util.stream.IntStream;

/**
 * ما حول الوجه: تلوين الشعر والأذنين والرقبة، ثم نقل كل ما في صورة القناع
 * (أذنان، قرون، أي شكل) وتثبيته على الرأس.
 */
final class HeadPaint {

    // أصناف نموذج التقسيم
    private static final int HAIR = 1;
    private static final int BODY_SKIN = 2;
    private static final int FACE_SKIN = 3;

    private static final int BANDS = 4;
    private static final int CELL = 4;

    /** مناطق الرأس كما رآها نموذج التقسيم، ومكان الوجه وقتها. */
    static final class Region {
        float[] weight;
        int width;
        int height;
        float scale;   // من بكسل الإطار إلى بكسل الخريطة
        float cx;
        float cy;
        float faceWidth;
    }

    private final int mw;
    private final int mh;
    private final int[] sprite;   // ألوان مضروبة في الشفافية
    private final float[] points;
    private final int base;
    private int left;
    private int top;
    private int right;
    private int bottom;

    HeadPaint(int[] mask, int mw, int mh, float[] maskPoints) {

        this.mw = mw;
        this.mh = mh;
        this.points = maskPoints;
        this.sprite = new int[mw * mh];

        float[] alpha = new float[mw * mh];
        float[] gray = new float[mw * mh];
        int[] histogram = new int[256];
        int[] sample = new int[256];
        left = mw;
        top = mh;

        for (int i = 0; i < alpha.length; i++) {
            if ((mask[i] >>> 24) >= 128) {
                alpha[i] = 1;
                gray[i] = luma(mask[i]) / 255f;
                histogram[luma(mask[i])]++;
                sample[luma(mask[i])] = mask[i];
                left = Math.min(left, i % mw);
                right = Math.max(right, i % mw);
                top = Math.min(top, i / mw);
                bottom = Math.max(bottom, i / mw);
            } else {
                gray[i] = 0.5f;
            }
        }

        // اللون الغالب (الأوسط) لتلوين بقية الرأس
        int total = 0;

        for (int count : histogram) {
            total += count;
        }

        int color = 0xff3ca050;

        for (int i = 0, seen = 0; i < 256 && total > 0; i++) {
            seen += histogram[i];

            if (seen * 2 >= total) {
                color = sample[i];
                break;
            }
        }

        base = color;

        float[] soft = blur(alpha, mw, mh, Math.max(2, mw / 45));
        float[] height = blur(gray, mw, mh, Math.max(1, mw / 250));

        // تظليل مسبق: حواف مستديرة وبروز
        for (int y = 0; y < mh; y++) {
            for (int x = 0; x < mw; x++) {
                int i = y * mw + x;

                if (alpha[i] == 0) {
                    continue;
                }

                float relief = (height[Math.max(0, y - 3) * mw
                        + Math.max(0, x - 3)]
                        - height[Math.min(mh - 1, y + 3) * mw
                        + Math.min(mw - 1, x + 3)]) * 90;
                float round = 0.45f + 0.62f * soft[i];

                sprite[i] = 0xff000000
                        | clamp(((mask[i] >> 16) & 255) * round + relief) << 16
                        | clamp(((mask[i] >> 8) & 255) * round + relief) << 8
                        | clamp((mask[i] & 255) * round + relief);
            }
        }
    }

    /**
     * خريطة الأوزان من أصناف التقسيم. cx,cy,faceWidth ببكسلات الإطار،
     * scale نسبة عرض الخريطة إلى عرض الإطار.
     */
    static Region region(byte[] category, int width, int height, float scale,
                         float cx, float cy, float faceWidth) {

        float x0 = cx * scale;
        float y0 = cy * scale;
        float f = faceWidth * scale;
        float[] weight = new float[width * height];

        for (int y = 0; y < height; y++) {
            float dy = (y - y0) / f;

            for (int x = 0; x < width; x++) {
                float dx = Math.abs(x - x0) / f;
                int kind = category[y * width + x];
                boolean head = (kind == HAIR && dx < 1.5f && dy < 1.5f)
                        || (kind == FACE_SKIN && dx < 1f)
                        // الأذنان والرقبة فقط، لا اليدان ولا الصدر
                        || (kind == BODY_SKIN && dx < 0.72f
                        && dy > -0.45f && dy < 1.15f);

                weight[y * width + x] = head ? 1 : 0;
            }
        }

        Region region = new Region();
        region.weight = blur(weight, width, height, Math.max(1, width / 170));
        region.width = width;
        region.height = height;
        region.scale = scale;
        region.cx = cx;
        region.cy = cy;
        region.faceWidth = faceWidth;
        return region;
    }

    /** يلون الشعر والأذنين والرقبة. source صورة الكاميرا الأصلية. */
    void skin(int[] pixels, int[] source, int w, int h, Region region,
              float cx, float cy, float faceWidth) {

        if (region == null || faceWidth < 20) {
            return;
        }

        // ضوء ناعم على شبكة صغيرة
        int gw = w / CELL + 1;
        int gh = h / CELL + 1;
        float[] grid = new float[gw * gh];

        for (int y = 0; y < gh; y++) {
            for (int x = 0; x < gw; x++) {
                grid[y * gw + x] = luma(source[Math.min(h - 1, y * CELL) * w
                        + Math.min(w - 1, x * CELL)]);
            }
        }

        float[] soft = blur(grid, gw, gh, 3);
        float zoom = region.faceWidth / faceWidth;

        // تعويض حركة الرأس منذ آخر تقسيم
        IntStream.range(0, BANDS).parallel().forEach(band -> {
            for (int y = h * band / BANDS; y < h * (band + 1) / BANDS; y++) {
                float my = (region.cy + (y - cy) * zoom) * region.scale;

                if (my < 0 || my > region.height - 1.001f) {
                    continue;
                }

                int iy = (int) my;
                float fy = my - iy;

                for (int x = 0; x < w; x++) {
                    float mx = (region.cx + (x - cx) * zoom) * region.scale;

                    if (mx < 0 || mx > region.width - 1.001f) {
                        continue;
                    }

                    int ix = (int) mx;
                    float fx = mx - ix;
                    int i = iy * region.width + ix;
                    float a = (region.weight[i] * (1 - fx)
                            + region.weight[i + 1] * fx) * (1 - fy)
                            + (region.weight[i + region.width] * (1 - fx)
                            + region.weight[i + region.width + 1] * fx) * fy;

                    if (a < 0.02f) {
                        continue;
                    }

                    int at = y * w + x;
                    int under = source[at];
                    float light = soft[(y / CELL) * gw + x / CELL];
                    float lit = 0.62f + light / 290f;
                    float detail = (luma(under) - light) * 0.22f;

                    pixels[at] = 0xff000000
                            | blend(base >> 16, under >> 16, lit, detail, a) << 16
                            | blend(base >> 8, under >> 8, lit, detail, a) << 8
                            | blend(base, under, lit, detail, a);
                }
            }
        });
    }

    /** يرسم صورة القناع كاملة مثبتة على الرأس. face: x,y,z. */
    void sprite(int[] pixels, int w, int h, float[] face, float brightness) {

        // محورا الرأس في القناع وفي الإطار
        float mrx = points[454 * 2] - points[234 * 2];
        float mry = points[454 * 2 + 1] - points[234 * 2 + 1];
        float mdx = points[152 * 2] - points[10 * 2];
        float mdy = points[152 * 2 + 1] - points[10 * 2 + 1];
        float rx = face[454 * 3] - face[234 * 3];
        float ry = face[454 * 3 + 1] - face[234 * 3 + 1];
        float dx = face[152 * 3] - face[10 * 3];
        float dy = face[152 * 3 + 1] - face[10 * 3 + 1];

        float maskDet = mrx * mdy - mdx * mry;
        float det = rx * dy - dx * ry;

        if (Math.abs(maskDet) < 1 || Math.abs(det) < 100
                || right <= left) {
            return;
        }

        float mcx = 0, mcy = 0, cx = 0, cy = 0;

        for (int i : new int[]{10, 152, 234, 454}) {
            mcx += points[i * 2] / 4;
            mcy += points[i * 2 + 1] / 4;
            cx += face[i * 3] / 4;
            cy += face[i * 3 + 1] / 4;
        }

        // من القناع إلى الإطار، لحساب حدود الرسم
        float x0 = w, y0 = h, x1 = 0, y1 = 0;

        for (int corner = 0; corner < 4; corner++) {
            float px = ((corner & 1) == 0 ? left : right) - mcx;
            float py = ((corner & 2) == 0 ? top : bottom) - mcy;
            float a = (px * mdy - mdx * py) / maskDet;
            float b = (mrx * py - px * mry) / maskDet;
            float x = cx + a * rx + b * dx;
            float y = cy + a * ry + b * dy;
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
        }

        final int fromX = Math.max(0, (int) x0);
        final int toX = Math.min(w, (int) x1 + 2);
        final int fromY = Math.max(0, (int) y0);
        final int toY = Math.min(h, (int) y1 + 2);

        // من الإطار إلى القناع
        final float xx = (mrx * dy - mdx * ry) / det;
        final float xy = (mdx * rx - mrx * dx) / det;
        final float yx = (mry * dy - mdy * ry) / det;
        final float yy = (mdy * rx - mry * dx) / det;
        final float ox = mcx - xx * cx - xy * cy;
        final float oy = mcy - yx * cx - yy * cy;
        final int k = (int) (Math.max(0.55f, Math.min(1.15f, brightness)) * 256);

        IntStream.range(0, BANDS).parallel().forEach(band -> {
            int from = fromY + Math.max(0, toY - fromY) * band / BANDS;
            int to = fromY + Math.max(0, toY - fromY) * (band + 1) / BANDS;

            for (int y = from; y < to; y++) {
                for (int x = fromX; x < toX; x++) {
                    float u = ox + xx * x + xy * y;
                    float v = oy + yx * x + yy * y;

                    if (u < 0 || v < 0 || u > mw - 1.001f || v > mh - 1.001f) {
                        continue;
                    }

                    int ix = (int) u;
                    int iy = (int) v;
                    int i = iy * mw + ix;
                    int fx = (int) ((u - ix) * 256);
                    int c = Repaint.mix(
                            Repaint.mix(sprite[i], sprite[i + 1], fx),
                            Repaint.mix(sprite[i + mw], sprite[i + mw + 1], fx),
                            (int) ((v - iy) * 256));
                    int a = c >>> 24;

                    if (a == 0) {
                        continue;
                    }

                    int at = y * w + x;
                    int under = pixels[at];
                    int rest = 255 - a;
                    int r = Math.min(255, (((c >> 16) & 255) * k >> 8)
                            + ((under >> 16) & 255) * rest / 255);
                    int g = Math.min(255, (((c >> 8) & 255) * k >> 8)
                            + ((under >> 8) & 255) * rest / 255);
                    int b = Math.min(255, ((c & 255) * k >> 8)
                            + (under & 255) * rest / 255);

                    pixels[at] = 0xff000000 | r << 16 | g << 8 | b;
                }
            }
        });
    }

    private static int blend(int paint, int under, float lit, float detail,
                             float a) {
        float painted = (paint & 255) * lit + detail;
        float old = under & 255;

        return clamp(old + (painted - old) * a);
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) v;
    }

    private static int luma(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
    }

    private static float[] blur(float[] in, int w, int h, int radius) {

        float[] row = new float[in.length];
        float[] out = new float[in.length];
        int n = radius * 2 + 1;

        for (int y = 0; y < h; y++) {
            float sum = 0;

            for (int d = -radius; d <= radius; d++) {
                sum += in[y * w + Math.max(0, Math.min(w - 1, d))];
            }

            for (int x = 0; x < w; x++) {
                row[y * w + x] = sum / n;
                sum += in[y * w + Math.min(w - 1, x + radius + 1)]
                        - in[y * w + Math.max(0, x - radius)];
            }
        }

        for (int x = 0; x < w; x++) {
            float sum = 0;

            for (int d = -radius; d <= radius; d++) {
                sum += row[Math.max(0, Math.min(h - 1, d)) * w + x];
            }

            for (int y = 0; y < h; y++) {
                out[y * w + x] = sum / n;
                sum += row[Math.min(h - 1, y + radius + 1) * w + x]
                        - row[Math.max(0, y - radius) * w + x];
            }
        }

        return out;
    }
}
