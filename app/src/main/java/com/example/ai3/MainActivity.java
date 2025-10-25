package com.example.ai3;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.LifecycleCameraController;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.camera.video.Recorder;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Quality;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.navigation.NavigationView;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import androidx.camera.core.CameraInfoUnavailableException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int REQUEST_CAMERA_PERMISSION = 1001;
    private static final int REQUEST_RECORD_AUDIO = 1002;

    // classifier will be initialized in background if model files exist
    private TFLiteClassifier classifier;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();

    private PreviewView previewView;
    private FaceOverlayView overlay;
    private Button btnToggleRecording;
    private Button btnAutoCapture;
    private TextView tvStatus;
    private TextView tvDebug;

    // new emotion display text views
    private TextView tvEmotionEmoji;
    private TextView tvEmotionLabel;

    // Capture UI
    private Button btnCapturePhoto;
    private TextView tvNoFaceMsg;

    // Camera switch button
    private Button btnSwitchCamera;
    // preferred lens facing selected by user (default to back)
    private int preferredLensFacing = CameraSelector.LENS_FACING_BACK;

    private ProcessFrameAnalyzer analyzer;
    private ListenableFuture<ProcessCameraProvider> cameraProviderFuture;
    private Camera camera;
    // remember which camera selector we used so we can rebind consistently
    private CameraSelector currentCameraSelector;
    // Video recording support
    private Recorder recorder;
    private VideoCapture<Recorder> videoCapture;
    private Recording currentRecording;
    private boolean isRecordingVideo = false;
    private boolean isRunning = false;

    // History manager to persist events
    private HistoryManager historyManager;
    private StudentsRepository studentsRepo; // new
    // previously selected student id (may be set from Settings or StudentsActivity)
    // will be loaded from SharedPreferences if present
    private String selectedStudentId = null;

    // ML Kit detector for ad-hoc captures
    private FaceDetector captureFaceDetector;

    // last captured face bitmap and label
    private Bitmap lastFaceBitmap = null;
    private String lastFaceLabel = null;
    private float lastFaceConfidence = 0f;

    // Auto capture scheduler
    private final Handler autoHandler = new Handler(Looper.getMainLooper());
    private boolean autoCaptureEnabled = false;
    private final long autoCaptureIntervalMs = 5 * 60 * 1000L; // default 5 minutes
    private final Runnable autoCaptureRunnable = new Runnable() {
        @Override
        public void run() {
            if (autoCaptureEnabled && analyzer != null) {
                analyzer.captureSnapshot();
                // schedule next
                autoHandler.postDelayed(this, autoCaptureIntervalMs);
            }
        }
    };

    // Drawer
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;

    // BroadcastReceiver to listen for student updates
    private BroadcastReceiver studentsUpdatedReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        // Drawer wiring
        drawerLayout = findViewById(R.id.drawer_layout);
        navigationView = findViewById(R.id.navigation_view);
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(this, drawerLayout, toolbar, R.string.nav_open, R.string.nav_close);
        drawerLayout.addDrawerListener(toggle);
        toggle.syncState();

        // Register back-press callback (AndroidX OnBackPressedDispatcher) so back gestures work correctly
        OnBackPressedCallback backCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(androidx.core.view.GravityCompat.START)) {
                    drawerLayout.closeDrawer(androidx.core.view.GravityCompat.START);
                } else {
                    // Default behavior for back: finish the activity
                    finish();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        navigationView.setNavigationItemSelectedListener(item -> {
            drawerLayout.closeDrawers();
            int id = item.getItemId();
            if (id == R.id.nav_students) {
                startActivity(new Intent(MainActivity.this, StudentsActivity.class));
                return true;
            } else if (id == R.id.nav_history) {
                startActivity(new Intent(MainActivity.this, HistoryActivity.class));
                return true;
            } else if (id == R.id.nav_alerts) {
                startActivity(new Intent(MainActivity.this, AlertsActivity.class));
                return true;
            } else if (id == R.id.nav_settings) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                return true;
            } else if (id == R.id.nav_about) {
                startActivity(new Intent(MainActivity.this, AboutActivity.class));
                return true;
            }
            return false;
        });

        previewView = findViewById(R.id.previewView);
        // Use default PreviewView implementation (avoid referencing ImplementationMode constants that may differ by library version)
        overlay = findViewById(R.id.overlay);
        btnToggleRecording = findViewById(R.id.btnToggleRecording);
        btnAutoCapture = findViewById(R.id.btnAutoCapture);
        tvStatus = findViewById(R.id.tvStatus);
        // set an initial status to guide debugging
        if (tvStatus != null) tvStatus.setText(getString(R.string.status_idle));
        // initialize new views
        tvEmotionEmoji = findViewById(R.id.tvEmotionEmoji);
        tvEmotionLabel = findViewById(R.id.tvEmotionLabel);
        // debug view
        tvDebug = findViewById(R.id.tvDebug);
        if (tvDebug != null) tvDebug.setText(getString(R.string.debug_created));

        // capture UI
        btnCapturePhoto = findViewById(R.id.btnCapturePhoto);
        tvNoFaceMsg = findViewById(R.id.tvNoFaceMsg);

        // Switch camera button
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        if (btnSwitchCamera != null) {
            btnSwitchCamera.setOnClickListener(v -> {
                // Prevent switching while recording to avoid unstable states
                if (isRecordingVideo) {
                    Toast.makeText(MainActivity.this, getString(R.string.stop_recording_switch_camera), Toast.LENGTH_SHORT).show();
                    return;
                }
                // toggle preferred lens facing
                preferredLensFacing = (preferredLensFacing == CameraSelector.LENS_FACING_BACK) ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK;
                // rebind camera using the camera provider if available
                try {
                    if (cameraProviderFuture == null) cameraProviderFuture = ProcessCameraProvider.getInstance(MainActivity.this);
                    if (cameraProviderFuture.isDone()) {
                        ProcessCameraProvider provider = cameraProviderFuture.get();
                        bindCameraUseCases(provider);
                    } else {
                        // wait until available then bind
                        cameraProviderFuture.addListener(() -> {
                            try {
                                ProcessCameraProvider provider = cameraProviderFuture.get();
                                bindCameraUseCases(provider);
                            } catch (Exception ignored) {}
                        }, ContextCompat.getMainExecutor(MainActivity.this));
                    }
                    if (tvDebug != null) tvDebug.setText(getString(R.string.debug_switched_camera));
                } catch (Exception e) {
                    Log.w(TAG, "Failed to switch camera: " + e.getMessage());
                    if (tvDebug != null) tvDebug.setText(getString(R.string.debug_switch_failed, e.getMessage()));
                }
            });
        }

        // Add listeners for the newly added buttons
        if (btnToggleRecording != null) {
            btnToggleRecording.setOnClickListener(v -> {
                if (!isRecordingVideo) {
                    // start recording
                    startRecording();
                } else {
                    // stop recording
                    stopRecording();
                }
            });
        }

        if (btnAutoCapture != null) {
            btnAutoCapture.setOnClickListener(v -> {
                autoCaptureEnabled = !autoCaptureEnabled;
                if (autoCaptureEnabled) {
                    btnAutoCapture.setText(getString(R.string.btn_auto_on));
                    // schedule first run
                    autoHandler.postDelayed(autoCaptureRunnable, autoCaptureIntervalMs);
                } else {
                    btnAutoCapture.setText(getString(R.string.btn_auto_off));
                    autoHandler.removeCallbacks(autoCaptureRunnable);
                }
            });
        }

        // create history manager early
        historyManager = new HistoryManager(this);
        // students repository (loads student list and sample images)
        studentsRepo = new StudentsRepository(this);
        // register receiver so MainActivity reloads students when they're updated elsewhere
        studentsUpdatedReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    if (studentsRepo != null) {
                        studentsRepo.reload();
                        if (tvDebug != null) tvDebug.setText(getString(R.string.debug_created) + " students:" + studentsRepo.getStudents().size());
                        Toast.makeText(MainActivity.this, "Students list updated", Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception ignored) {}
            }
        };
        try { registerReceiver(studentsUpdatedReceiver, new IntentFilter("com.example.ai3.ACTION_STUDENTS_UPDATED")); } catch (Exception ignored) {}
        // load previously selected student id (if any) from SharedPreferences
        try {
            SharedPreferences prefs = getSharedPreferences("ai3_prefs", MODE_PRIVATE);
            selectedStudentId = prefs.getString("selected_student_id", null);
        } catch (Exception ignored) {}
        // apply any previously chosen student id to history manager
        if (selectedStudentId != null) historyManager.setCurrentStudentId(selectedStudentId);

        // setup a simple ML Kit face detector for capture actions
        FaceDetectorOptions fdOptions = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking()
                .build();
        captureFaceDetector = FaceDetection.getClient(fdOptions);

        // Capture button behavior
        if (btnCapturePhoto != null) {
            btnCapturePhoto.setOnClickListener(v -> {
                // ensure camera permission and preview running
                if (!isRunning) {
                    Toast.makeText(MainActivity.this, getString(R.string.start_camera_first), Toast.LENGTH_SHORT).show();
                    startDetection();
                    // let preview warm up
                    new Handler(Looper.getMainLooper()).postDelayed(this::performCapture, 700);
                } else {
                    performCapture();
                }
            });
        }

        // initialize classifier in background so main thread is not blocked
        backgroundExecutor.execute(() -> {
            try {
                // the recommended asset paths where you (the developer) will put files:
                // app/src/main/assets/models/model_unquant.tflite
                // app/src/main/assets/models/labels.txt
                classifier = new TFLiteClassifier(getAssets(), "models/model_unquant.tflite", "models/labels.txt");
                // when model loaded, start detection on UI thread (this will request CAMERA permission if needed)
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, getString(R.string.model_loaded), Toast.LENGTH_SHORT).show();
                     // attempt to start detection immediately
                     startDetection();
                 });
                 Log.i(TAG, "TFLite model loaded");
                 // prepare camera provider future after model is ready
                 cameraProviderFuture = ProcessCameraProvider.getInstance(this);
             } catch (Exception e) {
                Log.w(TAG, "No model found or failed to initialize classifier: " + e.getMessage());
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Model not found in assets/models/ - place .tflite and labels.txt there", Toast.LENGTH_LONG).show());
             }
         });

        // Try to start preview/detection immediately (will request permission if needed)
        startDetection();
    }

    private void startDetection() {
        // don't block starting preview if model not loaded; allow preview-only mode
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA_PERMISSION);
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_requested_camera_permission)));
            return;
        }

        if (classifier == null) {
            // model not ready yet; start preview only and update status
            runOnUiThread(() -> tvStatus.setText(getString(R.string.status_starting)));
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_classifier_preview_only)));
             analyzer = null; // ensure analyzer will not be used until model loads
         } else {
            // initialize analyzer with classifier
            analyzer = new ProcessFrameAnalyzer(previewView, overlay, classifier, studentsRepo, historyManager, (faceId, emotion) -> {
                runOnUiThread(() -> {
                    Log.i(TAG, String.format("Alert: face=%s emotion=%s", String.valueOf(faceId), emotion));
                    // translate emotion for UI display but keep original for storage/logic
                    String uiEmotion = translateLabel(emotion);
                    Toast.makeText(MainActivity.this, getString(R.string.alert_face_emotion, String.valueOf(faceId), uiEmotion), Toast.LENGTH_LONG).show();
                    if (tvStatus != null) tvStatus.setText(getString(R.string.status_alert, uiEmotion));
                });
             }, results -> {
                if (results == null || results.isEmpty()) {
                    runOnUiThread(() -> {
                        tvEmotionLabel.setText("-");
                        tvEmotionEmoji.setText(getString(R.string.emotion_default_emoji));
                    });
                    return;
                }
                FaceOverlayView.FaceResult best = null;
                for (FaceOverlayView.FaceResult r : results) {
                    if (best == null || r.confidence > best.confidence) best = r;
                }
                final String label = (best != null) ? best.label : "-";
                final String emoji = emojiForLabel(label);
                // Always show either the matched student's name or "Người lạ" when no match.
                final String displayNameOrUnknown = (best != null && best.displayName != null) ? best.displayName : "Người lạ";
                runOnUiThread(() -> {
                    String shownLabel = translateLabel(label);
                    tvEmotionLabel.setText(displayNameOrUnknown + " — " + shownLabel);
                    tvEmotionEmoji.setText(emoji);
                });
            });
            runOnUiThread(() -> tvStatus.setText(getString(R.string.status_starting)));
        }

        // prepare camera provider and bind use cases (preview-only if analyzer==null)
        if (cameraProviderFuture == null) cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_camera_provider_received)));
                 bindCameraUseCases(cameraProvider);
                 isRunning = true;
                 runOnUiThread(() -> tvStatus.setText(getString(R.string.status_running)));
             } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Camera provider error: " + e.getMessage());
                runOnUiThread(() -> tvStatus.setText(getString(R.string.status_failed_start)));
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_camera_provider_failed, e.getMessage())));
             }
        }, ContextCompat.getMainExecutor(this));

        btnToggleRecording.setText(getString(R.string.btn_stop));
    }

    private void stopDetection() {
        if (cameraProviderFuture != null) {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                cameraProvider.unbindAll();
            } catch (Exception ignored) {
            }
        }
        if (analyzer != null) {
            analyzer.shutdown();
            analyzer = null;
        }
        // disable auto-capture when stopping
        autoCaptureEnabled = false;
        autoHandler.removeCallbacks(autoCaptureRunnable);
        btnAutoCapture.setText(getString(R.string.btn_auto_off));

        isRunning = false;
        btnToggleRecording.setText(getString(R.string.btn_start));
        tvStatus.setText(getString(R.string.status_idle));
    }

    private void bindCameraUseCases(@NonNull ProcessCameraProvider cameraProvider) {
        // Unbind use cases before rebinding
        cameraProvider.unbindAll();

        // Do NOT create VideoCapture here. Some devices cannot support Preview + ImageAnalysis + VideoCapture at once.
        // Video capture will be created only when the user starts recording.

        Preview preview = new Preview.Builder().build();

        CameraSelector backSelector = new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build();
        CameraSelector frontSelector = new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_FRONT).build();

        CameraSelector chosenSelector = null;
        try {
            runOnUiThread(() -> {
                if (tvStatus != null) tvStatus.setText(getString(R.string.checking_cameras));
            });
            // Prefer the lens facing requested by the user; fall back to the other if unavailable
            if (preferredLensFacing == CameraSelector.LENS_FACING_BACK) {
                if (cameraProvider.hasCamera(backSelector)) {
                    chosenSelector = backSelector;
                    Log.i(TAG, "Using back camera (preferred)");
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_has_back_camera)));
                } else if (cameraProvider.hasCamera(frontSelector)) {
                    chosenSelector = frontSelector;
                    Log.i(TAG, "Back camera not available - using front camera");
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_using_front_camera)));
                }
            } else {
                if (cameraProvider.hasCamera(frontSelector)) {
                    chosenSelector = frontSelector;
                    Log.i(TAG, "Using front camera (preferred)");
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_has_front_camera)));
                } else if (cameraProvider.hasCamera(backSelector)) {
                    chosenSelector = backSelector;
                    Log.i(TAG, "Front camera not available - using back camera");
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_using_back_camera)));
                }
            }

            if (chosenSelector == null) {
                Log.w(TAG, "No camera available on device");
                runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.no_camera_available), Toast.LENGTH_LONG).show());
                runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.no_camera_available)); });
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_no_camera_available)));
                 return;
             }
         } catch (CameraInfoUnavailableException e) {
             // If hasCamera checks fail for any reason, default to preferred selector behavior and log for debugging
             Log.w(TAG, "hasCamera check failed, will attempt to bind preferred camera first: " + e.getMessage());
             chosenSelector = (preferredLensFacing == CameraSelector.LENS_FACING_BACK) ? backSelector : frontSelector;
             if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_hascamera_failed, e.getMessage())));
         }

        // persist chosen selector so other flows (startRecording) can rebind using the same camera
        currentCameraSelector = chosenSelector;

         try {
             runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.setting_preview_surface)); });
            // Some devices/emulators show a black preview when PreviewView uses default implementation.
            // For compatibility, try to force SURFACE_VIEW mode using reflection (avoids compile error if the enum constant name doesn't exist).
            try {
                Class<?> implModeClass = Class.forName("androidx.camera.view.PreviewView$ImplementationMode");
                Object mode = null;
                // try common enum names
                String[] names = new String[]{"SURFACE_VIEW", "SURFACE", "SURFACE_VIEW_IMPLEMENTATION", "SURFACE_VIEW_MODE"};
                for (String n : names) {
                    try {
                        mode = java.lang.Enum.valueOf((Class) implModeClass, n);
                        break;
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (mode != null) {
                    try {
                        java.lang.reflect.Method m = previewView.getClass().getMethod("setImplementationMode", implModeClass);
                        m.invoke(previewView, mode);
                        if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_implmode_set)));
                    } catch (NoSuchMethodException nsme) {
                        Log.w(TAG, "setImplementationMode method not found: " + nsme.getMessage());
                    }
                } else {
                    Log.w(TAG, "No matching ImplementationMode enum constant found via reflection");
                }
            } catch (ClassNotFoundException cnfe) {
                Log.w(TAG, "PreviewView.ImplementationMode class not found: " + cnfe.getMessage());
            } catch (Throwable t) {
                Log.w(TAG, "Failed to set ImplementationMode via reflection: " + t.getMessage());
            }

            preview.setSurfaceProvider(previewView.getSurfaceProvider());
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_setsurface_provider_called)));
        } catch (Exception e) {
            Log.e(TAG, "Failed to set surface provider: " + e.getMessage());
            runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.failed_set_preview_surface, e.getMessage())); });
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_setsurface_provider_failed, e.getMessage())));
        }

        if (analyzer == null) {
            // bind preview only so user sees camera immediately
            try {
                camera = cameraProvider.bindToLifecycle(this, chosenSelector, preview);
                Log.i(TAG, "Preview bound (no analysis) successfully");
                runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.status_running)); });
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_preview_no_analysis)));
            } catch (Exception e) {
                Log.e(TAG, "Failed to bind preview: " + e.getMessage());
                runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.failed_bind_preview, e.getMessage()), Toast.LENGTH_LONG).show());
                runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.failed_bind_preview, e.getMessage())); });
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_bind_preview_failed, e.getMessage())));

                // Fallback: try using LifecycleCameraController attached to PreviewView
                try {
                    LifecycleCameraController controller = new LifecycleCameraController(MainActivity.this);
                    if (chosenSelector != null) controller.setCameraSelector(chosenSelector);
                    previewView.setController(controller);
                    controller.bindToLifecycle(MainActivity.this);
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_lifecycle_fallback_bound)));
                    runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.status_running)); });
                } catch (Exception ex) {
                    Log.e(TAG, "LifecycleCameraController fallback failed: " + ex.getMessage());
                    if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_lifecycle_fallback_failed, ex.getMessage())));
                }

            }
            return;
        }

        // analyzer != null => bind image analysis along with preview
        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();

        imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this), analyzer::analyze);

        try {
            // Only bind Preview + ImageAnalysis here. VideoCapture is added only when recording starts to avoid
            // exceeding surface combination limits on some devices.
            camera = cameraProvider.bindToLifecycle(this, chosenSelector, preview, imageAnalysis);
            Log.i(TAG, "Camera and analysis bound successfully");
            runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.status_running)); });
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_camera_analysis_bound)));
        } catch (Exception e) {
            Log.e(TAG, "Failed to bind camera use cases: " + e.getMessage());
            runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.failed_bind_camera, e.getMessage()), Toast.LENGTH_LONG).show());
            runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.failed_bind_camera, e.getMessage())); });
            if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_bind_camera_failed, e.getMessage())));
            // try fallback
            try {
                CameraSelector other = (chosenSelector == backSelector) ? frontSelector : backSelector;
                camera = cameraProvider.bindToLifecycle(this, other, preview, imageAnalysis);
                Log.i(TAG, "Fallback camera bound successfully");
                runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.status_running)); });
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_fallback_camera_bound)));
            } catch (Exception ex) {
                Log.e(TAG, "Fallback bind also failed: " + ex.getMessage());
                runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.no_camera_available), Toast.LENGTH_LONG).show());
                runOnUiThread(() -> { if (tvStatus != null) tvStatus.setText(getString(R.string.no_camera_available)); });
                if (tvDebug != null) runOnUiThread(() -> tvDebug.setText(getString(R.string.debug_fallback_bind_failed, ex.getMessage())));
            }
        }
    }

    private void startRecording() {
        // request audio permission if not granted
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
            return;
        }
        try {
            // create recorder and videoCapture when starting recording (not earlier)
            recorder = new Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HD))
                    .build();
            videoCapture = VideoCapture.withOutput(recorder);

            // prepare output file
            File dir = new File(getFilesDir(), "videos");
            if (!dir.exists()) {
                boolean ok = dir.mkdirs();
                if (!ok) Log.w(TAG, "Failed to create videos dir: " + dir.getAbsolutePath());
            }
            String fname = "video_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
            File outFile = new File(dir, fname);
            FileOutputOptions outputOptions = new FileOutputOptions.Builder(outFile).build();

            // rebind camera use cases to include videoCapture. We'll temporarily stop analysis while recording
            if (cameraProviderFuture == null) cameraProviderFuture = ProcessCameraProvider.getInstance(this);
            final ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

            // Unbind all and bind Preview + VideoCapture to avoid exceeding surface limits
            cameraProvider.unbindAll();
            Preview preview = new Preview.Builder().build();
            preview.setSurfaceProvider(previewView.getSurfaceProvider());
            CameraSelector sel = (currentCameraSelector != null) ? currentCameraSelector : new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build();
            camera = cameraProvider.bindToLifecycle(this, sel, preview, videoCapture);

            final PendingRecording pendingRecording = videoCapture.getOutput().prepareRecording(this, outputOptions);
            try { pendingRecording.withAudioEnabled(); } catch (Exception ignored) {}
            currentRecording = pendingRecording.start(ContextCompat.getMainExecutor(this), (VideoRecordEvent event) -> {
                if (event instanceof VideoRecordEvent.Start) {
                    isRecordingVideo = true;
                    runOnUiThread(() -> {
                        if (tvDebug != null) tvDebug.setText(getString(R.string.debug_recording_started));
                        btnToggleRecording.setText(getString(R.string.btn_stop));
                    });
                } else if (event instanceof VideoRecordEvent.Finalize) {
                    VideoRecordEvent.Finalize finalize = (VideoRecordEvent.Finalize) event;
                    isRecordingVideo = false;
                    runOnUiThread(() -> {
                        btnToggleRecording.setText(getString(R.string.btn_start));
                        if (tvDebug != null) tvDebug.setText(getString(R.string.debug_recording_finished));
                        if (finalize.hasError()) {
                            Toast.makeText(MainActivity.this, getString(R.string.recording_failed, String.valueOf(finalize.getError())), Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this, getString(R.string.recording_saved, outFile.getAbsolutePath()), Toast.LENGTH_SHORT).show();
                        }
                    });
                    currentRecording = null;

                    // restore normal bindings (preview + analysis) after recording stops
                    try {
                        bindCameraUseCases(cameraProvider);
                    } catch (Exception ex) {
                        Log.w(TAG, "Failed to restore camera bindings after recording: " + ex.getMessage());
                    }
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Failed to start recording: " + e.getMessage());
            Toast.makeText(this, getString(R.string.failed_start_recording, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void stopRecording() {
        try {
            if (currentRecording != null) {
                currentRecording.stop();
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to stop recording: " + e.getMessage());
            Toast.makeText(this, getString(R.string.failed_stop_recording, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void saveCapturedFace(Bitmap faceBmp, String label, float conf) {
        try {
            File dir = new File(getFilesDir(), "captures");
            if (!dir.exists()) {
                boolean ok = dir.mkdirs();
                if (!ok) Log.w(TAG, "Failed to create captures dir: " + dir.getAbsolutePath());
            }
            String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            String fname = "capture_" + ts + ".png";
            File out = new File(dir, fname);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                faceBmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                fos.flush();
            }
            // log and notify user that the capture was written (internal storage)
            Log.i(TAG, "Saved capture (internal) to: " + out.getAbsolutePath());
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Saved capture: " + out.getAbsolutePath(), Toast.LENGTH_SHORT).show());
            // also save to history
            if (historyManager != null) historyManager.saveEvent(-1, label, conf, faceBmp);

            // Also attempt to save a copy to the MediaStore so the image appears in Gallery
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fname);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AI3");
                }
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os != null) {
                            faceBmp.compress(Bitmap.CompressFormat.PNG, 90, os);
                            os.flush();
                            Log.i(TAG, "Saved capture to MediaStore: " + uri.toString());
                        }
                    }
                } else {
                    Log.w(TAG, "MediaStore insert returned null for " + fname);
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to write capture to MediaStore: " + e.getMessage());
            }

            // update UI to show the saved bubble and filename
            final String shownName = fname;
            runOnUiThread(() -> {
                try {
                    TextView tvSavedFile = findViewById(R.id.tvSavedFile);
                    View bubble = findViewById(R.id.saved_bubble);
                    TextView tvSavedCount = findViewById(R.id.tvSavedCount);
                    if (tvSavedFile != null) tvSavedFile.setText(shownName);
                    if (bubble != null) bubble.setVisibility(View.VISIBLE);
                    // increment saved count text if present
                    if (tvSavedCount != null) {
                        String cur = tvSavedCount.getText().toString();
                        int n = 0;
                        try {
                            String s = cur.replaceAll("[^0-9]", "");
                            if (!s.isEmpty()) n = Integer.parseInt(s);
                        } catch (Exception ignored) {}
                        n++;
                        tvSavedCount.setText(getString(R.string.saved_count, n));
                    }
                    // hide bubble after 3 seconds
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        try { if (bubble != null) bubble.setVisibility(View.GONE); } catch (Exception ignored) {}
                    }, 3000);
                } catch (Exception ignored) {}
            });

        } catch (Exception e) {
            Log.w(TAG, "Failed to save captured face: " + e.getMessage());
        }
    }

    // perform capture: get bitmap from preview, detect faces, crop the largest face, run classifier on it
    private void performCapture() {
        Log.i(TAG, "performCapture: started");
        Bitmap bmp = previewView.getBitmap();
        if (bmp == null) {
            Log.w(TAG, "performCapture: preview bitmap is null");
            Toast.makeText(this, getString(R.string.no_preview), Toast.LENGTH_SHORT).show();
            return;
        }
        if (tvNoFaceMsg != null) tvNoFaceMsg.setVisibility(View.GONE);
        // detect faces
        try {
            com.google.mlkit.vision.common.InputImage image = com.google.mlkit.vision.common.InputImage.fromBitmap(bmp, 0);
            if (captureFaceDetector == null) {
                Log.w(TAG, "performCapture: captureFaceDetector is null");
                Toast.makeText(MainActivity.this, getString(R.string.face_detector_unavailable), Toast.LENGTH_SHORT).show();
                return;
            }
            captureFaceDetector.process(image)
                    .addOnSuccessListener(faces -> {
                        Log.i(TAG, "performCapture: detection success, faces found=" + (faces == null ? 0 : faces.size()));
                        if (faces == null || faces.isEmpty()) {
                            if (tvNoFaceMsg != null) tvNoFaceMsg.setVisibility(View.VISIBLE);
                            if (btnToggleRecording != null) btnToggleRecording.setEnabled(false);
                            return;
                        }
                        // find largest face
                        com.google.mlkit.vision.face.Face best = faces.get(0);
                        for (com.google.mlkit.vision.face.Face f : faces) {
                            if (f.getBoundingBox().width() * f.getBoundingBox().height() > best.getBoundingBox().width() * best.getBoundingBox().height()) {
                                best = f;
                            }
                        }
                        android.graphics.Rect r = best.getBoundingBox();
                        Log.i(TAG, String.format("performCapture: best face bbox l=%d t=%d r=%d b=%d", r.left, r.top, r.right, r.bottom));
                        int left = Math.max(0, r.left);
                        int top = Math.max(0, r.top);
                        int right = Math.min(bmp.getWidth(), r.right);
                        int bottom = Math.min(bmp.getHeight(), r.bottom);
                        if (right - left <= 0 || bottom - top <= 0) {
                            if (tvNoFaceMsg != null) tvNoFaceMsg.setVisibility(View.VISIBLE);
                            if (btnToggleRecording != null) btnToggleRecording.setEnabled(false);
                            return;
                        }
                        Bitmap faceBmp = Bitmap.createBitmap(bmp, left, top, right - left, bottom - top);
                        Log.i(TAG, String.format("performCapture: cropped face size=%dx%d", faceBmp.getWidth(), faceBmp.getHeight()));
                        // run classifier on background thread
                        backgroundExecutor.execute(() -> {
                            Log.i(TAG, "performCapture: background task running classifier");
                            java.util.List<TFLiteClassifier.Recognition> recs = classifier != null ? classifier.recognize(faceBmp, 1) : null;
                            String label = "?";
                            float conf = 0f;
                            if (recs != null && !recs.isEmpty()) {
                                label = recs.get(0).title;
                                conf = recs.get(0).confidence;
                            }
                            Log.i(TAG, "performCapture: classifier result label=" + label + " conf=" + conf);

                            // attempt to match to known student samples
                            StudentsRepository.StudentEntry matched = null;
                            float matchedScore = Float.MAX_VALUE;
                            try {
                                if (studentsRepo != null) {
                                    StudentsRepository.MatchResult mr = studentsRepo.findBestMatchWithScore(faceBmp);
                                    if (mr != null) {
                                        matched = mr.entry;
                                        matchedScore = mr.avgMSE;
                                    }
                                }
                            } catch (Exception ignored) {}
                            Log.i(TAG, "performCapture: matched student=" + (matched != null ? matched.id : "null") + " score=" + matchedScore);

                            final String finalLabel = label;
                            final float finalConf = conf;
                            final StudentsRepository.StudentEntry finalMatched = matched;
                            final float finalMatchedScore = matchedScore;
                             // Ensure a captured image file is written when user presses Capture.
                             // If a student match exists, save to student history; otherwise save to captures folder.
                             try {
                                 if (finalMatched != null) {
                                     Log.i(TAG, "performCapture: saving to student history for id=" + finalMatched.id);
                                     if (historyManager != null) historyManager.saveEventForStudent(finalMatched.id, -1, finalLabel, finalConf, faceBmp);
                                 } else {
                                     Log.i(TAG, "performCapture: saving to captures folder");
                                     // saveCapturedFace writes an image file under filesDir/captures and updates UI via runOnUiThread
                                     saveCapturedFace(faceBmp, finalLabel, finalConf);
                                 }
                             } catch (Exception ignored) {}
                              runOnUiThread(() -> {
                                 // show results - display matched student name or Người lạ
                                 String shownLabel = translateLabel(finalLabel);
                                 String displayNameOrUnknown = (finalMatched != null && finalMatched.name != null) ? finalMatched.name : "Người lạ";
                                 if (tvEmotionLabel != null) tvEmotionLabel.setText(displayNameOrUnknown + " — " + shownLabel);
                                 if (tvEmotionEmoji != null) tvEmotionEmoji.setText(emojiForLabel(finalLabel));
                                 if (tvNoFaceMsg != null) tvNoFaceMsg.setVisibility(View.GONE);
                                 // store for Done
                                 lastFaceBitmap = faceBmp;
                                 lastFaceLabel = finalLabel;
                                 lastFaceConfidence = finalConf;

                                 // history for this capture has already been saved above (saveCapturedFace or saveEventForStudent)
                            });
                        });
                    })
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "Face detection failed on capture: " + e.getMessage());
                        if (tvNoFaceMsg != null) tvNoFaceMsg.setVisibility(View.VISIBLE);
                    });
        } catch (Exception ex) {
            Log.w(TAG, "performCapture failed: " + ex.getMessage());
        }
    }

    // helper to map label text to a simple emoji
    private String emojiForLabel(String label) {
        if (label == null) return "🤷";
        switch (label) {
            case "angry": return "😠";
            case "disgust": return "🤢";
            case "fear": return "😨";
            case "happy": return "😃";
            case "neutral": return "😐";
            case "sad": return "😢";
            case "surprise": return "😮";
            default: return "🤷";
        }
    }

    // map model English label keys to string resource ids
    private int resourceIdForLabel(String label) {
        if (label == null) return 0;
        switch (label) {
            case "surprise": return R.string.label_surprise;
            case "sad": return R.string.label_sad;
            case "neutral": return R.string.label_neutral;
            case "happy": return R.string.label_happy;
            case "fear": return R.string.label_fear;
            case "disgust": return R.string.label_disgust;
            case "angry": return R.string.label_angry;
            default: return 0;
        }
    }

    // return localized display string for a model label; fall back to the English label if no mapping
    private String translateLabel(String label) {
        int id = resourceIdForLabel(label);
        if (id != 0) return getString(id);
        return label != null ? label : "";
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startDetection();
            } else {
                Toast.makeText(this, getString(R.string.camera_permission_required), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // audio permission granted, can start recording
                startRecording();
            } else {
                Toast.makeText(this, getString(R.string.audio_permission_required), Toast.LENGTH_LONG).show();
            }
        }
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (studentsUpdatedReceiver != null) unregisterReceiver(studentsUpdatedReceiver); } catch (Exception ignored) {}
        try { if (captureFaceDetector != null) captureFaceDetector.close(); } catch (Exception ignored) {}
        stopDetection();
        backgroundExecutor.shutdownNow();
        if (classifier != null) {
            classifier.close();
        }
        if (historyManager != null) historyManager.shutdown();
        autoHandler.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // reload student samples in case the list changed (e.g., user added a student)
        try {
            if (studentsRepo != null) studentsRepo.reload();
            if (tvDebug != null) tvDebug.setText(getString(R.string.debug_created) + " students:" + (studentsRepo != null ? studentsRepo.getStudents().size() : 0));
        } catch (Exception ignored) {}
    }

}
