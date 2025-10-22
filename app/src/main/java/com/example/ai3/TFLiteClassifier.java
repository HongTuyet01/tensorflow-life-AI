package com.example.ai3;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.util.Log;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Minimal TFLite classifier utility.
 * - Loads model from assets
 * - Loads labels from assets
 * - Runs inference on a Bitmap and returns top-K results
 */
public class TFLiteClassifier {
    private static final String TAG = "TFLiteClassifier";

    private Interpreter interpreter;
    private List<String> labels;
    private int inputWidth;
    private int inputHeight;
    private int inputChannels;
    private DataType inputDataType;

    // quant params (if any)
    private float inputScale = 0f;
    private int inputZeroPoint = 0;
    private DataType outputDataType;
    private float outputScale = 0f;
    private int outputZeroPoint = 0;

    public static class Recognition {
        public final String id;
        public final String title;
        public final float confidence;

        public Recognition(String id, String title, float confidence) {
            this.id = id;
            this.title = title;
            this.confidence = confidence;
        }

        @Override
        public String toString() {
            return title + " (" + confidence + ")";
        }
    }

    public TFLiteClassifier(AssetManager assetManager, String modelPath, String labelsPath) throws IOException {
        MappedByteBuffer model = loadModelFile(assetManager, modelPath);
        interpreter = new Interpreter(model);

        // read labels
        labels = loadLabels(assetManager, labelsPath);

        // input details
        int[] inShape = interpreter.getInputTensor(0).shape(); // e.g., [1, height, width, 3]
        inputHeight = inShape[1];
        inputWidth = inShape[2];
        inputChannels = inShape[3];
        inputDataType = interpreter.getInputTensor(0).dataType();

        // attempt to read quant params (if present)
        try {
            // quantizationParams() exists on Tensor; methods may be getScale/getZeroPoint
            // We defensively try both access patterns.
            Object q = interpreter.getInputTensor(0).quantizationParams();
            if (q != null) {
                // try reflection-safe extraction
                try {
                    // common API: getScale(), getZeroPoint()
                    java.lang.reflect.Method mScale = q.getClass().getMethod("getScale");
                    java.lang.reflect.Method mZP = q.getClass().getMethod("getZeroPoint");
                    Object s = mScale.invoke(q);
                    Object z = mZP.invoke(q);
                    if (s instanceof Float) inputScale = (Float) s; else if (s instanceof Double) inputScale = ((Double) s).floatValue();
                    if (z instanceof Integer) inputZeroPoint = (Integer) z; else if (z instanceof Short) inputZeroPoint = ((Short) z).intValue();
                } catch (Exception ex) {
                    // best-effort: ignore if reflection fails
                }
            }
        } catch (Exception ignored) {}

        // output details (log shapes/dtypes/quant params)
        int[] outShape = interpreter.getOutputTensor(0).shape();
        outputDataType = interpreter.getOutputTensor(0).dataType();
        try {
            Object qout = interpreter.getOutputTensor(0).quantizationParams();
            if (qout != null) {
                try {
                    java.lang.reflect.Method mScale = qout.getClass().getMethod("getScale");
                    java.lang.reflect.Method mZP = qout.getClass().getMethod("getZeroPoint");
                    Object s = mScale.invoke(qout);
                    Object z = mZP.invoke(qout);
                    if (s instanceof Float) outputScale = (Float) s; else if (s instanceof Double) outputScale = ((Double) s).floatValue();
                    if (z instanceof Integer) outputZeroPoint = (Integer) z; else if (z instanceof Short) outputZeroPoint = ((Short) z).intValue();
                } catch (Exception ex) {
                    // ignore
                }
            }
        } catch (Exception ignored) {}

        Log.i(TAG, "Model input width=" + inputWidth + " height=" + inputHeight + " channels=" + inputChannels + " dtype=" + inputDataType + " scale=" + inputScale + " zp=" + inputZeroPoint);
        Log.i(TAG, "Model output shape=[" + outShape[0] + "," + (outShape.length>1?outShape[1]:0) + "] dtype=" + outputDataType + " scale=" + outputScale + " zp=" + outputZeroPoint);
    }

    private MappedByteBuffer loadModelFile(AssetManager assetManager, String modelPath) throws IOException {
        AssetFileDescriptor fileDescriptor = assetManager.openFd(modelPath);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();
        long startOffset = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    private List<String> loadLabels(AssetManager assetManager, String labelsPath) throws IOException {
        List<String> out = new ArrayList<>();
        try (InputStream is = assetManager.open(labelsPath);
             BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) out.add(line);
            }
        }
        return out;
    }

    public synchronized List<Recognition> recognize(final Bitmap bitmap, final int topK) {
        if (interpreter == null) return new ArrayList<>();

        Bitmap resized = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true);

        int bytesPerChannel = (inputDataType == DataType.FLOAT32) ? 4 : 1;
        ByteBuffer inputBuffer = ByteBuffer.allocateDirect(bytesPerChannel * inputWidth * inputHeight * inputChannels);
        inputBuffer.order(ByteOrder.nativeOrder());

        // Fill the input buffer
        int[] intValues = new int[inputWidth * inputHeight];
        resized.getPixels(intValues, 0, inputWidth, 0, 0, inputWidth, inputHeight);
        int pixel = 0;
        // use row-major order: y (height) then x (width)
        for (int y = 0; y < inputHeight; ++y) {
            for (int x = 0; x < inputWidth; ++x) {
                final int val = intValues[pixel++];
                // extract RGB
                int r = (val >> 16) & 0xFF;
                int g = (val >> 8) & 0xFF;
                int b = val & 0xFF;

                if (inputDataType == DataType.UINT8) {
                    // assume model expects raw 0..255 bytes
                    inputBuffer.put((byte) r);
                    inputBuffer.put((byte) g);
                    inputBuffer.put((byte) b);
                } else if (inputDataType == DataType.INT8) {
                    // quantize from float normalized [0,1] -> int8 using scale and zeroPoint
                    float rf = r / 255.0f;
                    float gf = g / 255.0f;
                    float bf = b / 255.0f;
                    int rq = Math.round(rf / (inputScale != 0f ? inputScale : 1.0f)) + inputZeroPoint;
                    int gq = Math.round(gf / (inputScale != 0f ? inputScale : 1.0f)) + inputZeroPoint;
                    int bq = Math.round(bf / (inputScale != 0f ? inputScale : 1.0f)) + inputZeroPoint;
                    inputBuffer.put((byte) rq);
                    inputBuffer.put((byte) gq);
                    inputBuffer.put((byte) bq);
                } else { // FLOAT32
                    // normalize to [0,1]
                    inputBuffer.putFloat(r / 255.0f);
                    inputBuffer.putFloat(g / 255.0f);
                    inputBuffer.putFloat(b / 255.0f);
                }
            }
        }
        inputBuffer.rewind();

        // Prepare output according to outputDataType
        float[] flatResultsFloat = null;
        float[][] outputFloat = null;
        byte[][] outputBytes = null;
        int numLabels = labels.size();

        if (outputDataType == DataType.FLOAT32) {
            outputFloat = new float[1][numLabels];
            interpreter.run(inputBuffer, outputFloat);
            flatResultsFloat = outputFloat[0];
        } else if (outputDataType == DataType.UINT8 || outputDataType == DataType.INT8) {
            outputBytes = new byte[1][numLabels];
            interpreter.run(inputBuffer, outputBytes);
            flatResultsFloat = new float[numLabels];
            for (int i = 0; i < numLabels; ++i) {
                int raw = outputBytes[0][i];
                // byte in Java is signed; convert to unsigned if UINT8
                if (outputDataType == DataType.UINT8) {
                    raw = raw & 0xFF;
                }
                // dequantize: real = (raw - zeroPoint) * scale
                flatResultsFloat[i] = (raw - outputZeroPoint) * outputScale;
            }
        } else {
            // fallback try float
            outputFloat = new float[1][numLabels];
            interpreter.run(inputBuffer, outputFloat);
            flatResultsFloat = outputFloat[0];
        }

        // Get top K results using flatResultsFloat
        PriorityQueue<Recognition> pq = new PriorityQueue<>(
                topK,
                Comparator.comparingDouble(r -> r.confidence)
        );
        for (int i = 0; i < numLabels; ++i) {
            float conf = (flatResultsFloat != null && i < flatResultsFloat.length) ? flatResultsFloat[i] : 0f;
            Recognition r = new Recognition(String.valueOf(i), labels.get(i), conf);
            pq.add(r);
            if (pq.size() > topK) pq.poll();
        }

        List<Recognition> recognitions = new ArrayList<>();
        while (!pq.isEmpty()) recognitions.add(0, pq.poll()); // reverse to descending
        return recognitions;
    }

    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }
}
