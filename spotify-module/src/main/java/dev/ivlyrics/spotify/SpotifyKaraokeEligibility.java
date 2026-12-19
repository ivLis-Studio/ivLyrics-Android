package dev.ivlyrics.spotify;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Reads native per-track eligibility without replacing Spotify's flags or lyrics responses. */
public final class SpotifyKaraokeEligibility {
    public interface Listener {
        /** Called on MAIN. Loaded means Spotify's own lyrics request completed successfully. */
        void onEligibility(String uri, boolean loaded, boolean supported);
    }

    private static final String TAG = "ivLyricsKaraoke";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long CACHE_MS = 120_000L;
    private static final long TIMEOUT_MS = 12_000L;
    private static final Pattern TRACK_URI = Pattern.compile("spotify:track:[A-Za-z0-9]{22}");
    private static volatile ProviderBinding providerBinding;
    private static volatile Object nativeAvailability;
    private static volatile ProviderDependencies providerDependencies;
    private static final Map<String, Cached> CACHE = new LinkedHashMap<String, Cached>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Cached> entry) {
            return size() > 128;
        }
    };
    private static Listener listener;
    private static Object repository;
    private static ProviderDependencies activeProvider;
    private static volatile Object playerSource;
    private static volatile Object playerSourceOwner;
    private static Object observedPlayerSource;
    private static Object playerSubscription;
    private static int playerGeneration;
    private static NativeTrack nativeTrack;
    private static Object subscription;
    private static String currentUri = "";
    private static String pendingUri = "";
    private static int generation;
    private static boolean loaded;
    private static boolean supported;
    private static boolean mappingWarningLogged;

    private SpotifyKaraokeEligibility() {}

    /** A listener is installed only while the embedded full lyrics page is active. */
    public static void setListener(Listener value) {
        runOnMain(() -> {
            listener = value;
            if (value == null) {
                stopObservingPlayer();
                if (activeProvider != null && activeProvider.binding.modern != null) clearEligibility();
                else cancel();
                return;
            }
            publish();
            requestIfNeeded();
        });
    }

    /** The controller supplies the current media-session URI, never a queued card's URI. */
    public static void onTrack(String value) {
        final String uri = canonicalUri(value);
        runOnMain(() -> {
            if (!currentUri.equals(uri)) {
                cancel();
                currentUri = uri;
                loaded = false;
                supported = false;
                publish();
            }
            requestIfNeeded();
        });
    }

    /** Captures dependencies from a provider constructor (null track) or availability call. */
    public static void onCardProvider(Object provider, Object track) {
        if (provider == null) return;
        Class<?> type = provider.getClass();
        ModernMapping mapping = ModernMapping.forProvider(type.getName());
        if (mapping == null && !type.getName().equals("p.yca0")) return;
        try {
            ProviderBinding binding = providerBindingFor(type, mapping);
            if (track != null) {
                if (!binding.contextTrack.isInstance(track)) return;
                String uri = canonicalUri((String) binding.trackUri.invoke(track));
                if (uri.isEmpty()) return;
            }
            ProviderDependencies captured = providerDependencies;
            // Recheck the mutable fields on R8's merged mapper before reusing a capture.
            if (captured == null || captured.provider != provider || !binding.stillBound(captured)) {
                captured = binding.capture(provider);
                if (captured == null) {
                    if (binding.modern != null) runOnMain(() -> invalidateProvider(provider));
                    return;
                }
            }
            if (captured.source == null) captured = binding.withPlayerSource(captured);
            providerDependencies = captured;
            final ProviderDependencies dependencies = captured;
            runOnMain(() -> useProvider(dependencies));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            runOnMain(() -> {
                if (mapping != null) invalidateProvider(provider);
                if (!mappingWarningLogged) {
                    mappingWarningLogged = true;
                    Log.w(TAG, "Native karaoke support mapping unavailable: " + error.getClass().getSimpleName());
                }
            });
        }
    }

    /** Called on main before a new enable request can use a cached eligibility result. */
    static void refreshBeforeEnable() {
        if (activeProvider != null && activeProvider.binding.modern != null
                && activeProvider.binding.modern.nativeFlags != null) requestIfNeeded();
    }

    static void onNativeAvailability(Object value) {
        nativeAvailability = value;
        runOnMain(SpotifyKaraokeEligibility::requestIfNeeded);
    }

    private static void useProvider(ProviderDependencies value) {
        boolean sourceChanged = playerSource != value.source;
        boolean dependenciesChanged = repository != value.repository
                || (value.binding.modern != null && activeProvider != null
                    && (activeProvider.predicate != value.predicate || sourceChanged));
        if (dependenciesChanged) {
            stopObservingPlayer();
            cancel();
            CACHE.clear();
            loaded = false;
            supported = false;
        }
        activeProvider = value;
        repository = value.repository;
        playerSource = value.source;
        playerSourceOwner = value.source != null ? value.pool : null;
        if (dependenciesChanged || sourceChanged) publish();
        requestIfNeeded();
    }

    private static void invalidateProvider(Object provider) {
        if (activeProvider == null || activeProvider.provider != provider) return;
        activeProvider = null;
        repository = null;
        playerSource = null;
        playerSourceOwner = null;
        stopObservingPlayer();
        CACHE.clear();
        clearEligibility();
    }

    /** Returns the captured native player-state Flowable. */
    public static Object playerStateSource() {
        return playerSource;
    }

    public static void stop() {
        runOnMain(() -> {
            listener = null;
            currentUri = "";
            loaded = false;
            supported = false;
            cancel();
            stopObservingPlayer();
        });
    }

    // Emit transitions only. Never include song IDs, request data or account details.
    private static String lastGate = "";

    private static void reportGate(String state) {
        if (state.equals(lastGate)) return;
        lastGate = state;
        Log.i(TAG, "Sing eligibility " + state);
    }

    private static void requestIfNeeded() {
        if (listener == null || currentUri.isEmpty()) return;
        if (activeProvider == null) {
            reportGate("waiting for card provider");
            return;
        }
        ProviderDependencies provider = activeProvider;
        ModernBinding modern = provider.binding.modern;
        if (modern != null) {
            observePlayer(provider);
            try {
                String blocked = null;
                if (provider.source == null) blocked = "waiting for player source";
                else if (nativeTrack == null) blocked = "no eligible player track";
                else if (!currentUri.equals(nativeTrack.uri)) blocked = "waiting for track change";
                else if (!provider.binding.stillBound(provider)) blocked = "card provider changed";
                else blocked = modern.featureBlockReason(provider.repository);
                if (blocked != null) {
                    reportGate(blocked);
                    clearEligibility();
                    return;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                reportGate("native check failed " + error.getClass().getSimpleName());
                clearEligibility();
                return;
            }
        }
        if (!pendingUri.isEmpty()) return;
        Cached cached = CACHE.get(currentUri);
        if (cached != null && SystemClock.elapsedRealtime() - cached.at < CACHE_MS) {
            if (loaded != cached.loaded || supported != cached.supported) {
                loaded = cached.loaded;
                supported = cached.supported;
                publish();
            }
            return;
        }
        final String uri = currentUri;
        final int requestGeneration = ++generation;
        pendingUri = uri;
        try {
            ClassLoader loader = provider.repository.getClass().getClassLoader();
            Object single;
            if (modern == null) {
                single = provider.repository.getClass().getMethod("b", String.class, String.class)
                        .invoke(provider.repository, uri, null);
            } else {
                Object cachedResponse = modern.cachedResponse(provider.repository, uri);
                if (cachedResponse != null) {
                    consume(requestGeneration, uri, cachedResponse, provider);
                    return;
                }
                single = modern.request.invoke(provider.repository, uri, nativeTrack.playbackId, modern.npv, null);
            }
            Class<?> singleType = Class.forName("io.reactivex.rxjava3.core.Single", false, loader);
            if (!singleType.isInstance(single)) throw new IllegalStateException("Native lyrics result type changed");
            Class<?> schedulerType = Class.forName("io.reactivex.rxjava3.core.Scheduler", false, loader);
            Object ioScheduler = Class.forName("io.reactivex.rxjava3.schedulers.Schedulers", true, loader)
                    .getField("c").get(null);
            single = singleType.getMethod("subscribeOn", schedulerType).invoke(single, ioScheduler);
            single = singleType.getMethod("timeout", long.class, TimeUnit.class)
                    .invoke(single, TIMEOUT_MS, TimeUnit.MILLISECONDS);
            Class<?> consumer = Class.forName("io.reactivex.rxjava3.functions.Consumer", false, loader);
            Object success = callback(consumer, "accept", response ->
                    consume(requestGeneration, uri, response, provider));
            Object failure = callback(consumer, "accept", ignored ->
                    finish(requestGeneration, uri, false, false));
            subscription = singleType.getMethod("subscribe", consumer, consumer).invoke(single, success, failure);
            MAIN.postDelayed(() -> finish(requestGeneration, uri, false, false), TIMEOUT_MS);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Log.w(TAG, "Native karaoke support request unavailable: " + error.getClass().getSimpleName());
            finish(requestGeneration, uri, false, false);
        }
    }

    private static void consume(int expectedGeneration, String uri, Object response, ProviderDependencies provider) {
        if (!isCurrent(expectedGeneration, uri)) return;
        try {
            ModernBinding modern = provider.binding.modern;
            if (modern != null) {
                if (!provider.binding.stillBound(provider) || modern.featureBlockReason(provider.repository) != null) {
                    clearEligibility();
                    return;
                }
                finish(expectedGeneration, uri, true, modern.supported(response));
                return;
            }
            if (response == null || !response.getClass().getName().equals("p.eve")) {
                throw new IllegalStateException("Native lyrics response shape changed");
            }
            Object lyrics = field(response, "a");
            if (!lyrics.getClass().getName().equals("p.q4a0")) throw new IllegalStateException("Native lyrics shape changed");
            Object vocalRemoval = field(lyrics, "g");
            if (!vocalRemoval.getClass().getName().equals("p.p4a0")) throw new IllegalStateException("Native support shape changed");
            finish(expectedGeneration, uri, true, (Boolean) field(vocalRemoval, "a"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            finish(expectedGeneration, uri, false, false);
        }
    }

    private static boolean isCurrent(int expectedGeneration, String uri) {
        return listener != null && generation == expectedGeneration && uri.equals(currentUri) && uri.equals(pendingUri);
    }

    private static void finish(int expectedGeneration, String uri, boolean resultLoaded, boolean resultSupported) {
        if (!isCurrent(expectedGeneration, uri)) return;
        loaded = resultLoaded;
        supported = resultLoaded && resultSupported;
        reportGate(!loaded ? "lookup failed" : supported ? "supported" : "unsupported track");
        CACHE.put(uri, new Cached(loaded, supported));
        cancel();
        publish();
    }

    private static void cancel() {
        generation++;
        pendingUri = "";
        Object current = subscription;
        subscription = null;
        dispose(current);
    }

    private static void dispose(Object current) {
        if (current == null) return;
        try {
            Class.forName("io.reactivex.rxjava3.disposables.Disposable", false, current.getClass().getClassLoader())
                    .getMethod("dispose").invoke(current);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
    }

    private static void clearEligibility() {
        cancel();
        if (!loaded && !supported) return;
        loaded = false;
        supported = false;
        publish();
    }

    private static void observePlayer(ProviderDependencies provider) {
        if (provider.source == null || observedPlayerSource == provider.source) return;
        stopObservingPlayer();
        observedPlayerSource = provider.source;
        int expected = playerGeneration;
        try {
            ClassLoader loader = provider.binding.providerType.getClassLoader();
            Class<?> consumer = Class.forName("io.reactivex.rxjava3.functions.Consumer", false, loader);
            Class<?> action = Class.forName("io.reactivex.rxjava3.functions.Action", false, loader);
            Object next = callback(consumer, "accept", state -> onPlayerState(expected, state));
            Object error = callback(consumer, "accept", ignored -> onPlayerState(expected, null));
            Object complete = callback(action, "run", ignored -> onPlayerState(expected, null));
            playerSubscription = provider.binding.flowable.getMethod("subscribe", consumer, consumer, action)
                    .invoke(provider.source, next, error, complete);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            clearEligibility();
        }
    }

    private static void onPlayerState(int expected, Object state) {
        if (expected != playerGeneration || listener == null || activeProvider == null) return;
        ProviderDependencies provider = activeProvider;
        NativeTrack next = null;
        try {
            next = provider.binding.modern.trackFromState(state, provider.predicate, provider.binding.trackUri);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        if (next == null ? nativeTrack == null : next.equals(nativeTrack)) return;
        nativeTrack = next;
        CACHE.clear();
        clearEligibility();
        requestIfNeeded();
    }

    private static void stopObservingPlayer() {
        playerGeneration++;
        observedPlayerSource = null;
        nativeTrack = null;
        dispose(playerSubscription);
        playerSubscription = null;
    }

    private static Object callback(Class<?> type, String callbackMethod, Consumer<Object> sink) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals(callbackMethod)) {
                Object value = args == null ? null : args[0];
                MAIN.post(() -> sink.accept(value));
                return null;
            }
            return objectMethod(proxy, method, args);
        });
    }

    private static void publish() {
        Listener current = listener;
        if (current != null) {
            try { current.onEligibility(currentUri, loaded, supported); }
            catch (RuntimeException error) {
                Log.w(TAG, "Native karaoke eligibility listener failed: " + error.getClass().getSimpleName());
            }
        }
    }

    private static void runOnMain(Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else MAIN.post(action);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getField(name);
        return field.get(owner);
    }

    private static String canonicalUri(String value) {
        return value != null && TRACK_URI.matcher(value).matches() ? value : "";
    }

    private static ProviderBinding providerBindingFor(Class<?> type, ModernMapping mapping)
            throws ReflectiveOperationException {
        ProviderBinding cached = providerBinding;
        if (cached == null || cached.providerType != type) {
            synchronized (SpotifyKaraokeEligibility.class) {
                cached = providerBinding;
                if (cached == null || cached.providerType != type) {
                    cached = new ProviderBinding(type, mapping);
                    providerDependencies = null;
                    providerBinding = cached;
                }
            }
        }
        return cached;
    }

    /** One validated provider is retained; no card, ContextTrack or Activity is cached. */
    private static final class ProviderDependencies {
        final ProviderBinding binding;
        final Object provider, mapper, repository, predicate, pool, source;

        ProviderDependencies(ProviderBinding binding, Object provider, Object mapper, Object repository,
                             Object predicate, Object pool, Object source) {
            this.binding = binding;
            this.provider = provider;
            this.mapper = mapper;
            this.repository = repository;
            this.predicate = predicate;
            this.pool = pool;
            this.source = source;
        }
    }

    private static final class ProviderBinding {
        final Class<?> providerType, contextTrack, mapperType, repositoryType, flowable;
        final Field providerMapper, providerPool, mapperBranch, mapperRepository, repositoryService;
        final Method trackUri;
        final int branch;
        final ModernBinding modern;
        Method poolState, stateFlow;
        Field playerSourceOwnerField;

        ProviderBinding(Class<?> type, ModernMapping mapping) throws ReflectiveOperationException {
            providerType = type;
            ClassLoader loader = type.getClassLoader();
            contextTrack = Class.forName("com.spotify.player.model.ContextTrack", false, loader);
            trackUri = contextTrack.getMethod("uri");
            mapperType = Class.forName(mapping == null ? "p.yh" : mapping.mapper, false, loader);
            repositoryType = Class.forName(mapping == null ? "p.eda0" : mapping.repository, false, loader);
            flowable = Class.forName("io.reactivex.rxjava3.core.Flowable", false, loader);
            providerMapper = finalField(type, "c");
            providerPool = finalField(type, "a");
            // The new card validates the concrete repository and predicate dependencies.
            mapperBranch = mapping == ModernMapping.V9_2_12 ? null : finalField(mapperType, "a");
            mapperRepository = mapperType.getField("c");
            repositoryService = finalField(repositoryType, "d");
            branch = mapping == null ? 26 : mapping.branch;
            modern = mapping == null ? null : new ModernBinding(mapping, this);
            try {
                if (modern == null) {
                    poolState = Class.forName("p.fzi0", false, loader).getMethod("c");
                    stateFlow = Class.forName("p.o131", false, loader).getMethod("e");
                } else {
                    poolState = providerPool.getType().getMethod("c");
                    playerSourceOwnerField = finalField(poolState.getReturnType(), "b");
                    // The card adds filters to this stream. Observe it before those filters
                    // so a state with no usable track also clears eligibility.
                    stateFlow = playerSourceOwnerField.getType().getMethod("a");
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Optional player-source compatibility cannot block support lookup.
            }
        }

        boolean stillBound(ProviderDependencies value) throws ReflectiveOperationException {
            return value.repository == mapperRepository.get(value.mapper)
                    && (modern == null || value.predicate == modern.mapperPredicate.get(value.mapper));
        }

        ProviderDependencies capture(Object provider) throws ReflectiveOperationException {
            Object mapper = providerMapper.get(provider);
            if (!mapperType.isInstance(mapper)
                    || (mapperBranch != null && mapperBranch.getInt(mapper) != branch)) return null;
            Object repository = mapperRepository.get(mapper);
            if (!repositoryType.isInstance(repository)) return null;
            Object service = repositoryService.get(repository);
            if (service == null) return null;
            Object predicate = null;
            if (modern == null) {
                String name = service.getClass().getName();
                if (!name.equals("p.gea0") && !name.equals("p.vja0")) return null;
            } else {
                predicate = modern.mapperPredicate.get(mapper);
                if (!modern.trackAllowed.getDeclaringClass().isInstance(predicate) || !modern.acceptsService(service)) {
                    return null;
                }
            }
            return new ProviderDependencies(this, provider, mapper, repository, predicate, providerPool.get(provider), null);
        }

        ProviderDependencies withPlayerSource(ProviderDependencies value) {
            Object source = null;
            try {
                if (value.pool == playerSourceOwner) source = playerSource;
                else if (poolState != null && stateFlow != null) {
                    Object stateOwner = poolState.invoke(value.pool);
                    if (playerSourceOwnerField != null) stateOwner = playerSourceOwnerField.get(stateOwner);
                    source = stateFlow.invoke(stateOwner);
                }
                if (!flowable.isInstance(source)) source = null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // Retry a not-yet-ready pool on the next provider event.
            }
            return source == null ? value : new ProviderDependencies(this, value.provider, value.mapper,
                    value.repository, value.predicate, value.pool, source);
        }

        private static Field finalField(Class<?> type, String name) throws NoSuchFieldException {
            Field field = type.getField(name);
            if (!Modifier.isFinal(field.getModifiers())) throw new NoSuchFieldException("Mutable provider dependency");
            return field;
        }
    }

    private enum ModernMapping {
        V9_2_4("p.pth0", "p.svc", 17, "p.xth0", "p.anh0", "p.cnh0", "p.qft0",
                "p.duh0", "p.b0i0", "p.mu4", "p.qx4", "a", "p.nyh", "p.yjh0", "p.xjh0"),
        V9_2_6("p.e5i0", "p.iyc", 18, "p.p5i0", "p.iyh0", "p.kyh0", "p.lvt0",
                "p.w5i0", "p.tbi0", "p.dv4", "p.hy4", "b", "p.l3i", "p.cvh0", "p.bvh0"),
        V9_2_8("p.h3j0", "p.t6d", 18, "p.u3j0", "p.rvi0", "p.yvi0", "p.wyu0",
                "p.b4j0", "p.iaj0", "p.uw4", "p.b05", "b", "p.dei", "p.psi0", "p.osi0"),
        V9_2_12("p.f4k0", "p.ogd", 0, "p.t4k0", "p.qwj0", "p.xwj0", "p.l5w0",
                "p.y4k0", "p.hbk0", "p.a15", "p.g45", "b", "p.lsi", "p.mtj0", "p.ltj0");

        final String provider, mapper, repository, predicate, requestOrigin, stateOptional;
        final int branch;
        final String service, serviceV3, removalConfig, singConfig, flagGetter, response, lyrics, removalStatus;

        ModernMapping(String provider, String mapper, int branch, String repository, String predicate,
                      String requestOrigin, String stateOptional, String service, String serviceV3,
                      String removalConfig, String singConfig, String flagGetter, String response,
                      String lyrics, String removalStatus) {
            this.provider = provider;
            this.mapper = mapper;
            this.branch = branch;
            this.repository = repository;
            this.predicate = predicate;
            this.requestOrigin = requestOrigin;
            this.stateOptional = stateOptional;
            this.service = service;
            this.serviceV3 = serviceV3;
            this.removalConfig = removalConfig;
            this.singConfig = singConfig;
            this.flagGetter = flagGetter;
            this.response = response;
            this.lyrics = lyrics;
            this.removalStatus = removalStatus;
        }

        static ModernMapping forProvider(String name) {
            if (V9_2_4.provider.equals(name)) return V9_2_4;
            if (V9_2_6.provider.equals(name)) return V9_2_6;
            if (V9_2_8.provider.equals(name)) return V9_2_8;
            if (V9_2_12.provider.equals(name)) return V9_2_12;
            return null;
        }
    }

    private static final class ModernBinding {
        final Field mapperPredicate, serviceField, flagProvider, flagProviderV3, remoteConfigStore;
        final Field repositoryCache, cacheEntries, lyrics, removal, hasRemoval, lyricsStatus, syncStatus;
        final Method trackAllowed, stateTrack, statePlaybackId, unwrapOptional, request, cacheGet;
        final Method providerGet, removalEnabled, singEnabled, nativeFlags;
        final Field nativeRepository;
        final Constructor<?> singConfig;
        final Object npv;
        Object currentStore;
        Object currentConfig;

        ModernBinding(ModernMapping mapping, ProviderBinding binding) throws ReflectiveOperationException {
            ClassLoader loader = binding.providerType.getClassLoader();
            mapperPredicate = binding.mapperType.getField("d");
            trackAllowed = Class.forName(mapping.predicate, false, loader).getMethod("a", binding.contextTrack);
            Class<?> state = Class.forName("com.spotify.player.model.PlayerState", false, loader);
            stateTrack = state.getMethod("track");
            statePlaybackId = state.getMethod("playbackId");
            Class<?> optional = Class.forName(mapping.stateOptional, false, loader);
            if (stateTrack.getReturnType() != optional || statePlaybackId.getReturnType() != optional) {
                throw new NoSuchMethodException("Native player state shape changed");
            }
            unwrapOptional = optional.getMethod("h");

            Class<?> origin = Class.forName(mapping.requestOrigin, false, loader);
            npv = ProviderBinding.finalField(origin, "c").get(null);
            if (!(npv instanceof Enum) || !((Enum<?>) npv).name().equals("NPV")) {
                throw new IllegalStateException("Native Sing request origin changed");
            }
            request = binding.repositoryType.getMethod("d", String.class, String.class, origin, String.class);
            repositoryCache = ProviderBinding.finalField(binding.repositoryType, "c");
            cacheEntries = ProviderBinding.finalField(repositoryCache.getType(), "a");
            cacheGet = cacheEntries.getType().getMethod("c", Object.class);
            lyrics = typedField(Class.forName(mapping.response, false, loader), "a",
                    Class.forName(mapping.lyrics, false, loader));
            removal = typedField(lyrics.getType(), "g", Class.forName(mapping.removalStatus, false, loader));
            hasRemoval = typedField(removal.getType(), "a", boolean.class);
            lyricsStatus = typedField(lyrics.getType(), "h", int.class);
            syncStatus = typedField(lyrics.getType(), "b", int.class);

            serviceField = binding.repositoryService;
            flagProvider = ProviderBinding.finalField(Class.forName(mapping.service, false, loader), "b");
            flagProviderV3 = typedField(Class.forName(mapping.serviceV3, false, loader), "b", flagProvider.getType());
            providerGet = flagProvider.getType().getMethod("get");
            if (mapping == ModernMapping.V9_2_12) {
                Class<?> availability = Class.forName("p.mwf1", false, loader);
                nativeFlags = availability.getMethod("c");
                nativeRepository = typedField(availability, "f", binding.repositoryType);
                if (nativeFlags.getReturnType() != boolean.class) throw new NoSuchMethodException("Native Sing flags");
                removalEnabled = singEnabled = null;
                remoteConfigStore = null;
                singConfig = null;
                return;
            }
            nativeFlags = null;
            nativeRepository = null;
            Class<?> removalConfig = Class.forName(mapping.removalConfig, false, loader);
            removalEnabled = removalConfig.getMethod(mapping.flagGetter);
            remoteConfigStore = ProviderBinding.finalField(removalConfig, "b");
            Class<?> singType = Class.forName(mapping.singConfig, false, loader);
            singEnabled = singType.getMethod(mapping.flagGetter);
            singConfig = singType.getConstructor(boolean.class, remoteConfigStore.getType());
        }

        boolean acceptsService(Object service) {
            return flagProvider.getDeclaringClass().isInstance(service)
                    || flagProviderV3.getDeclaringClass().isInstance(service);
        }

        /** A null reason means Spotify has enabled both native features. */
        String featureBlockReason(Object repository) throws ReflectiveOperationException {
            if (nativeFlags != null) {
                Object availability = nativeAvailability;
                if (!nativeFlags.getDeclaringClass().isInstance(availability)) return "waiting for Sing service";
                if (nativeRepository.get(availability) != repository) return "different Sing repository";
                return Boolean.TRUE.equals(nativeFlags.invoke(availability)) ? null : "native Sing flags disabled";
            }
            Object service = serviceField.get(repository);
            Field provider = flagProvider.getDeclaringClass().isInstance(service) ? flagProvider : flagProviderV3;
            Object config = providerGet.invoke(provider.get(service));
            if (!Boolean.TRUE.equals(removalEnabled.invoke(config))) return "vocal removal disabled";
            Object store = remoteConfigStore.get(config);
            if (store == null) return "waiting for native config";
            if (currentStore != store) {
                // Same read-only property model and false default used by SingAvailabilityImpl.
                currentConfig = singConfig.newInstance(false, store);
                currentStore = store;
            }
            return Boolean.TRUE.equals(singEnabled.invoke(currentConfig)) ? null : "native Sing disabled";
        }

        NativeTrack trackFromState(Object state, Object predicate, Method trackUri) throws ReflectiveOperationException {
            if (!stateTrack.getDeclaringClass().isInstance(state)) return null;
            Object track = unwrapOptional.invoke(stateTrack.invoke(state));
            if (!trackUri.getDeclaringClass().isInstance(track)) return null;
            String uri = canonicalUri((String) trackUri.invoke(track));
            if (uri.isEmpty()) return null;
            Object id = unwrapOptional.invoke(statePlaybackId.invoke(state));
            if (!(id instanceof String) || ((String) id).isEmpty()
                    || !Boolean.TRUE.equals(trackAllowed.invoke(predicate, track))) return null;
            return new NativeTrack(uri, (String) id);
        }

        Object cachedResponse(Object repository, String uri) throws ReflectiveOperationException {
            return cacheGet.invoke(cacheEntries.get(repositoryCache.get(repository)), uri);
        }

        boolean supported(Object response) throws ReflectiveOperationException {
            Object model = lyrics.get(response);
            return hasRemoval.getBoolean(removal.get(model))
                    && lyricsStatus.getInt(model) == 1 && syncStatus.getInt(model) == 3;
        }

        private static Field typedField(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
            Field field = ProviderBinding.finalField(owner, name);
            if (field.getType() != type) throw new NoSuchFieldException("Native eligibility field type changed");
            return field;
        }
    }

    private record NativeTrack(String uri, String playbackId) {}

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
        if (method.getName().equals("equals")) return proxy == args[0];
        if (method.getName().equals("toString")) return "ivLyrics native karaoke support callback";
        throw new UnsupportedOperationException(method.getName());
    }

    private static final class Cached {
        final boolean loaded;
        final boolean supported;
        final long at = SystemClock.elapsedRealtime();

        Cached(boolean loaded, boolean supported) {
            this.loaded = loaded;
            this.supported = supported;
        }
    }
}
