#!/usr/bin/env python3
"""Run production local-override bridge invalidation, page opening, engine routing and the hand-over of
lyrics between the player's card and the page with controlled collaborators."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, java_tool

source = (SHARED / "IvLyricsBridge.java").read_text()
page = (SHARED / "BaseLyricsActivity.java").read_text()

def declaration(signature, start=0, text=source):
    begin = text.index(signature, start)
    cursor = text.index("{", begin) + 1
    depth = 1
    while depth:
        depth += (text[cursor] == "{") - (text[cursor] == "}")
        cursor += 1
    return text[begin:cursor]

def delivery(signature, shown):
    """What a delivery changes before it reaches the views, which are a list here."""
    body = declaration(signature, text=page)
    return body[:body.index('lyricsLoadingProviderName = "";')] + f"show({shown}); }}"

# Of a change of track or its metadata only the steps that decide on a lookup run here.
changed = declaration("public void onNowPlayingChanged(TrackSnapshot snapshot)", text=page)
enriched = changed[changed.index("boolean embeddedMetadataEnriched"):].split(";", 1)[0] + ";"
lookup = declaration("if (lyricsRepository != null) {\n                boolean localOverride", text=changed)
refresh = changed.split(lookup, 1)[1].split("}", 1)[1].split("updateYouTubeBackgroundPlaybackState();", 1)[0]

engine = source.index("private static final class Engine")
methods = {
    "OBSERVER": declaration("private static void observeLocalLyrics(Context context)"),
    "OPEN": declaration("public static void openLyrics(Context context)"),
    "FOREGROUND": declaration("static void setLyricsPageForeground(BaseLyricsActivity activity, boolean visible)"),
    "CHANGE": declaration("private static void onLocalLyricsChanged(String changedKey)"),
    "PUBLISH": declaration("static void publishLyrics(TrackSnapshot track, LyricsResult result, String sourceLanguage)"),
    "CACHED": declaration("static LyricsResult cachedLyrics(TrackSnapshot track)"),
    "AWAIT": declaration("static boolean awaitCardLyrics(TrackSnapshot track)"),
    "FINISHED": declaration("static LyricsResult finishedCardLyrics(TrackSnapshot track)"),
    "MATCHES": declaration("private static boolean metadataMatches(TrackSnapshot track, LyricsResult result)"),
    "ENGINE_CHANGE": declaration("void onLocalLyricsChanged(String changedKey)", engine),
    "PLAYBACK": declaration("@Override public void onNowPlayingChanged(TrackSnapshot next)", engine),
    "ACCEPT": declaration("void acceptShared(TrackSnapshot shared, LyricsResult value, String language)", engine),
    "VALID": declaration("boolean valid(long request, String callbackKey)", engine),
    "RENDER": declaration("void renderCards()", engine),
    "PAGE_ENRICHED": enriched,
    "PAGE_LOOKUP": lookup,
    "PAGE_REFRESH": refresh,
    "PAGE_LOADED": delivery("public void onLyricsLoaded(String trackKey, LyricsResult result)", "result"),
    "PAGE_ERROR": delivery("public void onLyricsError(String trackKey, String message)", "LyricsResult.empty(message)"),
    "PAGE_MANUAL": delivery("public void onManualLrclibLyricsLoaded(String trackKey, LyricsResult result)", "result"),
    "PAGE_SHARED": declaration("void acceptSharedLyrics(String trackKey, LyricsResult result)", text=page),
    "PAGE_ACCEPT": declaration("boolean acceptEmbeddedLyrics(String trackKey, LyricsResult result)", text=page),
    "PAGE_RELOAD": declaration("private void reloadCurrentLyricsFromSettings()", text=page),
}
fixture = (ROOT / "tests/LocalLyricsBridgeRegression.java.in").read_text()
for name, body in methods.items():
    # Page and bridge are one class here.
    fixture = fixture.replace("// INSERT_" + name + "\n", body.replace("IvLyricsBridge.", "") + "\n")
work = REPORTS / "local-lyrics-bridge"
work.mkdir(parents=True, exist_ok=True)
test = work / "LocalLyricsBridgeRegression.java"
test.write_text(fixture)
subprocess.run([java_tool("javac"), "-d", str(work), str(test)], check=True)
subprocess.run([java_tool("java"), "-cp", str(work), "LocalLyricsBridgeRegression"], check=True, timeout=20)
