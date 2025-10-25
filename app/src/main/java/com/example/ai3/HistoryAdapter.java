package com.example.ai3;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {
    private final List<HistoryEvent> events = new ArrayList<>();
    private final List<HistoryEvent> allEvents = new ArrayList<>();
    private final File baseDir;
    private OnItemActionListener listener;

    public interface OnItemActionListener {
        void onDetailsClicked(HistoryEvent event);
    }

    public void setOnItemActionListener(OnItemActionListener l) {
        this.listener = l;
    }

    public HistoryAdapter(File baseDir) {
        this.baseDir = baseDir;
    }

    public void setEvents(List<HistoryEvent> items) {
        events.clear();
        allEvents.clear();
        if (items != null) {
            events.addAll(items);
            allEvents.addAll(items);
        }
        notifyDataSetChanged();
    }

    // simple filter by student name (case-insensitive substring)
    public void filterByStudentName(String q) {
        events.clear();
        if (q == null || q.trim().isEmpty()) {
            events.addAll(allEvents);
        } else {
            String qq = q.toLowerCase(Locale.ROOT);
            for (HistoryEvent e : allEvents) {
                // prefer resolved studentName field; fallback to deriving from image filename
                String studentName = (e.studentName != null) ? e.studentName : deriveStudentNameFromImage(e.imageFileName);
                if (studentName != null && studentName.toLowerCase(Locale.ROOT).contains(qq)) {
                    events.add(e);
                }
            }
        }
        notifyDataSetChanged();
    }

    private String deriveStudentNameFromImage(String imageFileName) {
        if (imageFileName == null) return null;
        // normalize separators so splitting works on both Windows and Unix-style paths
        String normalized = imageFileName.replace('\\', '/');
        String[] parts = normalized.split("/");
        if (parts.length >= 2) return parts[0];
        return null;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.history_item, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        HistoryEvent e = events.get(position);
        holder.tvTimestamp.setText(e.timestamp);
        holder.tvLabel.setText(LabelUtils.translateLabel(holder.itemView.getContext(), e.label));
        holder.tvConfidence.setText(String.format(Locale.US, "%.2f", e.confidence));

        // try to set student name if available: HistoryEvent doesn't have student id/name stored in this class
        // If events.csv format included student id as second field previously, adapter's load should be updated.
        // Here we display fallback 'Người lạ' when not known.
        holder.tvStudentName.setText(e.studentName != null ? e.studentName : "Người lạ");

        // load image if exists
        if (e.imageFileName != null && !e.imageFileName.isEmpty() && baseDir != null) {
            File img = new File(baseDir, e.imageFileName);
            if (!img.exists()) {
                // try event under student id folder
                if (e.studentId != null && !e.studentId.isEmpty()) {
                    img = new File(new File(baseDir, e.studentId), e.imageFileName);
                }
            }
            if (img.exists()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 2;
                Bitmap bmp = BitmapFactory.decodeFile(img.getAbsolutePath(), opts);
                holder.img.setImageBitmap(bmp);
            } else {
                holder.img.setImageDrawable(null);
            }
        } else {
            holder.img.setImageDrawable(null);
        }

        holder.btnDetails.setOnClickListener(v -> {
            if (listener != null) listener.onDetailsClicked(e);
        });
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView img;
        TextView tvStudentName;
        TextView tvTimestamp;
        TextView tvLabel;
        TextView tvConfidence;
        Button btnDetails;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            img = itemView.findViewById(R.id.imgSnapshot);
            tvStudentName = itemView.findViewById(R.id.tvStudentName);
            tvTimestamp = itemView.findViewById(R.id.tvTimestamp);
            tvLabel = itemView.findViewById(R.id.tvLabel);
            tvConfidence = itemView.findViewById(R.id.tvConfidence);
            btnDetails = itemView.findViewById(R.id.btnDetails);
        }
    }
}
