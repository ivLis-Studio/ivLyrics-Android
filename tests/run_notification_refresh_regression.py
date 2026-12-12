#!/usr/bin/env python3
"""Verify standalone listener recovery and session refreshes without a device.

Run the production launcher and listener against a counting notification and media session manager.
"""
from pathlib import Path
import hashlib
import subprocess

from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "notification-refresh"
work.mkdir(parents=True, exist_ok=True)
stubs = {
    "android/app/NotificationManager.java": """
package android.app;
import android.content.ComponentName;
public final class NotificationManager {
    public ComponentName grantedListener;
    public boolean isNotificationListenerAccessGranted(ComponentName listener) {
        return listener.equals(grantedListener);
    }
}
""",
    "android/content/Context.java": """
package android.content;
import android.app.NotificationManager;
import android.media.session.MediaSessionManager;
public class Context {
    public static final String MEDIA_SESSION_SERVICE = "media_session";
    public final MediaSessionManager sessions = new MediaSessionManager();
    public final NotificationManager notifications = new NotificationManager();
    public Object getSystemService(String name) { return MEDIA_SESSION_SERVICE.equals(name) ? sessions : null; }
    public <T> T getSystemService(Class<T> type) { return type.cast(notifications); }
    public ContentResolver getContentResolver() { return null; }
    public String getPackageName() { return "kr.ivlis.ivlyricsandroid.qa"; }
    public Context getApplicationContext() { return this; }
}
""",
    "android/content/ComponentName.java": """
package android.content;
public record ComponentName(String packageName, String className) {
    public ComponentName(Context context, Class<?> type) { this(context.getPackageName(), type.getName()); }
    public static ComponentName unflattenFromString(String value) {
        String[] parts = value.split("/", -1);
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null;
        String className = parts[1].startsWith(".") ? parts[0] + parts[1] : parts[1];
        return new ComponentName(parts[0], className);
    }
}
""",
    "android/os/Build.java": """
package android.os;
public final class Build {
    public static final class VERSION { public static int SDK_INT = 36; }
    public static final class VERSION_CODES { public static final int O_MR1 = 27; }
}
""",
    "android/os/SystemClock.java": """
package android.os;
public final class SystemClock {
    public static long timeMs = 1;
    public static long uptimeMillis() { return timeMs; }
    public static long elapsedRealtime() { return timeMs; }
}
""",
    "android/provider/Settings.java": """
package android.provider;
import android.content.ContentResolver;
public final class Settings {
    public static final class Secure {
        public static String enabledListeners;
        public static String getString(ContentResolver resolver, String name) { return enabledListeners; }
    }
}
""",
    "android/media/MediaMetadata.java": """
package android.media;
import android.graphics.Bitmap;
import java.util.Set;
public record MediaMetadata(String title) {
    private static final String TITLE = "android.media.metadata.TITLE";
    public Set<String> keySet() { return Set.of(TITLE); }
    public CharSequence getText(String key) { return TITLE.equals(key) ? title : null; }
    public long getLong(String key) { return 0L; }
    public Bitmap getBitmap(String key) { return null; }
    public MediaDescription getDescription() { return null; }
}
""",
    "android/media/session/MediaController.java": """
package android.media.session;
import android.media.MediaMetadata;
import android.os.Bundle;
import android.os.Handler;
public final class MediaController {
    private final String packageName;
    private final MediaSession.Token token;
    private MediaMetadata metadata;
    public int registrations;
    public Callback callback;
    public MediaController(String packageName, String sessionId, String title) {
        this.packageName = packageName;
        token = new MediaSession.Token(sessionId);
        metadata = title == null ? null : new MediaMetadata(title);
    }
    public String getPackageName() { return packageName; }
    public MediaMetadata getMetadata() { return metadata; }
    public PlaybackState getPlaybackState() { return new PlaybackState(); }
    public Bundle getExtras() { return null; }
    public CharSequence getQueueTitle() { return null; }
    public TransportControls getTransportControls() { return null; }
    public MediaSession.Token getSessionToken() { return token; }
    public void reportSong(String title) {
        metadata = new MediaMetadata(title);
        if (callback != null) callback.onMetadataChanged(metadata);
    }
    public void registerCallback(Callback callback, Handler handler) {
        registrations++;
        this.callback = callback;
    }
    public void unregisterCallback(Callback callback) {
        if (this.callback == callback) this.callback = null;
    }
    public abstract static class Callback {
        public void onMetadataChanged(MediaMetadata metadata) { }
        public void onPlaybackStateChanged(PlaybackState state) { }
        public void onQueueTitleChanged(CharSequence title) { }
        public void onExtrasChanged(Bundle extras) { }
        public void onSessionDestroyed() { }
    }
    public static final class TransportControls {
        public void play() { }
        public void pause() { }
        public void skipToNext() { }
        public void skipToPrevious() { }
        public void seekTo(long position) { }
    }
}
""",
    "android/media/session/PlaybackState.java": """
package android.media.session;
import android.os.Bundle;
public final class PlaybackState {
    public int getState() { return 3; }  // STATE_PLAYING
    public long getPosition() { return 0L; }
    public long getLastPositionUpdateTime() { return 1L; }
    public float getPlaybackSpeed() { return 1f; }
    public Bundle getExtras() { return null; }
}
""",
    "android/media/session/MediaSession.java": """
package android.media.session;
public final class MediaSession {
    public record Token(String value) { }
}
""",
    "android/media/session/MediaSessionManager.java": """
package android.media.session;
import android.content.ComponentName;
import android.os.Handler;
import java.util.List;
public final class MediaSessionManager {
    public int lookups;
    public int registrations;
    public OnActiveSessionsChangedListener listener;
    private List<MediaController> controllers = List.of();
    public List<MediaController> getActiveSessions(ComponentName listener) { lookups++; return controllers; }
    public void addOnActiveSessionsChangedListener(OnActiveSessionsChangedListener listener,
            ComponentName component, Handler handler) {
        registrations++;
        this.listener = listener;
    }
    public void removeOnActiveSessionsChangedListener(OnActiveSessionsChangedListener listener) {
        if (this.listener == listener) this.listener = null;
    }
    public void changeSessions(MediaController... controllers) {
        this.controllers = List.of(controllers);
        if (listener != null) listener.onActiveSessionsChanged(this.controllers);
    }
    public interface OnActiveSessionsChangedListener {
        void onActiveSessionsChanged(List<MediaController> controllers);
    }
}
""",
    "android/service/notification/StatusBarNotification.java": """
package android.service.notification;
public class StatusBarNotification {
    private final String packageName;
    public StatusBarNotification(String packageName) { this.packageName = packageName; }
    public String getPackageName() { return packageName; }
}
""",
    "android/service/notification/NotificationListenerService.java": """
package android.service.notification;
import android.content.ComponentName;
import android.content.Context;
public abstract class NotificationListenerService extends Context {
    public static int rebindRequests;
    public static ComponentName reboundComponent;
    public static boolean rejectRebind;
    public static void requestRebind(ComponentName component) {
        rebindRequests++;
        reboundComponent = component;
        if (rejectRebind) throw new SecurityException();
    }
    public void onCreate() { }
    public void onDestroy() { onListenerDisconnected(); }
    public void onListenerConnected() { }
    public void onListenerDisconnected() { }
    public void onNotificationPosted(StatusBarNotification sbn) { }
    public void onNotificationRemoved(StatusBarNotification sbn) { }
}
""",
    "kr/ivlis/ivlyricsandroid/BaseLyricsActivity.java": """
package kr.ivlis.ivlyricsandroid;
public class BaseLyricsActivity extends android.content.Context {
    protected void onResume() { }
}
""",
    "kr/ivlis/ivlyricsandroid/IvLyricsBridge.java": """
package kr.ivlis.ivlyricsandroid;
final class IvLyricsBridge {
    static boolean embedded;
    static boolean isEmbedded(android.content.Context context) { return embedded; }
}
""",
    "kr/ivlis/ivlyricsandroid/DistributionChannel.java": """
package kr.ivlis.ivlyricsandroid;
final class DistributionChannel {
    static boolean isGooglePlay(android.content.Context context) { return true; }
}
""",
}
files = []
for name, content in stubs.items():
    path = work / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content)
    files.append(path)
production = SHARED / "NowPlayingService.java"
launcher = ROOT / "app/src/main/java/kr/ivlis/ivlyricsandroid/MainActivity.java"
files += [launcher, ROOT / "tests/android/os/Handler.java", ROOT / "tests/android/os/Looper.java",
          ROOT / "tests/NotificationRefreshRegression.java"]
service_classes = work / "service-classes"
service_classes.mkdir(exist_ok=True)
shared_classpath = classpath(json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", shared_classpath,
                "-d", str(service_classes), str(production)], check=True)
test_classpath = classpath(work, service_classes, shared_classpath)
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", test_classpath,
                "-d", str(work), *map(str, files)], check=True)
result = subprocess.run([java_tool("java"), "-cp", test_classpath, "kr.ivlis.ivlyricsandroid.NotificationRefreshRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
report = ("Production launcher and notification listener recovery with stub Android services.\n"
          f"{production.name} SHA256 {hashlib.sha256(production.read_bytes()).hexdigest()}\n" + result.stdout)
(work / "result.txt").write_text(report)
print(report, end="")
raise SystemExit(result.returncode)

