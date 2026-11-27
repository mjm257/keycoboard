package dev.suiyan.keyboard;

import org.json.JSONObject;
import org.json.JSONArray;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

final class AiClient {
    static String rewrite(Config.Connection config,String text,int[] style,String language) throws Exception {
        String key=config.key();
        if(key.isEmpty()) throw new IllegalArgumentException("先在应用的「连接设置」填写 API Key");
        JSONObject body=new JSONObject().put("model",config.model()).put("stream",false)
            .put("messages",new JSONArray()
                .put(new JSONObject().put("role","system").put("content",Core.prompt(style,language)))
                .put(new JSONObject().put("role","user").put("content",text)));
        HttpsURLConnection conn=(HttpsURLConnection)new URL(config.endpoint()).openConnection();
        try {
            conn.setInstanceFollowRedirects(false); conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000); conn.setReadTimeout(60000); conn.setDoOutput(true);
            conn.setRequestProperty("Authorization","Bearer "+key);
            conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
            byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            try(java.io.OutputStream out=conn.getOutputStream()) { out.write(bytes); }
            int status=conn.getResponseCode();
            if(status<200 || status>=300) {
                String message=switch(status) { case 401,403 -> "鉴权失败，请检查 Key 和接口权限"; case 402 -> "服务商余额不足，请检查 API 账户余额"; case 429 -> "请求过多或额度不足，请稍后重试"; case 404 -> "接口或模型不存在，请检查连接设置"; default -> "服务返回 HTTP "+status+"，请检查服务状态"; };
                throw new java.io.IOException(message);
            }
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()) {
                byte[] buffer=new byte[8192]; int count;
                while((count=in.read(buffer))!=-1) {
                    if(output.size()+count>1024*1024) throw new java.io.IOException("服务响应过大");
                    output.write(buffer,0,count);
                }
            }
            JSONObject json=new JSONObject(output.toString("UTF-8"));
            String result=json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "").trim();
            if(result.isEmpty() || result.equals("null")) throw new java.io.IOException("服务未返回可用文字");
            return result;
        } finally { conn.disconnect(); }
    }
}
