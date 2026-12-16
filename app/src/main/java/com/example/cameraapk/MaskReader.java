package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** يقرأ الصورة المرفوعة ويفحصها ويجهزها كقناع. */
class MaskReader {

    private static final int MAX_SIDE = 800;
    private static final int[] OVAL = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};

    /** النتيجة: مرفوض (image = null)، أو صورة مع نقاطها إن وجدت. */
    static final class Result {
        Bitmap image;
        float[] points;
    }

    static Result read(Context context, Uri uri) throws IOException {

        Bitmap picture = withoutBackground(load(context, uri));
        Result result = new Result();

        // البحث عن ملامح وجه في أربعة اتجاهات
        float[] points = null;
        Bitmap upright = picture;

        try (FaceLandmarker finder = FaceLandmarker.createFromOptions(context,
                FaceLandmarker.FaceLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("face_landmarker.task")
                                .build())
                        .setRunningMode(RunningMode.IMAGE)
                        .setMinFaceDetectionConfidence(0.15f)
                        .setMinFacePresenceConfidence(0.15f)
                        .setNumFaces(1)
                        .build())) {

            float best = -Float.MAX_VALUE;

            // نجرب الاتجاهات الأربعة ونختار الذي ترتيب ملامحه أصح
            for (int angle = 0; angle < 360; angle += 90) {
                Matrix turn = new Matrix();
                turn.postRotate(angle);
                Bitmap turned = Bitmap.createBitmap(picture, 0, 0,
                        picture.getWidth(), picture.getHeight(), turn, true);
                int tw = turned.getWidth();
                int th = turned.getHeight();
                int[] seen = new int[tw * th];
                turned.getPixels(seen, 0, tw, 0, 0, tw, th);

                // نجرب الصورة كما هي، ثم بهامش حولها (للوجوه الكبيرة)
                for (int margin = 0; margin < 2; margin++) {
                    int pad = margin == 0 ? 0 : Math.max(tw, th) / 4;
                    Bitmap source = pad == 0 ? onGray(turned)
                            : onGray(withMargin(turned, pad));

                    List<List<NormalizedLandmark>> faces = finder.detect(
                            new BitmapImageBuilder(source).build())
                            .faceLandmarks();

                    if (faces.isEmpty()) {
                        continue;
                    }

                    float[] found = new float[468 * 2];

                    for (int i = 0; i < 468; i++) {
                        found[i * 2] = faces.get(0).get(i).x()
                                * source.getWidth() - pad;
                        found[i * 2 + 1] = faces.get(0).get(i).y()
                                * source.getHeight() - pad;
                    }

                    float score = Orientation.score(seen, tw, th, found);

                    if (score > best) {
                        best = score;
                        upright = turned;
                        points = found;
                    }
                }
            }
        }

        int w = upright.getWidth();
        int h = upright.getHeight();
        int[] pixels = new int[w * h];
        upright.getPixels(pixels, 0, w, 0, 0, w, h);

        float[] oval = null;

        if (points != null) {
            oval = new float[OVAL.length * 2];

            for (int i = 0; i < OVAL.length; i++) {
                oval[i * 2] = points[OVAL[i] * 2];
                oval[i * 2 + 1] = points[OVAL[i] * 2 + 1];
            }
        }

        // أعضاء بشرية حقيقية: ممنوع
        if (RealFace.looksReal(pixels, w, h, points)) {
            return result;
        }

        if (!GreenCheck.isGreenMask(pixels, w, h, oval)) {
            return result;
        }

        // لا يبقى إلا القناع نفسه: الأخضر وخطوطه
        MaskClean.clean(pixels, w, h);
        upright = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);

        // هامش شفاف حول القناع، مع نقل النقاط معه
        int padX = w * 2 / 5;
        int padY = h * 2 / 5;
        Bitmap padded = Bitmap.createBitmap(
                w + padX * 2, h + padY * 2, Bitmap.Config.ARGB_8888);
        new Canvas(padded).drawBitmap(painted(upright), padX, padY, null);

        if (points != null) {
            for (int i = 0; i < points.length; i += 2) {
                points[i] += padX;
                points[i + 1] += padY;
            }
        }

        result.image = padded;
        result.points = points;
        return result;
    }

    private static Bitmap load(Context context, Uri uri) throws IOException {

        Bitmap bitmap;

        if (Build.VERSION.SDK_INT >= 28) {
            bitmap = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(context.getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int side = Math.max(info.getSize().getWidth(),
                                info.getSize().getHeight());

                        if (side > MAX_SIDE) {
                            decoder.setTargetSize(
                                    info.getSize().getWidth() * MAX_SIDE / side,
                                    info.getSize().getHeight() * MAX_SIDE / side);
                        }
                    });
        } else {
            try (InputStream in =
                         context.getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in);
            }
        }

        if (bitmap == null) {
            throw new IOException("unreadable image");
        }

        float scale = Math.min(1f, (float) MAX_SIDE
                / Math.max(bitmap.getWidth(), bitmap.getHeight()));

        return Bitmap.createScaledBitmap(
                bitmap.copy(Bitmap.Config.ARGB_8888, false),
                Math.max(1, Math.round(bitmap.getWidth() * scale)),
                Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
    }

    // خلفية بلون واحد (بيضاء مثلا) تصبح شفافة
    private static Bitmap withoutBackground(Bitmap source) {

        int w = source.getWidth();
        int h = source.getHeight();
        int[] p = new int[w * h];
        source.getPixels(p, 0, w, 0, 0, w, h);

        int[] corners = {p[0], p[w - 1], p[(h - 1) * w], p[h * w - 1]};
        int alike = 0;

        for (int c : corners) {
            if ((c >>> 24) > 200 && distance(c, corners[0]) < 40) {
                alike++;
            }
        }

        if (alike < 3) {
            return source;
        }

        int[] queue = new int[w * h];
        boolean[] seen = new boolean[w * h];
        int size = 0;

        for (int i = 0; i < w * h; i++) {
            int x = i % w;
            int y = i / w;

            if ((x == 0 || y == 0 || x == w - 1 || y == h - 1)
                    && distance(p[i], corners[0]) < 40) {
                seen[i] = true;
                queue[size++] = i;
            }
        }

        for (int head = 0; head < size; head++) {
            int i = queue[head];
            int[] near = {
                    i % w > 0 ? i - 1 : -1, i % w < w - 1 ? i + 1 : -1,
                    i - w, i + w};

            for (int j : near) {
                if (j >= 0 && j < w * h && !seen[j]
                        && distance(p[j], corners[0]) < 40) {
                    seen[j] = true;
                    queue[size++] = j;
                }
            }
        }

        for (int head = 0; head < size; head++) {
            p[queue[head]] = 0;
        }

        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int distance(int a, int b) {
        return Math.abs(Color.red(a) - Color.red(b))
                + Math.abs(Color.green(a) - Color.green(b))
                + Math.abs(Color.blue(a) - Color.blue(b));
    }

    // أسلوب مرسوم: ست درجات من الأخضر
    private static Bitmap painted(Bitmap source) {

        int w = source.getWidth();
        int h = source.getHeight();
        int[] p = new int[w * h];
        source.getPixels(p, 0, w, 0, 0, w, h);

        for (int i = 0; i < p.length; i++) {
            int c = p[i];
            int light = (Color.red(c) * 3 + Color.green(c) * 6
                    + Color.blue(c)) / 10;
            float t = Math.min(11, light * 12 / 256) / 11f;

            p[i] = Color.argb(c >>> 24,
                    (int) (5 + 190 * t * t),
                    (int) (35 + 220 * t),
                    (int) (15 + 170 * t * t));
        }

        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap withMargin(Bitmap source, int pad) {
        Bitmap out = Bitmap.createBitmap(source.getWidth() + pad * 2,
                source.getHeight() + pad * 2, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(source, pad, pad, null);
        return out;
    }

    private static Bitmap onGray(Bitmap source) {
        Bitmap out = Bitmap.createBitmap(source.getWidth(), source.getHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.rgb(128, 128, 128));
        canvas.drawBitmap(source, 0, 0, null);
        return out;
    }
}
