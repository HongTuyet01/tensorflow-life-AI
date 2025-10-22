package com.example.ai3;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
    private final File baseDir;

    public HistoryAdapter(File baseDir) {
        this.baseDir = baseDir;
    }

    public void setEvents(List<HistoryEvent> items) {
        events.clear();
        if (items != null) events.addAll(items);
        notifyDataSetChanged();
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
        // show localized label for UI while keeping stored label in English
        holder.tvLabel.setText(LabelUtils.translateLabel(holder.itemView.getContext(), e.label));
        holder.tvConfidence.setText(String.format(Locale.US, "%.2f", e.confidence));
        // load image if exists
        if (e.imageFileName != null && !e.imageFileName.isEmpty() && baseDir != null) {
            File img = new File(baseDir, e.imageFileName);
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
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView img;
        TextView tvTimestamp;
        TextView tvLabel;
        TextView tvConfidence;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            img = itemView.findViewById(R.id.imgSnapshot);
            tvTimestamp = itemView.findViewById(R.id.tvTimestamp);
            tvLabel = itemView.findViewById(R.id.tvLabel);
            tvConfidence = itemView.findViewById(R.id.tvConfidence);
        }
    }
}
