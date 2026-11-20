package dev.suiyan.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

final class Config {
    private final SharedPreferences prefs;
    Config(Context c) { prefs=c.getSharedPreferences("connection",Context.MODE_PRIVATE); }
    String base() { return prefs.getString("base", "https://api.deepseek.com/v1"); }
    String model() { return prefs.getString("model", "deepseek-flash"); }
    private SecretKey secret() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        String alias="suiyan-api-key";
        if (!ks.containsAlias(alias)) {
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        return ((KeyStore.SecretKeyEntry)ks.getEntry(alias,null)).getSecretKey();
    }
    String key() throws Exception {
        String data=prefs.getString("key", "");
        if(data.isEmpty()) return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(data,Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    boolean hasKey() { return !prefs.getString("key", "").isEmpty(); }
    record Connection(String endpoint, String model, String key) {}
    Connection snapshot() throws Exception {
        return new Connection(Core.endpoint(base()), model(), key());
    }
    void save(String base,String model,String key) throws Exception {
        Core.endpoint(base);
        if(hasKey() && !Core.endpoint(base).equals(Core.endpoint(base())) && key.trim().isEmpty())
            throw new IllegalArgumentException("更改接口时，请重新输入该接口的 API Key");
        if(model.trim().isEmpty()) throw new IllegalArgumentException("请填写模型名称");
        SharedPreferences.Editor e=prefs.edit().putString("base",base.trim()).putString("model",model.trim());
        if(!key.trim().isEmpty()) {
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,secret());
            e.putString("key",Base64.encodeToString(c.doFinal(key.trim().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP))
             .putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP));
        }
        if(!e.commit()) throw new IllegalStateException("保存失败，请重试");
    }
    void clearKey() { prefs.edit().remove("key").remove("iv").apply(); }
}
