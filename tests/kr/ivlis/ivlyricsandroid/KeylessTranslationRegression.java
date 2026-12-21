package kr.ivlis.ivlyricsandroid;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.net.URLStreamHandler;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static kr.ivlis.ivlyricsandroid.KeylessTranslationProviders.*;

// Only the localization layer is stubbed. Run in a dedicated JVM because the URL handler is global.
final class AppI18n {
    static String t(String language, String key) { return key; }
}

public final class KeylessTranslationRegression {
    private record Reply(int status, String body) {}
    private static final ArrayDeque<Reply> replies = new ArrayDeque<>();
    private static final List<String> posts = new ArrayList<>();
    private static String bingUserAgent;
    private static int configLoads;
    private static int checks;

    private static void check(boolean success, String message) {
        if (!success) throw new AssertionError(message);
        checks++;
    }

    private static String result(String provider, String text) {
        String quoted = JSONObject.quote(text);
        return provider.equals(BING_ID) ? "[{\"translations\":[{\"text\":" + quoted + "}]}]" : "[[[" + quoted + "]]]";
    }

    private static final class MockConnection extends HttpURLConnection {
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();
        private Reply reply;

        MockConnection(URL url) { super(url); }
        @Override public void connect() {}
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public OutputStream getOutputStream() { return body; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(reply.body.getBytes(UTF_8)); }
        @Override public InputStream getErrorStream() { return getInputStream(); }
        @Override public Map<String, List<String>> getHeaderFields() { return Map.of(); }

        @Override public int getResponseCode() {
            if (reply != null) return reply.status;
            String agent = getRequestProperty("User-Agent");
            if (agent == null || !agent.startsWith("ivLyrics-Android/")) {
                throw new AssertionError("The Android app must identify itself on every request");
            }
            if (method.equals("GET")) {
                bingUserAgent = agent;
                reply = new Reply(200, "IG:\"fixture\" data-iid=\"translator\" params_AbusePreventionHelper = ["
                        + System.currentTimeMillis() + ",\"token-" + (++configLoads) + "\",600000]");
                return reply.status;
            }
            if (!method.equals("POST") || !"application/json".equals(getRequestProperty("Accept"))) {
                throw new AssertionError("Expected a translation POST accepting JSON");
            }
            for (String field : body.toString(UTF_8).split("&")) {
                if (!field.startsWith("q=") && !field.startsWith("text=")) continue;
                String provider = field.startsWith("q=") ? GOOGLE_ID : BING_ID;
                if (provider.equals(BING_ID)) {
                    String query = url.getQuery();
                    if (!agent.equals(bingUserAgent) || !query.contains("&IG=fixture")
                            || query.indexOf("&IG=") != query.lastIndexOf("&IG=")
                            || query.contains("&&") || query.contains("edgepdftranslator=1")) {
                        throw new AssertionError("Inconsistent Bing translator page and POST");
                    }
                }
                String source = URLDecoder.decode(field.substring(field.indexOf('=') + 1), UTF_8);
                posts.add(source);
                reply = replies.isEmpty()
                        ? new Reply(200, result(provider, "T:" + source.replace("\n", "\nT:")))
                        : replies.remove();
                return reply.status;
            }
            throw new AssertionError("Missing translation text");
        }
    }

    private static void rejectsOnce(String provider, Reply reply) throws Exception {
        int before = posts.size();
        replies.add(reply);
        try {
            translateWithProvider(provider, Collections.nCopies(40, "Hello"), "ko");
            throw new AssertionError("Invalid reply accepted: " + reply);
        } catch (ProviderException expected) {
            check(posts.size() == before + 1, "Unexpected retry or paragraph split: " + reply);
        }
    }

    private static void checkAlignment(String provider) throws Exception {
        posts.clear();
        List<String> markers = List.of("", "[Verse]", "[Bridge / Chorus]", "♪", "(...)", "（！）", " ");
        check(translateWithProvider(provider, markers, "ko").values.equals(markers) && posts.isEmpty(),
                "Do not translate markers or punctuation");
        List<String> lines = List.of("[Verse]", "Lead / (Echo)", "", " （ 夕日 ） ", "♪", "(Hello)");
        check(translateWithProvider(provider, lines, "ko").values.equals(
                List.of("[Verse]", "T:Lead / (T:Echo)", "", " （ T:夕日 ） ", "♪", "(T:Hello)")),
                "Preserve row positions, vocal parts, whitespace and original parentheses");
        check(posts.equals(List.of("Lead\nEcho\n夕日\nHello")), "Batch only translatable parts");
        check(translateWithProvider(provider, List.of("（Lead / Echo）", "([Verse])"), "ko").values
                .equals(List.of("（T:Lead / T:Echo）", "([Verse])")), "Keep outer parentheses on a duet");
        check(translateMetadataWithProvider(provider, List.of("[Album]", "Singer / Guest"), "ko").values
                .equals(List.of("T:[Album]", "T:Singer / Guest")), "No lyric rules on metadata");
        posts.clear();
        replies.add(new Reply(200, result(provider, "Merged\n")));
        check(translateWithProvider(provider, List.of("Hello", "Bye"), "ko").values
                .equals(List.of("T:Hello", "T:Bye")), "Recover a missing last line");
        check(posts.equals(List.of("Hello\nBye", "Hello", "Bye")), "Split an incomplete paragraph");
        posts.clear();
        List<String> batch = new ArrayList<>(Collections.nCopies(39, "Hello"));
        batch.add("Lead / (Echo)");
        check(translateWithProvider(provider, batch, "ko").values.get(39).equals("T:Lead / (T:Echo)")
                && posts.size() == 2 && posts.get(1).equals("Echo"), "Vocal parts can straddle a batch boundary");
        rejectsOnce(provider, new Reply(200, result(provider, "\r\n　 \n")));
    }

    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> switch (protocol) {
            case "http", "https" -> new URLStreamHandler() {
                @Override protected URLConnection openConnection(URL url) { return new MockConnection(url); }
            };
            default -> null;
        });
        checkAlignment(BING_ID);
        checkAlignment(GOOGLE_ID);
        for (String invalid : List.of("[[]]", "[[[]]]", "[[[null]]]", "[[[42]]]", "[[[\"ok\"],null]]",
                "[[[\"ok\"],[\"\"]]]")) {
            rejectsOnce(GOOGLE_ID, new Reply(200, invalid));
        }
        rejectsOnce(GOOGLE_ID, new Reply(429, ""));
        rejectsOnce(BING_ID, new Reply(200, "[{\"translations\":[{\"text\":false}]}]"));
        for (Reply rejection : List.of(new Reply(200, "{\"StatusCode\":401}"),
                new Reply(200, "{\"statusCode\":403}"), new Reply(403, ""))) {
            int before = configLoads;
            replies.add(rejection);
            check(translateWithProvider(BING_ID, List.of("Hello"), "ko").values.equals(List.of("T:Hello"))
                    && configLoads == before + 1, "Refresh rejected session once");
        }
        int before = configLoads;
        replies.add(new Reply(200, "{\"StatusCode\":401}"));
        replies.add(new Reply(200, "{\"statusCode\":403}"));
        check(translate(List.of("Hello"), "ko", true, true).providerId.equals(GOOGLE_ID)
                && configLoads == before + 1, "Stop refreshing after a repeated rejection");
        translateWithProvider(BING_ID, List.of("Next song"), "ko");
        check(configLoads == before + 2, "Do not keep a rejected replacement token");
        rejectsOnce(BING_ID, new Reply(200, "{\"ShowCaptcha\":true,\"StatusCode\":401}"));
        rejectsOnce(BING_ID, new Reply(403, "{\"showCaptcha\":true}"));
        rejectsOnce(BING_ID, new Reply(200, "{\"statusCode\":429}"));
        rejectsOnce(BING_ID, new Reply(429, "{\"StatusCode\":401}"));
        replies.add(new Reply(200, result(BING_ID, "\n")));
        Result fallback = translate(List.of("Hello", "Bye"), "ko", true, true);
        check(fallback.providerId.equals(GOOGLE_ID) && fallback.values.equals(List.of("T:Hello", "T:Bye")),
                "A blank Bing result must allow Google fallback");
        System.out.println("Keyless translation regression: " + checks + " checks passed");
    }
}
