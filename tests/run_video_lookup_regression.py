#!/usr/bin/env python3
"""Count the background video requests of the production repository with a synthetic server and clock."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

STUBS = {
    "android/content/Context.java": """
package android.content;
import java.util.*;
public class Context {
    public static final int MODE_PRIVATE = 0;
    private final Map<String, SharedPreferences> preferences = new HashMap<>();
    public Context getApplicationContext() { return this; }
    public android.content.pm.PackageManager getPackageManager() { return null; }
    public String getPackageName() { return "fixture"; }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return preferences.computeIfAbsent(name, ignored -> {
            Map<String, Object> values = Collections.synchronizedMap(new HashMap<>());
            Object editor = java.lang.reflect.Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                    new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "putString" -> values.put((String) args[0], args[1]);
                            case "remove" -> values.remove(args[0]);
                            case "clear" -> values.clear();
                            case "apply" -> { return null; }
                            default -> throw new AssertionError(method.getName());
                        }
                        return proxy;
                    });
            return (SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                    new Class<?>[]{SharedPreferences.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getString" -> values.getOrDefault(args[0], args[1]);
                        case "edit" -> editor;
                        default -> throw new AssertionError(method.getName());
                    });
        });
    }
}
""",
    "android/net/Uri.java": """
package android.net;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
public final class Uri {
    private final String value;
    private Uri(String value) { this.value = value; }
    public static Uri parse(String value) { return new Uri(value); }
    public Builder buildUpon() { return new Builder(value); }
    @Override public String toString() { return value; }
    public static final class Builder {
        private final StringBuilder value;
        private Builder(String base) { value = new StringBuilder(base); }
        public Builder appendQueryParameter(String name, String parameter) {
            value.append(value.indexOf("?") < 0 ? '?' : '&').append(name).append('=')
                    .append(URLEncoder.encode(parameter, StandardCharsets.UTF_8));
            return this;
        }
        public Uri build() { return new Uri(value.toString()); }
    }
}
""",
    "android/os/Handler.java": """
package android.os;
public final class Handler {
    public Handler(Looper looper) { }
    public boolean post(Runnable task) { task.run(); return true; }
}
""",
    "android/os/SystemClock.java": """
package android.os;
public final class SystemClock {
    public static volatile long now = 1_000_000L;
    public static long elapsedRealtime() { return now; }
    public static long elapsedRealtimeNanos() { return now * 1_000_000L; }
}
""",
}

work = REPORTS / "video-lookup"
files = []
for relative, content in STUBS.items():
    path = work / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content)
    files.append(path)
fixture = work / "VideoLookupRegression.java"
fixture.write_text((ROOT / "tests/VideoLookupRegression.java.in").read_text())
files += [SHARED / "YouTubeBackgroundRepository.java", SHARED / "TrackSnapshot.java", ROOT / "tests/android/os/Looper.java", fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.VideoLookupRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
