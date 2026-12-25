#!/usr/bin/env python3
"""The complete production LyricsView shows, frame by frame, what a frozen version showed.

Both versions run on recording Android stubs (tests/canvas) and play the same songs: karaoke and line
timing, every script, effect and speaker, duets, supplements that stream in, interludes, furigana,
annotations, seeks, pauses, a manual scroll, resizes and changed settings. Every canvas call with its
exact arguments and paint is compared for every display frame. No device rasterization or frame rate.
"""
from pathlib import Path
import shutil
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
VIEWS = ("LyricsView", "PlaybackRenderWindow")
TESTS = Path(__file__).resolve().parent

work = REPORTS / "lyrics-canvas"
shutil.rmtree(work, ignore_errors=True)
stubs = work / "stubs"
stubs.mkdir(parents=True)
android = str(android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", android, "-d", str(stubs),
                *map(str, sorted((TESTS / "canvas").rglob("*.java")))], check=True)


def build(name, sources):
    classes = work / name
    classes.mkdir()
    # Concatenation as Android's compiler writes it, for the allocation figures.
    subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-XDstringConcat=inline", "-nowarn",
                    "-cp", classpath(stubs, compiled_classes("shared"), android), "-d", str(classes),
                    *map(str, sources), str(TESTS / "LyricsCanvasDriver.java")], check=True)
    return classpath(classes, stubs, compiled_classes("shared"), json_jar(), android)


frozen = work / "frozen"
frozen.mkdir()
for view in VIEWS:
    path = f"shared/src/main/java/kr/ivlis/ivlyricsandroid/{view}.java"
    (frozen / f"{view}.java").write_bytes(subprocess.check_output(["git", "show", f"{BASELINE}:{path}"], cwd=ROOT))
versions = {"baseline": build("baseline", sorted(frozen.glob("*.java"))),
            "candidate": build("candidate", [SHARED / f"{view}.java" for view in VIEWS])}
frames, output = {}, {}
for name, entries in versions.items():
    log = work / f"{name}-frames.txt"
    command = [java_tool("java"), "-cp", entries, "kr.ivlis.ivlyricsandroid.LyricsCanvasDriver"]
    output[name] = (subprocess.check_output(command + [str(log)], text=True)
                    + subprocess.check_output(command + ["measure"], text=True)).splitlines()
    frames[name] = log.read_text().splitlines()

report = [f"Frozen baseline: {BASELINE}"]
failed = False
if len(frames["baseline"]) != len(frames["candidate"]):
    failed = True
    report.append("FAIL: different frame counts")
first = {}
for before, after in zip(frames["baseline"], frames["candidate"]):
    if before != after:
        first.setdefault(before.split()[0], []).append(before)
for scenario, differing in first.items():
    failed = True
    report.append(f"FAIL: {scenario}: {len(differing)} frames show something else, first {differing[0]}")
report += [f"{name}: {line}" for name in versions for line in output[name]]
report.append(f"{len(frames['candidate'])} display frames compared")
(work / "result.txt").write_text("\n".join(report) + "\n")
print("\n".join(report))
raise SystemExit(1 if failed else 0)
