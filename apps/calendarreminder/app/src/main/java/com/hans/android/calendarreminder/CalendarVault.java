package com.hans.android.calendarreminder;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Private per-installation storage. Neither the browser nor the APK contains a credential. */
final class CalendarVault {
    private static final String ALIAS="com.hans.android.calendarreminder.vault.v1";
    private static final String PROVIDER="AndroidKeyStore";
    private CalendarVault() {}
    private static synchronized SecretKey key(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance(PROVIDER);
        ks.load(null);
        if(!ks.containsAlias(ALIAS)) {
            if(!create) throw new IllegalStateException("Device key unavailable");
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,PROVIDER);
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS,null);
    }
    private static byte[] aad(Context c,String purpose) {
        return (c.getPackageName()+":"+purpose).getBytes(StandardCharsets.UTF_8);
    }
    static String seal(Context c,String purpose,String value) {
        byte[] clear=value.getBytes(StandardCharsets.UTF_8);
        try {
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key(true));
            cipher.updateAAD(aad(c,purpose));
            byte[] encrypted=cipher.doFinal(clear),iv=cipher.getIV();
            if(iv.length!=12) throw new IllegalStateException("Invalid encryption IV");
            byte[] data=new byte[iv.length+encrypted.length];
            System.arraycopy(iv,0,data,0,iv.length);
            System.arraycopy(encrypted,0,data,iv.length,encrypted.length);
            return Base64.encodeToString(data,Base64.NO_WRAP);
        }catch(Exception ex) { throw new IllegalStateException("Secure device storage unavailable"); }
        finally { Arrays.fill(clear,(byte)0); }
    }
    static String open(Context c,String purpose,String value) {
        if(value==null || value.isEmpty()) return "";
        byte[] clear=null;
        try {
            byte[] data=Base64.decode(value,Base64.NO_WRAP);
            if(data.length<29 || data.length>8192) return "";
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,data,0,12));
            cipher.updateAAD(aad(c,purpose));
            clear=cipher.doFinal(data,12,data.length-12);
            return new String(clear,StandardCharsets.UTF_8);
        } catch(Exception ex) { return ""; }
        finally { if(clear!=null) Arrays.fill(clear,(byte)0); }
    }
}
