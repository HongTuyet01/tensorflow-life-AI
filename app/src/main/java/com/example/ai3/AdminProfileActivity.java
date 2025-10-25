package com.example.ai3;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.textfield.TextInputEditText;

public class AdminProfileActivity extends AppCompatActivity {
    private static final String PREFS = "app_prefs";
    private static final String KEY_ADMIN_NAME = "admin_name";
    private static final String KEY_ADMIN_PHONE = "admin_phone";
    private static final String KEY_ADMIN_EMAIL = "admin_email";

    private TextInputEditText etName;
    private TextInputEditText etPhone;
    private TextInputEditText etEmail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_profile);

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        etName = findViewById(R.id.etAdminName);
        etPhone = findViewById(R.id.etAdminPhone);
        etEmail = findViewById(R.id.etAdminEmail);
        Button btnSave = findViewById(R.id.btnSaveAdmin);

        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        etName.setText(sp.getString(KEY_ADMIN_NAME, ""));
        etPhone.setText(sp.getString(KEY_ADMIN_PHONE, ""));
        etEmail.setText(sp.getString(KEY_ADMIN_EMAIL, ""));

        btnSave.setOnClickListener(v -> {
            sp.edit()
                    .putString(KEY_ADMIN_NAME, etName.getText() != null ? etName.getText().toString().trim() : "")
                    .putString(KEY_ADMIN_PHONE, etPhone.getText() != null ? etPhone.getText().toString().trim() : "")
                    .putString(KEY_ADMIN_EMAIL, etEmail.getText() != null ? etEmail.getText().toString().trim() : "")
                    .apply();
            finish();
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

