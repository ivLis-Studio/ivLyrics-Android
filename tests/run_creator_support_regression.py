#!/usr/bin/env python3
"""Count the support tier requests for community sync contributors with a synthetic server."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

STUBS = {
    "android/content/Context.java": """
package android.content;
import java.util.*;
public class Context {
    public static final int MODE_PRIVATE = 0;
    private final Map<String, Object> values = Collections.synchronizedMap(new HashMap<>());
    public Context getApplicationContext() { return this; }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        Object editor = java.lang.reflect.Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, args) -> {
                    if (method.getName().equals("putString")) values.put((String) args[0], args[1]);
                    return method.getName().equals("apply") ? null : proxy;
                });
        return (SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getString" -> values.getOrDefault(args[0], args[1]);
                    case "edit" -> editor;
                    default -> throw new AssertionError(method.getName());
                });
    }
}
""",
    "android/net/Uri.java": """
package android.net;
public final class Uri { public static String encode(String value) { return value; } }
""",
}

work = REPORTS / "creator-support"
files = []
for relative, content in STUBS.items():
    path = work / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content)
    files.append(path)
fixture = work / "CreatorSupportRegression.java"
fixture.write_text((ROOT / "tests/CreatorSupportRegression.java.in").read_text())
files += [SHARED / "CreatorSupportRepository.java", SHARED / "LyricsResult.java", fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.CreatorSupportRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
