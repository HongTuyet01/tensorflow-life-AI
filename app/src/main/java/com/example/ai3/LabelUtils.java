package com.example.ai3;

import android.content.Context;
import java.util.Locale;

public final class LabelUtils {

    private LabelUtils() {}

    public static int resourceIdForLabel(String label) {
        if (label == null) return 0;
        String l = label.trim().toLowerCase(Locale.US);
        switch (l) {
            case "surprise": return R.string.label_surprise;
            case "sad": return R.string.label_sad;
            case "neutral": return R.string.label_neutral;
            case "happy": return R.string.label_happy;
            case "fear": return R.string.label_fear;
            case "disgust": return R.string.label_disgust;
            case "angry": return R.string.label_angry;
            default: return 0;
        }
    }

    public static String translateLabel(Context ctx, String label) {
        int id = resourceIdForLabel(label);
        if (id != 0 && ctx != null) return ctx.getString(id);
        return label != null ? label : "";
    }
}
