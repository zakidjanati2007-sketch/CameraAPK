package com.example.cameraapk;

/**
 * يحكم هل الملامح الموجودة في الصورة في مكانها الصحيح: في الاتجاه الصحيح
 * تكون العينان والفم أغنى بالتفاصيل من الخدين والجبهة.
 */
final class Orientation {

    private Orientation() {
    }

    private static final int[] EYE_A = {33, 133, 159, 145};
    private static final int[] EYE_B = {362, 263, 386, 374};
    private static final int[] MOUTH = {61, 291, 0, 17};
    private static final int[] NOSE = {98, 327, 4, 168};
    private static final int[] CHEEK_A = {50, 205, 187, 123};
    private static final int[] CHEEK_B = {280, 425, 411, 352};
    private static final int[] FOREHEAD = {9, 107, 336, 151};

    /** كلما زادت القيمة زادت الثقة بأن الاتجاه صحيح. */
    static float score(int[] p, int w, int h, float[] points) {

        float parts = spread(p, w, h, points, EYE_A, 0.5f)
                + spread(p, w, h, points, EYE_B, 0.5f)
                + spread(p, w, h, points, MOUTH, 0.5f)
                + spread(p, w, h, points, NOSE, 0.3f);

        float rest = spread(p, w, h, points, CHEEK_A, 0.2f)
                + spread(p, w, h, points, CHEEK_B, 0.2f)
                + spread(p, w, h, points, FOREHEAD, 0.2f);

        // العينان فوق الفم، والجبهة فوق الذقن
        float order = points[33 * 2 + 1] < points[13 * 2 + 1]
                && points[263 * 2 + 1] < points[13 * 2 + 1]
                && points[13 * 2 + 1] < points[152 * 2 + 1] ? 20 : -20;

        return parts - rest * 1.3f + order;
    }

    // تباين الإضاءة (الانحراف المعياري) في مستطيل حول النقاط
    private static float spread(int[] p, int w, int h, float[] pts,
                                int[] ids, float grow) {

        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -1, y1 = -1;

        for (int i : ids) {
            x0 = Math.min(x0, pts[i * 2]);
            x1 = Math.max(x1, pts[i * 2]);
            y0 = Math.min(y0, pts[i * 2 + 1]);
            y1 = Math.max(y1, pts[i * 2 + 1]);
        }

        float gx = Math.max(2, (x1 - x0) * grow);
        float gy = Math.max(2, (y1 - y0) * grow);
        int left = Math.max(0, (int) (x0 - gx));
        int right = Math.min(w - 1, (int) (x1 + gx));
        int top = Math.max(0, (int) (y0 - gy));
        int bottom = Math.min(h - 1, (int) (y1 + gy));
        double sum = 0, square = 0;
        int count = 0;

        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                int c = p[y * w + x];
                float v = (c >>> 24) < 128 ? 128
                        : (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6
                        + (c & 255)) / 10f;
                sum += v;
                square += v * v;
                count++;
            }
        }

        if (count < 4) {
            return 0;
        }

        double mean = sum / count;
        return (float) Math.sqrt(Math.max(0, square / count - mean * mean));
    }
}
