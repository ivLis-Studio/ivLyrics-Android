package kr.ivlis.ivlyricsandroid;

import android.content.ComponentName;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.List;

/** Exercises the standalone launcher, listener lifecycle and Spotify session replacement. */
public final class NotificationRefreshRegression {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        MainActivity activity = new MainActivity();
        NowPlayingService service = new NowPlayingService();
        MediaSessionManager sessions = service.sessions;
        ComponentName listener = new ComponentName(activity, NowPlayingService.class);
        ComponentName other = new ComponentName(activity.getPackageName(), "example.OtherListener");
        service.onCreate();
        NowPlayingService.requestRefresh(activity);
        check(sessions.lookups == 0, "service creation is not a listener connection");

        activity.notifications.grantedListener = other;
        activity.onResume();
        check(NotificationListenerService.rebindRequests == 0, "a different listener's grant does not allow rebinding");
        Build.VERSION.SDK_INT = 26;
        Settings.Secure.enabledListeners = "unrelated/" + activity.getPackageName();
        check(!NowPlayingService.isNotificationAccessEnabled(activity), "Android 8.0 ignores package substrings");
        Settings.Secure.enabledListeners += ":" + listener.packageName() + "/" + listener.className();
        check(NowPlayingService.isNotificationAccessEnabled(activity), "Android 8.0 accepts the exact component");
        Build.VERSION.SDK_INT = 36;

        activity.notifications.grantedListener = listener;
        IvLyricsBridge.embedded = true;
        activity.onResume();
        check(NotificationListenerService.rebindRequests == 0, "embedded activities never request standalone access");
        IvLyricsBridge.embedded = false;

        NotificationListenerService.rejectRebind = true;
        activity.onResume();
        check(NotificationListenerService.rebindRequests == 1, "launch tolerates permission revocation during rebind");
        check(listener.equals(NotificationListenerService.reboundComponent), "rebind targets the runtime QA package");
        NotificationListenerService.rejectRebind = false;
        activity.onResume();
        Handler.drain();
        check(NotificationListenerService.rebindRequests == 1, "a quick resume coalesces with the last request");
        SystemClock.timeMs += 6_000;
        Handler.drain();
        check(NotificationListenerService.rebindRequests == 1, "recovery has no periodic retry");
        activity.onResume();
        check(NotificationListenerService.rebindRequests == 2, "a later resume can recover a still disconnected listener");

        service.notifications.grantedListener = listener;
        service.onListenerConnected();
        service.onListenerConnected();
        check(sessions.registrations == 1 && sessions.lookups == 1, "connection subscribes and reads sessions once");
        SystemClock.timeMs += 6_000;
        activity.onResume();
        check(NotificationListenerService.rebindRequests == 2, "a connected listener skips rebind");

        checkNotificationRefresh(service, sessions);
        checkSpotifyRestart(sessions);

        MediaController staleController = new MediaController("com.spotify.music", "stale", "Stale song");
        sessions.changeSessions(staleController);
        MediaController.Callback staleCallback = staleController.callback;
        MediaSessionManager.OnActiveSessionsChangedListener staleSessionListener = sessions.listener;
        service.onNotificationPosted(new StatusBarNotification("com.spotify.music"));
        int lookupsBeforeDisconnect = sessions.lookups;
        service.onListenerDisconnected();
        check(sessions.listener == null && staleController.callback == null, "disconnect unregisters both callbacks");
        check(NowPlayingService.getLatestSnapshot() == null, "disconnect clears the last player snapshot");
        NowPlayingService.requestRefresh(activity);
        staleCallback.onMetadataChanged(staleController.getMetadata());
        staleSessionListener.onActiveSessionsChanged(List.of(staleController));
        service.onNotificationPosted(new StatusBarNotification("com.spotify.music"));
        service.onDestroy();
        Handler.drain();
        check(NowPlayingService.getLatestSnapshot() == null, "late callbacks cannot restore a stale snapshot");
        check(sessions.lookups == lookupsBeforeDisconnect, "disconnect cancels pending refresh work");
        check(NotificationListenerService.rebindRequests == 3, "disconnect and destruction request a single rebind");

        NowPlayingService restored = new NowPlayingService();
        restored.onCreate();
        restored.onListenerConnected();
        restored.sessions.changeSessions(new MediaController("com.spotify.music", "restored", "Restored song"));
        Handler.drain();
        check("Restored song".equals(NowPlayingService.getLatestSnapshot().title), "rebind restores session tracking");
        SystemClock.timeMs += 6_000;
        restored.onListenerDisconnected();
        Handler.drain();
        check(NotificationListenerService.rebindRequests == 3, "disconnect after revocation does not request access");
        restored.onDestroy();
        System.out.println("PASS " + checks + " checks: listener recovery, Spotify restart and bounded refreshes");
    }

    private static void checkNotificationRefresh(NowPlayingService service, MediaSessionManager sessions) {
        int initialLookups = sessions.lookups;
        for (String other : new String[]{"com.whatsapp", "com.android.providers.downloads", "kr.ivlis.ivlyricsandroid",
                "com.spotifyfake.player", ""}) {
            service.onNotificationPosted(new StatusBarNotification(other));
            service.onNotificationRemoved(new StatusBarNotification(other));
            Handler.drain();
        }
        check(sessions.lookups == initialLookups, "another app's notification does not re-read the media sessions");
        service.onNotificationPosted(new StatusBarNotification("com.spotify.music"));
        check(sessions.lookups == initialLookups + 1, "a Spotify notification re-reads the sessions at once");
        Handler.drain();
        check(sessions.lookups == initialLookups + 4, "and three more times in the follow-up burst");
        service.onNotificationPosted(new StatusBarNotification("com.spotify.lite"));
        service.onNotificationPosted(new StatusBarNotification("com.spotify.music"));
        Handler.drain();
        check(sessions.lookups == initialLookups + 9, "closely spaced Spotify events share one follow-up burst");
        service.onNotificationRemoved(new StatusBarNotification("com.spotify.music"));
        check(sessions.lookups == initialLookups + 10, "a removed Spotify notification re-reads the sessions once");
        Handler.drain();
        check(sessions.lookups == initialLookups + 10, "with no follow-up burst");
        service.onNotificationPosted(null);
        Handler.drain();
        check(sessions.lookups == initialLookups + 14, "a notification of unknown origin still refreshes");
    }

    private static void checkSpotifyRestart(MediaSessionManager sessions) {
        int initialLookups = sessions.lookups;
        MediaController first = new MediaController("com.spotify.music", "first", "First song");
        sessions.changeSessions(first);
        check(first.registrations == 1, "Spotify's new session is recognized without a notification");
        MediaController wrapper = new MediaController("com.spotify.music", "first", "First song");
        sessions.changeSessions(wrapper);
        check(first.callback != null && wrapper.registrations == 0, "a fresh wrapper preserves the callback for its token");
        sessions.changeSessions();
        check(first.callback == null && NowPlayingService.getLatestSnapshot() == null,
                "Spotify exit removes its callback and track");
        MediaController second = new MediaController("com.spotify.lite", "reopened", null);
        sessions.changeSessions(second);
        check(second.callback != null, "Spotify reopening subscribes even before metadata arrives");
        second.reportSong("Reopened song");
        check("Reopened song".equals(NowPlayingService.getLatestSnapshot().title),
                "late metadata from the replacement session reaches listeners");
        check(sessions.lookups == initialLookups, "session list events use the supplied controllers without re-querying");
        Handler.drain();
    }
}

