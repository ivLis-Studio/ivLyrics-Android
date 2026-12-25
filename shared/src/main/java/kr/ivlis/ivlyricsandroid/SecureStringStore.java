package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecureStringStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "ivlyrics.settings.secrets.v1";
    private static final String PREFS_NAME = "ai_lyrics_secure_values_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /**
     * Decrypted values by key, each with the stored text it came from. Decrypting asks the system keystore
     * several times per value, and every settings change in every instance reads all of them again.
     */
    private static final Map<String, String[]> DECRYPTED = new ConcurrentHashMap<>();

    private final SharedPreferences preferences;
    private int failedReads;

    SecureStringStore(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    void registerOnSharedPreferenceChangeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.registerOnSharedPreferenceChangeListener(listener);
    }

    void unregisterOnSharedPreferenceChangeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener);
    }

    synchronized String getString(String key, String defaultValue) {
        String encoded = preferences.getString(key, "");
        if (encoded == null || encoded.isEmpty()) {
            DECRYPTED.remove(key);
            return defaultValue;
        }
        String[] known = DECRYPTED.get(key);
        if (known != null && known[0].equals(encoded)) return known[1];
        try {
            byte[] payload = Base64.decode(encoded, Base64.NO_WRAP);
            ByteBuffer buffer = ByteBuffer.wrap(payload);
            int ivLength = buffer.getInt();
            if (ivLength < 12 || ivLength > 32 || buffer.remaining() <= ivLength) {
                throw new IllegalArgumentException("Invalid encrypted value");
            }
            byte[] iv = new byte[ivLength];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
            String value = new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
            DECRYPTED.put(key, new String[]{encoded, value});
            return value;
        } catch (Exception error) {
            // The value stays: a busy system keystore fails only for a moment, and the user would have to
            // enter the key again.
            if (!isPermanent(error)) failedReads++;
            return defaultValue;
        }
    }

    /** Reads so far that found a value but could not decrypt it at that moment. */
    synchronized int failedReads() {
        return failedReads;
    }

    /** Damaged data and data of a lost key can never be decrypted. Any other error may pass. */
    static boolean isPermanent(Throwable error) {
        return error instanceof AEADBadTagException
                || error instanceof IllegalArgumentException
                || error instanceof BufferUnderflowException;
    }

    // Listeners run inside apply() and take the settings lock, whose owner may be waiting for this one.
    // Values are therefore stored without holding it.
    void putString(String key, String value) {
        String normalized = value == null ? "" : value;
        if (normalized.isEmpty()) {
            remove(key);
            return;
        }
        String encoded = encrypt(normalized);
        // The settings save a key with every typed character and read it back at once.
        DECRYPTED.put(key, new String[]{encoded, normalized});
        preferences.edit().putString(key, encoded).apply();
    }

    private synchronized String encrypt(String value) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] iv = cipher.getIV();
            byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            ByteBuffer payload = ByteBuffer.allocate(4 + iv.length + ciphertext.length);
            payload.putInt(iv.length);
            payload.put(iv);
            payload.put(ciphertext);
            return Base64.encodeToString(payload.array(), Base64.NO_WRAP);
        } catch (Exception error) {
            throw new IllegalStateException("Unable to protect ivLyrics credentials", error);
        }
    }

    void remove(String key) {
        preferences.edit().remove(key).apply();
    }

    synchronized void migrateFrom(SharedPreferences source, String... keys) {
        if (source == null || keys == null) return;
        SharedPreferences.Editor editor = source.edit();
        boolean changed = false;
        for (String key : keys) {
            if (key == null || !source.contains(key)) continue;
            String value = source.getString(key, "");
            if (value != null && !value.isEmpty()) {
                putString(key, value);
            }
            editor.remove(key);
            changed = true;
        }
        if (changed) editor.apply();
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        keyStore.load(null);
        java.security.Key existing = keyStore.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) {
            return (SecretKey) existing;
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
