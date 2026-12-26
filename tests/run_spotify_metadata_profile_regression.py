#!/usr/bin/env python3
"""Exercise the production TrackV4 request and response path with JVM fixtures."""
import subprocess
import tempfile
from pathlib import Path

from regression_runtime import MODULE, ROOT, java_tool


SOURCES = {
    "android/os/Handler.java": """package android.os;
import java.util.ArrayDeque;
public final class Handler {
    private static final ArrayDeque<Runnable> QUEUE = new ArrayDeque<>();
    public Handler(Looper looper) {}
    public boolean post(Runnable task) { return QUEUE.add(task); }
    public boolean postDelayed(Runnable task, long delay) { return true; }
    public static void drain() { while (!QUEUE.isEmpty()) QUEUE.remove().run(); }
}""",
    "android/os/SystemClock.java": """package android.os;
public final class SystemClock { public static long elapsedRealtime() { return 1; } }""",
    "android/util/Log.java": """package android.util;
public final class Log {
    public static int i(String tag, String text) { return 0; }
    public static int w(String tag, String text) { return 0; }
}""",
    "android/media/MediaMetadata.java": "package android.media; public final class MediaMetadata {}",
    "android/media/session/MediaController.java": """package android.media.session;
import android.media.MediaMetadata;
import android.os.Handler;
public class MediaController {
    public void registerCallback(Callback callback, Handler handler) {}
    public static class Callback {
        public void onMetadataChanged(MediaMetadata metadata) {}
        public void onSessionDestroyed() {}
    }
}""",
    "android/media/session/MediaSession.java": """package android.media.session;
public class MediaSession { public MediaController getController() { return new MediaController(); } }""",
    "io/reactivex/rxjava3/functions/Consumer.java": """package io.reactivex.rxjava3.functions;
public interface Consumer { void accept(Object value); }""",
    "io/reactivex/rxjava3/functions/Action.java": """package io.reactivex.rxjava3.functions;
public interface Action { void run(); }""",
    "io/reactivex/rxjava3/disposables/Disposable.java": """package io.reactivex.rxjava3.disposables;
public interface Disposable { void dispose(); }""",
    "io/reactivex/rxjava3/core/Observable.java": """package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.functions.*;
import java.util.concurrent.TimeUnit;
public final class Observable {
    private Consumer success;
    public boolean disposed;
    public Observable timeout(long count, TimeUnit unit) {
        if (count != 12 || unit != TimeUnit.SECONDS) throw new AssertionError("timeout");
        return this;
    }
    public Disposable subscribe(Consumer next, Consumer failure, Action complete) {
        success = next;
        return () -> disposed = true;
    }
    // Allow a late callback after disposal to exercise the module's generation check.
    public void emit(Object value) { success.accept(value); }
}""",
    "kr/ivlis/ivlyricsandroid/TrackSnapshot.java": """package kr.ivlis.ivlyricsandroid;
final class TrackSnapshot {
    final String mediaId, isrc;
    TrackSnapshot(String uri, String code) { mediaId = uri; isrc = code; }
}""",
    "kr/ivlis/ivlyricsandroid/NowPlayingService.java": """package kr.ivlis.ivlyricsandroid;
import java.util.function.Consumer;
final class NowPlayingService {
    static TrackSnapshot current;
    static Consumer<TrackSnapshot> listener;
    static int enrichments;
    static java.util.function.UnaryOperator<String> hostIsrcs = mediaId -> "";
    static void register(Consumer<TrackSnapshot> observer) { listener = observer; }
    static TrackSnapshot getLatestSnapshot() { return current; }
    static void publish(String uri) {
        current = new TrackSnapshot(uri, "");
        if (listener != null) listener.accept(current);
    }
    static void enrichEmbeddedIsrc(String uri, String isrc) {
        if (!current.mediaId.equals(uri)) throw new AssertionError("wrong player track");
        current = new TrackSnapshot(uri, isrc);
        enrichments++;
    }
}""",
    "fixture/Host.java": """package fixture;
import io.reactivex.rxjava3.core.Observable;
public final class Host {
    public static String uri;
    public static Class<?> track;
    public static Observable stream;
    public static int queries;
    public static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}""",
    "kr/ivlis/ivlyricsandroid/SpotifyMetadataProfileRegression.java": """package kr.ivlis.ivlyricsandroid;
import android.os.Handler;
import fixture.Host;
import io.reactivex.rxjava3.core.Observable;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import static fixture.Host.check;

public final class SpotifyMetadataProfileRegression {
    private static String uri(int suffix) { return "spotify:track:" + String.format(Locale.ROOT, "%022d", suffix); }
    private record OtherId(String a, String b) {}

    public static void main(String[] args) throws Exception {
        String version = args[0];
        Class<?> client = Class.forName(args[1]);
        Method request = SpotifyMetadataProfile.forVersion(version).requestMethod(client.getClassLoader());
        check(request.getDeclaringClass() == client && request.getName().equals("b"), "hook target");
        check(request.getParameterTypes()[0] == Class.forName(args[2]), "request type");
        check(SpotifyMetadataProfile.forVersion("9.2.4.2660") == null, "unverified version");
        check(SpotifyMetadataProfile.forVersion("unknown") == null, "unknown version");
        Class<?> track = Class.forName(args[3]);
        Object id = Class.forName(args[4]).getConstructor(String.class, String.class)
            .newInstance("jp-abc-0000001", "ISRC");
        List<?> ids = version.equals("9.1.80.2221") ? List.of(id)
            : Arrays.asList(null, new OtherId("USXYZ0000002", "ISRC"), id);
        Object relinked = track.getConstructor(String.class, List.class).newInstance(uri(2), ids);
        var response = Class.forName(args[5]).getConstructor(String.class, Object.class);

        NowPlayingService.publish(uri(1));
        SpotifyMetadataBridge.onMetadataClient(new Object());
        Handler.drain();
        check(Host.queries == 0, "unrecognized client");
        SpotifyMetadataBridge.onMetadataClient(client.getConstructor().newInstance());
        Handler.drain();
        check(Host.queries == 1 && Host.uri.equals(uri(1)) && Host.track == track, "TrackV4 query");
        Observable first = Host.stream;
        first.emit(response.newInstance(uri(3), relinked));
        first.emit(response.newInstance(uri(1), null));
        Handler.drain();
        check(NowPlayingService.enrichments == 0 && !first.disposed, "ignore unrelated and loading responses");

        first.emit(response.newInstance(uri(1), relinked));
        Handler.drain();
        check(first.disposed && NowPlayingService.current.isrc.equals("JPABC0000001"), "relinked ISRC");
        NowPlayingService.publish(uri(2));
        Handler.drain();
        check(NowPlayingService.current.isrc.equals("JPABC0000001") && Host.queries == 1, "canonical cache");

        NowPlayingService.publish(uri(4));
        Handler.drain();
        Observable cancelled = Host.stream;
        NowPlayingService.publish(uri(5));
        Handler.drain();
        check(cancelled.disposed && Host.queries == 3 && Host.uri.equals(uri(5)), "cancel switched track");
        cancelled.emit(response.newInstance(uri(4), relinked));
        Handler.drain();
        check(NowPlayingService.current.isrc.isEmpty() && !Host.stream.disposed, "ignore stale generation");
        System.out.println("SPOTIFY_METADATA_PROFILE_PASSED " + version);
    }
}""",
}

PROFILES = [
    ("9.1.80.2221", "w1x", "yh", "kotlin.jvm.functions.Function1", "x181", "fs61",
     "LegacyId", "LegacyBuilder", "LegacyResponse", "LegacyResult"),
    ("9.2.4.2659", "rk20", "nh", "p.bn50", "vel1", "zvj1", "xvj1", "nl20", "ul20", "rl20"),
    ("9.2.6.2785", "zw20", "yg", "p.xy50", "j2m1", "cjk1", "ajk1", "wx20", "dy20", "ay20"),
    ("9.2.8.2987", "wd30", "ch", "p.ci60", "dkn1", "q0m1", "o0m1", "te30", "af30", "xe30"),
    ("9.2.12.3767", "f640", "ah", "p.db70", "r3p1", "ghn1", "ehn1", "d740", "k740", "h740"),
]


def host_sources(profile):
    version, client, request, function_type, unit, track, id_type, builder, response, result = profile
    function_package, function = function_type.rsplit(".", 1)
    builder_type, builder_return = ("void", "") if version == "9.1.80.2221" else ("boolean", "return true;")
    return {
        function_type.replace(".", "/") + ".java":
            f"package {function_package}; public interface {function} {{ Object invoke(Object value); }}",
        f"p/{unit}.java": f"package p; public final class {unit} {{ public static final {unit} a = new {unit}(); }}",
        f"p/{builder}.java": f"""package p;
public final class {builder} {{
    public {builder_type} a(String uri, Class<?> track, boolean option) {{
        fixture.Host.check(!option, "TrackV4 option");
        fixture.Host.uri = uri;
        fixture.Host.track = track;
        {builder_return}
    }}
}}""",
        f"p/{request}.java": f"""package p;
public final class {request} {{
    public {request}(String label, boolean option, {function_type} builder) {{
        fixture.Host.check(label.equals("ivlyrics-isrc") && !option, "request options");
        fixture.Host.check(builder.invoke(new {builder}()) == {unit}.a, "host Kotlin Unit singleton");
    }}
}}""",
        f"p/{client}.java": f"""package p;
import fixture.Host;
import io.reactivex.rxjava3.core.Observable;
public final class {client} {{
    public Observable b({request} request) {{ Host.queries++; return Host.stream = new Observable(); }}
}}""",
        f"p/{track}.java": f"""package p;
import java.util.List;
public final class {track} {{
    public final String a;
    public final List<?> j;
    public {track}(String uri, List<?> ids) {{ a = uri; j = ids; }}
}}""",
        f"p/{id_type}.java": f"package p; public record {id_type}(String a, String b) {{}}",
        f"p/{result}.java": f"package p; public record {result}(String a, Object b) {{}}",
        f"p/{response}.java": f"""package p;
public final class {response} {{
    private final {result} result;
    public {response}(String uri, Object track) {{ result = new {result}(uri, track); }}
    public {result} a(Class<?> track, String uri) {{
        fixture.Host.check(track == fixture.Host.track && uri.equals(fixture.Host.uri), "result lookup");
        return result;
    }}
}}""",
    }


with tempfile.TemporaryDirectory(prefix="ivlyrics-spotify-metadata-test-") as directory:
    work = Path(directory)
    for profile in PROFILES:
        SOURCES.update(host_sources(profile))
    files = [ROOT / "tests/android/os/Looper.java"] + [
        MODULE / name for name in ("SpotifyMetadataProfile.java", "SpotifyNativeMetadataClient.java",
                                   "SpotifyMetadataBridge.java", "NativeTrackIdentity.java")
    ]
    for name, source in SOURCES.items():
        path = work / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(source, encoding="utf-8")
        files.append(path)
    subprocess.run([java_tool("javac"), "--release", "17", "-d", str(work), *map(str, files)], check=True)
    for version, client, request, _, _, track, id_type, _, response, _ in PROFILES:
        subprocess.run([java_tool("java"), "-cp", str(work),
                        "kr.ivlis.ivlyricsandroid.SpotifyMetadataProfileRegression",
                        version, *[f"p.{name}" for name in (client, request, track, id_type, response)]], check=True)
