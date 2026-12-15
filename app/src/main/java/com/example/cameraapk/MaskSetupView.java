package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** تحديد ملامح القناع بالضغط عندما لا يتعرف عليها النموذج. */
class MaskSetupView extends View {

    interface Done {
        void onPoints(float[] points);
    }

    private final Bitmap image;
    private final Done done;
    private final float[] points = new float[Mask.KEY_NAMES.length * 2];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF target = new RectF();
    private final float unit;
    private int count;

    MaskSetupView(Context context, Bitmap image, Done done) {
        super(context);
        this.image = image;
        this.done = done;
        unit = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(Color.rgb(20, 20, 20));
    }

    void undo() {
        if (count > 0) {
            count--;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float scale = Math.min((float) getWidth() / image.getWidth(),
                (float) getHeight() / image.getHeight());
        float w = image.getWidth() * scale;
        float h = image.getHeight() * scale;
        target.set((getWidth() - w) / 2, (getHeight() - h) / 2,
                (getWidth() + w) / 2, (getHeight() + h) / 2);
        canvas.drawBitmap(image, null, target, paint);

        paint.setColor(Color.YELLOW);

        for (int i = 0; i < count; i++) {
            canvas.drawCircle(
                    target.left + points[i * 2] * scale,
                    target.top + points[i * 2 + 1] * scale, 4 * unit, paint);
        }

        if (count < Mask.KEY_NAMES.length) {
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(18 * unit);
            canvas.drawText("اضغط على: " + Mask.KEY_NAMES[count],
                    getWidth() / 2f, 60 * unit, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {

        if (e.getAction() == MotionEvent.ACTION_DOWN
                && count < Mask.KEY_NAMES.length
                && target.contains(e.getX(), e.getY())) {

            float scale = target.width() / image.getWidth();
            points[count * 2] = (e.getX() - target.left) / scale;
            points[count * 2 + 1] = (e.getY() - target.top) / scale;
            count++;
            invalidate();

            if (count == Mask.KEY_NAMES.length) {
                done.onPoints(points.clone());
            }
        }

        return true;
    }
}
