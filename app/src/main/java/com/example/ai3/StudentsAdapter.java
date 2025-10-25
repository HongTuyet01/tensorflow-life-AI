package com.example.ai3;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class StudentsAdapter extends RecyclerView.Adapter<StudentsAdapter.ViewHolder> {
    // students -> currently displayed (filtered), allStudents -> master list
    private final List<Student> students = new ArrayList<>();
    private final List<Student> allStudents = new ArrayList<>();
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(Student student);
    }

    public void setOnItemClickListener(OnItemClickListener l) { this.listener = l; }

    public void setStudents(List<Student> items) {
        students.clear();
        allStudents.clear();
        if (items != null) {
            students.addAll(items);
            allStudents.addAll(items);
        }
        notifyDataSetChanged();
    }

    public void addStudent(Student s) {
        allStudents.add(s);
        students.add(s);
        notifyItemInserted(students.size() - 1);
    }

    // expose current list
    public List<Student> getAll() {
        return new ArrayList<>(allStudents);
    }

    // filter by query (name, phone, id, email)
    public void filter(String q) {
        if (q == null) q = "";
        String ql = q.trim().toLowerCase();
        students.clear();
        if (ql.isEmpty()) {
            students.addAll(allStudents);
        } else {
            for (Student s : allStudents) {
                if ((s.name != null && s.name.toLowerCase().contains(ql)) ||
                        (s.phone != null && s.phone.toLowerCase().contains(ql)) ||
                        (s.id != null && s.id.toLowerCase().contains(ql)) ||
                        (s.email != null && s.email.toLowerCase().contains(ql))) {
                    students.add(s);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.student_item, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Student s = students.get(position);
        holder.tvName.setText(s.name);
        StringBuilder meta = new StringBuilder();
        if (s.phone != null && !s.phone.isEmpty()) meta.append(s.phone);
        if (s.id != null && !s.id.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(s.id);
        }
        if (s.email != null && !s.email.isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(s.email);
        }
        holder.tvMeta.setText(meta.toString());
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(s);
        });
    }

    @Override
    public int getItemCount() {
        return students.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName;
        TextView tvMeta;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvStudentName);
            tvMeta = itemView.findViewById(R.id.tvStudentMeta);
        }
    }
}
