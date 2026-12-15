package com.example.cameraapk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PointF;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.ByteBufferExtractor;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** يحدد الشعر في الصورة ويعيد محيطه. */
class HairOutliner {

    private static final int INPUT_WIDTH = 384;
    private static final int GRID_WIDTH = 192;

    private final ImageSegmenter segmenter;

    HairOutliner(Context context) {

        segmenter = ImageSegmenter.createFromOptions(context,
                ImageSegmenter.ImageSegmenterOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("hair_segmenter.tflite")
                                .build())
                        .setRunningMode(RunningMode.IMAGE)
                        .setOutputCategoryMask(true)
                        .setOutputConfidenceMasks(false)
                        .build());
    }

    List<PointF[]> outline(Bitmap frame) {

        Bitmap small = Bitmap.createScaledBitmap(frame, INPUT_WIDTH,
                INPUT_WIDTH * frame.getHeight() / frame.getWidth(), true);

        ImageSegmenterResult result =
                segmenter.segment(new BitmapImageBuilder(small).build());

        if (!result.categoryMask().isPresent()) {
            return new ArrayList<>();
        }

        MPImage image = result.categoryMask().get();
        ByteBuffer bytes = ByteBufferExtractor.extract(image);
        int width = image.getWidth();
        int height = image.getHeight();

        int gridHeight = GRID_WIDTH * height / width;
        boolean[] mask = new boolean[GRID_WIDTH * gridHeight];

        for (int y = 0; y < gridHeight; y++) {
            int row = y * height / gridHeight;

            for (int x = 0; x < GRID_WIDTH; x++) {
                // الصنف 1 = شعر
                mask[y * GRID_WIDTH + x] =
                        bytes.get(row * width + x * width / GRID_WIDTH) == 1;
            }
        }

        return Contours.find(mask, GRID_WIDTH, gridHeight, 0.004f);
    }

    void close() {
        segmenter.close();
    }
}
