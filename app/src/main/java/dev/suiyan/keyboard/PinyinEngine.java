package dev.suiyan.keyboard;

import android.content.Context;
import java.io.File;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class PinyinEngine {
    private static boolean ready;

    static synchronized List<String> candidates(Context context, boolean nine, String code) throws IOException {
        if (!ready) {
            System.loadLibrary("suiyan_rime");
            File shared = new File(context.getFilesDir(), "rime-shared-v2");
            File user = new File(context.getFilesDir(), "rime-user");
            if ((!shared.isDirectory() && !shared.mkdirs()) || (!user.isDirectory() && !user.mkdirs()))
                throw new IOException("无法建立拼音词库目录");
            for (String name : context.getAssets().list("rime")) {
                File target = new File(shared, name);
                if (target.isFile()) continue;
                File pending = new File(shared, name + ".tmp");
                try (InputStream from = context.getAssets().open("rime/" + name);
                     FileOutputStream to = new FileOutputStream(pending)) {
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = from.read(buffer)) != -1) to.write(buffer, 0, count);
                }
                if (!pending.renameTo(target)) throw new IOException("无法安装拼音词库");
            }
            if (!nativeStart(shared.getAbsolutePath(), user.getAbsolutePath()))
                throw new IOException("拼音引擎启动失败");
            ready = true;
        }
        String query = code;
        if (nine) {
            StringBuilder mapped = new StringBuilder();
            for (int i = 0; i < code.length(); i++) mapped.append((char) ('a' + code.charAt(i) - '2'));
            query = mapped.toString();
        }
        String text = new String(nativeCandidates(nine ? "suiyan_nine" : "suiyan_pinyin", query), StandardCharsets.UTF_8);
        if (text.trim().isEmpty()) return java.util.Collections.emptyList();
        java.util.LinkedHashSet<String> unique = new java.util.LinkedHashSet<>();
        for (String candidate : text.split("\\n")) {
            unique.add(android.os.Build.VERSION.SDK_INT >= 29 ? Simplified.convert(candidate) : candidate);
        }
        return new java.util.ArrayList<>(unique);
    }

    @android.annotation.TargetApi(29)
    private static final class Simplified {
        private static final android.icu.text.Transliterator CONVERTER =
                android.icu.text.Transliterator.getInstance("Traditional-Simplified");
        static String convert(String candidate) { return CONVERTER.transliterate(candidate); }
    }

    private static native boolean nativeStart(String shared, String user);
    private static native byte[] nativeCandidates(String schema, String input);
}
