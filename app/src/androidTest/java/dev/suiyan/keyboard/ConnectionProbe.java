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
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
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
