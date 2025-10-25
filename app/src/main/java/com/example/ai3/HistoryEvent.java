package com.example.ai3;

public class HistoryEvent {
    public final String timestamp;
    public final int faceId;
    public final String label;
    public final float confidence;
    public final String imageFileName;
    // optional student id (may be "unassigned") and resolved student name
    public final String studentId;
    public String studentName;

    public HistoryEvent(String timestamp, String studentId, int faceId, String label, float confidence, String imageFileName) {
        this.timestamp = timestamp;
        this.faceId = faceId;
        this.label = label;
        this.confidence = confidence;
        this.imageFileName = imageFileName;
        this.studentId = studentId;
        this.studentName = null;
    }
}
