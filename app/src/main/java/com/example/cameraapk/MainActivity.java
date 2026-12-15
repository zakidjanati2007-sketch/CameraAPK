package com.example.cameraapk;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "CameraAPK";
    private static final int REQ_CAMERA = 1;
    private static final int MAX_SIDE = 960;

    // خيط للوجه وآخر للشعر حتى لا يبطئ الشعر حركة الصورة
    private final ExecutorService faceThread = Executors.newSingleThreadExecutor();
    private final ExecutorService hairThread = Executors.newSingleThreadExecutor();

    private FaceView view;
    private FaceTracker face;
    private HairOutliner hair;
    private volatile boolean hairBusy;
    private volatile List<PointF[]> hairLoops = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new FaceView(this);
        setContentView(view);

        faceThread.execute(() -> {
            try {
                face = new FaceTracker(this);
            } catch (Exception e) {
                fail("تعذر تحميل نموذج الوجه", e);
            }
        });
        hairThread.execute(() -> {
            try {
                hair = new HairOutliner(this);
            } catch (Exception e) {
                Log.e(TAG, "hair model", e);
            }
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int code, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);

        if (code == REQ_CAMERA && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            view.showMessage("يجب السماح باستعمال الكاميرا");
        }
    }

    private void fail(String message, Exception e) {
        Log.e(TAG, message, e);
        runOnUiThread(() -> view.showMessage(message));
    }

    private void startCamera() {

        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(720, 960))
                        .setOutputImageFormat(
                                ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(
                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(faceThread, this::analyze);

                provider.unbindAll();
                provider.bindToLifecycle(
                        this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
            } catch (Exception e) {
                fail("تعذر تشغيل الكاميرا الأمامية", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void analyze(ImageProxy image) {

        try {
            Bitmap frame = upright(image);
            List<PointF[]> shapes = null;

            if (face != null) {
                shapes = face.detect(frame, SystemClock.uptimeMillis());
            }

            if (hair != null && !hairBusy) {
                hairBusy = true;
                hairThread.execute(() -> {
                    try {
                        hairLoops = hair.outline(frame);
                    } catch (Exception e) {
                        Log.e(TAG, "hair", e);
                    } finally {
                        hairBusy = false;
                    }
                });
            }

            List<PointF[]> result = shapes;
            runOnUiThread(() -> view.show(frame, result, hairLoops));

        } catch (Exception e) {
            Log.e(TAG, "frame", e);
        } finally {
            image.close();
        }
    }

    // تدوير الإطار ليكون قائما ومعكوسا كالمرآة
    private Bitmap upright(ImageProxy image) {

        Bitmap raw = image.toBitmap();
        float scale = Math.min(1f,
                (float) MAX_SIDE / Math.max(raw.getWidth(), raw.getHeight()));

        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        matrix.postRotate(image.getImageInfo().getRotationDegrees());
        matrix.postScale(-1f, 1f);

        return Bitmap.createBitmap(
                raw, 0, 0, raw.getWidth(), raw.getHeight(), matrix, true);
    }

    @Override
    protected void onDestroy() {
        faceThread.execute(() -> {
            if (face != null) {
                face.close();
                face = null;
            }
        });
        hairThread.execute(() -> {
            if (hair != null) {
                hair.close();
                hair = null;
            }
        });
        faceThread.shutdown();
        hairThread.shutdown();
        super.onDestroy();
    }
}
