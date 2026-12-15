package com.example.cameraapk;

import java.util.ArrayList;
import java.util.List;

/** تقسيم النقاط إلى مثلثات (خوارزمية Bowyer-Watson). */
final class Delaunay {

    private Delaunay() {
    }

    private static final class Triangle {
        final int a, b, c;
        double x, y, r2;

        Triangle(int a, int b, int c, double[] p) {
            this.a = a;
            this.b = b;
            this.c = c;

            double ax = p[a * 2], ay = p[a * 2 + 1];
            double bx = p[b * 2] - ax, by = p[b * 2 + 1] - ay;
            double cx = p[c * 2] - ax, cy = p[c * 2 + 1] - ay;
            double d = 2 * (bx * cy - by * cx);

            if (Math.abs(d) < 1e-12) {
                r2 = Double.MAX_VALUE;
                return;
            }

            double ux = (cy * (bx * bx + by * by) - by * (cx * cx + cy * cy)) / d;
            double uy = (bx * (cx * cx + cy * cy) - cx * (bx * bx + by * by)) / d;
            x = ax + ux;
            y = ay + uy;
            r2 = ux * ux + uy * uy;
        }
    }

    /** xy = x0,y0,x1,y1,... يعيد أرقام رؤوس المثلثات ثلاثة ثلاثة. */
    static short[] triangulate(float[] xy) {

        int n = xy.length / 2;
        double[] p = new double[(n + 3) * 2];
        double max = 1;

        for (int i = 0; i < xy.length; i++) {
            p[i] = xy[i];
            max = Math.max(max, Math.abs(xy[i]));
        }

        double big = max * 30;
        p[n * 2] = -big;
        p[n * 2 + 1] = -big;
        p[n * 2 + 2] = big;
        p[n * 2 + 3] = -big;
        p[n * 2 + 4] = 0;
        p[n * 2 + 5] = big;

        List<Triangle> triangles = new ArrayList<>();
        triangles.add(new Triangle(n, n + 1, n + 2, p));

        for (int i = 0; i < n; i++) {

            List<int[]> edges = new ArrayList<>();

            for (int t = triangles.size() - 1; t >= 0; t--) {
                Triangle tr = triangles.get(t);
                double dx = p[i * 2] - tr.x;
                double dy = p[i * 2 + 1] - tr.y;

                if (tr.r2 == Double.MAX_VALUE || dx * dx + dy * dy < tr.r2) {
                    edges.add(new int[]{tr.a, tr.b});
                    edges.add(new int[]{tr.b, tr.c});
                    edges.add(new int[]{tr.c, tr.a});
                    triangles.remove(t);
                }
            }

            // الأضلاع غير المشتركة تشكل حدود الثقب
            for (int e = 0; e < edges.size(); e++) {
                int[] one = edges.get(e);
                boolean shared = false;

                for (int f = 0; f < edges.size(); f++) {
                    int[] two = edges.get(f);

                    if (e != f && ((one[0] == two[0] && one[1] == two[1])
                            || (one[0] == two[1] && one[1] == two[0]))) {
                        shared = true;
                        break;
                    }
                }

                if (!shared) {
                    triangles.add(new Triangle(one[0], one[1], i, p));
                }
            }
        }

        List<Triangle> inside = new ArrayList<>();

        for (Triangle t : triangles) {
            if (t.a < n && t.b < n && t.c < n) {
                inside.add(t);
            }
        }

        short[] result = new short[inside.size() * 3];

        for (int i = 0; i < inside.size(); i++) {
            result[i * 3] = (short) inside.get(i).a;
            result[i * 3 + 1] = (short) inside.get(i).b;
            result[i * 3 + 2] = (short) inside.get(i).c;
        }

        return result;
    }
}
