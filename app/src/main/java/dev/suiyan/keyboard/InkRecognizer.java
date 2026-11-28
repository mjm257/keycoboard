package dev.suiyan.keyboard;

import ai.onnxruntime.*;
import android.content.Context;
import android.graphics.PointF;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import java.util.*;

/** Och w Pro tensor preprocessing adapted from CyIME HandwritingInference (GPL-3.0). */
final class InkRecognizer {
    private static final int POINT_LIMIT = 200;
    private static final int POINTS_PER_STROKE = 8;
    private static OrtSession session;
    private static JSONArray chars;

    static synchronized List<String> recognize(Context context, List<List<PointF>> strokes) throws Exception {
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        if (session == null) {
            JSONArray labels = new JSONObject(new String(asset(context, "char_index.json"), StandardCharsets.UTF_8))
                    .getJSONArray("chars");
            try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
                options.setIntraOpNumThreads(1);
                session = environment.createSession(asset(context, "ochwpro.onnx"), options);
            }
            chars = labels;
        }

        ArrayList<PointF> points = new ArrayList<>();
        ArrayList<Boolean> ends = new ArrayList<>();
        for (List<PointF> stroke : strokes) {
            int count = Math.min(POINTS_PER_STROKE, stroke.size());
            for (int i = 0; i < count; i++) {
                int index = count < 2 ? 0 : Math.round(i * (stroke.size() - 1f) / (count - 1));
                points.add(stroke.get(index));
                ends.add(i == count - 1);
            }
        }
        if (points.isEmpty()) return Collections.emptyList();
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (PointF point : points) {
            minX = Math.min(minX, point.x);
            maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y);
            maxY = Math.max(maxY, point.y);
        }
        float width = Math.max(1, maxX - minX), height = Math.max(1, maxY - minY);
        float[] data = new float[POINT_LIMIT * 5];
        boolean[][] mask = new boolean[1][POINT_LIMIT];
        for (int i = 0; i < Math.min(points.size(), POINT_LIMIT); i++) {
            PointF point = points.get(i);
            PointF previous = points.get(Math.max(0, i - 1));
            data[i * 5] = (point.x - minX) / width;
            data[i * 5 + 1] = (point.y - minY) / height;
            data[i * 5 + 2] = (point.x - previous.x) / width;
            data[i * 5 + 3] = (point.y - previous.y) / height;
            data[i * 5 + 4] = ends.get(i) ? 0 : 1;
            mask[0][i] = true;
        }
        Map<String, OnnxTensor> inputs = new LinkedHashMap<>();
        try (OnnxTensor ink = OnnxTensor.createTensor(environment, FloatBuffer.wrap(data), new long[]{1, POINT_LIMIT, 5});
             OnnxTensor valid = OnnxTensor.createTensor(environment, mask)) {
            for (var node : session.getInputInfo().entrySet())
                inputs.put(node.getKey(), ((TensorInfo) node.getValue().getInfo()).type == OnnxJavaType.BOOL ? valid : ink);
            try (OrtSession.Result result = session.run(inputs)) {
                Object tensor = result.get(0).getValue();
                float[] logits = tensor instanceof float[][] matrix ? matrix[0] : (float[]) tensor;
                List<Integer> indexes = new ArrayList<>(logits.length);
                for (int i = 0; i < Math.min(logits.length, chars.length()); i++) indexes.add(i);
                indexes.sort((a,b) -> Float.compare(logits[b], logits[a]));
                List<String> words = new ArrayList<>();
                for (int idx : indexes) {
                    String value = chars.optString(idx);
                    if (!value.isEmpty() && Character.UnicodeScript.of(value.codePointAt(0)) == Character.UnicodeScript.HAN)
                        words.add(value);
                    if (words.size() >= 14) break;
                }
                return words;
            }
        }
    }

    private static byte[] asset(Context context, String name) throws Exception {
        try (InputStream stream = context.getAssets().open("ink/" + name);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[16384];
            int length;
            while ((length = stream.read(bytes)) != -1) buffer.write(bytes, 0, length);
            return buffer.toByteArray();
        }
    }
}
