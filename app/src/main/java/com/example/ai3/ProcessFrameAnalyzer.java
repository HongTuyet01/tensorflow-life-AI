package com.example.ai3;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.view.PreviewView;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ProcessFrameAnalyzer implements ImageAnalysis.Analyzer {
    private static final String TAG = "ProcessFrameAnalyzer";

    private final PreviewView previewView;
    private final FaceOverlayView overlay;
    private final TFLiteClassifier classifier;
    private final StudentsRepository studentsRepo; // new
    private final FaceDetector detector;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    // Track negative emotion count per face id
    private final Map<Integer, Integer> negativeCount = new HashMap<>();
    private final int NEGATIVE_THRESHOLD = 5; // frames

    public interface AlertCallback {
        void onAlert(int faceId, String emotion);
    }

    // New listener for per-frame results
    public interface ResultListener {
        void onResults(List<FaceOverlayView.FaceResult> results);
    }

    private final AlertCallback alertCallback;
    private final ResultListener resultListener;
    private final HistoryManager historyManager;

    public ProcessFrameAnalyzer(PreviewView previewView, FaceOverlayView overlay, TFLiteClassifier classifier, StudentsRepository studentsRepo, HistoryManager historyManager, AlertCallback alertCallback, ResultListener resultListener) {
        this.previewView = previewView;
        this.overlay = overlay;
        this.classifier = classifier;
        this.studentsRepo = studentsRepo;
        this.alertCallback = alertCallback;
        this.resultListener = resultListener;
        this.historyManager = historyManager;

        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking() // so faces have tracking IDs
                .build();
        detector = FaceDetection.getClient(options);
    }

    @Override
    public void analyze(@NonNull ImageProxy imageProxy) {
        // We will take a bitmap snapshot from the PreviewView on the main thread,
        // feed it to ML Kit, and then to the TFLite classifier on a worker.
        mainHandler.post(() -> {
            try {
                Bitmap bitmap = previewView.getBitmap();
                if (bitmap == null) {
                    imageProxy.close();
                    return;
                }
                InputImage inputImage = InputImage.fromBitmap(bitmap, 0);
                detector.process(inputImage)
                        .addOnSuccessListener(faces -> handleFaces(bitmap, faces))
                        .addOnFailureListener(e -> Log.w(TAG, "Face detection failed: " + e.getMessage()))
                        .addOnCompleteListener(task -> imageProxy.close());
            } catch (Exception e) {
                Log.w(TAG, "Exception in analyzer mainHandler: " + e.getMessage());
                imageProxy.close();
            }
        });
    }

    private void handleFaces(Bitmap frameBitmap, List<Face> faces) {
        if (faces == null || faces.isEmpty()) {
            mainHandler.post(() -> {
                overlay.setFaces(new ArrayList<>());
                if (resultListener != null) resultListener.onResults(new ArrayList<>());
            });
            return;
        }

        worker.execute(() -> {
            List<FaceOverlayView.FaceResult> results = new ArrayList<>();
            for (Face face : faces) {
                Rect r = face.getBoundingBox();
                // Clamp rect to bitmap
                int left = Math.max(0, r.left);
                int top = Math.max(0, r.top);
                int right = Math.min(frameBitmap.getWidth(), r.right);
                int bottom = Math.min(frameBitmap.getHeight(), r.bottom);
                if (right - left <= 0 || bottom - top <= 0) continue;
                Bitmap faceBmp = Bitmap.createBitmap(frameBitmap, left, top, right - left, bottom - top);

                // call classifier
                String label = "?";
                float conf = 0f;
                try {
                    if (classifier != null) {
                        List<TFLiteClassifier.Recognition> recs = classifier.recognize(faceBmp, 1);
                        if (recs != null && !recs.isEmpty()) {
                            label = recs.get(0).title;
                            conf = recs.get(0).confidence;
                        }
                    } else {
                        label = "-";
                        conf = 0f;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Classifier error: " + e.getMessage());
                    label = "?";
                    conf = 0f;
                }

                // attempt to match to known students using studentsRepo
                StudentsRepository.StudentEntry matched = null;
                float matchScore = Float.MAX_VALUE;
                try {
                    if (studentsRepo != null) {
                        StudentsRepository.MatchResult mr = studentsRepo.findBestMatchWithScore(faceBmp);
                        if (mr != null) {
                            matched = mr.entry;
                            matchScore = mr.avgMSE;
                        }
                    }
                } catch (Exception ignored) {}
                String displayName = (matched != null) ? matched.name : null;
                String matchedStudentId = (matched != null) ? matched.id : null;

                // Map face bounding box to view coordinates
                float scaleX = (float) overlay.getWidth() / (float) frameBitmap.getWidth();
                float scaleY = (float) overlay.getHeight() / (float) frameBitmap.getHeight();
                RectF box = new RectF(left * scaleX, top * scaleY, right * scaleX, bottom * scaleY);

                int faceId = face.getTrackingId() != null ? face.getTrackingId() : (left + top + right + bottom);
                results.add(new FaceOverlayView.FaceResult(box, label, conf, faceId, displayName, matchedStudentId, matchScore));

                // Track negative emotions
                if (isNegativeEmotion(label)) {
                    Integer prevVal = negativeCount.get(faceId);
                    int prev = (prevVal == null) ? 1 : prevVal + 1;
                    negativeCount.put(faceId, prev);
                    if (prev >= NEGATIVE_THRESHOLD) {
                        // Save snapshot and history — prefer per-student
                        if (historyManager != null) {
                            if (matched != null) {
                                historyManager.saveEventForStudent(matched.id, faceId, label, conf, faceBmp);
                            } else {
                                historyManager.saveEvent(faceId, label, conf, faceBmp);
                            }
                        }
                        if (alertCallback != null) alertCallback.onAlert(faceId, label);
                        negativeCount.put(faceId, 0); // reset after alert
                    }
                } else {
                    negativeCount.put(faceId, 0);
                }
            }

            // post results to overlay on main thread and notify listener
            mainHandler.post(() -> {
                overlay.setFaces(results);
                if (resultListener != null) resultListener.onResults(results);
            });
        });
    }

    private boolean isNegativeEmotion(String label) {
        if (label == null) return false;
        String l = label.toLowerCase();
        return l.contains("sad") || l.contains("fear") || l.contains("disgust") || l.contains("angry");
    }

    public void captureSnapshot() {
        mainHandler.post(() -> {
            try {
                Bitmap bitmap = previewView.getBitmap();
                if (bitmap == null) return;
                InputImage inputImage = InputImage.fromBitmap(bitmap, 0);
                detector.process(inputImage)
                        .addOnSuccessListener(faces -> {
                            // run same face handling but treat every detected face as an event to save
                            worker.execute(() -> {
                                for (Face face : faces) {
                                    Rect r = face.getBoundingBox();
                                    int left = Math.max(0, r.left);
                                    int top = Math.max(0, r.top);
                                    int right = Math.min(bitmap.getWidth(), r.right);
                                    int bottom = Math.min(bitmap.getHeight(), r.bottom);
                                    if (right - left <= 0 || bottom - top <= 0) continue;
                                    Bitmap faceBmp = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
                                    String label = "?";
                                    float conf = 0f;
                                    List<TFLiteClassifier.Recognition> recs;
                                    try {
                                        if (classifier != null) {
                                            recs = classifier.recognize(faceBmp, 1);
                                            if (recs != null && !recs.isEmpty()) {
                                                label = recs.get(0).title;
                                                conf = recs.get(0).confidence;
                                            }
                                        } else {
                                            label = "-";
                                            conf = 0f;
                                        }
                                    } catch (Exception e) {
                                        Log.w(TAG, "Classifier error on snapshot: " + e.getMessage());
                                        label = "?";
                                        conf = 0f;
                                    }
                                    int faceId = face.getTrackingId() != null ? face.getTrackingId() : (left + top + right + bottom);
                                    // try to match student
                                    StudentsRepository.StudentEntry matchedLocal = null;
                                    float matchedLocalScore = Float.MAX_VALUE;
                                    try {
                                        if (studentsRepo != null) {
                                            StudentsRepository.MatchResult mr = studentsRepo.findBestMatchWithScore(faceBmp);
                                            if (mr != null) {
                                                matchedLocal = mr.entry;
                                                matchedLocalScore = mr.avgMSE;
                                            }
                                        }
                                    } catch (Exception ignored) {}
                                     if (historyManager != null) {
                                         if (matchedLocal != null) historyManager.saveEventForStudent(matchedLocal.id, faceId, label, conf, faceBmp);
                                         else historyManager.saveEvent(faceId, label, conf, faceBmp);
                                     }
                                 }
                             });
                         })
                         .addOnFailureListener(e -> Log.w(TAG, "Snapshot face detection failed: " + e.getMessage()));
             } catch (Exception e) {
                 Log.w(TAG, "captureSnapshot exception: " + e.getMessage());
             }
         });
     }

    public void shutdown() {
        try {
            detector.close();
        } catch (Exception ignored) {
        }
        worker.shutdownNow();
    }
}
