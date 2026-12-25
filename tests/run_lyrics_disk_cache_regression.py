#!/usr/bin/env python3
"""Clear one song from the production lyrics disk cache among many stored songs."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "lyrics-disk-cache"
context = work / "android/content/Context.java"
context.parent.mkdir(parents=True, exist_ok=True)
context.write_text("""package android.content;
public class Context {
    private final java.io.File files;
    public Context(java.io.File files) { this.files = files; }
    public Context getApplicationContext() { return this; }
    public java.io.File getFilesDir() { return files; }
}
""")
fixture = work / "LyricsDiskCacheRegression.java"
fixture.write_text((ROOT / "tests/LyricsDiskCacheRegression.java.in").read_text())
files = [context, SHARED / "LyricsDiskCache.java", SHARED / "LyricsResult.java", SHARED / "LyricsLine.java", fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.LyricsDiskCacheRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=120)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
