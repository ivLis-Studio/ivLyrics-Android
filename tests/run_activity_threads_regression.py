#!/usr/bin/env python3
"""Run production activity methods on their real executors while a network request hangs."""
import re
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "activity-threads"
work.mkdir(parents=True, exist_ok=True)
activity = (SHARED / "BaseLyricsActivity.java").read_text()


def declaration(signature):
    if activity.count(signature) != 1:
        raise ValueError(f"Expected one source match: {signature}")
    begin = activity.index(signature)
    cursor = activity.index("{", begin) + 1
    depth = 1
    while depth:
        depth += (activity[cursor] == "{") - (activity[cursor] == "}")
        cursor += 1
    return "    " + activity[begin:cursor] + "\n"


production = "\n".join(re.findall(r"^    private final ExecutorService \w+ = .*;$", activity, re.M)) + "\n\n" + "\n".join(
    declaration(signature) for signature in (
        "private void openSyncContributorProfile(LyricsResult.SyncContributor contributor)",
        "private void runTransportCommand(Runnable command)",
        "private void startPollinationsLogin()",
    ))
fixture = work / "ActivityThreadsRegression.java"
fixture.write_text((ROOT / "tests/ActivityThreadsRegression.java.in").read_text().replace("    // PRODUCTION_METHODS", production))
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-cp", cp, "-d", str(work), str(fixture)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.ActivityThreadsRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
