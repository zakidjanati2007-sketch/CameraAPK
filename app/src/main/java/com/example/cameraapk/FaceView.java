package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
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
    private boolean masked;
    private String notice;
    private long noticeUntil;

    FaceView(Context context) {
        super(context);
        float unit = context.getResources().getDisplayMetrics().density;

        setBackgroundColor(Color.BLACK);

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * unit);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        text.setColor(Color.WHITE);
        text.setTextSize(18f * unit);
        text.setTextAlign(Paint.Align.CENTER);
        text.setShadowLayer(4f * unit, 0, 0, Color.BLACK);
    }

    // مع القناع تختفي الخطوط
    void setMasked(boolean value) {
        masked = value;
        invalidate();
    }

    void showNotice(String value) {
        notice = value;
        noticeUntil = SystemClock.uptimeMillis() + 3500;
        invalidate();
    }

    void show(Bitmap newFrame, List<PointF[]> face, List<PointF[]> hairLoops) {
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

            if (masked) {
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
