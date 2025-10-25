package com.example.ai3;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.SearchView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class StudentsActivity extends AppCompatActivity {
    private static final String PREFS = "app_prefs";
    private static final String KEY_STUDENTS = "students_list";

    private StudentsAdapter adapter;
    private Student pendingStudent;
    private ActivityResultLauncher<Intent> captureLauncher; // new

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_students);
        setTitle(getString(R.string.title_students));

        // register activity result launcher before it may be used
        captureLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result != null && result.getResultCode() == RESULT_OK) {
                if (pendingStudent != null) {
                    adapter.addStudent(pendingStudent);
                    saveStudents(adapter.getAll());
                    pendingStudent = null;
                }
            }
        });

        // Toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            }
        }

        // RecyclerView
        RecyclerView rv = findViewById(R.id.recyclerStudents);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new StudentsAdapter();
        rv.setAdapter(adapter);

        // SearchView - hook up filtering
        SearchView searchView = findViewById(R.id.searchStudent);
        if (searchView != null) {
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    adapter.filter(query);
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    adapter.filter(newText);
                    return true;
                }
            });
        }

        adapter.setOnItemClickListener(student -> {
            Intent it = new Intent(StudentsActivity.this, StudentDetailActivity.class);
            it.putExtra("student_name", student.name);
            it.putExtra("student_phone", student.phone);
            it.putExtra("student_email", student.email);
            it.putExtra("student_id", student.id);
            startActivity(it);
        });

        // load students
        adapter.setStudents(loadStudents());

        // FAB - add student
        FloatingActionButton fab = findViewById(R.id.fabAddStudent);
        fab.setOnClickListener(v -> showAddDialog());
    }

    private List<Student> loadStudents() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String json = sp.getString(KEY_STUDENTS, null);
        List<Student> out = new ArrayList<>();
        if (json != null) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); ++i) {
                    JSONObject o = arr.getJSONObject(i);
                    String name = o.optString("name");
                    String phone = o.optString("phone");
                    String id = o.optString("id");
                    String email = o.optString("email");
                    out.add(new Student(name, phone, id, email));
                }
            } catch (Exception ignored) {}
        }
        return out;
    }

    private void saveStudents(List<Student> students) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONArray arr = new JSONArray();
        for (Student s : students) {
            JSONObject o = new JSONObject();
            try {
                o.put("name", s.name);
                o.put("phone", s.phone);
                o.put("id", s.id);
                o.put("email", s.email);
            } catch (Exception ignored) {}
            arr.put(o);
        }
        sp.edit().putString(KEY_STUDENTS, arr.toString()).apply();

        // notify other components (e.g., MainActivity) that students list changed
        try {
            Intent update = new Intent("com.example.ai3.ACTION_STUDENTS_UPDATED");
            sendBroadcast(update);
        } catch (Exception ignored) {}
    }

    private void showAddDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_student, null);
        EditText etName = dialogView.findViewById(R.id.etStudentName);
        EditText etPhone = dialogView.findViewById(R.id.etStudentPhone);
        EditText etEmail = dialogView.findViewById(R.id.etStudentEmail);
        EditText etId = dialogView.findViewById(R.id.etStudentId);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Thêm học sinh")
                .setView(dialogView)
                .setPositiveButton("Tiếp tục", (d, which) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    String email = etEmail.getText().toString().trim();
                    String id = etId.getText().toString().trim();
                    if (!name.isEmpty()) {
                        // If no ID provided, generate a sanitized id from the name to use as stable folder/id
                        if (id == null || id.isEmpty()) {
                            id = name.replaceAll("[^a-zA-Z0-9._-]", "_");
                        }
                        pendingStudent = new Student(name, phone, id, email);
                        // start capture activity to collect face images; StudentCaptureActivity saves images under name
                        Intent it = new Intent(StudentsActivity.this, StudentCaptureActivity.class);
                        it.putExtra("student_name", name);
                        captureLauncher.launch(it);
                    }
                })
                .setNegativeButton("Huỷ", null)
                .show();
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
