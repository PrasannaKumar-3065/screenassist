package p.security;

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

public final class SecretStore {
    private static final String ALIAS = "screenagent.gemini.key";
    private static final String PREFS = "screenagent.secure-settings";
    private static final String API_KEY = "gemini-api-key";
    private final String alias;
    private final String prefsName;

    public SecretStore() { this(ALIAS, PREFS); }

    /** Package-private injection seam for isolated credential tests. */
    SecretStore(String alias, String prefsName) {
        this.alias = alias;
        this.prefsName = prefsName;
    }

    public void saveApiKey(Context context, String apiKey) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty() || apiKey.length() > 512
                || apiKey.indexOf('\r') >= 0 || apiKey.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Enter a valid Gemini API key.");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] ciphertext = cipher.doFinal(apiKey.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        byte[] combined = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
        preferences(context).edit().putString(API_KEY, Base64.encodeToString(combined, Base64.NO_WRAP)).apply();
    }

    public String getApiKey(Context context) throws Exception {
        String encoded = preferences(context).getString(API_KEY, null);
        if (encoded == null) return "";
        byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
        int ivLength = 12;
        if (combined.length <= ivLength) throw new IllegalStateException("Stored API key is invalid");
        byte[] iv = new byte[ivLength];
        byte[] ciphertext = new byte[combined.length - ivLength];
        System.arraycopy(combined, 0, iv, 0, ivLength);
        System.arraycopy(combined, ivLength, ciphertext, 0, ciphertext.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ciphertext), java.nio.charset.StandardCharsets.UTF_8);
    }

    public void clearApiKey(Context context) {
        if (!preferences(context).edit().remove(API_KEY).commit())
            throw new IllegalStateException("Could not remove the saved API key.");
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias);
        } catch (Exception e) {
            throw new IllegalStateException("The saved key was removed, but its encryption key could not be cleared.", e);
        }
    }

    /** Reports whether an encrypted credential is stored without decrypting or exposing it. */
    public boolean hasApiKey(Context context) {
        String encrypted = preferences(context).getString(API_KEY, null);
        return encrypted != null && !encrypted.isEmpty();
    }

    private SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        java.security.Key existing = keyStore.getKey(alias, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
