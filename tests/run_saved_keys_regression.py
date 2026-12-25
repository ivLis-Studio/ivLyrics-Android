#!/usr/bin/env python3
"""Run production settings and login storage against a synthetic Android keystore and preferences."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

STUBS = {
    "android/content/Context.java": """
package android.content;
import java.util.*;
public class Context {
    public static final int MODE_PRIVATE = 0;
    private final Map<String, MemoryPreferences> preferences = new HashMap<>();
    public Context getApplicationContext() { return this; }
    public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
        return preferences.computeIfAbsent(name, ignored -> new MemoryPreferences());
    }
}
""",
    "android/content/MemoryPreferences.java": """
package android.content;
import java.util.*;
/** Like Android's: listeners hear only of values that really changed, before apply() returns. */
public final class MemoryPreferences implements SharedPreferences {
    private final Map<String, Object> values = Collections.synchronizedMap(new HashMap<>());
    private final List<OnSharedPreferenceChangeListener> listeners = Collections.synchronizedList(new ArrayList<>());
    private <T> T read(String key, T fallback, Class<?> type) {
        Object value = values.get(key);
        if (value == null) return fallback;
        @SuppressWarnings("unchecked") T typed = (T) type.cast(value);
        return typed;
    }
    public Map<String, ?> getAll() { return new HashMap<>(values); }
    public String getString(String key, String fallback) { return read(key, fallback, String.class); }
    public Set<String> getStringSet(String key, Set<String> fallback) { return read(key, fallback, Set.class); }
    public int getInt(String key, int fallback) { return read(key, fallback, Integer.class); }
    public long getLong(String key, long fallback) { return read(key, fallback, Long.class); }
    public float getFloat(String key, float fallback) { return read(key, fallback, Float.class); }
    public boolean getBoolean(String key, boolean fallback) { return read(key, fallback, Boolean.class); }
    public boolean contains(String key) { return values.containsKey(key); }
    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { listeners.add(listener); }
    public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { listeners.remove(listener); }
    public Editor edit() {
        Map<String, Object> changes = new LinkedHashMap<>();
        return (Editor) java.lang.reflect.Proxy.newProxyInstance(Editor.class.getClassLoader(), new Class<?>[]{Editor.class},
                (editor, method, args) -> {
                    if (method.getName().startsWith("put")) changes.put((String) args[0], args[1]);
                    else if (method.getName().equals("remove")) changes.put((String) args[0], null);
                    else if (method.getName().equals("apply")) { commit(changes); return null; }
                    else throw new AssertionError(method.getName());
                    return editor;
                });
    }
    private void commit(Map<String, Object> changes) {
        for (Map.Entry<String, Object> change : changes.entrySet()) {
            Object before = change.getValue() == null
                    ? values.remove(change.getKey()) : values.put(change.getKey(), change.getValue());
            if (Objects.equals(before, change.getValue())) continue;
            for (OnSharedPreferenceChangeListener listener : new ArrayList<>(listeners)) {
                listener.onSharedPreferenceChanged(this, change.getKey());
            }
        }
    }
}
""",
    "android/security/keystore/KeyGenParameterSpec.java": """
package android.security.keystore;
public final class KeyGenParameterSpec implements java.security.spec.AlgorithmParameterSpec {
    private final String alias;
    private KeyGenParameterSpec(String alias) { this.alias = alias; }
    public String getKeystoreAlias() { return alias; }
    public static final class Builder {
        private final String alias;
        public Builder(String alias, int purposes) { this.alias = alias; }
        public Builder setBlockModes(String... modes) { return this; }
        public Builder setEncryptionPaddings(String... paddings) { return this; }
        public Builder setRandomizedEncryptionRequired(boolean required) { return this; }
        public Builder setKeySize(int size) { return this; }
        public KeyGenParameterSpec build() { return new KeyGenParameterSpec(alias); }
    }
}
""",
    "android/util/Base64.java": """
package android.util;
public final class Base64 {
    public static final int NO_WRAP = 2;
    public static String encodeToString(byte[] value, int flags) { return java.util.Base64.getEncoder().encodeToString(value); }
    public static byte[] decode(String value, int flags) { return java.util.Base64.getDecoder().decode(value); }
}
""",
}

work = REPORTS / "saved-keys"
files = []
for relative, content in STUBS.items():
    path = work / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content)
    files.append(path)
fixture = work / "SavedKeysRegression.java"
fixture.write_text((ROOT / "tests/SavedKeysRegression.java.in").read_text())
files += [SHARED / name for name in ("SecureStringStore.java", "AiLyricsSettings.java", "CreatorPrivacyRepository.java")]
files.append(fixture)
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.SavedKeysRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
