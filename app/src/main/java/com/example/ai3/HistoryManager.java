package com.example.ai3;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Simple manager to persist emotion events (timestamp, faceId, label, confidence) and save a snapshot image.
 * Files saved under: {filesDir}/emotion_history/
 */
public class HistoryManager {
    private static final String TAG = "HistoryManager";
    private final File baseDir;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
    // optional current student id - if set, events will be stored under baseDir/{studentId}/
    private volatile String currentStudentId = null;

    public HistoryManager(Context ctx) {
        baseDir = new File(ctx.getFilesDir(), "emotion_history");
        if (!baseDir.exists()) baseDir.mkdirs();
    }

    public void setCurrentStudentId(String studentId) {
        this.currentStudentId = (studentId != null && !studentId.isEmpty()) ? studentId : null;
    }

    public String getCurrentStudentId() {
        return currentStudentId;
    }

    public void saveEvent(int faceId, String label, float confidence, Bitmap snapshot) {
        final String sid = currentStudentId; // if set, use student folder
        writer.execute(() -> {
            File destDir = baseDir;
            if (sid != null) {
                destDir = new File(baseDir, sid);
                if (!destDir.exists()) destDir.mkdirs();
            }
            String ts = sdf.format(new Date());
            String imgName = "img_" + ts + "_f" + faceId + ".png";
            File imgFile = new File(destDir, imgName);
            try (FileOutputStream fos = new FileOutputStream(imgFile)) {
                snapshot.compress(Bitmap.CompressFormat.PNG, 90, fos);
                fos.flush();
            } catch (IOException e) {
                Log.w(TAG, "Failed to save snapshot: " + e.getMessage());
            }

            File csv = new File(destDir, "events.csv");
            String sidField = (sid != null) ? sid : "unassigned";
            String line = String.format(Locale.US, "%s,%s,%d,%s,%.4f,%s\n", ts, sidField, faceId, label.replace(',', '_'), confidence, imgName);
            try (FileWriter fw = new FileWriter(csv, true)) {
                fw.append(line);
                fw.flush();
            } catch (IOException e) {
                Log.w(TAG, "Failed to append event: " + e.getMessage());
            }
        });
    }

    public void saveEventForStudent(String studentId, int faceId, String label, float confidence, Bitmap snapshot) {
        final String sid = (studentId != null && !studentId.isEmpty()) ? studentId : null;
        writer.execute(() -> {
            File destDir = baseDir;
            if (sid != null) {
                destDir = new File(baseDir, sid);
                if (!destDir.exists()) destDir.mkdirs();
            }

            String ts = sdf.format(new Date());
            String imgName = "img_" + ts + "_f" + faceId + ".png";
            File imgFile = new File(destDir, imgName);
            try (FileOutputStream fos = new FileOutputStream(imgFile)) {
                snapshot.compress(Bitmap.CompressFormat.PNG, 90, fos);
                fos.flush();
            } catch (IOException e) {
                Log.w(TAG, "Failed to save snapshot for student: " + e.getMessage());
            }

            File csv = new File(destDir, "events.csv");
            String sidField = (sid != null) ? sid : "unassigned";
            String line = String.format(Locale.US, "%s,%s,%d,%s,%.4f,%s\n", ts, sidField, faceId, label.replace(',', '_'), confidence, imgName);
            try (FileWriter fw = new FileWriter(csv, true)) {
                fw.append(line);
                fw.flush();
            } catch (IOException e) {
                Log.w(TAG, "Failed to append event for student: " + e.getMessage());
            }
        });
    }

    public File getBaseDir() {
        return baseDir;
    }

    public void shutdown() {
        writer.shutdownNow();
    }
}
