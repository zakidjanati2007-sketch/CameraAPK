package com.example.cameraapk;

/**
 * يبقي من صورة القناع ما هو أخضر (وخطوطه الداكنة) فقط، حتى لا تنتقل
 * خلفية أو بشرة أو أشياء منفصلة إلى الرأس مع الأذنين والقرون.
 */
final class MaskClean {

    private MaskClean() {
    }

    static void clean(int[] p, int w, int h) {

        int n = w * h;
        int[] queue = new int[n];
        boolean[] seen = new boolean[n];
        int size = 0;

        // لون البشرة يحذف أينما كان
        for (int i = 0; i < n; i++) {
            if (isSkin(p[i])) {
                p[i] = 0;
            }
        }

        // ما ليس أخضر ولا داكنا ومتصل بالخارج هو خلفية
        for (int i = 0; i < n; i++) {
            int x = i % w;
            boolean border = x == 0 || x == w - 1 || i < w || i >= n - w;

            if ((p[i] >>> 24) < 128 || (border && !belongs(p[i]))) {
                seen[i] = true;
                queue[size++] = i;
            }
        }

        for (int head = 0; head < size; head++) {
            int i = queue[head];
            int x = i % w;
            int[] near = {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1,
                    i - w, i + w};

            for (int j : near) {
                if (j >= 0 && j < n && !seen[j] && !belongs(p[j])) {
                    seen[j] = true;
                    queue[size++] = j;
                }
            }
        }

        for (int k = 0; k < size; k++) {
            p[queue[k]] = 0;
        }

        keepLargest(p, w, h, queue);
    }

    // أكبر قطعة متصلة هي القناع
    private static void keepLargest(int[] p, int w, int h, int[] queue) {

        int n = w * h;
        int[] label = new int[n];
        int best = 0;
        int bestSize = 0;
        int next = 0;

        for (int start = 0; start < n; start++) {
            if (label[start] != 0 || (p[start] >>> 24) < 128) {
                continue;
            }

            label[start] = ++next;
            queue[0] = start;
            int size = 1;

            for (int head = 0; head < size; head++) {
                int i = queue[head];
                int x = i % w;
                int y = i / w;

                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;

                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                            continue;
                        }

                        int j = ny * w + nx;

                        if (label[j] == 0 && (p[j] >>> 24) >= 128) {
                            label[j] = next;
                            queue[size++] = j;
                        }
                    }
                }
            }

            if (size > bestSize) {
                bestSize = size;
                best = next;
            }
        }

        for (int i = 0; i < n; i++) {
            if (label[i] != best) {
                p[i] = 0;
            }
        }
    }

    // أخضر أو خط داكن
    private static boolean belongs(int c) {

        if ((c >>> 24) < 128) {
            return false;
        }

        int r = (c >> 16) & 255;
        int g = (c >> 8) & 255;
        int b = c & 255;
        int max = Math.max(r, Math.max(g, b));

        if (max < 60) {
            return true;
        }

        float delta = max - Math.min(r, Math.min(g, b));

        if (max != g || delta / max < 0.15f) {
            return false;
        }

        float hue = 60 * ((b - r) / delta + 2);
        return hue >= 70 && hue <= 175;
    }

    private static boolean isSkin(int c) {

        int r = (c >> 16) & 255;
        int g = (c >> 8) & 255;
        int b = c & 255;
        int max = Math.max(r, Math.max(g, b));
        float delta = max - Math.min(r, Math.min(g, b));

        if (max < 31 || delta / max < 0.15f || delta / max > 0.85f
                || max != r) {
            return false;
        }

        float hue = 60 * ((g - b) / delta);
        return hue <= 50 && hue >= -25;
    }
}
