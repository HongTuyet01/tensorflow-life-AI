package com.example.ai3;

public class HistoryEvent {
    public final String timestamp;
    public final int faceId;
    public final String label;
    public final float confidence;
    public final String imageFileName;

    public HistoryEvent(String timestamp, int faceId, String label, float confidence, String imageFileName) {
        this.timestamp = timestamp;
        this.faceId = faceId;
        this.label = label;
        this.confidence = confidence;
        this.imageFileName = imageFileName;
    }
}

