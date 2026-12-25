#!/usr/bin/env python3
"""Run the production community sync index refresh and lookup with synthetic HTTP and storage."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "open-db"
work.mkdir(parents=True, exist_ok=True)
stubs = {
    "Log.java": """package android.util;
public final class Log { public static int d(String tag,String text){return 0;} public static int i(String tag,String text){return 0;} }
""",
    "Handler.java": """package android.os;
public final class Handler { public Handler(Looper looper){} public boolean post(Runnable task){return true;} }
""",
    "ArraySet.java": """package android.util;
public final class ArraySet<E> extends java.util.HashSet<E> { public ArraySet(int capacity){super(capacity);} }
""",
    "IvLyricsBridge.java": """package kr.ivlis.ivlyricsandroid;
public final class IvLyricsBridge { public static boolean isEmbedded(android.content.Context context){return false;} }
""",
}
files = []
for name, source in stubs.items():
    file = work / name
    file.write_text(source)
    files.append(file)
fixture = work / "OpenDbRegression.java"
fixture.write_text((ROOT / "tests/OpenDbRegression.java.in").read_text())
files += [SHARED / name for name in (
    "LyricsRepository.java", "RequestCancellation.java", "LatestLyricsRequest.java", "LyricsResult.java", "LyricsLine.java",
    "TrackSnapshot.java", "LyricsProviderSettings.java", "LocalLyricsStore.java", "LocalLyricsI18n.java",
    "LyricsSearchI18n.java", "LrcRedWordSync.java", "ProviderLookupWindow.java",
)]
files += [ROOT / "tests/android/os/Looper.java", fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.OpenDbRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
