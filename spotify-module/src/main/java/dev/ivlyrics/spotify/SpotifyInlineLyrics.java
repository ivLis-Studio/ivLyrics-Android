package dev.ivlyrics.spotify;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import kr.ivlis.ivlyricsandroid.IvLyricsBridge;

/** Supplies Spotify's Now Playing lyric line and follows the host's existing visibility option. */
final class SpotifyInlineLyrics {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<InlineHost>> HOSTS = new ArrayList<>();
    private static final AtomicBoolean UPDATE_PENDING = new AtomicBoolean();
    private static volatile boolean nativeLayoutAllows;
    private static volatile boolean nativePlaybackAllows;
    private static volatile boolean userEnabled;
    private static volatile boolean visibilityObserved;
    private static volatile boolean playbackObserved;
    private static volatile boolean rendererObserved;
    private static volatile boolean canvasBlocked;
    private static volatile boolean mixingActive;
    private static volatile boolean automobileActive;
    private static volatile boolean automobileAllowed;
    private static volatile boolean videoPlayerBlocked;
    private static String lastGateLog = "";

    private SpotifyInlineLyrics() {}

    static void install(ClassLoader loader, SpotifyHostProfile profile, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        SpotifyHostProfile.Inline mapping = profile.inline;
        Class<?> renderer = SpotifyHostProfile.type(loader, mapping.rendererOwner());
        Class<?> model = SpotifyHostProfile.type(loader, mapping.model());
        Class<?> composer = SpotifyHostProfile.type(loader, profile.compose.composer());
        Object unit = SpotifyHostProfile.type(loader, mapping.unit()).getField("a").get(null);
        Field renderBranch = field(renderer, "a", mapping.rendererBranchType());
        boolean nativeAvailability = profile.usesNativeLyricsAvailability();
        Field nativeState = nativeAvailability ? model.getField("c") : null;
        Class<?> loadedLyrics = nativeAvailability ? SpotifyHostProfile.type(loader, "p.y1k0") : null;
        Method render = renderer.getDeclaredMethod(mapping.rendererMethod(), Object.class, Object.class,
                Object.class, Object.class, Object.class);
        if (render.getReturnType() != Object.class || unit == null) {
            throw new NoSuchMethodException("Native inline lyrics renderer shape changed");
        }
        ComposeAdapter.AndroidView inlineView = ComposeAdapter.inlineView(loader, profile);
        if (!nativeAvailability) hookVisibility(loader, profile, hooks);
        hooks.add(XposedBridge.hookMethod(render, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (renderBranch.getInt(param.thisObject) != mapping.rendererBranch() || !model.isInstance(param.args[1])
                        || !composer.isInstance(param.args[3])) return;
                if (nativeState != null && !loadedLyrics.isInstance(nativeState.get(param.args[1]))) return;
                if (!nativeAvailability && !rendererObserved) { rendererObserved = true; updateHosts(); }
                try {
                    inlineView.render(param.args[3]);
                    param.setResult(unit);
                } catch (InvocationTargetException error) {
                    // AndroidView entered Compose; do not advance the same composer a second time.
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    param.setThrowable(cause);
                    Log.e("ivLyricsInline", "Native inline composition failed", cause);
                } catch (ReflectiveOperationException | RuntimeException error) {
                    Log.e("ivLyricsInline", "Inline mapping failed before composition", error);
                }
            }
        }));
        Log.i("ivLyricsInline", "Now Playing inline lyrics hooks installed");
    }

    private static void hookVisibility(ClassLoader loader, SpotifyHostProfile profile,
                                       List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        SpotifyHostProfile.Inline mapping = profile.inline;
        Class<?> visibility = SpotifyHostProfile.type(loader, mapping.visibilityOwner());
        Field visibilityBranch = field(visibility, "a", mapping.rendererBranchType());
        Field layoutBlocked = field(visibility, "b", boolean.class);
        Field preferenceEnabled = field(visibility, "c", boolean.class);
        // 9.2.8 combines three flows. Its last flag is mixing, not playback availability.
        Field playbackAvailable = mapping.playbackField() == null ? null
                : field(visibility, mapping.playbackField(), boolean.class);
        Field mixingBlocked = field(visibility, mapping.mixingField(), boolean.class);
        Method visibilityUpdate = visibility.getDeclaredMethod("invokeSuspend", Object.class);
        if (visibilityUpdate.getReturnType() != Object.class) {
            throw new NoSuchMethodException("Native inline lyrics visibility shape changed");
        }
        boolean legacy = profile == SpotifyHostProfile.V9_1_80;
        if (legacy) {
            hookLegacyPlayback(loader, hooks);
            hooks.addAll(SpotifyInlineLyricsMenu.install(loader));
        }
        hooks.add(XposedBridge.hookMethod(visibilityUpdate, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (param.hasThrowable() || !(param.getResult() instanceof Boolean)
                        || visibilityBranch.getInt(param.thisObject) != mapping.visibilityBranch()) return;
                userEnabled = preferenceEnabled.getBoolean(param.thisObject);
                canvasBlocked = layoutBlocked.getBoolean(param.thisObject);
                mixingActive = mixingBlocked.getBoolean(param.thisObject);
                nativeLayoutAllows = Gates.layoutAllows(canvasBlocked, mixingActive);
                boolean allowed = playbackAvailable == null || playbackAvailable.getBoolean(param.thisObject);
                if (!legacy) {
                    // Newer hosts share availability with video reporting and the Lyrics menu.
                    // Leave those checks intact and only adjust the inline layout's mixing gate.
                    nativePlaybackAllows = allowed;
                    playbackObserved = true;
                }
                param.setResult(Gates.show(nativeLayoutAllows, allowed, userEnabled));
                visibilityObserved = true;
                updateHosts();
            }
        }));
    }

    private static void hookLegacyPlayback(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> availability = SpotifyHostProfile.type(loader, "p.jm7");
        Field branch = field(availability, "a", int.class);
        Field automobileDevice = field(availability, "b", boolean.class);
        Field automobileException = field(availability, "d", boolean.class);
        Field videoPlayerMode = field(availability, "c", boolean.class);
        // 9.1.80's lyrics gate has no video-reporting side effect and can ignore native lyric presence.
        hooks.add(XposedBridge.hookMethod(availability.getDeclaredMethod("invokeSuspend", Object.class), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (param.hasThrowable() || !(param.getResult() instanceof Boolean) || branch.getInt(param.thisObject) != 1) return;
                automobileActive = automobileDevice.getBoolean(param.thisObject);
                automobileAllowed = automobileException.getBoolean(param.thisObject);
                videoPlayerBlocked = videoPlayerMode.getBoolean(param.thisObject);
                nativePlaybackAllows = Gates.playbackAllows(automobileActive, automobileAllowed, videoPlayerBlocked);
                param.setResult(nativePlaybackAllows);
                playbackObserved = true;
                updateHosts();
            }
        }));
    }

    private static Field field(Class<?> type, String name, Class<?> expected) throws ReflectiveOperationException {
        Field field = type.getField(name);
        if (field.getType() != expected) throw new NoSuchFieldException(name);
        return field;
    }

    static View createView(Context context) { return new InlineHost(context, false); }

    static View createNativeView(Context context) { return new InlineHost(context, true); }

    /** Pure player restrictions; Spotify lyric presence is intentionally not an input. */
    static final class Gates {
        static boolean playbackAllows(boolean automobileActive, boolean automobileAllowed, boolean videoPlayerBlocked) {
            return (!automobileActive || automobileAllowed) && !videoPlayerBlocked;
        }
        static boolean layoutAllows(boolean canvasBlocked, boolean mixing) {
            return !canvasBlocked;
        }
        static boolean show(boolean layout, boolean playback, boolean enabled) {
            return layout && playback && enabled;
        }
    }

    private static void logGateState() {
        int mounted = 0;
        for (WeakReference<InlineHost> reference : HOSTS) {
            InlineHost host = reference.get();
            if (host != null && host.preview != null) mounted++;
        }
        String state = "enabled=" + userEnabled + " layout=" + nativeLayoutAllows
                + " playback=" + nativePlaybackAllows + " canvas=" + canvasBlocked
                + " mixing=" + mixingActive + " automobile=" + automobileActive
                + " automobileAllowed=" + automobileAllowed + " videoPlayerBlocked=" + videoPlayerBlocked
                + " observed=" + visibilityObserved + "/" + playbackObserved + "/" + rendererObserved
                + " hosts=" + HOSTS.size() + " mounted=" + mounted;
        if (!state.equals(lastGateLog)) {
            lastGateLog = state;
            Log.d("ivLyricsInline", state);
        }
    }

    private static void updateHosts() {
        if (!UPDATE_PENDING.compareAndSet(false, true)) return;
        MAIN.post(() -> {
            UPDATE_PENDING.set(false);
            HOSTS.removeIf(reference -> reference.get() == null);
            for (WeakReference<InlineHost> reference : HOSTS) {
                InlineHost host = reference.get();
                if (host != null) host.update();
            }
            logGateState();
        });
    }

    private static final class InlineHost extends FrameLayout {
        private final boolean nativeAvailability;
        private View preview;

        InlineHost(Context context, boolean nativeAvailability) {
            super(context);
            this.nativeAvailability = nativeAvailability;
            setTag("ivLyricsInlineHost");
            setLayoutParams(new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            HOSTS.add(new WeakReference<>(this));
            update();
            logGateState();
        }

        @Override protected void onDetachedFromWindow() {
            HOSTS.removeIf(reference -> reference.get() == null || reference.get() == this);
            removeAllViews();
            preview = null;
            super.onDetachedFromWindow();
            logGateState();
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            if (width != oldWidth || height != oldHeight) {
                Log.d("ivLyricsInline", "host size=" + width + "x" + height + " mounted=" + (preview != null));
            }
        }

        void update() {
            if (!isAttachedToWindow()) return;
            boolean show = nativeAvailability || Gates.show(nativeLayoutAllows, nativePlaybackAllows, userEnabled);
            if (show && preview == null) {
                preview = IvLyricsBridge.createInlinePreview(getContext());
                addView(preview, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            } else if (!show && preview != null) {
                removeView(preview);
                preview = null;
            }
        }
    }
}
