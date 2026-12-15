package com.example.cameraapk;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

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
    private static final int REQ_PICTURE = 2;
    private static final int MAX_SIDE = 960;

    private FrameLayout root;
    private View setup;

    // خيط للوجه وآخر للشعر حتى لا يبطئ الشعر حركة الصورة
    private final ExecutorService faceThread = Executors.newSingleThreadExecutor();
    private final ExecutorService hairThread = Executors.newSingleThreadExecutor();

    private FaceView view;
    private FaceTracker face;
    private volatile Mask mask;
    private HairOutliner hair;
    private HeadSegmenter head;
    private volatile HeadPaint.Region region;
    private volatile boolean hairBusy;
    private volatile List<PointF[]> hairLoops = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new FaceView(this);
        setContentView(buildScreen());

        try {
            setMask(Mask.load(this));
        } catch (Exception e) {
            Log.e(TAG, "saved mask", e);
        }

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
            try {
                head = new HeadSegmenter(this);
            } catch (Exception e) {
                Log.e(TAG, "head model", e);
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

    private View buildScreen() {
        root = new FrameLayout(this);
        root.addView(view);

        LinearLayout bar = row();
        bar.addView(button("رفع قناع", v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_PICTURE);
        }));
        bar.addView(button("إزالة القناع", v -> {
            Mask.delete(this);
            setMask(null);
        }));
        root.addView(bar, bottom());

        return root;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private Button button(String label, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(action);
        return button;
    }

    private FrameLayout.LayoutParams bottom() {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        p.bottomMargin = Math.round(
                24 * getResources().getDisplayMetrics().density);
        return p;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);

        if (request != REQ_PICTURE || result != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }

        Uri uri = data.getData();
        view.showNotice("جار فحص الصورة...");

        faceThread.execute(() -> {
            try {
                MaskReader.Result found = MaskReader.read(this, uri);
                runOnUiThread(() -> accept(found));
            } catch (Exception | OutOfMemoryError e) {
                Log.e(TAG, "picture", e);
                runOnUiThread(() -> view.showNotice("تعذر قراءة الصورة"));
            }
        });
    }

    private void accept(MaskReader.Result found) {
        if (found.image == null) {
            view.showNotice("هذا ممنوع");
        } else if (found.points != null) {
            use(new Mask(found.image, found.points, true));
        } else {
            askPoints(found.image);
        }
    }

    private void setMask(Mask value) {
        mask = value;
        view.setMasked(value != null);
    }

    private void use(Mask mask) {
        setMask(mask);
        view.showNotice("تم وضع القناع");

        try {
            mask.save(this);
        } catch (Exception e) {
            Log.e(TAG, "save mask", e);
        }
    }

    // لم تعرف الملامح تلقائيا: يحددها المستخدم
    private void askPoints(Bitmap image) {
        closeSetup();

        FrameLayout screen = new FrameLayout(this);
        screen.setClickable(true);

        MaskSetupView picker = new MaskSetupView(this, image, points -> {
            closeSetup();
            use(new Mask(image, points, false));
        });
        screen.addView(picker);

        LinearLayout bar = row();
        bar.addView(button("تراجع", v -> picker.undo()));
        bar.addView(button("إلغاء", v -> closeSetup()));
        screen.addView(bar, bottom());

        setup = screen;
        root.addView(screen);
    }

    private void closeSetup() {
        if (setup != null) {
            root.removeView(setup);
            setup = null;
        }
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

            int w = frame.getWidth();
            int h = frame.getHeight();
            float[] points = face == null ? null : face.points3d(w, h);
            Mask current = mask;
            boolean wearing = current != null && points != null;

            if (points == null) {
                region = null;
            }

            // مع القناع نقسم الرأس، وبدونه نرسم محيط الشعر
            if (!hairBusy && (wearing ? head != null : hair != null)) {
                hairBusy = true;
                hairThread.execute(() -> {
                    try {
                        if (wearing) {
                            region = head.segment(frame, points);
                        } else {
                            hairLoops = hair.outline(frame);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "segment", e);
                    } finally {
                        hairBusy = false;
                    }
                });
            }

            List<PointF[]> result = shapes;
            Bitmap shown = wearing ? wear(frame, current, points) : frame;
            runOnUiThread(() -> view.show(shown, result, hairLoops));

        } catch (Exception e) {
            Log.e(TAG, "frame", e);
        } finally {
            image.close();
        }
    }

    // يعيد رسم بكسلات الوجه والرأس حسب القناع، على نسخة من الإطار
    private Bitmap wear(Bitmap frame, Mask current, float[] points) {

        int w = frame.getWidth();
        int h = frame.getHeight();
        int[] pixels = new int[w * h];
        frame.getPixels(pixels, 0, w, 0, 0, w, h);
        current.repaint(points).apply(pixels, w, h, points, region);

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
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
            if (head != null) {
                head.close();
                head = null;
            }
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
