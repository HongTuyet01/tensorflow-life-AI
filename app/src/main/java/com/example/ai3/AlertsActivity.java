package com.example.ai3;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AlertsActivity extends AppCompatActivity {
    private HistoryAdapter adapter;
    private HistoryManager historyManager;
    private StudentsRepository studentsRepo;

    private static final double SAD_THRESHOLD = 0.30; // 30%
    private static final int SAD_COUNT_THRESHOLD = 5; // NEW: if a student has >= 5 sad images -> alert teacher
    private static final String PREFS = "app_prefs";
    private static final String KEY_ADMIN_EMAIL = "admin_email";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alerts);
        setTitle(getString(R.string.title_alerts));

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        RecyclerView rv = findViewById(R.id.recyclerAlerts);
        rv.setLayoutManager(new LinearLayoutManager(this));

        historyManager = new HistoryManager(this);
        adapter = new HistoryAdapter(historyManager.getBaseDir());
        rv.setAdapter(adapter);

        studentsRepo = new StudentsRepository(this);

        findViewById(R.id.fabSendAlerts).setOnClickListener(v -> runAlertsCheckAndSend());

        loadAlerts();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAlerts();
        if (studentsRepo != null) studentsRepo.reload();
    }

    private void loadAlerts() {
        List<HistoryEvent> list = new ArrayList<>();
        File base = historyManager.getBaseDir();
        File csv = new File(base, "events.csv");
        if (csv.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
                String line;
                while ((line = br.readLine()) != null) {
                    // support new format: ts,studentId,faceId,label,confidence,imgName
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
                        if (isNegativeEmotion(label)) {
                            HistoryEvent he = new HistoryEvent(ts, sid, fid, label, conf, img);
                            // resolve student name if possible
                            if (sid != null && !sid.isEmpty() && !sid.equals("unassigned")) {
                                StudentsRepository.StudentEntry se = studentsRepo.getById(sid);
                                if (se != null) he.studentName = se.name;
                            }
                            list.add(he);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        adapter.setEvents(list);
    }

    private boolean isNegativeEmotion(String label) {
        if (label == null) return false;
        String l = label.toLowerCase(Locale.ROOT);
        return l.contains("sad") || l.contains("fear") || l.contains("disgust") || l.contains("angry");
    }

    private void runAlertsCheckAndSend() {
        // compute per-student counts and sad counts
        File base = historyManager.getBaseDir();
        File csv = new File(base, "events.csv");
        if (!csv.exists()) {
            Toast.makeText(this, "Không có dữ liệu lịch sử.", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Integer> totalCounts = new HashMap<>();
        Map<String, Integer> sadCounts = new HashMap<>();

        try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",", 6);
                if (parts.length >= 6) {
                    String sid = parts[1];
                    String label = parts[3];
                    if (sid == null || sid.isEmpty() || sid.equals("unassigned")) continue;
                    totalCounts.put(sid, totalCounts.getOrDefault(sid, 0) + 1);
                    if (label != null && label.toLowerCase(Locale.ROOT).contains("sad")) {
                        sadCounts.put(sid, sadCounts.getOrDefault(sid, 0) + 1);
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Đọc dữ liệu thất bại: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        // collect students to alert parents (pct) and to alert teacher (count >= SAD_COUNT_THRESHOLD)
        List<AlertCandidate> candidates = new ArrayList<>();
        List<AlertCandidate> teacherCandidates = new ArrayList<>();
        for (Map.Entry<String, Integer> e : totalCounts.entrySet()) {
            String sid = e.getKey();
            int total = e.getValue();
            int sad = sadCounts.getOrDefault(sid, 0);
            double pct = (total > 0) ? ((double) sad / (double) total) : 0.0;
            StudentsRepository.StudentEntry se = studentsRepo.getById(sid);
            String name = (se != null) ? se.name : sid;
            String phone = (se != null) ? se.phone : "";
            String email = (se != null) ? se.email : "";
            if (pct >= SAD_THRESHOLD) {
                candidates.add(new AlertCandidate(sid, name, phone, email, pct, sad, total));
            }
            if (sad >= SAD_COUNT_THRESHOLD) {
                teacherCandidates.add(new AlertCandidate(sid, name, phone, email, pct, sad, total));
            }
        }

        if (candidates.isEmpty()) {
            Toast.makeText(this, "Không có học sinh vượt ngưỡng để gửi cảnh báo đến phụ huynh.", Toast.LENGTH_SHORT).show();
        } else {
            // build summary message and show confirmation dialog with options to send SMS or Email to parents
            StringBuilder summary = new StringBuilder();
            for (AlertCandidate c : candidates) {
                summary.append(String.format(Locale.getDefault(), "%s: %.0f%% (%d/%d)\n", c.name, c.pct * 100.0, c.sadCount, c.totalCount));
            }

            new AlertDialog.Builder(this)
                    .setTitle("Học sinh cần cảnh báo (phụ huynh)")
                    .setMessage(summary.toString())
                    .setPositiveButton("Gửi SMS", (dlg, which) -> sendSmsToParents(candidates))
                    .setNeutralButton("Gửi Email", (dlg, which) -> sendEmailToParents(candidates))
                    .setNegativeButton("Huỷ", null)
                    .show();
        }

        // If there are teacher candidates (sad count >= threshold), offer to send email to teacher
        if (!teacherCandidates.isEmpty()) {
            StringBuilder tmsg = new StringBuilder();
            for (AlertCandidate c : teacherCandidates) {
                tmsg.append(String.format(Locale.getDefault(), "%s: %d ảnh buồn\n", c.name, c.sadCount));
            }
            new AlertDialog.Builder(this)
                    .setTitle("Gửi cảnh báo đến giáo viên")
                    .setMessage("Những học sinh có >= " + SAD_COUNT_THRESHOLD + " ảnh buồn:\n\n" + tmsg.toString())
                    .setPositiveButton("Gửi email cho giáo viên", (dlg, which) -> sendEmailToTeacher(teacherCandidates))
                    .setNegativeButton("Huỷ", null)
                    .show();
        }
    }

    private void sendSmsToParents(List<AlertCandidate> candidates) {
        // collect phone numbers
        List<String> phones = new ArrayList<>();
        for (AlertCandidate c : candidates) {
            if (c.phone != null && !c.phone.trim().isEmpty()) phones.add(c.phone.trim());
        }
        if (phones.isEmpty()) {
            Toast.makeText(this, "Không tìm thấy số điện thoại phụ huynh.", Toast.LENGTH_SHORT).show();
            return;
        }

        String joined = String.join(";", phones); // smsto: supports semicolon-separated on many devices
        String body = buildAlertMessageBody(candidates);

        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("smsto:" + Uri.encode(joined)));
        intent.putExtra("sms_body", body);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this, "Không tìm thấy ứng dụng SMS để gửi.", Toast.LENGTH_SHORT).show();
        }
    }

    private void sendEmailToParents(List<AlertCandidate> candidates) {
        List<String> emails = new ArrayList<>();
        for (AlertCandidate c : candidates) {
            if (c.email != null && !c.email.trim().isEmpty()) emails.add(c.email.trim());
        }
        if (emails.isEmpty()) {
            Toast.makeText(this, "Không tìm thấy email phụ huynh.", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] tos = emails.toArray(new String[0]);
        String subject = "[Thông báo] Tình trạng cảm xúc của học sinh";
        String body = buildAlertMessageBody(candidates);

        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:"));
        intent.putExtra(Intent.EXTRA_EMAIL, tos);
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.putExtra(Intent.EXTRA_TEXT, body);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this, "Không tìm thấy ứng dụng Email để gửi.", Toast.LENGTH_SHORT).show();
        }
    }

    // NEW: send email to teacher (admin) listing students with sadCount >= SAD_COUNT_THRESHOLD
    private void sendEmailToTeacher(List<AlertCandidate> teacherCandidates) {
        // read admin email from SharedPreferences
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String adminEmail = sp.getString(KEY_ADMIN_EMAIL, "");
        if (adminEmail == null || adminEmail.trim().isEmpty()) {
            Toast.makeText(this, "Chưa cấu hình email giáo viên trong Settings.", Toast.LENGTH_SHORT).show();
            return;
        }

        String subject = "[Cảnh báo học sinh] Một số học sinh có nhiều ảnh buồn";
        StringBuilder body = new StringBuilder();
        body.append("Kính gửi giáo viên,\n\nCác học sinh sau đã có >= ").append(SAD_COUNT_THRESHOLD).append(" ảnh buồn:\n\n");
        for (AlertCandidate c : teacherCandidates) {
            body.append(String.format(Locale.getDefault(), "%s - %d ảnh buồn (tổng %d sự kiện)\n", c.name, c.sadCount, c.totalCount));
        }
        body.append("\nXin giáo viên lưu ý và liên hệ phụ huynh nếu cần.\n");

        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:" + Uri.encode(adminEmail)));
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.putExtra(Intent.EXTRA_TEXT, body.toString());
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this, "Không tìm thấy ứng dụng Email để gửi.", Toast.LENGTH_SHORT).show();
        }
    }

    private String buildAlertMessageBody(List<AlertCandidate> candidates) {
        StringBuilder sb = new StringBuilder();
        sb.append("Kính gửi phụ huynh,\n");
        sb.append("Dựa trên phân tích cảm xúc, chúng tôi nhận thấy các mức buồn của học sinh như sau:\n\n");
        for (AlertCandidate c : candidates) {
            sb.append(String.format(Locale.getDefault(), "%s: %.0f%% (%d/%d)\n", c.name, c.pct * 100.0, c.sadCount, c.totalCount));
        }
        sb.append("\nXin quý phụ huynh lưu ý và liên hệ nhà trường nếu cần.");
        return sb.toString();
    }

    static class AlertCandidate {
        final String studentId;
        final String name;
        final String phone;
        final String email;
        final double pct;
        final int sadCount;
        final int totalCount;

        AlertCandidate(String studentId, String name, String phone, String email, double pct, int sadCount, int totalCount) {
            this.studentId = studentId;
            this.name = name;
            this.phone = phone;
            this.email = email;
            this.pct = pct;
            this.sadCount = sadCount;
            this.totalCount = totalCount;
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
