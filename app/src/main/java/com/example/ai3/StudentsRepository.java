package com.example.ai3;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads students from SharedPreferences and their captured face sample images from filesDir/students/{sanitizedName}/
 * Provides a simple nearest-sample matcher using normalized MSE on resized grayscale images.
 */
public class StudentsRepository {
    private static final String TAG = "StudentsRepo";
    private static final String PREFS = "app_prefs";
    private static final String KEY_STUDENTS = "students_list";

    private final Context ctx;

    public static class StudentEntry {
        public final String name;
        public final String phone;
        public final String id;
        public final String email;
        public final List<Bitmap> samples = new ArrayList<>();

        public StudentEntry(String name, String phone, String id, String email) {
            this.name = name;
            this.phone = phone;
            this.id = id;
            this.email = (email != null) ? email : "";
        }
    }

    private final List<StudentEntry> students = new ArrayList<>();
    private final Map<String, StudentEntry> byId = new HashMap<>();

    public StudentsRepository(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        reload();
    }

    public synchronized void reload() {
        students.clear();
        byId.clear();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = sp.getString(KEY_STUDENTS, null);
        if (json == null) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); ++i) {
                JSONObject o = arr.getJSONObject(i);
                String name = o.optString("name");
                String phone = o.optString("phone");
                String id = o.optString("id");
                String email = o.optString("email");
                StudentEntry s = new StudentEntry(name, phone, id, email);
                students.add(s);
                if (id != null) byId.put(id, s);
                loadSamplesForStudent(s);
                android.util.Log.d(TAG, "reload: loaded student='" + name + "' id='" + id + "' samples=" + s.samples.size());
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to load students: " + e.getMessage());
        }
    }

    private void loadSamplesForStudent(StudentEntry s) {
        try {
            String folderName = (s.name != null) ? s.name.replaceAll("[^a-zA-Z0-9._-]", "_") : "unknown";
            File studentDir = new File(ctx.getFilesDir(), "students" + File.separator + folderName);
            if (!studentDir.exists() || !studentDir.isDirectory()) return;
            File[] files = studentDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png") || name.toLowerCase(Locale.ROOT).endsWith(".jpg") || name.toLowerCase(Locale.ROOT).endsWith(".jpeg"));
            if (files == null) return;
            for (File f : files) {
                try {
                    Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (bmp != null) s.samples.add(bmp);
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            Log.w(TAG, "loadSamplesForStudent failed: " + e.getMessage());
        }
    }

    public synchronized List<StudentEntry> getStudents() {
        return new ArrayList<>(students);
    }

    public synchronized StudentEntry getById(String id) {
        return byId.get(id);
    }

    public static class MatchResult {
        public final StudentEntry entry;
        public final float avgMSE;

        public MatchResult(StudentEntry entry, float avgMSE) {
            this.entry = entry;
            this.avgMSE = avgMSE;
        }
    }

    // New API: return both matched entry and average MSE score for debugging/tuning
    public synchronized MatchResult findBestMatchWithScore(Bitmap faceBmp) {
        if (faceBmp == null) return null;
        if (students.isEmpty()) return null;
        Bitmap probe = Bitmap.createScaledBitmap(faceBmp, 64, 64, true);
        StudentEntry best = null;
        float bestAvg = Float.MAX_VALUE;
        for (StudentEntry s : students) {
            if (s.samples.isEmpty()) continue;
            double sum = 0.0;
            int count = 0;
            for (Bitmap sample : s.samples) {
                try {
                    Bitmap sres = Bitmap.createScaledBitmap(sample, 64, 64, true);
                    float mse = computeNormalizedMSE(probe, sres);
                    sum += mse;
                    count++;
                } catch (Exception ignored) {}
            }
            if (count == 0) continue;
            float avg = (float) (sum / (double) count);
            if (avg < bestAvg) {
                bestAvg = avg;
                best = s;
            }
        }
        float threshold = 0.18f; // same threshold as findBestMatch
        android.util.Log.d(TAG, "findBestMatchWithScore: bestAvg=" + bestAvg + " threshold=" + threshold + " best=" + (best != null ? best.name : "null"));
        if (best != null && bestAvg <= threshold) return new MatchResult(best, bestAvg);
        return null;
    }

    // keep compatibility: delegate to new method
    // Simple matcher: returns best StudentEntry or null if no good match.
    public synchronized StudentEntry findBestMatch(Bitmap faceBmp) {
        MatchResult mr = findBestMatchWithScore(faceBmp);
        return (mr != null) ? mr.entry : null;
    }

    // normalized MSE between two same-size bitmaps (convert to grayscale)
    private float computeNormalizedMSE(Bitmap a, Bitmap b) {
        try {
            int w = a.getWidth();
            int h = a.getHeight();
            long sum = 0L;
            long max = 0L;
            for (int y = 0; y < h; ++y) {
                for (int x = 0; x < w; ++x) {
                    int pa = a.getPixel(x, y);
                    int pb = b.getPixel(x, y);
                    int ga = ((pa >> 16) & 0xFF) * 299 + ((pa >> 8) & 0xFF) * 587 + (pa & 0xFF) * 114;
                    int gb = ((pb >> 16) & 0xFF) * 299 + ((pb >> 8) & 0xFF) * 587 + (pb & 0xFF) * 114;
                    int da = ga - gb;
                    sum += (long) da * (long) da;
                    max += 255L * 255L;
                }
            }
            if (max == 0) return Float.MAX_VALUE;
            return (float) sum / (float) max;
        } catch (Exception e) {
            Log.w(TAG, "computeNormalizedMSE error: " + e.getMessage());
            return Float.MAX_VALUE;
        }
    }
}
