package com.example.ai3;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import android.util.Log;

public class HistoryActivity extends AppCompatActivity {
    private static final String TAG = "HistoryActivity";
    private HistoryAdapter adapter;
    private HistoryManager historyManager;
    private StudentsRepository studentsRepo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        setTitle(getString(R.string.title_history));

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        RecyclerView rv = findViewById(R.id.recyclerHistory);
        rv.setLayoutManager(new LinearLayoutManager(this));

        historyManager = new HistoryManager(this);
        adapter = new HistoryAdapter(historyManager.getBaseDir());
        rv.setAdapter(adapter);

        studentsRepo = new StudentsRepository(this);

        // wire SearchView
        SearchView sv = findViewById(R.id.searchView);
        if (sv != null) {
            sv.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    adapter.filterByStudentName(query);
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    adapter.filterByStudentName(newText);
                    return true;
                }
            });
        }

        // handle details click
        adapter.setOnItemActionListener(event -> {
            // try to resolve student info
            String sid = event.studentId;
            StudentsRepository.StudentEntry se = null;
            if (sid != null && !sid.isEmpty() && !sid.equals("unassigned")) {
                se = studentsRepo.getById(sid);
            }
            Intent it = new Intent(HistoryActivity.this, StudentDetailActivity.class);
            if (se != null) {
                it.putExtra("student_name", se.name);
                it.putExtra("student_phone", se.phone);
                it.putExtra("student_email", ""); // email not currently stored in StudentsRepository
                it.putExtra("student_id", se.id);
            } else {
                // fallback: try to infer name from event image path or use unassigned
                it.putExtra("student_name", event.studentName != null ? event.studentName : "Người lạ");
                it.putExtra("student_phone", "");
                it.putExtra("student_email", "");
                it.putExtra("student_id", event.studentId != null ? event.studentId : "");
            }
            startActivity(it);
        });

        // stats FAB
        findViewById(R.id.fabStats).setOnClickListener(v -> showStatsDialog());

        loadEvents();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (studentsRepo != null) studentsRepo.reload();
        loadEvents();
    }

    private void loadEvents() {
        List<HistoryEvent> list = new ArrayList<>();
        File base = historyManager.getBaseDir();
        if (base == null || !base.exists()) {
            adapter.setEvents(list);
            return;
        }

        // Read top-level events.csv
        File topCsv = new File(base, "events.csv");
        readEventsCsvIntoList(topCsv, null, list);

        // Read per-student events.csv files under base/{studentId}/events.csv
        File[] subdirs = base.listFiles(File::isDirectory);
        if (subdirs != null) {
            for (File sd : subdirs) {
                File csv = new File(sd, "events.csv");
                readEventsCsvIntoList(csv, sd.getName(), list);
            }
        }

        adapter.setEvents(list);
    }

    // Read a CSV file and append parsed HistoryEvent objects into the provided list.
    // folderName: when CSV sits under base/{folderName}/events.csv this is the folder name; may be null.
    private void readEventsCsvIntoList(File csv, String folderName, List<HistoryEvent> out) {
        if (csv == null || !csv.exists()) return;
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csv))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",", 6);
                if (parts.length >= 6) {
                    String ts = parts[0];
                    String sid = parts[1];
                    // if sid is empty or unassigned and we read from a student subfolder, use folderName as sid
                    if ((sid == null || sid.isEmpty() || "unassigned".equals(sid))) {
                        if (folderName != null && !folderName.isEmpty()) {
                            sid = folderName;
                        } else {
                            // try to locate the image under a subfolder of baseDir to infer the folderName
                            File base = historyManager.getBaseDir();
                            if (base != null && base.exists()) {
                                String imgName = parts[5];
                                if (imgName != null && !imgName.isEmpty()) {
                                    File[] subdirs = base.listFiles(File::isDirectory);
                                    if (subdirs != null) {
                                        for (File sd : subdirs) {
                                            File f = new File(sd, imgName);
                                            if (f.exists()) { sid = sd.getName(); break; }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    int fid = 0;
                    try { fid = Integer.parseInt(parts[2]); } catch (Exception ignored) {}
                    String label = parts[3];
                    float conf = 0f;
                    try { conf = Float.parseFloat(parts[4]); } catch (Exception ignored) {}
                    String img = parts[5];

                    HistoryEvent ev = new HistoryEvent(ts, sid, fid, label, conf, img);

                    // Try to resolve student name by id
                    if (sid != null && !sid.isEmpty() && !"unassigned".equals(sid)) {
                        // Try get by id first (case-insensitive)
                        StudentsRepository.StudentEntry se = studentsRepo.getById(sid);
                        if (se == null) {
                            // try case-insensitive id match
                            for (StudentsRepository.StudentEntry s : studentsRepo.getStudents()) {
                                if (s.id != null && s.id.equalsIgnoreCase(sid)) { se = s; break; }
                            }
                        }
                        if (se != null) {
                            ev.studentName = se.name;
                            Log.d(TAG, "Resolved event " + ts + " sid=" + sid + " -> student=" + ev.studentName);
                        } else {
                            // try treat sid as sanitized folder name mapping to a student name
                            StudentsRepository.StudentEntry matched = findStudentBySanitizedFolder(sid);
                            if (matched == null) matched = findStudentBySanitizedFolder(folderName);
                            if (matched != null) {
                                ev.studentName = matched.name;
                                Log.d(TAG, "Matched folder " + sid + " to student=" + ev.studentName);
                            }
                            else {
                                // Try image-based matching against student samples as a last resort
                                boolean foundByImage = false;
                                try {
                                    File baseHist = historyManager.getBaseDir();
                                    File imgFile = null;
                                    if (baseHist != null && baseHist.exists()) {
                                        if (folderName != null && !folderName.isEmpty()) {
                                            File f = new File(baseHist, folderName + File.separator + img);
                                            if (f.exists()) imgFile = f;
                                        }
                                        if (imgFile == null) {
                                            File f2 = new File(baseHist, img);
                                            if (f2.exists()) imgFile = f2;
                                        }
                                    }
                                    if (imgFile != null && imgFile.exists()) {
                                      android.graphics.Bitmap bmp = null;
                                      try {
                                        android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                                        opts.inSampleSize = 4;
                                        bmp = android.graphics.BitmapFactory.decodeFile(imgFile.getAbsolutePath(), opts);
                                        if (bmp != null) {
                                          StudentsRepository.MatchResult mr = studentsRepo.findBestMatchWithScore(bmp);
                                          if (mr != null && mr.entry != null) {
                                            ev.studentName = mr.entry.name;
                                            Log.d(TAG, "Image-based matched event " + ts + " -> student=" + ev.studentName + " score=" + mr.avgMSE);
                                            foundByImage = true;
                                          }
                                        }
                                      } finally {
                                        if (bmp != null) bmp.recycle();
                                      }
                                    }
                                } catch (Exception ex) {
                                    Log.w(TAG, "Image-match fallback failed: " + ex.getMessage());
                                }
                                if (!foundByImage) {
                                    ev.studentName = "Người lạ";
                                    Log.d(TAG, "Could not resolve sid=" + sid + " or folder=" + folderName + " -> Người lạ");
                                }
                            }
                        }
                    } else {
                        // no sid: try to derive from image path or folderName
                        String derived = deriveStudentNameFromImage(img);
                        if (derived != null) {
                            ev.studentName = derived;
                            Log.d(TAG, "Derived name from image: " + derived + " for img=" + img);
                        } else {
                            StudentsRepository.StudentEntry matched = findStudentBySanitizedFolder(folderName);
                            if (matched != null) {
                                ev.studentName = matched.name;
                                Log.d(TAG, "Matched folderName " + folderName + " -> " + ev.studentName);
                            }
                            else {
                                ev.studentName = "Người lạ";
                                Log.d(TAG, "No sid and could not derive name for img=" + img + " folder=" + folderName);
                            }
                        }
                    }

                    out.add(ev);
                }
            }
        } catch (Exception ignored) {}
    }

    // Try to find a student whose sanitized name (used as folder) equals folderName.
    private StudentsRepository.StudentEntry findStudentBySanitizedFolder(String folderName) {
        if (folderName == null || folderName.isEmpty()) return null;
        try {
            for (StudentsRepository.StudentEntry s : studentsRepo.getStudents()) {
                String folder = (s.name != null) ? s.name.replaceAll("[^a-zA-Z0-9._-]", "_") : "unknown";
                if (folder.equals(folderName)) return s;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void showStatsDialog() {
        String[] options = new String[]{"Ngày", "Tuần", "Tháng"};
        new AlertDialog.Builder(this)
                .setTitle("Thống kê cảm xúc")
                .setItems(options, (dialog, which) -> {
                    String choice = options[which];
                    // simple placeholder: implement actual aggregation in next iteration
                    if ("Ngày".equals(choice)) {
                        // compute daily sad counts and show summary; allow sending alerts
                        List<StudentAlert> alerts = computeDailySadAlerts();
                        StringBuilder msg = new StringBuilder();
                        if (alerts.isEmpty()) {
                            msg.append("Không có học sinh nào vượt ngưỡng cảnh báo hôm nay.");
                            new AlertDialog.Builder(HistoryActivity.this)
                                    .setTitle("Thống kê: " + choice)
                                    .setMessage(msg.toString())
                                    .setPositiveButton("OK", null)
                                    .show();
                        } else {
                            msg.append("Danh sách học sinh vượt ngưỡng hôm nay:\n\n");
                            for (StudentAlert a : alerts) {
                                msg.append(String.format("%s — %d lần (confidence>0.6)\n", a.entry.name != null ? a.entry.name : a.entry.id, a.count));
                            }
                            new AlertDialog.Builder(HistoryActivity.this)
                                    .setTitle("Thống kê: " + choice)
                                    .setMessage(msg.toString())
                                    .setPositiveButton("Gửi cảnh báo", (d2, w2) -> showAlertEmailsDialog(alerts))
                                    .setNegativeButton("Đóng", null)
                                    .show();
                        }
                    } else {
                        new AlertDialog.Builder(HistoryActivity.this)
                                .setTitle("Thống kê: " + choice)
                                .setMessage("Chức năng thống kê tạm thời chưa triển khai chi tiết. (Dự kiến: tổng các nhãn theo khoảng thời gian)")
                                .setPositiveButton("OK", null)
                                .show();
                    }
                })
                .show();
    }

    // Helper: represent a student that should be alerted
    private static class StudentAlert {
        final StudentsRepository.StudentEntry entry;
        final int count;
        StudentAlert(StudentsRepository.StudentEntry e, int c) { entry = e; count = c; }
    }

    // Compute list of students who had >=10 'sad' events today with confidence > 0.6
    private List<StudentAlert> computeDailySadAlerts() {
        List<StudentAlert> out = new ArrayList<>();
        if (historyManager == null) return out;
        if (studentsRepo == null) studentsRepo = new StudentsRepository(this);
        studentsRepo.reload();

        File base = historyManager.getBaseDir();
        if (base == null || !base.exists()) return out;

        String todayPrefix = new java.text.SimpleDateFormat("yyyyMMdd").format(new java.util.Date());

        // map studentId -> count
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();

        // scan top-level and subfolder CSVs
        File topCsv = new File(base, "events.csv");
        accumulateSadCountsFromCsv(topCsv, null, todayPrefix, counts);
        File[] subdirs = base.listFiles(File::isDirectory);
        if (subdirs != null) {
            for (File sd : subdirs) {
                File csv = new File(sd, "events.csv");
                accumulateSadCountsFromCsv(csv, sd.getName(), todayPrefix, counts);
            }
        }

        // Build alerts list for those meeting threshold
        for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() >= 10) {
                String sid = e.getKey();
                StudentsRepository.StudentEntry se = studentsRepo.getById(sid);
                if (se == null) se = findStudentBySanitizedFolder(sid);
                if (se != null) out.add(new StudentAlert(se, e.getValue()));
            }
        }
        return out;
    }

    // Accumulate sad counts for events in csv that belong to today (timestamp prefix)
    private void accumulateSadCountsFromCsv(File csv, String folderName, String todayPrefix, java.util.Map<String, Integer> counts) {
        if (csv == null || !csv.exists()) return;
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csv))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",", 6);
                if (parts.length >= 6) {
                    String ts = parts[0];
                    if (!ts.startsWith(todayPrefix)) continue; // not today's event
                    String sid = parts[1];
                    if (sid == null || sid.isEmpty() || "unassigned".equals(sid)) {
                        if (folderName != null && !folderName.isEmpty()) sid = folderName;
                    }
                    String label = parts[3];
                    float conf = 0f;
                    try { conf = Float.parseFloat(parts[4]); } catch (Exception ignored) {}
                    if (label != null && label.equalsIgnoreCase("sad") && conf > 0.6f) {
                        String key = (sid != null && !sid.isEmpty()) ? sid : "__unknown__";
                        counts.put(key, counts.getOrDefault(key, 0) + 1);
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    // Show dialog listing alerts and offer to send emails (one-by-one via email client)
    private void showAlertEmailsDialog(List<StudentAlert> alerts) {
        if (alerts == null || alerts.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (StudentAlert a : alerts) {
            sb.append(String.format("%s — %d lần\n", a.entry.name != null ? a.entry.name : a.entry.id, a.count));
        }
        new AlertDialog.Builder(this)
                .setTitle("Gửi cảnh báo phụ huynh")
                .setMessage(sb.toString())
                .setPositiveButton("Gửi từng mail", (d, w) -> {
                    for (StudentAlert a : alerts) {
                        if (a.entry.email != null && !a.entry.email.isEmpty()) {
                            sendEmailToParent(a.entry, a.count);
                        } else {
                            // show simple notice if missing email
                            new AlertDialog.Builder(HistoryActivity.this)
                                    .setTitle("Thiếu email")
                                    .setMessage("Không có email phụ huynh cho " + (a.entry.name != null ? a.entry.name : a.entry.id))
                                    .setPositiveButton("OK", null)
                                    .show();
                        }
                    }
                })
                .setNegativeButton("Huỷ", null)
                .show();
    }

    private void sendEmailToParent(StudentsRepository.StudentEntry s, int count) {
        if (s == null || s.email == null || s.email.isEmpty()) return;
        String subject = "Cảnh báo: Thống kê cảm xúc hôm nay cho " + (s.name != null ? s.name : s.id);
        String body = String.format("Kính gửi phụ huynh của %s,\n\nHôm nay hệ thống đã ghi nhận %d lần biểu hiện cảm xúc 'buồn' (confidence > 60%%). Vui lòng lưu ý và theo dõi học sinh.\n\nTrân trọng,\nTrường học/Ứng dụng AI3", (s.name != null ? s.name : s.id), count);
        android.net.Uri uri = android.net.Uri.parse("mailto:" + android.net.Uri.encode(s.email) + "?subject=" + android.net.Uri.encode(subject) + "&body=" + android.net.Uri.encode(body));
        Intent it = new Intent(Intent.ACTION_SENDTO, uri);
        try {
            startActivity(Intent.createChooser(it, "Gửi email tới phụ huynh"));
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                    .setTitle("Lỗi gửi mail")
                    .setMessage("Không thể mở ứng dụng email: " + e.getMessage())
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    // helper copied from adapter to extract folder (student folder) from image filename
    private String deriveStudentNameFromImage(String imageFileName) {
        if (imageFileName == null) return null;
        String normalized = imageFileName.replace('\\', '/');
        String[] parts = normalized.split("/");
        if (parts.length >= 2) return parts[0];
        return null;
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
