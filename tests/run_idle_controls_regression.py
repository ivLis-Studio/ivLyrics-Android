#!/usr/bin/env python3
"""Controls that hide after a few idle seconds stay on screen while a screen reader is in use.

TalkBack turns a finger's touches into hover events, so the touch that brings hidden controls back
never reaches the page. The production idle code of the pronunciation-first button, Spotify's vocal
control and the landscape player controls runs on a hand-stepped clock: with touch exploration on
nothing hides, without it everything still hides and returns as before. The code of 2.0.34 hid the
controls from both. No device, TalkBack or drawing.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, REPORTS, java_tool

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
SHARED = "shared/src/main/java/kr/ivlis/ivlyricsandroid/"
BUTTONS = {"Pronunciation": SHARED + "PronunciationFirstButton.java",
           "Vocal": "spotify-module/src/main/java/dev/ivlyrics/spotify/SpotifyKaraokeToolbar.java"}


def declaration(source, signature):
    assert source.count(signature) == 1, signature
    start = source.index(signature)
    cursor = source.index("{", start) + 1
    depth = 1
    while depth:
        depth += (source[cursor] == "{") - (source[cursor] == "}")
        cursor += 1
    return source[start:cursor]


def field(source, start):
    """A field's declaration through the end of its initializer, which may hold a block."""
    assert source.count(start) == 1, start
    begin = cursor = source.index(start)
    depth = 0
    while source[cursor] != ";" or depth:
        depth += (source[cursor] in "({") - (source[cursor] in ")}")
        cursor += 1
    return source[begin:cursor + 1]


def button(name, source):
    return (f"static final class {name} extends Control {{\n    private static final long IDLE_HIDE_MS = 3000L;\n"
            + field(source, "    private final Runnable hideWhenIdle") + "\n"
            + declaration(source, "    void revealTemporarily()") + "\n}\n")


def page(name, source):
    methods = "\n".join(declaration(source, signature) for signature in (
        "private boolean landscapeControlsAutoHideEnabled()", "private void applyLandscapeControlsAutoHideSetting()",
        "private boolean handleLandscapeControlTouch(MotionEvent event)", "private void scheduleLandscapeControlsAutoHide()"))
    listener = field(source, "    private final AccessibilityManager.TouchExplorationStateChangeListener")
    runnable = "    private final Runnable landscapeControlsAutoHideRunnable = () -> setLandscapeControlsVisible(false, true);\n"
    assert source.count(runnable) == 1
    return f"static final class {name} extends Page {{\n{runnable}{listener}\n{methods}\n" + (
        "    boolean touch(int action) { return handleLandscapeControlTouch(new MotionEvent(action)); }\n"
        "    void screenReader(boolean on) { TalkBack.on = on; onboardingTouchExplorationListener.onTouchExplorationStateChanged(on); }\n"
        "    void resume() { applyLandscapeControlsAutoHideSetting(); }\n}\n")


def version(suffix, read):
    return ("".join(button(name + suffix, read(path)) for name, path in BUTTONS.items())
            + page("Landscape" + suffix, read(SHARED + "BaseLyricsActivity.java")))


frozen = version("Frozen", lambda path: subprocess.check_output(["git", "show", f"{BASELINE}:{path}"], cwd=ROOT, text=True))
current = version("", lambda path: (ROOT / path).read_text())
work = REPORTS / "idle-controls"
work.mkdir(parents=True, exist_ok=True)
test = work / "IdleControlsRegression.java"
test.write_text(Path(__file__).with_name("IdleControlsRegression.java.in").read_text().replace(
    "// INSERT_CONTROLS", frozen + current))
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-d", str(work), str(test)], check=True)
result = subprocess.run([java_tool("java"), "-cp", str(work), "IdleControlsRegression"],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
