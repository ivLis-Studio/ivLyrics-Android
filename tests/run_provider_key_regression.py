#!/usr/bin/env python3
"""Check where the production AI client sends provider keys, with synthetic servers and settings."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "provider-keys"
work.mkdir(parents=True, exist_ok=True)
stubs = {
    "Handler.java": """package android.os;
import java.util.concurrent.ConcurrentLinkedQueue;
public final class Handler {
 private static final ConcurrentLinkedQueue<Runnable> queue=new ConcurrentLinkedQueue<>();
 public Handler(Looper looper){} public boolean post(Runnable task){queue.add(task);return true;}
 public boolean postDelayed(Runnable task,long delay){return post(task);}
 public void removeCallbacks(Runnable task){queue.removeIf(queued->queued==task);}
 public static void drain(){Runnable task;while((task=queue.poll())!=null)task.run();}
}
""",
    "SystemClock.java": """package android.os;
public final class SystemClock {
 public static long uptimeMillis(){return 1000L;} public static long elapsedRealtime(){return 1000L;}
 public static long elapsedRealtimeNanos(){return 1_000_000_000L;}
}
""",
}
files = []
for name, source in stubs.items():
    file = work / name
    file.write_text(source)
    files.append(file)
fixture = work / "ProviderKeyRegression.java"
fixture.write_text((ROOT / "tests/ProviderKeyRegression.java.in").read_text())
files += [SHARED / name for name in ("AiLyricsRepository.java", "AiProviderModels.java", "AiLyricsSettings.java",
                                     "LyricsLine.java", "LyricsResult.java", "TrackSnapshot.java", "LyricsDiskCache.java")]
files += [ROOT / "tests/android/os/Looper.java", fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.ProviderKeyRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
