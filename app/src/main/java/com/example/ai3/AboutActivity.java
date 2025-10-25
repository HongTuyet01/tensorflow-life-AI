package com.example.ai3;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class AboutActivity extends AppCompatActivity {
    private GuideAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        setTitle(getString(R.string.title_about));

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        RecyclerView rv = findViewById(R.id.rvGuides);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GuideAdapter();
        rv.setAdapter(adapter);

        TextView tvDetail = findViewById(R.id.tvGuideDetail);

        // prepare guide items
        List<GuideItem> guides = new ArrayList<>();
        guides.add(new GuideItem("Thêm học sinh và thu mẫu mặt",
                "Vào mục Students -> Thêm học sinh, nhập tên, số điện thoại, email và mã học sinh. Sau đó chụp mẫu mặt để hệ thống lưu ảnh mẫu cho việc nhận diện."));
        guides.add(new GuideItem("Sử dụng camera / Quay video",
                "Từ màn chính, bật camera để hệ thống nhận diện cảm xúc theo thời gian thực. Chọn camera trước để chụp mặt học sinh (nếu thiết bị hỗ trợ)."));
        guides.add(new GuideItem("Xem lịch sử cảm xúc",
                "Vào mục History hoặc Student Detail để xem các lần nhận diện đã lưu, bao gồm ảnh chụp, nhãn cảm xúc và độ tin cậy."));
        guides.add(new GuideItem("Cấu hình cảnh báo",
                "Vào mục Alerts để xem các sự kiện cảm xúc tiêu cực. Dùng nút 'Thống kê & Gửi cảnh báo' để gửi SMS/Email cho phụ huynh khi tỷ lệ buồn vượt ngưỡng."));
        guides.add(new GuideItem("Cài đặt và tuỳ chọn",
                "Vào Settings để bật/tắt auto-capture, thông báo, và quản lý tài khoản giáo viên (Admin)."));
        guides.add(new GuideItem("Nhãn (labels) và hiển thị",
                "Model lưu labels bằng tiếng Anh (ví dụ: sad, happy). Ứng dụng sẽ hiển thị nhãn đã được dịch sang tiếng Việt trong UI để người dùng dễ hiểu."));

        adapter.setItems(guides);

        adapter.setOnItemClickListener(item -> {
            tvDetail.setText(item.content);
        });

        findViewById(R.id.fabChatBot).setOnClickListener(v -> {
            Intent it = new Intent(AboutActivity.this, ChatActivity.class);
            startActivity(it);
        });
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
