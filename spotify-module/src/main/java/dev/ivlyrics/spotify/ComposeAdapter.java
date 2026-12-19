package dev.ivlyrics.spotify;

import android.app.Activity;
import android.content.Context;
import android.media.session.MediaSession;
import android.util.Log;
import android.view.View;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import kr.ivlis.ivlyricsandroid.IvLyricsBridge;
import kr.ivlis.ivlyricsandroid.SpotifyMetadataBridge;

/** Calls the host's own Compose AndroidView interop. No second Compose runtime is bundled. */
public final class ComposeAdapter {
    private static final String TAG = "ivLyricsPatch";

    // Spotify can switch to Media3 on the first cold start after login. The ID
    // increments for each music session. Preview and video sessions stay excluded.
    private static final Pattern MUSIC_MEDIA3 = Pattern.compile(
            "androidx[.]media3[.]session[.]id[.]spotify-media3-session-id-[0-9]+");

    private ComposeAdapter() {}

    public static void initialize(Context context) {
        IvLyricsBridge.initialize(context);
        Log.i(TAG, "ivLyrics initialized in " + context.getPackageName());
    }

    public static void onMediaSession(MediaSession session, String sessionTag) {
        // Spotify also constructs Media3 sessions for other surfaces. Bind only its music session.
        // The constructor tag is available on API 26; MediaController.getTag requires API 30.
        if (session == null || sessionTag == null) return;
        boolean media3 = MUSIC_MEDIA3.matcher(sessionTag).matches();
        if (!media3 && !"spotify-media-session".equals(sessionTag)) return;
        IvLyricsBridge.onMediaSession(session);
        SpotifyMetadataBridge.onMediaSession(session);
        SpotifyKaraokePlayback.onMediaSession(session);
        Log.i(TAG, media3 ? "Captured in-process Media3 music session" : "Captured in-process MediaSession");
    }

    public static void openLyrics(Activity activity) {
        IvLyricsBridge.openLyrics(activity);
        activity.finish();
    }

    /** Creates a song card without consulting Spotify's lyrics or server-selected card list. */
    static Object createSongCard(Availability current, String uri, Map<String, String> metadata)
            throws ReflectiveOperationException {
        // Keep non-song content outside the lyrics card; ivLyrics resolves song lyrics independently.
        if (uri == null || !uri.startsWith("spotify:track:") || !value(metadata, "parent_episode_uri").isEmpty()) {
            return null;
        }
        Object model = current.model.newInstance(current.emptyLyrics, uri, "absent",
                value(metadata, "title"), value(metadata, "artist_name"), value(metadata, "image_url"));
        return current.card.newInstance(model);
    }

    private static String value(Map<String, String> metadata, String key) {
        String result = metadata.get(key);
        return result == null ? "" : result;
    }

    static AndroidView cardView(ClassLoader loader, SpotifyHostProfile.Compose mapping) throws ReflectiveOperationException {
        Constructor<?> ratio = SpotifyHostProfile.type(loader, mapping.aspectRatio())
                .getDeclaredConstructor(float.class, boolean.class);
        ratio.setAccessible(true);
        // Give Compose the ratio too, including its intrinsic measurement of AndroidView.
        return new AndroidView(loader, mapping, ratio.newInstance(1f, false), IvLyricsBridge::createPreview);
    }

    static AndroidView inlineView(ClassLoader loader, SpotifyHostProfile profile) throws ReflectiveOperationException {
        SpotifyHostProfile.Inline mapping = profile.inline;
        Class<?> modifier = SpotifyHostProfile.type(loader, profile.compose.modifier());
        Object empty = SpotifyHostProfile.type(loader, mapping.emptyModifier()).getField("a").get(null);
        Class<?> widthOwner = SpotifyHostProfile.type(loader, mapping.widthOwner());
        Object fullWidth = mapping.modifierFirst()
                ? widthOwner.getMethod("f", modifier, float.class).invoke(null, empty, 1f)
                : widthOwner.getMethod("f", float.class, modifier).invoke(null, 1f, empty);
        Object padded = SpotifyHostProfile.type(loader, mapping.paddingOwner())
                .getMethod(mapping.paddingMethod(), float.class, float.class, int.class, modifier)
                .invoke(null, 8f, 0f, 2, fullWidth);
        return new AndroidView(loader, profile.compose, padded, profile.usesNativeLyricsAvailability()
                ? SpotifyInlineLyrics::createNativeView : SpotifyInlineLyrics::createView);
    }

    /** Resolve the declared ABI once, before hooking any Compose method. */
    static final class AndroidView {
        private final Method render;
        private final Object factory;
        private final Object modifier;

        AndroidView(ClassLoader loader, SpotifyHostProfile.Compose mapping, Object modifier,
                    Function<Context, View> makeView) throws ReflectiveOperationException {
            Class<?> factoryType = SpotifyHostProfile.type(loader, mapping.function());
            Class<?> modifierType = SpotifyHostProfile.type(loader, mapping.modifier());
            Class<?> composerType = SpotifyHostProfile.type(loader, mapping.composer());
            render = SpotifyHostProfile.type(loader, mapping.androidViewOwner()).getDeclaredMethod(
                    mapping.androidViewMethod(), factoryType, modifierType, factoryType, composerType, int.class, int.class);
            if (render.getReturnType() != void.class || !Modifier.isStatic(render.getModifiers())
                    || !modifierType.isInstance(modifier)) {
                throw new NoSuchMethodException("Invalid native AndroidView binding");
            }
            render.setAccessible(true);
            this.modifier = modifier;
            factory = Proxy.newProxyInstance(loader, new Class<?>[]{factoryType}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "invoke": return makeView.apply((Context) args[0]);
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "ivLyrics native AndroidView factory";
                    default: throw new UnsupportedOperationException(method.toString());
                }
            });
        }

        void render(Object composer) throws ReflectiveOperationException {
            render.invoke(null, factory, modifier, null, composer, 0, 4);
        }
    }

    static final class Availability {
        final Class<?> track;
        final Class<?> cardType;
        final Method uri;
        final Method metadata;
        final Object emptyLyrics;
        final Constructor<?> model;
        final Constructor<?> card;
        final Constructor<?> maybeJust;
        final Object empty;

        Availability(ClassLoader loader, SpotifyHostProfile.Card mapping) throws ReflectiveOperationException {
            track = SpotifyHostProfile.type(loader, "com.spotify.player.model.ContextTrack");
            uri = track.getMethod("uri");
            metadata = track.getMethod("metadata");
            if (uri.getReturnType() != String.class || !Map.class.isAssignableFrom(metadata.getReturnType())) {
                throw new NoSuchMethodException("Native track identity shape changed");
            }
            Class<?> state = SpotifyHostProfile.type(loader, mapping.seedOwner());
            Field lyrics = state.getField("a");
            emptyLyrics = lyrics.get(state.getField(mapping.seedField()).get(null));
            if (emptyLyrics == null) throw new IllegalStateException("Missing empty lyrics model");
            Class<?> modelType = SpotifyHostProfile.type(loader, mapping.model());
            model = modelType.getConstructor(lyrics.getType(), String.class, String.class, String.class, String.class, String.class);
            cardType = SpotifyHostProfile.type(loader, mapping.section());
            card = cardType.getConstructor(modelType);
            maybeJust = Class.forName("io.reactivex.rxjava3.internal.operators.maybe.MaybeJust", false, loader).getConstructor(Object.class);
            Class<?> emptyType = Class.forName("io.reactivex.rxjava3.internal.operators.maybe.MaybeEmpty", true, loader);
            Object emptyValue = null;
            for (Field field : emptyType.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && field.getType() == emptyType) {
                    field.setAccessible(true);
                    emptyValue = field.get(null);
                    break;
                }
            }
            if (emptyValue == null) throw new NoSuchFieldException("MaybeEmpty singleton");
            empty = emptyValue;
        }

        String uri(Object contextTrack) throws ReflectiveOperationException {
            return (String) uri.invoke(contextTrack);
        }

        @SuppressWarnings("unchecked")
        Map<String, String> metadata(Object contextTrack) throws ReflectiveOperationException {
            return (Map<String, String>) metadata.invoke(contextTrack);
        }
    }
}
