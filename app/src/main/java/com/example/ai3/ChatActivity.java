package com.example.ai3;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Locale;

public class ChatActivity extends AppCompatActivity {
    private ChatAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        RecyclerView rv = findViewById(R.id.rvChat);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChatAdapter();
        rv.setAdapter(adapter);

        EditText et = findViewById(R.id.etMessage);
        Button btn = findViewById(R.id.btnSend);

        // welcome message
        adapter.addMessage(new Message("Xin chào! Tôi có thể trợ giúp hướng dẫn sử dụng ứng dụng. Bạn muốn biết gì?", false));

        btn.setOnClickListener(v -> {
            String q = et.getText() != null ? et.getText().toString().trim() : "";
            if (q.isEmpty()) return;
            adapter.addMessage(new Message(q, true));
            String resp = generateReply(q);
            adapter.addMessage(new Message(resp, false));
            et.setText("");
            rv.scrollToPosition(adapter.getItemCount()-1);
        });

        // also send when pressing IME action send
        et.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                btn.performClick();
                return true;
            }
            return false;
        });
    }

    private String generateReply(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        if (s.contains("thêm") || s.contains("học sinh") || s.contains("mẫu")) {
            return "Để thêm học sinh: vào Students -> Thêm học sinh, nhập thông tin và chụp mẫu mặt. Xem phần 'Thêm học sinh và thu mẫu mặt' trong hướng dẫn.";
        }
        if (s.contains("camera") || s.contains("quay") || s.contains("trước")) {
            return "Để bật camera: từ màn chính bấm nút Camera. Nếu muốn camera trước, chọn icon camera để chuyển camera (nếu thiết bị hỗ trợ).";
        }
        if (s.contains("lịch sử") || s.contains("history")) {
            return "Vào mục History để xem các sự kiện đã lưu; hoặc vào Student Detail để xem lịch sử của từng học sinh.";
        }
        if (s.contains("cảnh báo") || s.contains("alerts") || s.contains("sms") || s.contains("email")) {
            return "Tại Alerts, bấm 'Thống kê & Gửi cảnh báo' để gửi SMS/Email cho phụ huynh khi tỷ lệ buồn vượt ngưỡng. Hệ thống sẽ mở ứng dụng SMS/Email để soạn tin.";
        }
        if (s.contains("label") || s.contains("nhãn") || s.contains("tiếng anh") || s.contains("dịch")) {
            return "Mô hình giữ labels bằng tiếng Anh (vd: sad, happy). Ứng dụng sẽ hiển thị phiên bản tiếng Việt cho người dùng trong UI.";
        }
        // fallback
        return "Mình chưa hiểu rõ. Bạn có thể hỏi: 'Thêm học sinh', 'Camera trước', 'Xem lịch sử', 'Gửi cảnh báo' hoặc 'labels'.";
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

