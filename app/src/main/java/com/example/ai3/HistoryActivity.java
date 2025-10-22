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

public class HistoryActivity extends AppCompatActivity {
    private HistoryAdapter adapter;
    private HistoryManager historyManager;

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

        loadEvents();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadEvents();
    }

    private void loadEvents() {
        List<HistoryEvent> list = new ArrayList<>();
        File base = historyManager.getBaseDir();
        File csv = new File(base, "events.csv");
        if (csv.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(csv))) {
                String line;
                while ((line = br.readLine()) != null) {
                    // format: ts,faceId,label,confidence,imgName
                    String[] parts = line.split(",", 5);
                    if (parts.length >= 5) {
                        String ts = parts[0];
                        int fid = Integer.parseInt(parts[1]);
                        String label = parts[2];
                        float conf = 0f;
                        try { conf = Float.parseFloat(parts[3]); } catch (Exception ignored) {}
                        String img = parts[4];
                        list.add(new HistoryEvent(ts, fid, label, conf, img));
                    }
                }
            } catch (Exception ignored) {}
        }
        adapter.setEvents(list);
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
