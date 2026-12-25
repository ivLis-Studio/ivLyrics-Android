#!/usr/bin/env python3
"""A page the system recreates goes on as the instance before it left it.

A theme, font size or keyboard change replaces the Activity. The production methods that save, restore
and open its pages run on a stub Activity whose window outlives the instances, as the system's does.
Motion lyrics' hold on the orientation ends with the instance that asked for it. The version of 2.0.34
runs through the same steps and must still show the defects. No device or rendering.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, java_tool

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
PATH = "shared/src/main/java/kr/ivlis/ivlyricsandroid/BaseLyricsActivity.java"
RESTORE = "        if (savedInstanceState != null) restorePages(savedInstanceState);\n"


def declaration(source, signature):
    assert source.count(signature) == 1, signature
    start = source.index(signature)
    cursor = source.index("{", start) + 1
    depth = 1
    while depth:
        depth += (source[cursor] == "{") - (source[cursor] == "}")
        cursor += 1
    return source[start:cursor]


def page(name, source, restores):
    methods = "\n".join(declaration(source, signature) for signature in (
        "protected void onSaveInstanceState(Bundle outState)", "private void holdLandscapeForMotionLyrics(boolean hold)",
        "private void requestOrientationQuietly(int orientation)") + (("private void restorePages(Bundle state)",) if restores else ()))
    # onCreate builds the whole page, so only its last steps run here.
    assert (RESTORE in declaration(source, "protected void onCreate(Bundle savedInstanceState)")) == restores
    return f"""static final class {name} extends Page {{
{methods}
void motionLyrics(boolean show) {{ motionModeVisible = show; holdLandscapeForMotionLyrics(show); }}
void create(Bundle savedInstanceState) {{
{RESTORE if restores else ""}}}
}}"""


work = REPORTS / "page-recreation"
work.mkdir(parents=True, exist_ok=True)
frozen = subprocess.check_output(["git", "show", f"{BASELINE}:{PATH}"], cwd=ROOT, text=True)
test = work / "PageRecreationRegression.java"
test.write_text(Path(__file__).with_name("PageRecreationRegression.java.in").read_text().replace(
    "// INSERT_PAGES", page("Frozen", frozen, False) + "\n"
    + page("Current", (SHARED / "BaseLyricsActivity.java").read_text(), True)))
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-d", str(work), str(test)], check=True)
result = subprocess.run([java_tool("java"), "-cp", str(work), "PageRecreationRegression"],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
