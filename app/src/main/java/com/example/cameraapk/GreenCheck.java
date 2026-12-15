package com.example.cameraapk;

/** شرط قبول القناع: أخضر، بلا لون بشرة. */
final class GreenCheck {

    private GreenCheck() {
    }

    /**
     * pixels بصيغة ARGB. polygon (x,y,...) بالبكسل يحدد الوجه داخل الصورة،
     * أو null لفحص كل ما ليس شفافا.
     */
    static boolean isGreenMask(int[] pixels, int w, int h, float[] polygon) {

        int region = 0;
        int lit = 0;
        int green = 0;
        int skin = 0;

        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {

                int c = pixels[y * w + x];

                if ((c >>> 24) < 128
                        || (polygon != null && !inside(polygon, x, y))) {
                    continue;
                }

                region++;

                float r = ((c >> 16) & 255) / 255f;
                float g = ((c >> 8) & 255) / 255f;
                float b = (c & 255) / 255f;
                float max = Math.max(r, Math.max(g, b));
                float delta = max - Math.min(r, Math.min(g, b));
                float sat = max == 0 ? 0 : delta / max;
                float hue = 0;

                if (delta > 0) {
                    if (max == r) {
                        hue = 60 * ((g - b) / delta);
                    } else if (max == g) {
                        hue = 60 * ((b - r) / delta + 2);
                    } else {
                        hue = 60 * ((r - g) / delta + 4);
                    }

                    if (hue < 0) {
                        hue += 360;
                    }
                }

                if (max >= 0.12f && sat >= 0.12f && sat <= 0.85f
                        && (hue <= 50 || hue >= 335)) {
                    skin++;
                }

                if (max >= 0.18f) {
                    lit++;

                    if (hue >= 70 && hue <= 175 && sat >= 0.22f) {
                        green++;
                    }
                }
            }
        }

        return lit > 0 && green >= lit * 0.6f && skin <= region * 0.08f;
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
