package com.example.cameraapk;

import android.graphics.PointF;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** استخراج محيط المساحات من قناع (خوارزمية المربعات المتحركة). */
final class Contours {

    private Contours() {
    }

    /**
     * mask بحجم w*h. يعيد الحلقات المغلقة بإحداثيات من 0 إلى 1،
     * ويتجاهل ما مساحته أقل من minShare من الصورة.
     */
    static List<PointF[]> find(boolean[] mask, int w, int h, float minShare) {

        // إطار فارغ حول القناع حتى تنغلق كل الحلقات
        int gw = w + 2;
        int gh = h + 2;
        boolean[] grid = new boolean[gw * gh];

        for (int y = 0; y < h; y++) {
            System.arraycopy(mask, y * w, grid, (y + 1) * gw + 1, w);
        }

        int[] next = new int[gw * gh * 2];
        Arrays.fill(next, -1);

        for (int y = 0; y + 1 < gh; y++) {
            for (int x = 0; x + 1 < gw; x++) {

                int kind = (grid[y * gw + x] ? 1 : 0)
                        | (grid[y * gw + x + 1] ? 2 : 0)
                        | (grid[(y + 1) * gw + x + 1] ? 4 : 0)
                        | (grid[(y + 1) * gw + x] ? 8 : 0);

                int top = (y * gw + x) * 2;
                int bottom = ((y + 1) * gw + x) * 2;
                int left = top + 1;
                int right = (y * gw + x + 1) * 2 + 1;

                switch (kind) {
                    case 1: next[left] = top; break;
                    case 2: next[top] = right; break;
                    case 3: next[left] = right; break;
                    case 4: next[right] = bottom; break;
                    case 5: next[left] = top; next[right] = bottom; break;
                    case 6: next[top] = bottom; break;
                    case 7: next[left] = bottom; break;
                    case 8: next[bottom] = left; break;
                    case 9: next[bottom] = top; break;
                    case 10: next[top] = right; next[bottom] = left; break;
                    case 11: next[bottom] = right; break;
                    case 12: next[right] = left; break;
                    case 13: next[right] = top; break;
                    case 14: next[top] = left; break;
                    default: break;
                }
            }
        }

        List<PointF[]> loops = new ArrayList<>();

        for (int start = 0; start < next.length; start++) {

            if (next[start] < 0) {
                continue;
            }

            List<PointF> loop = new ArrayList<>();
            int edge = start;

            while (next[edge] >= 0) {
                int cell = edge / 2;
                boolean vertical = (edge & 1) == 1;
                float x = cell % gw + (vertical ? 0f : 0.5f);
                float y = cell / gw + (vertical ? 0.5f : 0f);
                loop.add(new PointF((x - 0.5f) / w, (y - 0.5f) / h));

                int following = next[edge];
                next[edge] = -1;
                edge = following;
            }

            float area = 0;

            for (int i = 0; i < loop.size(); i++) {
                PointF a = loop.get(i);
                PointF b = loop.get((i + 1) % loop.size());
                area += a.x * b.y - b.x * a.y;
            }

            if (Math.abs(area) / 2 >= minShare) {
                loops.add(simplify(loop));
            }
        }

        return loops;
    }

    // تنعيم درجات البكسلات ثم تقليل عدد النقاط
    private static PointF[] simplify(List<PointF> loop) {

        PointF[] points = loop.toArray(new PointF[0]);
        int n = points.length;

        for (int pass = 0; pass < 4; pass++) {
            PointF[] out = new PointF[n];

            for (int i = 0; i < n; i++) {
                PointF a = points[(i + n - 1) % n];
                PointF b = points[i];
                PointF c = points[(i + 1) % n];
                out[i] = new PointF(
                        (a.x + 2 * b.x + c.x) / 4, (a.y + 2 * b.y + c.y) / 4);
            }

            points = out;
        }

        PointF[] result = new PointF[(n + 3) / 4];

        for (int i = 0; i < result.length; i++) {
            result[i] = points[i * 4];
        }

        return result;
    }
}
