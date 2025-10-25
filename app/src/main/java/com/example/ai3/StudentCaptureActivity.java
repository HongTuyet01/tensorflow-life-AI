package com.example.ai3;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class StudentCaptureActivity extends AppCompatActivity {
    private static final String TAG = "StudentCapture";
    private static final int REQUEST_CAMERA = 500;

    private PreviewView previewView;
    private Button btnCapture;
    private Button btnDone;
    private TextView tvStatus;
    private LinearProgressIndicator progress;

    private ProcessCameraProvider cameraProvider;
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private FaceDetector faceDetector;

    private String studentName;
    private File studentDir;
    private int savedCount = 0;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmssSSS", Locale.US);

    // auto-capture
    private final int targetCountDefault = 10;
    private int targetCount = targetCountDefault;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean isDetecting = new AtomicBoolean(false);
    private final Runnable autoRunnable = new Runnable() {
        @Override
        public void run() {
            if (savedCount >= targetCount) {
                // done
                progress.setIndeterminate(false);
                updateUi();
                return;
            }
            if (!isDetecting.get()) {
                captureOnce();
            }
            mainHandler.postDelayed(this, 700);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_capture);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        previewView = findViewById(R.id.previewViewCapture);
        btnCapture = findViewById(R.id.btnCaptureFace);
        btnDone = findViewById(R.id.btnDoneCapture);
        tvStatus = findViewById(R.id.tvCaptureStatus);
        progress = findViewById(R.id.progressCapture);

        studentName = getIntent().getStringExtra("student_name");
        if (studentName == null) studentName = "unknown";
        // sanitize folder name
        String folderName = studentName.replaceAll("[^a-zA-Z0-9._-]", "_");
        studentDir = new File(getFilesDir(), "students" + File.separator + folderName);
        if (!studentDir.exists()) studentDir.mkdirs();

        // target count optionally passed in
        targetCount = getIntent().getIntExtra("target_count", targetCountDefault);
        progress.setMax(targetCount);

        // face detector (fast)
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking()
                .build();
        faceDetector = FaceDetection.getClient(options);

        btnCapture.setOnClickListener(v -> captureOnce());
        btnDone.setOnClickListener(v -> finishWithResult());

        // request permission and start camera
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        } else {
            startCamera();
            // automatically begin capture cycle
            mainHandler.postDelayed(autoRunnable, 800);
        }

        updateUi();
    }

    private void updateUi() {
        tvStatus.setText(getString(R.string.saved_count, savedCount));
        progress.setProgress(savedCount);
        btnDone.setEnabled(savedCount > 0);
    }

    private void startCamera() {
        // Use the standard ListenableFuture pattern for CameraX initialization
        final com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                Preview preview = new Preview.Builder().build();

                // ensure Preview rotation matches the PreviewView's display
                try {
                    if (previewView != null && previewView.getDisplay() != null) {
                        preview.setTargetRotation(previewView.getDisplay().getRotation());
                    }
                } catch (Exception ignored) {}

                // prefer front camera, fall back to back camera if not available
                CameraSelector frontSelector = new CameraSelector.Builder()
                        .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
                        .build();

                CameraSelector backSelector = new CameraSelector.Builder()
                        .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                        .build();

                CameraSelector selectorToUse = frontSelector;
                if (!cameraProvider.hasCamera(frontSelector)) {
                    Log.w(TAG, "Front camera not available, falling back to back camera");
                    selectorToUse = backSelector;
                    runOnUiThread(() -> Toast.makeText(StudentCaptureActivity.this, "Front camera not available — using back camera", Toast.LENGTH_SHORT).show());
                }

                CameraSelector selector = CameraSelector.DEFAULT_FRONT_CAMERA;
                // override selector variable with selectorToUse
                selector = selectorToUse;
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, selector, preview);
                Log.d(TAG, "Camera started and bound to lifecycle");
            } catch (ExecutionException | InterruptedException e) {
                Log.w(TAG, "Camera provider failed: " + e.getMessage(), e);
                final String msg = "Failed to start camera: " + (e.getMessage() != null ? e.getMessage() : e.toString());
                runOnUiThread(() -> {
                    Toast.makeText(StudentCaptureActivity.this, msg, Toast.LENGTH_LONG).show();
                    try { tvStatus.setText(msg); } catch (Exception ignored) {}
                });
            } catch (Exception e) {
                Log.w(TAG, "Unexpected error while starting camera: " + e.getMessage(), e);
                final String msg = "Failed to start camera: " + (e.getMessage() != null ? e.getMessage() : e.toString());
                runOnUiThread(() -> {
                    Toast.makeText(StudentCaptureActivity.this, msg, Toast.LENGTH_LONG).show();
                    try { tvStatus.setText(msg); } catch (Exception ignored) {}
                });
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureOnce() {
        if (!isDetecting.compareAndSet(false, true)) return; // already detecting
        Bitmap bmp = previewView.getBitmap();
        if (bmp == null) {
            isDetecting.set(false);
            Toast.makeText(this, R.string.no_preview, Toast.LENGTH_SHORT).show();
            return;
        }
        progress.setIndeterminate(true);
        tvStatus.setText(getString(R.string.detecting));

        InputImage img = InputImage.fromBitmap(bmp, 0);
        faceDetector.process(img)
                .addOnSuccessListener(faces -> {
                    if (faces == null || faces.isEmpty()) {
                        Toast.makeText(StudentCaptureActivity.this, R.string.no_face_detected, Toast.LENGTH_SHORT).show();
                        progress.setIndeterminate(false);
                        tvStatus.setText(getString(R.string.saved_count, savedCount));
                        isDetecting.set(false);
                        return;
                    }
                    // find largest face
                    Face best = faces.get(0);
                    for (Face f : faces) {
                        if (f.getBoundingBox().width() * f.getBoundingBox().height() > best.getBoundingBox().width() * best.getBoundingBox().height()) {
                            best = f;
                        }
                    }
                    Rect r = best.getBoundingBox();
                    int left = Math.max(0, r.left);
                    int top = Math.max(0, r.top);
                    int right = Math.min(bmp.getWidth(), r.right);
                    int bottom = Math.min(bmp.getHeight(), r.bottom);
                    if (right - left <= 0 || bottom - top <= 0) {
                        Toast.makeText(StudentCaptureActivity.this, R.string.face_too_small, Toast.LENGTH_SHORT).show();
                        progress.setIndeterminate(false);
                        tvStatus.setText(getString(R.string.saved_count, savedCount));
                        isDetecting.set(false);
                        return;
                    }
                    Bitmap faceBmp = Bitmap.createBitmap(bmp, left, top, right - left, bottom - top);
                    // save on background
                    bgExecutor.execute(() -> {
                        String fname = "face_" + sdf.format(new Date()) + ".png";
                        File out = new File(studentDir, fname);
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            faceBmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                            fos.flush();
                            savedCount++;
                            runOnUiThread(() -> {
                                Toast.makeText(StudentCaptureActivity.this, getString(R.string.saved_one, fname), Toast.LENGTH_SHORT).show();
                                updateUi();
                            });
                        } catch (Exception e) {
                            Log.w(TAG, "Failed to save face: " + e.getMessage());
                            runOnUiThread(() -> Toast.makeText(StudentCaptureActivity.this, R.string.save_failed, Toast.LENGTH_SHORT).show());
                        } finally {
                            runOnUiThread(() -> progress.setIndeterminate(false));
                            isDetecting.set(false);
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Face detection error: " + e.getMessage());
                    Toast.makeText(StudentCaptureActivity.this, R.string.detection_failed, Toast.LENGTH_SHORT).show();
                    progress.setIndeterminate(false);
                    tvStatus.setText(getString(R.string.saved_count, savedCount));
                    isDetecting.set(false);
                });
    }

    private void finishWithResult() {
        // stop auto runnable
        mainHandler.removeCallbacks(autoRunnable);
        // Ensure background saves have completed before returning result to caller to avoid race where
        // StudentsActivity/MainActivity reloads students but images are not yet written.
        try {
            // submit a no-op task to the bgExecutor and wait for it to run, which implies previous saves finished
            java.util.concurrent.Future<?> f = bgExecutor.submit(() -> {});
            try {
                f.get(2500, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                // timeout or interruption - log but continue to return result
                Log.w(TAG, "finishWithResult: background tasks did not finish in time: " + e.getMessage());
            }
        } catch (Exception ignored) {}

        Intent it = new Intent();
        it.putExtra("student_name", studentName);
        setResult(RESULT_OK, it);
        finish();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
                mainHandler.postDelayed(autoRunnable, 800);
            } else {
                Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // stop auto runnable
        try { mainHandler.removeCallbacks(autoRunnable); } catch (Exception ignored) {}

        // close face detector
        if (faceDetector != null) {
            try {
                faceDetector.close();
            } catch (Exception e) {
                Log.w(TAG, "Failed to close face detector: " + e.getMessage(), e);
            }
            faceDetector = null;
        }

        // unbind camera provider
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception e) {
                Log.w(TAG, "Failed to unbind camera provider: " + e.getMessage(), e);
            }
            cameraProvider = null;
        }

        // shutdown background executor
        try {
            bgExecutor.shutdownNow();
        } catch (Exception e) {
            Log.w(TAG, "Failed to shutdown bgExecutor: " + e.getMessage(), e);
        }
    }
}
