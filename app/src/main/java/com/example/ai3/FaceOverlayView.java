package com.example.ai3;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class FaceOverlayView extends View {

    private final Paint boxPaint = new Paint();
    private final Paint textPaint = new Paint();

    private final List<FaceResult> faces = new ArrayList<>();

    public FaceOverlayView(Context context) {
        super(context);
        init();
    }

    public FaceOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        boxPaint.setColor(0x55FF0000); // semi-transparent red
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(6f);

        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(36f);
        textPaint.setAntiAlias(true);
    }

    public void setFaces(List<FaceResult> newFaces) {
        synchronized (faces) {
            faces.clear();
            if (newFaces != null) faces.addAll(newFaces);
        }
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        synchronized (faces) {
            for (FaceResult f : faces) {
                RectF r = f.box;
                canvas.drawRect(r, boxPaint);
                // translate label for UI display (preserve original label in data/storage)
                String translated = LabelUtils.translateLabel(getContext(), f.label);
                String emotionText = translated + String.format(" (%.2f)", f.confidence);
                String name = (f.displayName != null) ? f.displayName : "Người lạ";
                String label = name + " — " + emotionText;
                canvas.drawText(label, r.left, Math.max(r.top - 8f, 24f), textPaint);
            }
        }
    }

    public static class FaceResult {
        public final RectF box;
        public final String label; // emotion label
        public final float confidence;
        public final int id;
        public final String displayName; // student name or null
        public final String studentId; // optional student id
        public final float matchScore; // average MSE score (lower is better)

        public FaceResult(RectF box, String label, float confidence, int id) {
            this(box, label, confidence, id, null, null, Float.MAX_VALUE);
        }

        public FaceResult(RectF box, String label, float confidence, int id, String displayName, String studentId, float matchScore) {
            this.box = box;
            this.label = label;
            this.confidence = confidence;
            this.id = id;
            this.displayName = displayName;
            this.studentId = studentId;
            this.matchScore = matchScore;
        }
    }
}
