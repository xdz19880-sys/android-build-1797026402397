package com.titanai.offline;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Independent AES-GCM encrypted storage for the user-provided Gemini key. */
public final class GeminiKeyStore {
    private static final String ALIAS="titan_gemini_api_key_v1", PREF="titan_gemini_api_secret", CIPHER="AES/GCM/NoPadding";
    private GeminiKeyStore() {}
    private static SecretKey secretKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        java.security.Key existing=ks.getKey(ALIAS,null); if(existing instanceof SecretKey)return (SecretKey)existing;
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
        return gen.generateKey();
    }
    public static void put(Context context,String value){try{Cipher c=Cipher.getInstance(CIPHER);c.init(Cipher.ENCRYPT_MODE,secretKey());byte[] enc=c.doFinal(value.getBytes(StandardCharsets.UTF_8));String packed=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(enc,Base64.NO_WRAP);context.getSharedPreferences("titan",Context.MODE_PRIVATE).edit().putString(PREF,packed).apply();}catch(Exception e){throw new IllegalStateException("تعذر تشفير مفتاح Gemini",e);}}
    public static String get(Context context){String packed=context.getSharedPreferences("titan",Context.MODE_PRIVATE).getString(PREF,"");if(packed.isEmpty())return "";try{String[] p=packed.split(":",2);Cipher c=Cipher.getInstance(CIPHER);c.init(Cipher.DECRYPT_MODE,secretKey(),new GCMParameterSpec(128,Base64.decode(p[0],Base64.NO_WRAP)));return new String(c.doFinal(Base64.decode(p[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);}catch(Exception e){return "";}}
    public static void clear(Context context){context.getSharedPreferences("titan",Context.MODE_PRIVATE).edit().remove(PREF).apply();}
}
