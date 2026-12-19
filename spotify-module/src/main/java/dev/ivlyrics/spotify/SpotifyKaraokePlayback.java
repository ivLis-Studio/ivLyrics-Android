package dev.ivlyrics.spotify;

import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Read-only Spotify playback gates for its native karaoke service. */
public final class SpotifyKaraokePlayback {
    public interface Listener {
        void onPlayback(boolean known, boolean allowed, String reason);
    }

    private static final String TAG = "ivLyricsKaraoke";
    private static final String OFFLINE_EXTRA = "com.spotify.music.extra.OFFLINE_MODE";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();
    private static final AtomicBoolean QUEUED = new AtomicBoolean();
    private static boolean attempted;
    private static boolean supported;
    private static volatile boolean useSessionOffline;
    private static boolean offlineKnown;
    private static boolean offline;
    private static boolean qualityKnown;
    private static boolean lowQuality;
    private static long qualityTimestamp = Long.MIN_VALUE;
    private static boolean routeKnown;
    private static boolean local;
    private static volatile NativeGate nativeGate;
    private static Boolean nativeAllowed;

    // MediaController registration and listener ownership are confined to the main thread.
    private static MediaController controller;
    private static MediaController.Callback controllerCallback;
    private static Boolean offlineFromSession;
    private static Boolean offlineFromPlayback;
    private static Listener listener;
    private static Listener deliveredListener;
    private static String deliveredReason;
    private static boolean deliveredKnown;
    private static boolean deliveredAllowed;

    private SpotifyKaraokePlayback() { }

    /** Compatibility failure is isolated from the lyrics UI; no host values are replaced. */
    static synchronized void install(ClassLoader loader, SpotifyHostProfile profile) {
        if (!profile.supportsSingAlong()) return;
        synchronized (LOCK) {
            if (attempted) return;
            attempted = true;
        }
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            if (profile == SpotifyHostProfile.V9_2_12) {
                NativeGate gate = new NativeGate(loader);
                hooks.addAll(XposedBridge.hookAllConstructors(gate.service, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable()) MAIN.post(() -> gate.attach(param.thisObject));
                    }
                }));
                Class<?> availability = Class.forName("p.mwf1", false, loader);
                hooks.addAll(XposedBridge.hookAllConstructors(availability, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable()) SpotifyKaraokeEligibility.onNativeAvailability(param.thisObject);
                    }
                }));
                nativeGate = gate;
                synchronized (LOCK) { supported = true; }
                Log.i(TAG, "Native Sing playback hooks installed (" + hooks.size() + ")");
                return;
            }
            boolean sessionOffline = profile != SpotifyHostProfile.V9_1_80;
            Binding mapping = new Binding(loader, sessionOffline);
            if (mapping.offlineField != null) {
                hooks.addAll(XposedBridge.hookAllConstructors(mapping.offlineField.getDeclaringClass(), new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable()) mapping.readSettings(param.thisObject);
                    }
                }));
            }
            hooks.addAll(XposedBridge.hookAllConstructors(mapping.playerState, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) mapping.readQuality(param.thisObject, null);
                }
            }));
            // Also observe immutable instances created before the installation point.
            hooks.add(XposedBridge.hookMethod(mapping.qualityGetter, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) mapping.readQuality(param.thisObject, param.getResult());
                }
            }));
            synchronized (LOCK) {
                useSessionOffline = sessionOffline;
                supported = true;
            }
            Log.i(TAG, "Native karaoke playback gate hooks installed (" + hooks.size() + ")");
        } catch (Throwable error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                try { hook.unhook(); } catch (Throwable ignoredUnhook) { }
            }
            Log.w(TAG, "KARAOKE_PLAYBACK_FAILED " + error.getClass().getSimpleName());
        } finally {
            scheduleDelivery();
        }
    }

    /** The caller must already have filtered this to Spotify's own MediaSession tag. */
    public static void onMediaSession(MediaSession session) {
        try {
            MediaController next = session == null ? null : session.getController();
            MAIN.post(() -> {
                if (controller != next) {
                    detachController();
                    controller = next;
                    if (nativeGate != null) nativeGate.observe();
                }
                attachController();
                refreshRoute();
            });
        } catch (Throwable ignored) {
            // Do not clear a newer session if an obsolete constructor cannot provide its controller.
        }
    }

    /** Callback values and all subsequent changes are delivered on Android's main thread. */
    public static void setListener(Listener next) {
        MAIN.post(() -> {
            listener = next;
            deliveredListener = null;
            if (nativeGate != null) nativeGate.observe();
            if (next == null) detachController();
            else {
                attachController();
                refreshRoute();
                deliver();
            }
        });
    }

    private static void attachController() {
        if (listener == null || controller == null || controllerCallback != null) return;
        MediaController owner = controller;
        MediaController.Callback callback = new MediaController.Callback() {
            @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) {
                if (controller == owner && controllerCallback == this) updateRoute(info);
            }

            @Override public void onExtrasChanged(Bundle extras) {
                if (!useSessionOffline || controller != owner || controllerCallback != this) return;
                offlineFromSession = readOffline(extras);
                deliverOfflineFromController();
            }

            @Override public void onPlaybackStateChanged(PlaybackState state) {
                if (!useSessionOffline || controller != owner || controllerCallback != this) return;
                offlineFromPlayback = readOffline(state == null ? null : state.getExtras());
                deliverOfflineFromController();
            }

            @Override public void onSessionDestroyed() {
                if (controller != owner || controllerCallback != this) return;
                detachController();
                controller = null;
                updateRoute(null);
            }
        };
        try {
            controllerCallback = callback;
            owner.registerCallback(callback, MAIN);
            if (useSessionOffline) {
                // Spotify publishes OfflineMode in session extras or its PlaybackState,
                // depending on which MediaSession implementation the device is using.
                try { offlineFromSession = readOffline(owner.getExtras()); }
                catch (RuntimeException ignored) { offlineFromSession = null; }
                try {
                    PlaybackState state = owner.getPlaybackState();
                    offlineFromPlayback = readOffline(state == null ? null : state.getExtras());
                } catch (RuntimeException ignored) { offlineFromPlayback = null; }
                deliverOfflineFromController();
            }
        } catch (Throwable ignored) {
            controllerCallback = null;
            updateRoute(null);
        }
    }

    private static void detachController() {
        if (controller != null && controllerCallback != null) {
            try { controller.unregisterCallback(controllerCallback); } catch (Throwable ignored) { }
        }
        controllerCallback = null;
        if (useSessionOffline) {
            offlineFromSession = null;
            offlineFromPlayback = null;
            setOffline(null);
        }
    }

    private static Boolean readOffline(Bundle extras) {
        try {
            Object value = extras == null ? null : extras.get(OFFLINE_EXTRA);
            return value instanceof Boolean ? (Boolean) value : null;
        } catch (RuntimeException ignored) { return null; }
    }

    private static void deliverOfflineFromController() {
        setOffline(offlineFromSession != null ? offlineFromSession : offlineFromPlayback);
    }

    private static void setOffline(Boolean value) {
        boolean known = value != null;
        boolean isOffline = Boolean.TRUE.equals(value);
        synchronized (LOCK) {
            if (offlineKnown == known && offline == isOffline) return;
            offlineKnown = known;
            offline = isOffline;
        }
        scheduleDelivery();
    }

    private static void refreshRoute() {
        try {
            // A route whose changes cannot be observed is not sufficient to enable karaoke.
            updateRoute(controller == null || controllerCallback == null ? null : controller.getPlaybackInfo());
        } catch (Throwable ignored) { updateRoute(null); }
    }

    private static void updateRoute(MediaController.PlaybackInfo info) {
        int type = info == null ? 0 : info.getPlaybackType();
        synchronized (LOCK) {
            routeKnown = type == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL
                    || type == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE;
            local = type == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL;
        }
        scheduleDelivery();
    }

    private static void scheduleDelivery() {
        if (QUEUED.compareAndSet(false, true)) {
            MAIN.post(() -> {
                QUEUED.set(false);
                deliver();
            });
        }
    }

    private static void deliver() {
        if (listener == null) return;
        String reason;
        boolean known;
        boolean allowed;
        synchronized (LOCK) {
            if (!attempted) reason = "WAITING";
            else if (!supported) reason = "UNSUPPORTED";
            else if (nativeGate != null) {
                if (routeKnown && !local) reason = "REMOTE";
                else if (!routeKnown || !Boolean.TRUE.equals(nativeAllowed)) reason = "WAITING";
                else reason = "";
            } else if (offlineKnown && offline) reason = "OFFLINE";
            else if (routeKnown && !local) reason = "REMOTE";
            else if (qualityKnown && lowQuality) reason = "LOW_QUALITY";
            else if (!offlineKnown || !qualityKnown || !routeKnown) reason = "WAITING";
            else reason = "";
            allowed = reason.isEmpty();
            known = !reason.equals("WAITING") && !reason.equals("UNSUPPORTED");
        }
        if (listener == deliveredListener && known == deliveredKnown && allowed == deliveredAllowed
                && reason.equals(deliveredReason)) return;
        deliveredListener = listener;
        deliveredKnown = known;
        deliveredAllowed = allowed;
        deliveredReason = reason;
        try { listener.onPlayback(known, allowed, reason); } catch (Throwable ignored) { }
    }

    /** The host combines its playback restrictions, offline state and bitrate in this observable. */
    private static final class NativeGate {
        final Class<?> service, consumer;
        final Method availability, subscribe, dispose;
        Object instance, subscription;
        int generation;

        NativeGate(ClassLoader loader) throws ReflectiveOperationException {
            service = Class.forName("p.uhs1", false, loader);
            consumer = Class.forName("io.reactivex.rxjava3.functions.Consumer", false, loader);
            Class<?> observable = Class.forName("io.reactivex.rxjava3.core.Observable", false, loader);
            availability = service.getMethod("d");
            if (availability.getReturnType() != observable) throw new NoSuchMethodException("Native playback gate");
            subscribe = observable.getMethod("subscribe", consumer, consumer);
            dispose = Class.forName("io.reactivex.rxjava3.disposables.Disposable", false, loader).getMethod("dispose");
        }

        void attach(Object value) {
            if (instance == value) return;
            instance = value;
            Log.i(TAG, "Native Sing playback service attached");
            observe();
        }

        void observe() {
            int token = ++generation;
            nativeAllowed = null;
            if (subscription != null) {
                try { dispose.invoke(subscription); } catch (ReflectiveOperationException | RuntimeException ignored) { }
                subscription = null;
            }
            if (listener != null && instance != null) {
                try {
                    subscription = subscribe.invoke(availability.invoke(instance), callback(token, true),
                            callback(token, false));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    Log.w(TAG, "Native Sing observation failed " + error.getClass().getSimpleName());
                }
            }
            scheduleDelivery();
        }

        Object callback(int token, boolean success) {
            return Proxy.newProxyInstance(consumer.getClassLoader(), new Class<?>[]{consumer}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "ivLyrics native playback callback";
                    case "accept":
                        Object value = success ? args[0] : null;
                        MAIN.post(() -> {
                            if (generation != token) return;
                            nativeAllowed = value instanceof Boolean ? (Boolean) value : null;
                            scheduleDelivery();
                        });
                        return null;
                    default: throw new UnsupportedOperationException(method.getName());
                }
            });
        }
    }

    private static final class Binding {
        final Class<?> playerState;
        final Field offlineField;
        final Field qualityField;
        final Field timestampField;
        final Method qualityGetter;
        final Method optionalPresent;
        final Method optionalGet;
        final Method bitrateLevel;
        boolean settingsFailed;
        boolean qualityFailed;
        Object decodedOptional;
        boolean optionalDecoded;
        boolean decodedKnown;
        boolean decodedLow;

        Binding(ClassLoader loader, boolean sessionOffline) throws ReflectiveOperationException {
            playerState = Class.forName("com.spotify.player.model.AutoValue_PlayerState", false, loader);
            offlineField = sessionOffline ? null : Class.forName("p.xky0", false, loader).getDeclaredField("a");
            if (offlineField != null) {
                if (offlineField.getType() != boolean.class) throw new NoSuchFieldException("offline");
                offlineField.setAccessible(true);
            }
            qualityField = playerState.getDeclaredField("playbackQuality");
            timestampField = playerState.getDeclaredField("timestamp");
            qualityGetter = playerState.getDeclaredMethod("playbackQuality");
            // Guava Optional changes its obfuscated class name in every Spotify build.
            // Resolve the checked c()/b() pair on this host's declared return type.
            Class<?> optional = qualityGetter.getReturnType();
            optionalPresent = optional.getMethod("c");
            optionalGet = optional.getMethod("b");
            bitrateLevel = Class.forName("com.spotify.player.model.PlaybackQuality", false, loader)
                    .getMethod("bitrateLevel");
            if (qualityField.getType() != optional || timestampField.getType() != long.class
                    || optionalPresent.getReturnType() != boolean.class || optionalGet.getReturnType() != Object.class
                    || !bitrateLevel.getReturnType().isEnum()) {
                throw new NoSuchMethodException("Unexpected native playback-quality shape");
            }
            qualityField.setAccessible(true);
            timestampField.setAccessible(true);
            qualityGetter.setAccessible(true);
        }

        void readSettings(Object value) {
            try {
                setOffline(offlineField.getBoolean(value));
            } catch (Throwable ignored) {
                setOffline(null);
                synchronized (LOCK) {
                    if (!settingsFailed) {
                        settingsFailed = true;
                        Log.w(TAG, "Playback offline state unavailable");
                    }
                }
            }
        }

        void readQuality(Object state, Object observedOptional) {
            try {
                long timestamp = timestampField.getLong(state);
                synchronized (LOCK) {
                    // Ignore stale snapshots before decoding their quality. Both PlayerState
                    // and its Optional are immutable; repeated getters can reuse this result.
                    if (timestamp < qualityTimestamp) return;
                    Object optional = observedOptional == null ? qualityField.get(state) : observedOptional;
                    if (!optionalDecoded || decodedOptional != optional) {
                        Object quality = optional != null && Boolean.TRUE.equals(optionalPresent.invoke(optional))
                                ? optionalGet.invoke(optional) : null;
                        Object level = quality == null ? null : bitrateLevel.invoke(quality);
                        String name = level instanceof Enum<?> ? ((Enum<?>) level).name() : "UNKNOWN";
                        decodedKnown = !name.equals("UNKNOWN");
                        decodedLow = name.equals("LOW");
                        decodedOptional = optional;
                        optionalDecoded = true;
                    }
                    qualityTimestamp = timestamp;
                    if (qualityKnown == decodedKnown && lowQuality == decodedLow) return;
                    qualityKnown = decodedKnown;
                    lowQuality = decodedLow;
                }
                scheduleDelivery();
            } catch (Throwable ignored) {
                synchronized (LOCK) {
                    optionalDecoded = false;
                    decodedOptional = null;
                    qualityKnown = false;
                    if (!qualityFailed) {
                        qualityFailed = true;
                        Log.w(TAG, "Playback quality state unavailable");
                    }
                }
                scheduleDelivery();
            }
        }
    }
}
