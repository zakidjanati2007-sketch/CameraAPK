package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PointF;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult;

import java.util.ArrayList;
import java.util.List;

/** نقاط الوجه وتحويلها إلى خطوط على شكل كل عضو. */
class FaceTracker {

    // أرقام النقاط في نموذج الوجه، بترتيب المشي على حدود كل عضو
    private static final int[] FACE = {
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109};
    private static final int[] RIGHT_EYE = {
            33, 7, 163, 144, 145, 153, 154, 155,
            133, 173, 157, 158, 159, 160, 161, 246};
    private static final int[] LEFT_EYE = {
            263, 249, 390, 373, 374, 380, 381, 382,
            362, 398, 384, 385, 386, 387, 388, 466};
    private static final int[] LIPS_OUTER = {
            61, 146, 91, 181, 84, 17, 314, 405, 321, 375,
            291, 409, 270, 269, 267, 0, 37, 39, 40, 185};
    private static final int[] LIPS_INNER = {
            78, 95, 88, 178, 87, 14, 317, 402, 318, 324,
            308, 415, 310, 311, 312, 13, 82, 81, 80, 191};
    private static final int[] NOSE = {
            168, 122, 196, 174, 198, 129, 64, 98, 97, 2,
            326, 327, 294, 358, 420, 399, 419, 351};
    private static final int[] NOSE_BRIDGE = {168, 6, 197, 195, 5, 4};

    // ترتيبها يوافق الألوان في FaceView
    static final int[][] SHAPES = {
            FACE, RIGHT_EYE, LEFT_EYE, LIPS_OUTER, LIPS_INNER,
            NOSE, NOSE_BRIDGE};

    private final FaceLandmarker landmarker;
    private float[] smooth;
    private float[] depth;
    private long lastTime;

    /** x,y,z بالبكسل للنقاط الـ468 لآخر إطار، أو null. */
    float[] points3d(int width, int height) {

        if (smooth == null) {
            return null;
        }

        float[] out = new float[Repaint.POINTS * 3];

        for (int i = 0; i < Repaint.POINTS; i++) {
            out[i * 3] = smooth[i * 2] * width;
            out[i * 3 + 1] = smooth[i * 2 + 1] * height;
            out[i * 3 + 2] = depth[i] * width;
        }

        return out;
    }

    FaceTracker(Context context) {

        landmarker = FaceLandmarker.createFromOptions(context,
                FaceLandmarker.FaceLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("face_landmarker.task")
                                .build())
                        .setRunningMode(RunningMode.VIDEO)
                        .setNumFaces(1)
                        .build());
    }

    /** خطوط كل عضو بإحداثيات من 0 إلى 1، أو null إذا لا يوجد وجه. */
    List<PointF[]> detect(Bitmap frame, long time) {

        // النموذج يشترط وقتا متزايدا
        lastTime = Math.max(time, lastTime + 1);

        FaceLandmarkerResult result = landmarker.detectForVideo(
                new BitmapImageBuilder(frame).build(), lastTime);

        if (result.faceLandmarks().isEmpty()) {
            smooth = null;
            return null;
        }

        List<NormalizedLandmark> marks = result.faceLandmarks().get(0);
        smoothPoints(marks);

        List<PointF[]> shapes = new ArrayList<>();

        for (int[] shape : SHAPES) {
            PointF[] points = new PointF[shape.length];

            for (int i = 0; i < shape.length; i++) {
                points[i] = new PointF(
                        smooth[shape[i] * 2], smooth[shape[i] * 2 + 1]);
            }

            shapes.add(points);
        }

        return shapes;
    }

    // تقليل الاهتزاز: تنعيم قوي عند الثبات ومعدوم تقريبا عند الحركة
    private void smoothPoints(List<NormalizedLandmark> marks) {

        boolean first = smooth == null || smooth.length != marks.size() * 2;

        if (first) {
            smooth = new float[marks.size() * 2];
            depth = new float[marks.size()];
        }

        for (int i = 0; i < marks.size(); i++) {
            float x = marks.get(i).x();
            float y = marks.get(i).y();
            float move = first ? 1f : (float) Math.hypot(
                    x - smooth[i * 2], y - smooth[i * 2 + 1]);
            float keep = first ? 1f : Math.min(1f, 0.35f + move * 60f);

            smooth[i * 2] += (x - smooth[i * 2]) * keep;
            smooth[i * 2 + 1] += (y - smooth[i * 2 + 1]) * keep;
            depth[i] += (marks.get(i).z() - depth[i]) * keep;
        }
    }

    void close() {
        landmarker.close();
    }
}
