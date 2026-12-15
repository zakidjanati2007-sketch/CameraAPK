package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.ByteBufferExtractor;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult;

import java.nio.ByteBuffer;

/** يفصل الشعر وجلد الوجه وجلد الجسم لتلوين الرأس كله. */
class HeadSegmenter {

    private static final int INPUT_WIDTH = 256;

    private final ImageSegmenter segmenter;

    HeadSegmenter(Context context) {

        segmenter = ImageSegmenter.createFromOptions(context,
                ImageSegmenter.ImageSegmenterOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("selfie_multiclass.tflite")
                                .build())
                        .setRunningMode(RunningMode.IMAGE)
                        .setOutputCategoryMask(true)
                        .setOutputConfidenceMasks(false)
                        .build());
    }

    /** face: x,y,z للوجه في نفس الإطار. */
    HeadPaint.Region segment(Bitmap frame, float[] face) {

        Bitmap small = Bitmap.createScaledBitmap(frame, INPUT_WIDTH,
                INPUT_WIDTH * frame.getHeight() / frame.getWidth(), true);

        ImageSegmenterResult result =
                segmenter.segment(new BitmapImageBuilder(small).build());

        if (!result.categoryMask().isPresent()) {
            return null;
        }

        MPImage image = result.categoryMask().get();
        ByteBuffer bytes = ByteBufferExtractor.extract(image);
        int width = image.getWidth();
        int height = image.getHeight();
        byte[] category = new byte[width * height];

        for (int i = 0; i < category.length; i++) {
            category[i] = bytes.get(i);
        }

        float[] at = Repaint.anchor(face);

        return HeadPaint.region(category, width, height,
                (float) width / frame.getWidth(), at[0], at[1], at[2]);
    }

    void close() {
        segmenter.close();
    }
}
