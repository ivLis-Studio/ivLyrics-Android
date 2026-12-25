#!/usr/bin/env python3
"""The complete production LyricsView shows, frame by frame, what a frozen version showed.

Both versions run on recording Android stubs (tests/canvas) and play the same songs: karaoke and line
timing, every script, effect and speaker, duets, supplements that stream in, interludes, furigana,
annotations, seeks, pauses, a manual scroll, resizes and changed settings. Titles too long for the page
slide through SlidingTextView the same way. Every canvas call with its exact arguments and paint is
compared for every display frame. No device rasterization or frame rate.
Annotated lines must also keep their markers after a resize, which the frozen version lost, and a page
scrolled while paused must return to the current line with animations off, which it did not after a fling.
Titles must stand at the side the page or a right-to-left title begins at, which the frozen one ignored.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
VIEWS = ("LyricsView", "PlaybackRenderWindow", "SlidingTextView")
TESTS = Path(__file__).resolve().parent

work = REPORTS / "lyrics-canvas"
stubs = work / "stubs"
stubs.mkdir(parents=True, exist_ok=True)
android = str(android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", android, "-d", str(stubs),
                *map(str, sorted((TESTS / "canvas").rglob("*.java")))], check=True)


def build(name, sources):
    classes = work / name
    classes.mkdir(exist_ok=True)
    # Concatenation as Android's compiler writes it, for the allocation figures.
    subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-XDstringConcat=inline", "-nowarn",
                    "-cp", classpath(stubs, compiled_classes("shared"), android), "-d", str(classes),
                    *map(str, sources), str(TESTS / "LyricsCanvasDriver.java")], check=True)
    return classpath(classes, stubs, compiled_classes("shared"), json_jar(), android)


frozen = work / "frozen"
frozen.mkdir(exist_ok=True)
for view in VIEWS:
    path = f"shared/src/main/java/kr/ivlis/ivlyricsandroid/{view}.java"
    (frozen / f"{view}.java").write_bytes(subprocess.check_output(["git", "show", f"{BASELINE}:{path}"], cwd=ROOT))
versions = {"baseline": build("baseline", sorted(frozen.glob("*.java"))),
            "candidate": build("candidate", [SHARED / f"{view}.java" for view in VIEWS])}
frames, output, lost_markers, stranded, misplaced = {}, {}, {}, {}, {}
for name, entries in versions.items():
    log = work / f"{name}-frames.txt"
    command = [java_tool("java"), "-cp", entries, "kr.ivlis.ivlyricsandroid.LyricsCanvasDriver"]
    output[name] = (subprocess.check_output(command + [str(log)], text=True)
                    + subprocess.check_output(command + ["measure"], text=True)).splitlines()
    frames[name] = log.read_text().splitlines()
    lost_markers[name] = int(subprocess.check_output(command + ["markers"], text=True))
    stranded[name] = int(subprocess.check_output(command + ["scrolls"], text=True))
    misplaced[name] = int(subprocess.check_output(command + ["titles"], text=True))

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
# Rows wrapped ahead after a resize used to replace the annotated ones: their [n] markers were gone.
report.append(f"annotated lines without their marker after a resize: {lost_markers['baseline']} -> {lost_markers['candidate']}")
if lost_markers["candidate"] or not lost_markers["baseline"]:
    failed = True
    report.append("FAIL: annotation markers")
# A finger scroll gives way to the current line after four seconds, also with no frame to notice it.
report.append(f"paused scrolls that never return with animations off: {stranded['baseline']} -> {stranded['candidate']}")
if stranded["candidate"] or not stranded["baseline"]:
    failed = True
    report.append("FAIL: return to playback")
report.append(f"titles at the wrong side in right-to-left text or layout: {misplaced['baseline']} -> {misplaced['candidate']}")
if misplaced["candidate"] or not misplaced["baseline"]:
    failed = True
    report.append("FAIL: right-to-left titles")
report += [f"{name}: {line}" for name in versions for line in output[name]]
report.append(f"{len(frames['candidate'])} display frames compared")
(work / "result.txt").write_text("\n".join(report) + "\n")
print("\n".join(report))
raise SystemExit(1 if failed else 0)
