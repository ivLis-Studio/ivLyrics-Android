package dev.ivlyrics.spotify;

import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.media.session.MediaSession;
import android.os.Build;
import android.util.Log;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import kr.ivlis.ivlyricsandroid.IvLyricsBridge;
import kr.ivlis.ivlyricsandroid.BaseLyricsActivity;
import kr.ivlis.ivlyricsandroid.SpotifyMetadataBridge;
import kr.ivlis.ivlyricsandroid.SpotifyMetadataProfile;

/** Native Spotify UI hooks for classic Xposed loaders, including LSPosed and LSPatch. */
public final class SpotifyXposedHooks implements IXposedHookLoadPackage, IXposedHookZygoteInit {
    private static final String TAG = "ivLyricsLSPatch";
    private static final String HOST = "com.spotify.music";
    private static volatile boolean installed;
    private static String modulePath;

    @Override public void initZygote(StartupParam startupParam) {
        modulePath = startupParam.modulePath;
        ContextBridge.initialize(modulePath);
    }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam packageParam) {
        if (!HOST.equals(packageParam.packageName) || !HOST.equals(packageParam.processName)) return;
        final ClassLoader loader = packageParam.classLoader;
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Context context = (Context) param.args[0];
                if (!HOST.equals(context.getPackageName()) || installed) return;
                synchronized (SpotifyXposedHooks.class) {
                    if (installed) return;
                    try {
                        PackageInfo host = context.getPackageManager().getPackageInfo(HOST, 0);
                        long versionCode = Build.VERSION.SDK_INT >= 28 ? host.getLongVersionCode() : host.versionCode;
                        SpotifyHostProfile profile = SpotifyHostProfile.forVersion(host.versionName, versionCode);
                        if (profile == null) {
                            Log.e(TAG, "Unsupported Spotify version " + host.versionName + " (" + versionCode + ")");
                            return;
                        }
                        Log.i(TAG, "Selected profile " + profile.name() + " for Spotify "
                                + host.versionName + " (" + versionCode + ")");
                        ContextBridge.initialize(modulePath);
                        SpotifyLyricsHost.install();
                        SpotifyWebViewSupport.install();
                        IvLyricsBridge.initialize(context);
                        installCoreHooks(loader, profile);
                        installed = true;
                        Log.i(TAG, "Native lyrics hooks installed for Spotify " + host.versionName);
                        installExtras(loader, profile);
                    } catch (Throwable error) {
                        failure("INSTALL", error);
                    }
                }
            }
        });
        Log.i(TAG, "Module loaded for Spotify main process");
    }

    private static Method cardRenderer(ClassLoader loader, SpotifyHostProfile profile) throws ReflectiveOperationException {
        SpotifyHostProfile.Card mapping = profile.card;
        Class<?> cardOwner = SpotifyHostProfile.type(loader, mapping.rendererOwner());
        Class<?> composer = SpotifyHostProfile.type(loader, profile.compose.composer());
        int index = mapping.composerIndex();
        Method cardRenderer = null;
        for (Method method : cardOwner.getDeclaredMethods()) {
            Class<?>[] types = method.getParameterTypes();
            if (method.getName().equals(mapping.rendererMethod()) && Modifier.isStatic(method.getModifiers()) &&
                method.getReturnType() == void.class && types.length == index + 2
                && types[index] == composer && types[index + 1] == int.class) {
                if (cardRenderer != null) throw new NoSuchMethodException("Ambiguous native lyrics card renderer");
                cardRenderer = method;
            }
        }
        if (cardRenderer == null) throw new NoSuchMethodException("Native lyrics card renderer not found");
        return cardRenderer;
    }

    private static void installCoreHooks(ClassLoader loader, SpotifyHostProfile profile) throws ReflectiveOperationException {
        SpotifyHostProfile.Card mapping = profile.card;
        Method renderer = cardRenderer(loader, profile);
        ComposeAdapter.AndroidView cardView = ComposeAdapter.cardView(loader, profile.compose);
        boolean nativeAvailability = profile.usesNativeLyricsAvailability();
        ComposeAdapter.Availability card = nativeAvailability ? null : new ComposeAdapter.Availability(loader, mapping);
        Class<?> trackType = nativeAvailability
                ? SpotifyHostProfile.type(loader, "com.spotify.player.model.ContextTrack") : card.track;
        Method nativeTrackUri = nativeAvailability ? trackType.getMethod("uri") : null;
        Method nativeTrackMetadata = nativeAvailability ? trackType.getMethod("metadata") : null;
        Field nativeCardLyrics = nativeAvailability ? renderer.getParameterTypes()[0].getField("a") : null;
        Class<?> availabilityOwner = SpotifyHostProfile.type(loader, mapping.availabilityOwner());
        Field branch = mapping.availabilityBranch() == null ? null : availabilityOwner.getField(mapping.availabilityBranch());
        Method availability = branch == null ? availabilityOwner.getDeclaredMethod(mapping.availabilityMethod(), trackType, String.class)
                : availabilityOwner.getDeclaredMethod(mapping.availabilityMethod(), trackType);
        if (!availability.getReturnType().getName().equals("io.reactivex.rxjava3.core.Maybe")) {
            throw new NoSuchMethodException("Native lyrics availability return type changed");
        }
        SpotifyHostProfile.type(loader, ContextBridge.HOST_LYRICS_ACTIVITY);
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            hooks.add(XposedBridge.hookMethod(renderer, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (nativeCardLyrics != null && (param.args[0] == null
                                || nativeCardLyrics.get(param.args[0]) == null)) return;
                        cardView.render(param.args[mapping.composerIndex()]);
                        param.setResult(null);
                    } catch (InvocationTargetException error) {
                        // AndroidView entered Compose: the native body cannot reuse that composer.
                        param.setThrowable(error.getCause() == null ? error : error.getCause());
                        failure("CARD_RENDER", error);
                    } catch (ReflectiveOperationException | RuntimeException error) { failure("CARD_BINDING", error); }
                }
            }));
            if (nativeAvailability) {
                hooks.add(XposedBridge.hookMethod(availability, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || !trackType.isInstance(param.args[0])) return;
                        try {
                            Object track = param.args[0];
                            SpotifyKaraokeEligibility.onCardProvider(param.thisObject, track);
                            @SuppressWarnings("unchecked")
                            Map<String, String> metadata = (Map<String, String>) nativeTrackMetadata.invoke(track);
                            SpotifyMetadataBridge.onContextTrack((String) nativeTrackUri.invoke(track), metadata);
                        } catch (ReflectiveOperationException | RuntimeException error) {
                            failure("CARD_METADATA", error);
                        }
                    }
                }));
            } else hooks.add(XposedBridge.hookMethod(availability, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (branch != null && branch.getInt(param.thisObject) != 0) return;
                        Object track = param.args[0];
                        if (profile.supportsSingAlong()) {
                            SpotifyKaraokeEligibility.onCardProvider(param.thisObject, track);
                        }
                        String uri = card.uri(track);
                        Map<String, String> metadata = card.metadata(track);
                        SpotifyMetadataBridge.onContextTrack(uri, metadata);
                        Object replacement = ComposeAdapter.createSongCard(card, uri, metadata);
                        param.setResult(replacement == null ? card.empty : card.maybeJust.newInstance(replacement));
                    } catch (ReflectiveOperationException | RuntimeException error) { failure("CARD_AVAILABILITY", error); }
                }
            }));

            // Keep the host component and Android lifecycle, substituting only its implementation.
            hooks.add(XposedHelpers.findAndHookMethod(Instrumentation.class, "newActivity", ClassLoader.class,
                String.class, Intent.class, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        if (!ContextBridge.HOST_LYRICS_ACTIVITY.equals(param.args[1])) return;
                        Intent intent = (Intent) param.args[2];
                        intent.putExtra(IvLyricsBridge.EXTRA_EMBEDDED_MODE, true);
                        intent.putExtra(BaseLyricsActivity.EXTRA_OPEN_LYRICS_PAGE, true);
                        param.setResult(new SpotifyLyricsActivity());
                        Log.i(TAG, "Native full lyrics component replaced with SpotifyLyricsActivity");
                    }
                }));

            hooks.addAll(XposedBridge.hookAllConstructors(MediaSession.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) return;
                    // Public MediaSession constructors begin with (Context, String tag).
                    if (param.args.length < 2 || !(param.args[0] instanceof Context)
                            || !(param.args[1] instanceof String)) return;
                    try { ComposeAdapter.onMediaSession((MediaSession) param.thisObject, (String) param.args[1]); }
                    catch (RuntimeException error) { failure("MEDIA_SESSION", error); }
                }
            }));
            if (!nativeAvailability) hooks.add(SpotifyLyricsCardPresence.install(loader, mapping, card));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unhook(hooks);
            throw error;
        }
    }

    private static void installExtras(ClassLoader loader, SpotifyHostProfile profile) {
        // Host releases can remove one protobuf package or add a parse overload.
        // A missing parser must not roll back other working metadata sources.
        boolean compactClassic = profile == SpotifyHostProfile.V9_2_12;
        optional("TRACK_CLASSIC", hooks -> hookMetadataParser(loader, hooks,
                "com.spotify.metadata.classic.proto.Metadata$Track", false, compactClassic));
        // In 9.2.12 only classic Track exposes a direct byte parser. TrackV4 and
        // ContextTrack supply the other metadata without hooking shared protobuf code.
        if (!compactClassic) {
            optional("TRACK_METADATA", hooks -> hookMetadataParser(loader, hooks,
                    "com.spotify.metadata.proto.Metadata$Track", false, false));
            optional("TRACK_BATCH", hooks -> hookMetadataParser(loader, hooks,
                    "com.spotify.metadata.cosmos.proto.MetadataCosmos$MultiResponse", true, false));
        }
        if (profile.usesNativeLyricsAvailability()) {
            // Keep Spotify's provider intact. If it omits a song card, mount our own
            // preview in the completed section list without changing native lyric data.
            optional("CARD_PRESENCE", hooks -> hooks.add(SpotifyLyricsCardPresence.install(
                    loader, profile.card, new ComposeAdapter.Availability(loader, profile.card))));
        }
        if (profile.order != null) optional("CARD_ORDER", hooks -> hooks.add(SpotifyLyricsOrder.install(loader, profile)));
        if (profile.inline != null) optional("INLINE", hooks -> SpotifyInlineLyrics.install(loader, profile, hooks));
        if (profile.supportsSingAlong()) optional("KARAOKE", hooks -> {
            SpotifyKaraokeTransport.install(loader);
            SpotifyKaraokePlayback.install(loader, profile);
            Class<?> provider = SpotifyHostProfile.type(loader, profile.card.availabilityOwner());
            hooks.addAll(XposedBridge.hookAllConstructors(provider, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) SpotifyKaraokeEligibility.onCardProvider(param.thisObject, null);
                }
            }));
        });
        SpotifyMetadataProfile metadata = SpotifyMetadataProfile.forVersion(profile.versionName);
        if (metadata != null) optional("METADATA_CLIENT", hooks -> hookMetadataClient(loader, metadata, hooks));
        if (profile == SpotifyHostProfile.V9_1_80) {
            optional("VIDEO_BUTTON", hooks -> hooks.addAll(SpotifyVideoButton.install(loader)));
        }
    }

    private static void hookMetadataParser(ClassLoader loader, List<XC_MethodHook.Unhook> hooks,
                                           String name, boolean batch, boolean compactClassic) throws ReflectiveOperationException {
        Class<?> type = Class.forName(name, false, loader);
        for (Method method : type.getDeclaredMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) || method.getReturnType() != type
                    || method.getParameterTypes().length != 1
                    || ((batch || compactClassic) && method.getParameterTypes()[0] != byte[].class)) continue;
            hooks.add(XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || param.getResult() == null) return;
                    if (batch) SpotifyMetadataBridge.onMetadataBatch(param.getResult());
                    else SpotifyMetadataBridge.onTrackMetadata(param.getResult(), compactClassic);
                }
            }));
        }
        if (hooks.isEmpty()) throw new NoSuchMethodException(name);
    }

    private static void hookMetadataClient(ClassLoader loader, SpotifyMetadataProfile profile,
                                           List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Method request = profile.requestMethod(loader);
        Class<?> client = request.getDeclaringClass();
        hooks.addAll(XposedBridge.hookAllConstructors(client, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) SpotifyMetadataBridge.onMetadataClient(param.thisObject);
            }
        }));
        // Observe instances constructed before Application.attach as well.
        hooks.add(XposedBridge.hookMethod(request, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                SpotifyMetadataBridge.onMetadataClient(param.thisObject);
            }
        }));
    }

    @FunctionalInterface
    private interface HookGroup {
        void install(List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException;
    }

    private static void optional(String stage, HookGroup group) {
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            group.install(hooks);
            Log.i(TAG, stage + " hooks installed (" + hooks.size() + ")");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unhook(hooks);
            failure(stage, error);
        }
    }

    private static void unhook(List<XC_MethodHook.Unhook> hooks) {
        for (int i = hooks.size() - 1; i >= 0; i--) hooks.get(i).unhook();
    }

    private static void failure(String stage, Throwable error) {
        // No host object, authentication response, request or exception message is logged.
        Log.e(TAG, stage + "_FAILED " + error.getClass().getSimpleName());
    }
}
