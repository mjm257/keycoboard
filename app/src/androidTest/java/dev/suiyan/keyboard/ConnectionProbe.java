package dev.suiyan.keyboard;

import android.app.Instrumentation;
import android.os.Bundle;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLStreamHandler;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;

/** Device-side test with an in-process HTTPS fixture and throwaway credentials. */
public final class ConnectionProbe extends Instrumentation {
    private boolean keyboard;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        keyboard = args.containsKey("keyboard");
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (keyboard) {
                var context = getTargetContext();
                var nine = PinyinEngine.candidates(context, true, "64426");
                var full = PinyinEngine.candidates(context, false, "nihao");
                if (!nine.contains("你好") || !full.contains("你好"))
                    throw new AssertionError("Rime 九键 " + nine + "；全拼 " + full);
                result.putString("pinyin", "PASS: 64426 and nihao both contain 你好");
                var strokes = java.util.Arrays.asList(
                    line(25,30,105,30), line(35,65,95,65), line(15,105,120,105));
                var ink = InkRecognizer.recognize(context, strokes);
                if (!ink.contains("三")) throw new AssertionError("手写「三」候选：" + ink);
                result.putString("ink", "PASS: handwritten 三 appears in candidates");
                finish(-1, result);
                return;
            }
            URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new URLStreamHandler() {
                @Override protected URLConnection openConnection(URL url) { return new Fixture(url); }
            } : null);
            Config config = new Config(getTargetContext().createDeviceProtectedStorageContext());
            config.save("https://fixture.invalid/v1", "test", "test-only-token");
            if (!config.key().equals("test-only-token")) throw new AssertionError("Keystore round trip");
            try {
                config.save("https://another.invalid", "test", "");
                throw new AssertionError("Key reused with another endpoint");
            } catch (IllegalArgumentException expected) { }
            Config.Connection original = config.snapshot();
            config.save("https://another.invalid", "new-model", "new-test-token");
            String answer = AiClient.rewrite(original, "测试原文", new int[]{0,2,2,2,0,1}, "英语");
            if (!"Edited.".equals(answer)) throw new AssertionError("Unexpected output");
            config.clearKey();
            if (config.hasKey()) throw new AssertionError("Key was not removed");
            result.putString("checks", "PASS: encrypted credential round trip, endpoint binding, request body, translation, response parsing");
            finish(-1, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            finish(0, result);
        }
    }

    private static java.util.List<android.graphics.PointF> line(float x1, float y1, float x2, float y2) {
        return java.util.Arrays.asList(new android.graphics.PointF(x1, y1),
                new android.graphics.PointF(x2, y2));
    }

    private static final class Fixture extends HttpsURLConnection {
        private final ByteArrayOutputStream request = new ByteArrayOutputStream();
        Fixture(URL url) { super(url); }
        @Override public OutputStream getOutputStream() { return request; }
        @Override public int getResponseCode() {
            try {
                JSONObject body = new JSONObject(request.toString("UTF-8"));
                if (!url.toString().equals("https://fixture.invalid/v1/chat/completions")
                        || !"Bearer test-only-token".equals(getRequestProperty("Authorization"))
                        || getInstanceFollowRedirects() || !"POST".equals(getRequestMethod())
                        || !body.getString("model").equals("test")
                        || !body.getJSONArray("messages").getJSONObject(0).getString("content").contains("英语")
                        || !body.getJSONArray("messages").getJSONObject(1).getString("content").equals("测试原文")) {
                    throw new AssertionError("Unexpected AI request");
                }
                return 200;
            } catch (Exception e) { throw new AssertionError(e); }
        }
        @Override public ByteArrayInputStream getInputStream() {
            return new ByteArrayInputStream("{\"choices\":[{\"message\":{\"content\":\"Edited.\"}}]}".getBytes(StandardCharsets.UTF_8));
        }
        @Override public void connect() {}
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public String getCipherSuite() { return "fixture"; }
        @Override public Certificate[] getLocalCertificates() { return null; }
        @Override public Certificate[] getServerCertificates() { return null; }
    }
}
