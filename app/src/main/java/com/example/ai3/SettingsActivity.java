package com.example.ai3;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.switchmaterial.SwitchMaterial;

public class SettingsActivity extends AppCompatActivity {
    private static final String PREFS = "app_prefs";
    private static final String KEY_AUTO_CAPTURE = "auto_capture";
    private static final String KEY_ENABLE_ALERTS = "enable_alerts";

    private SwitchMaterial switchAuto;
    private SwitchMaterial switchAlerts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setTitle(getString(R.string.title_settings));

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        switchAuto = findViewById(R.id.switchAutoCapture);
        switchAlerts = findViewById(R.id.switchEnableAlerts);

        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean auto = sp.getBoolean(KEY_AUTO_CAPTURE, false);
        boolean alerts = sp.getBoolean(KEY_ENABLE_ALERTS, true);
        switchAuto.setChecked(auto);
        switchAlerts.setChecked(alerts);

        switchAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            sp.edit().putBoolean(KEY_AUTO_CAPTURE, isChecked).apply();
        });
        switchAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            sp.edit().putBoolean(KEY_ENABLE_ALERTS, isChecked).apply();
        });

        // Open Admin profile screen
        findViewById(R.id.btnOpenAdmin).setOnClickListener(v -> {
            Intent it = new Intent(SettingsActivity.this, AdminProfileActivity.class);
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
