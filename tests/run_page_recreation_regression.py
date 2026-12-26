#!/usr/bin/env python3
"""A page the system recreates goes on as the instance before it left it.

A theme, font size or keyboard change replaces the Activity. The production methods that save, restore
and open its pages run on a stub Activity whose window outlives the instances, as the system's does.
An open lyrics page is open again and a closed one stays closed, whatever intent first launched the app.
In picture-in-picture, where the system tells the new instance nothing, it shows that window's page.
Motion lyrics' hold on the orientation ends with the instance that asked for it. The version of 2.0.34
runs through the same steps and must still show the defects. The page inside Spotify stands in its place
at once, without sliding up again, and slides down when it is closed. No device or rendering.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, java_tool

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
PATH = "shared/src/main/java/kr/ivlis/ivlyricsandroid/BaseLyricsActivity.java"
LAUNCH = "        handleLaunchIntent(getIntent());\n"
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
        "private void requestOrientationQuietly(int orientation)", "private void handleLaunchIntent(Intent intent)",
        "private void consumeOpenLyricsPageRequest()", "private void reopenLyricsPageAfterMotionMode()",
        "private boolean isPictureInPictureUiActive()",
        "public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig)")
        + (("private void restorePages(Bundle state)",) if restores else ()))
    # They are called through the stub page.
    for called in ("void handleLaunchIntent(Intent", "void consumeOpenLyricsPageRequest(",
                   "void reopenLyricsPageAfterMotionMode(", "boolean isPictureInPictureUiActive("):
        methods = methods.replace("private " + called, called)
    # onCreate builds the whole page, so only its last steps run here.
    created = declaration(source, "protected void onCreate(Bundle savedInstanceState)")
    assert (LAUNCH + RESTORE in created) == restores and LAUNCH in created
    return f"""static final class {name} extends Page {{
{methods}
void motionLyrics(boolean show) {{
    if (show) {{
        lyricsPageOpenBeforeMotionMode = !embedded && lyricsPageVisible && !isLandscapeLayout();
        if (!embedded) showLyricsPage(false);
    }}
    motionModeVisible = show;
    holdLandscapeForMotionLyrics(show);
}}
void create(Bundle savedInstanceState) {{
{LAUNCH}{RESTORE if restores else ""}}}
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
if result.returncode:
    raise SystemExit(result.returncode)


def body(path):
    """A top-level type as a nested one, so that it finds the stubs beside it."""
    text = path.read_text()
    text = text[text.index("public "):]
    return "static " + text.removeprefix("public ")


module = ROOT / "spotify-module/src/main/java/dev/ivlyrics/spotify"
activity = (module / "SpotifyLyricsActivity.java").read_text()
page_methods = [declaration(activity, signature) for signature in (
    "@Override protected void onCreate(Bundle savedInstanceState)",
    "@Override protected LyricsActivityHost createLyricsActivityHost(View root)") if signature in activity]
sheet = work / "SpotifySheetRecreationRegression.java"
sheet.write_text(Path(__file__).with_name("SpotifySheetRecreationRegression.java.in").read_text().replace(
    "// INSERT_SHEET", body(SHARED / "LyricsActivityHost.java") + body(module / "LyricsSheetTransition.java")).replace(
    "// INSERT_PAGE", "boolean recreated;\n" + "\n".join(page_methods)))
cp = classpath(work, android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", cp, "-d", str(work), str(sheet)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "SpotifySheetRecreationRegression"],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(work / "sheet-result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
