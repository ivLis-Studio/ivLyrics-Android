#!/usr/bin/env python3
"""The player keeps its playing order in right-to-left languages.

Playback runs from left to right everywhere: the bar fills that way and the icons point that way, so
the times under the bar and the transport buttons must not be mirrored with the rest of the page. The
production code that builds both rows, upright and sideways, runs on stub views that order a row's
children as Android does. The version of 2.0.34 is built the same way and must still mirror them.
"""
from pathlib import Path
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, java_tool

BASELINE = "61e6dc862174b8de9650ea758f55651077aa0505"
PATH = "shared/src/main/java/kr/ivlis/ivlyricsandroid/BaseLyricsActivity.java"


def rows(name, source):
    """Both page builders' statements from the times under the bar to the last transport button."""
    builders = []
    start = 0
    for method, parent in (("upright", "main"), ("sideways", "landscapeControls")):
        begin = source.index("        LinearLayout times = new LinearLayout(this);", start)
        last = "        controls.addView(nextButton, "
        end = source.index("\n", source.index(last, begin)) + 1
        builders.append(f"    void {method}(LinearLayout {parent}) {{\n{source[begin:end]}    }}\n")
        start = end
    assert "LinearLayout times = new LinearLayout(this);" not in source[start:]
    return f"static final class {name} extends Page {{\n" + "".join(builders) + "}\n"


work = REPORTS / "player-rtl"
work.mkdir(parents=True, exist_ok=True)
frozen = subprocess.check_output(["git", "show", f"{BASELINE}:{PATH}"], cwd=ROOT, text=True)
test = work / "PlayerRtlRegression.java"
test.write_text(Path(__file__).with_name("PlayerRtlRegression.java.in").read_text().replace(
    "// INSERT_ROWS", rows("Frozen", frozen) + rows("Current", (SHARED / "BaseLyricsActivity.java").read_text())))
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-d", str(work), str(test)], check=True)
result = subprocess.run([java_tool("java"), "-cp", str(work), "PlayerRtlRegression"],
                        text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)
