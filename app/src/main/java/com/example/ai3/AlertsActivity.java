package com.example.ai3;

import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

public class AlertsActivity extends AppCompatActivity {
    private HistoryAdapter adapter;
    private HistoryManager historyManager;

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

        loadAlerts();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAlerts();
    }

    private void loadAlerts() {
        List<HistoryEvent> list = new ArrayList<>();
        File base = historyManager.getBaseDir();
        File csv = new File(base, "events.csv");
        if (csv.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split(",", 5);
                    if (parts.length >= 5) {
                        String ts = parts[0];
                        int fid = Integer.parseInt(parts[1]);
                        String label = parts[2];
                        float conf = 0f;
                        try { conf = Float.parseFloat(parts[3]); } catch (Exception ignored) {}
                        String img = parts[4];
                        if (isNegativeEmotion(label)) {
                            list.add(new HistoryEvent(ts, fid, label, conf, img));
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        adapter.setEvents(list);
    }

    private boolean isNegativeEmotion(String label) {
        if (label == null) return false;
        String l = label.toLowerCase();
        return l.contains("sad") || l.contains("fear") || l.contains("disgust") || l.contains("angry");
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
