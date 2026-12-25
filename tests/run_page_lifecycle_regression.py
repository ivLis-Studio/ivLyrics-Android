#!/usr/bin/env python3
"""A lyrics page follows playback only while it shows, picture-in-picture included.

The production lifecycle methods and playback clock of BaseLyricsActivity run on a stub Activity
with a hand-stepped vsync. A page in picture-in-picture is paused yet keeps its frame clock, its
playback listener and its foreground mark. Closing that window only stops the Activity: then all
three end. Turning the screen off and on restores them, with or without a resume. The version of
2.0.34 kept them after the window had closed. Before Android 10 the same holds for the window of a
split screen that is not in use, where 2.0.34 stood still. A closed page that Android stops late must
not take the foreground mark from the page opened since. No device or player.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, java_tool

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
PATH = "shared/src/main/java/kr/ivlis/ivlyricsandroid/BaseLyricsActivity.java"


def declaration(source, signature):
    assert source.count(signature) == 1, signature
    start = source.index(signature)
    cursor = source.index("{", start) + 1
    depth = 1
    while depth:
        depth += (source[cursor] == "{") - (source[cursor] == "}")
        cursor += 1
    return source[start:cursor]


def page(name, source, signatures):
    clock = source[source.index("    private boolean playbackClockActive;"):
                   source.index("    private LyricsActivityHost lyricsActivityHost;")]
    methods = "\n".join(declaration(source, signature) for signature in signatures)
    return f"static final class {name} extends Page {{\n{clock}\n{methods}\n}}"


work = REPORTS / "page-lifecycle"
work.mkdir(parents=True, exist_ok=True)
frozen = subprocess.check_output(["git", "show", f"{BASELINE}:{PATH}"], cwd=ROOT, text=True)
common = ("protected void onResume()", "protected void onPause()",
          "public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig)",
          "private boolean isPictureInPictureUiActive()")
overlay = (SHARED / "SpotifyShortcutOverlayController.java").read_text()
foreground = overlay[overlay.index("    private static volatile boolean appForeground;"):
                     overlay.index("    private static volatile boolean spotifyNowPlayingForeground;")] + declaration(
    overlay, "static void setIvLyricsForeground(Object page, boolean foreground)")
test = work / "PageLifecycleRegression.java"
test.write_text(Path(__file__).with_name("PageLifecycleRegression.java.in").read_text().replace(
    "// INSERT_FOREGROUND", foreground).replace(
    "// INSERT_PAGES", page("Frozen", frozen, common) + "\n" + page("Current", (SHARED / "BaseLyricsActivity.java").read_text(), common + (
        "protected void onStart()", "protected void onStop()", "private void stopFollowingPlayback()",
        "private boolean showsWhilePaused()"))))
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-d", str(work), str(test)], check=True)
result = subprocess.run([java_tool("java"), "-cp", str(work), "PageLifecycleRegression"],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
