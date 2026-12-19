package kr.ivlis.ivlyricsandroid;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Bindings for Spotify's native TrackV4 API, independent of the lyrics UI. */
public enum SpotifyMetadataProfile {
    V9_1_80("9.1.80.2221", "p.w1x", "p.yh", "kotlin.jvm.functions.Function1", "p.x181", "p.fs61", null),
    V9_2_4("9.2.4.2659", "p.rk20", "p.nh", "p.bn50", "p.vel1", "p.zvj1", "p.xvj1"),
    V9_2_6("9.2.6.2785", "p.zw20", "p.yg", "p.xy50", "p.j2m1", "p.cjk1", "p.ajk1"),
    V9_2_8("9.2.8.2987", "p.wd30", "p.ch", "p.ci60", "p.dkn1", "p.q0m1", "p.o0m1"),
    V9_2_12("9.2.12.3767", "p.f640", "p.ah", "p.db70", "p.r3p1", "p.ghn1", "p.ehn1");

    private final String versionName;
    private final String clientType;
    private final String requestType;
    final String functionType;
    final String unitType;
    final String trackType;
    final String externalIdType;

    SpotifyMetadataProfile(String versionName, String clientType, String requestType, String functionType,
                           String unitType, String trackType, String externalIdType) {
        this.versionName = versionName;
        this.clientType = clientType;
        this.requestType = requestType;
        this.functionType = functionType;
        this.unitType = unitType;
        this.trackType = trackType;
        this.externalIdType = externalIdType;
    }

    public static SpotifyMetadataProfile forVersion(String versionName) {
        for (SpotifyMetadataProfile profile : values()) {
            if (profile.versionName.equals(versionName)) return profile;
        }
        return null;
    }

    static SpotifyMetadataProfile forClient(Class<?> clientType) {
        for (SpotifyMetadataProfile profile : values()) {
            if (profile.clientType.equals(clientType.getName())) return profile;
        }
        return null;
    }

    public Method requestMethod(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> client = Class.forName(clientType, false, loader);
        Class<?> request = Class.forName(requestType, false, loader);
        Method method = client.getDeclaredMethod("b", request);
        if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
                || !method.getReturnType().getName().equals("io.reactivex.rxjava3.core.Observable")) {
            throw new NoSuchMethodException("Unexpected native metadata request method");
        }
        return method;
    }
}
