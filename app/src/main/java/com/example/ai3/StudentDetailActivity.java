package com.example.ai3;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class StudentDetailActivity extends AppCompatActivity {
    private ImageAdapter adapter;
    private HistoryAdapter historyAdapter;
    private HistoryManager historyManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_detail);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        TextView tvName = findViewById(R.id.tvDetailName);
        TextView tvPhone = findViewById(R.id.tvDetailParentPhone);
        TextView tvParentEmail = findViewById(R.id.tvDetailParentEmail);
        TextView tvId = findViewById(R.id.tvDetailId);
        RecyclerView rv = findViewById(R.id.recyclerImages);
        rv.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new ImageAdapter();
        rv.setAdapter(adapter);

        // history recycler
        RecyclerView rvHistory = findViewById(R.id.recyclerHistory);
        rvHistory.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        historyManager = new HistoryManager(this);
        historyAdapter = new HistoryAdapter(historyManager.getBaseDir());
        rvHistory.setAdapter(historyAdapter);

        String name = getIntent().getStringExtra("student_name");
        String phone = getIntent().getStringExtra("student_phone");
        String email = getIntent().getStringExtra("student_email");
        String id = getIntent().getStringExtra("student_id");

        tvName.setText(name != null ? name : "");
        tvPhone.setText(phone != null ? phone : "");
        tvParentEmail.setText(email != null ? email : "");
        tvId.setText(id != null ? id : "");

        // load images from filesDir/students/{sanitized_name}
        String folderName = (name != null) ? name.replaceAll("[^a-zA-Z0-9._-]", "_") : "unknown";
        File dir = new File(getFilesDir(), "students" + File.separator + folderName);
        List<File> imgs = new ArrayList<>();
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (File f : files) {
                    if (f.isFile() && (f.getName().toLowerCase().endsWith(".png") || f.getName().toLowerCase().endsWith(".jpg"))) {
                        imgs.add(f);
                    }
                }
            }
        }
        adapter.setImages(imgs);

        // load and filter history events for this student
        loadStudentHistory(id, folderName, imgs);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // refresh history when returning
        String name = getIntent().getStringExtra("student_name");
        String folderName = (name != null) ? name.replaceAll("[^a-zA-Z0-9._-]", "_") : "unknown";
        String id = getIntent().getStringExtra("student_id");

        // reload student images
        File dir = new File(getFilesDir(), "students" + File.separator + folderName);
        List<File> imgs = new ArrayList<>();
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (File f : files) {
                    if (f.isFile() && (f.getName().toLowerCase().endsWith(".png") || f.getName().toLowerCase().endsWith(".jpg"))) {
                        imgs.add(f);
                    }
                }
            }
        }
        adapter.setImages(imgs);
        loadStudentHistory(id, folderName, imgs);
    }

    private void loadStudentHistory(String studentIdStr, String studentFolderName, List<File> studentImages) {
        // Do the potentially heavy IO and image comparisons on a background thread
        new Thread(() -> {
            List<HistoryEvent> list = new ArrayList<>();
            File base = historyManager.getBaseDir();
            File csv = new File(base, "events.csv");
            if (csv.exists()) {
                try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
                    String line;

                    while ((line = br.readLine()) != null) {
                        // new format: ts,studentId,faceId,label,confidence,imgName
                        String[] parts = line.split(",", 6);
                        if (parts.length >= 6) {
                            String ts = parts[0];
                            String sid = parts[1];
                            int fid = 0;
                            try { fid = Integer.parseInt(parts[2]); } catch (Exception ignored) {}
                            String label = parts[3];
                            float conf = 0f;
                            try { conf = Float.parseFloat(parts[4]); } catch (Exception ignored) {}
                            String img = parts[5];

                            boolean include = false;
                            // if student id matches the event's sid, include
                            if (studentIdStr != null && !studentIdStr.isEmpty() && studentIdStr.equals(sid)) {
                                include = true;
                            }

                            // otherwise try to compare the event image to student's saved images
                            if (!include && studentImages != null && !studentImages.isEmpty()) {
                                // try both base/img and base/studentFolder/img
                                File eventImgFile = new File(base, img);
                                if (!eventImgFile.exists()) {
                                    eventImgFile = new File(new File(base, studentFolderName), img);
                                }
                                if (eventImgFile.exists()) {
                                    try {
                                        BitmapFactory.Options opts = new BitmapFactory.Options();
                                        opts.inSampleSize = 4; // reduce memory
                                        Bitmap eventBmp = BitmapFactory.decodeFile(eventImgFile.getAbsolutePath(), opts);
                                        if (eventBmp != null) {
                                            for (File sImg : studentImages) {
                                                try {
                                                    Bitmap studentBmp = BitmapFactory.decodeFile(sImg.getAbsolutePath(), opts);
                                                    if (studentBmp == null) continue;
                                                    if (imagesSimilar(eventBmp, studentBmp)) {
                                                        include = true;
                                                        studentBmp.recycle();
                                                        break;
                                                    }
                                                    studentBmp.recycle();
                                                } catch (Exception ignored) {}
                                            }
                                            eventBmp.recycle();
                                        }
                                    } catch (Exception ignored) {}
                                }
                            }

                            if (include) {
                                HistoryEvent he = new HistoryEvent(ts, sid, fid, label, conf, img);
                                list.add(he);
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            // post results to UI
            runOnUiThread(() -> historyAdapter.setEvents(list));
        }).start();
    }

    // simple image similarity: scale down to small grayscale and compute average absolute difference
    private boolean imagesSimilar(Bitmap a, Bitmap b) {
        try {
            final int size = 64;
            Bitmap as = Bitmap.createScaledBitmap(a, size, size, true);
            Bitmap bs = Bitmap.createScaledBitmap(b, size, size, true);
            long totalDiff = 0;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int pa = as.getPixel(x, y);
                    int pb = bs.getPixel(x, y);
                    int ra = (pa >> 16) & 0xFF;
                    int ga = (pa >> 8) & 0xFF;
                    int ba = pa & 0xFF;
                    int rb = (pb >> 16) & 0xFF;
                    int gb = (pb >> 8) & 0xFF;
                    int bb = pb & 0xFF;
                    int gaGray = (ra + ga + ba) / 3;
                    int gbGray = (rb + gb + bb) / 3;
                    totalDiff += Math.abs(gaGray - gbGray);
                }
            }
            as.recycle();
            bs.recycle();
            double avg = (double) totalDiff / (size * size);
            // threshold: consider similar if average per-pixel gray difference < 18
            return avg < 18.0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
