#!/usr/bin/env python3
"""Production lrc.red parsing, selection, timing upgrades and HTTP fallback with synthetic input."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "lrcred"
work.mkdir(parents=True, exist_ok=True)
fixture = work / "LrcRedRegression.java"
fixture.write_text((ROOT / "tests/LrcRedRegression.java.in").read_text())
files = [SHARED / name for name in (
    "LrcRedLyricsProvider.java", "LrcRedWordSync.java", "UnisonLyricsProvider.java", "OpenLyricsProvider.java", "LyricsTimingUpgrade.java",
    "LyricsProviderSettings.java", "LyricsProviderSelectionPlan.java", "LyricsResult.java", "LyricsLine.java", "LyricRadicals.java",
)] + [ROOT / "tests/android/os" / name for name in ("Handler.java", "Looper.java")] + [fixture]
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-nowarn", "-cp", cp, "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.LrcRedRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=30)
print(result.stdout, end="")
raise SystemExit(result.returncode)

