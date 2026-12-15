package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** يعرض صورة الكاميرا وفوقها الرسم الهندسي. */
class FaceView extends View {

    // نفس ترتيب FaceTracker.SHAPES
    private static final int[] COLORS = {
            Color.rgb(0, 255, 120),   // الوجه
            Color.rgb(0, 220, 255),   // العين
            Color.rgb(0, 220, 255),   // العين
            Color.rgb(255, 80, 160),  // الشفتان
            Color.rgb(255, 80, 160),
            Color.rgb(255, 215, 0),   // الأنف
            Color.rgb(255, 215, 0)};

    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF target = new RectF();

    private Bitmap frame;
    private List<PointF[]> shapes;
    private List<PointF[]> hair = new ArrayList<>();
    private String message = "جار التشغيل...";
    private float[] points;
    private Mask mask;
    private final Paint skin = new Paint(
            Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.FILTER_BITMAP_FLAG);
    private String notice;
    private long noticeUntil;

    FaceView(Context context) {
        super(context);
        float unit = context.getResources().getDisplayMetrics().density;

        setBackgroundColor(Color.BLACK);

        // drawVertices بصورة لا يعمل بالعتاد قبل أندرويد 10
        if (Build.VERSION.SDK_INT < 29) {
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * unit);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        text.setColor(Color.WHITE);
        text.setTextSize(18f * unit);
        text.setTextAlign(Paint.Align.CENTER);
        text.setShadowLayer(4f * unit, 0, 0, Color.BLACK);
    }

    void setMask(Mask value) {
        mask = value;

        if (mask != null) {
            BitmapShader shader = new BitmapShader(mask.image,
                    Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            skin.setShader(shader);
            shadow.setShader(shader);
            shadow.setColorFilter(new PorterDuffColorFilter(
                    Color.argb(70, 0, 0, 0), PorterDuff.Mode.SRC_IN));
        }

        invalidate();
    }

    void showNotice(String value) {
        notice = value;
        noticeUntil = SystemClock.uptimeMillis() + 3500;
        invalidate();
    }

    void show(Bitmap newFrame, List<PointF[]> face, List<PointF[]> hairLoops,
              float[] facePoints) {
        points = facePoints;
        frame = newFrame;
        shapes = face;
        hair = hairLoops;
        message = face == null ? "لا يوجد وجه" : null;
        invalidate();
    }

    void showMessage(String value) {
        message = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (frame != null) {
            // تملأ الشاشة مع الحفاظ على النسبة
            float scale = Math.max(
                    (float) getWidth() / frame.getWidth(),
                    (float) getHeight() / frame.getHeight());
            float w = frame.getWidth() * scale;
            float h = frame.getHeight() * scale;
            target.set((getWidth() - w) / 2, (getHeight() - h) / 2,
                    (getWidth() + w) / 2, (getHeight() + h) / 2);
            canvas.drawBitmap(frame, null, target, image);

            // مع القناع تختفي الخطوط
            if (mask != null) {
                if (points != null) {
                    drawMask(canvas);
                }
                drawText(canvas);
                return;
            }

            line.setColor(Color.rgb(255, 140, 0));

            for (PointF[] loop : hair) {
                draw(canvas, loop, true);
            }

            if (shapes != null) {
                for (int i = 0; i < shapes.size(); i++) {
                    line.setColor(COLORS[i]);
                    // آخر خط (جسر الأنف) مفتوح
                    draw(canvas, shapes.get(i), i < shapes.size() - 1);
                }
            }
        }

        drawText(canvas);
    }

    private void drawText(Canvas canvas) {
        String value = notice != null
                && SystemClock.uptimeMillis() < noticeUntil ? notice : message;

        if (value != null) {
            canvas.drawText(value, getWidth() / 2f, getHeight() * 0.12f, text);
        }
    }

    // يشد كل مثلث من صورة القناع على مكانه في الوجه
    private void drawMask(Canvas canvas) {

        float[] face = new float[points.length];

        for (int i = 0; i + 1 < points.length; i += 2) {
            face[i] = target.left + points[i] * target.width();
            face[i + 1] = target.top + points[i + 1] * target.height();
        }

        float[] from = mask.texture;
        float[] to = mask.target(face);
        short[] all = mask.triangles;
        short[] shown = new short[all.length];
        int count = 0;

        for (int t = 0; t < all.length; t += 3) {
            // المثلث المقلوب في الجهة المخفية من الرأس
            if (turn(from, all, t) * turn(to, all, t) > 0) {
                shown[count++] = all[t];
                shown[count++] = all[t + 1];
                shown[count++] = all[t + 2];
            }
        }

        if (count == 0) {
            return;
        }

        float offset = 5 * getResources().getDisplayMetrics().density;
        canvas.save();
        canvas.translate(offset, offset);
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, to.length, to, 0,
                from, 0, null, 0, shown, 0, count, shadow);
        canvas.restore();
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, to.length, to, 0,
                from, 0, null, 0, shown, 0, count, skin);
    }

    private static float turn(float[] p, short[] t, int i) {
        int a = t[i] * 2;
        int b = t[i + 1] * 2;
        int c = t[i + 2] * 2;

        return (p[b] - p[a]) * (p[c + 1] - p[a + 1])
                - (p[b + 1] - p[a + 1]) * (p[c] - p[a]);
    }

    // منحنى ناعم يمر بكل نقطة (Catmull-Rom)
    private void draw(Canvas canvas, PointF[] p, boolean closed) {
        int n = p.length;

        if (n < 2) {
            return;
        }

        path.reset();
        path.moveTo(x(p[0]), y(p[0]));

        for (int i = 0; i < (closed ? n : n - 1); i++) {
            PointF a = p[closed ? (i + n - 1) % n : Math.max(i - 1, 0)];
            PointF b = p[i];
            PointF c = p[closed ? (i + 1) % n : i + 1];
            PointF d = p[closed ? (i + 2) % n : Math.min(i + 2, n - 1)];

            path.cubicTo(
                    x(b) + (x(c) - x(a)) / 6, y(b) + (y(c) - y(a)) / 6,
                    x(c) - (x(d) - x(b)) / 6, y(c) - (y(d) - y(b)) / 6,
                    x(c), y(c));
        }

        canvas.drawPath(path, line);
    }

    private float x(PointF p) {
        return target.left + p.x * target.width();
    }

    private float y(PointF p) {
        return target.top + p.y * target.height();
    }
}
