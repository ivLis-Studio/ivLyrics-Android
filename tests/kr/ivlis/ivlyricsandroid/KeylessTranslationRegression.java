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
import java.util.stream.Collectors;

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

    private static boolean hasOtherScript(String text) {
        return text.codePoints().anyMatch(letter -> Character.isLetter(letter)
                && Character.UnicodeScript.of(letter) != Character.UnicodeScript.LATIN);
    }

    /** Bing refuses more than 1,000 characters. Google leaves Latin lines alone next to another script. */
    private static Reply answer(String provider, String source) {
        boolean google = provider.equals(GOOGLE_ID);
        if (!google && source.length() > 1_000) return new Reply(200, "{\"statusCode\":400}");
        boolean skipLatin = google && hasOtherScript(source);
        return new Reply(200, result(provider, source.lines()
                .map(line -> skipLatin && !hasOtherScript(line) ? line : "T:" + line)
                .collect(Collectors.joining("\n"))));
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
                reply = replies.isEmpty() ? answer(provider, source) : replies.remove();
                return reply.status;
            }
            throw new AssertionError("Missing translation text");
        }
    }

    private static String rejectsOnce(String provider, Reply reply) throws Exception {
        int before = posts.size();
        replies.add(reply);
        try {
            translateWithProvider(provider, Collections.nCopies(40, "Hello"), "ko");
            throw new AssertionError("Invalid reply accepted: " + reply);
        } catch (ProviderException expected) {
            check(posts.size() == before + 1, "Unexpected retry or paragraph split: " + reply);
            return expected.getMessage();
        }
    }

    private static List<String> translatePosts(String provider, List<String> lines) throws Exception {
        posts.clear();
        return translateWithProvider(provider, lines, "ko").values;
    }

    private static void checkLimit(String provider, int limit) throws Exception {
        String half = "x".repeat(limit / 2 - 1);
        translatePosts(provider, List.of(half, half + "x"));
        check(posts.size() == 1 && posts.get(0).length() == limit, "Fill a request up to the limit");
        translatePosts(provider, List.of(half, half + "xx"));
        check(posts.size() == 2, "Start another request above the limit");
        translatePosts(provider, List.of("x".repeat(limit)));
        check(posts.size() == 1, "Send a line at the limit whole");
        translatePosts(provider, List.of("x".repeat(limit + 1)));
        check(posts.equals(List.of("x".repeat(limit), "x")), "Split a line above the limit");

        List<String> song = new ArrayList<>();
        List<String> japanese = new ArrayList<>();
        for (int line = 10; line < 50; line++) {
            song.add("Line " + line + " keeps on singing until sunrise");
            japanese.add("第" + line + "夜の歌");
        }
        // The English song reaches Bing's 1,000 characters at 25 lines. The short Japanese one is split by the line cap.
        for (List<String> lines : List.of(song, japanese)) {
            check(translatePosts(provider, lines).equals(lines.stream().map(line -> "T:" + line).toList())
                    && posts.equals(provider.equals(GOOGLE_ID) ? List.of(String.join("\n", lines))
                    : List.of(String.join("\n", lines.subList(0, 25)), String.join("\n", lines.subList(25, 40)))),
                    "Send a 40-line song to Google whole and to Bing as 25 and 15 lines");
        }

        // Neither limit is a multiple of 11 characters, so every window ends inside a word.
        String words = "everything ".repeat(limit / 4).trim();
        List<String> translated = translatePosts(provider, List.of("Hello", "Lead / (" + words + ")", "Bye"));
        List<String> pieces = posts.subList(1, posts.size() - 1);
        check(posts.get(0).equals("Hello\nLead") && String.join(" ", pieces).equals(words) && pieces.size() == 3
                && pieces.stream().allMatch(piece -> piece.length() <= limit && piece.endsWith("everything")),
                "Split a long line between words");
        check(translated.equals(List.of("T:Hello", "T:Lead / (T:" + String.join(" T:", pieces) + ")", "T:Bye")),
                "Join a long line in its place");
        String head = "x".repeat(limit - 1);
        check(translatePosts(provider, List.of(head + "😀end")).equals(List.of("T:" + head + " T:😀end"))
                && posts.equals(List.of(head, "😀end")), "Keep a surrogate pair together");
        translatePosts(provider, List.of("a " + "x".repeat(limit)));
        check(posts.get(0).length() == limit, "Ignore a space in the first half");
        check(translatePosts(provider, List.of("Hello" + " ".repeat(limit * 2) + "Bye")).equals(List.of("T:Hello T:Bye"))
                && posts.size() == 2, "Do not send a blank piece");
    }

    private static void checkScripts() throws Exception {
        List<String> song = List.of("[Verse]", "Like this", "창문에 비친", "Stay / 내게 와", "", "(Come back)",
                "Baby 이 밤이 지나면", "（너에게 / Te quiero, bébé）", "1, 2, 3");
        List<String> translated = List.of("[Verse]", "T:Like this", "T:창문에 비친", "T:Stay / T:내게 와", "",
                "(T:Come back)", "T:Baby 이 밤이 지나면", "（T:너에게 / T:Te quiero, bébé）", "T:1, 2, 3");
        for (String language : List.of("ko", "ja", "zh-CN", "ru", "en")) {
            posts.clear();
            check(translateWithProvider(GOOGLE_ID, song, language).values.equals(translated)
                    && posts.equals(List.of("Like this\nStay\nCome back\nTe quiero, bébé\n1, 2, 3",
                    "창문에 비친\n내게 와\nBaby 이 밤이 지나면\n너에게")), "Send Latin lines to Google apart: " + language);
        }
        check(translatePosts(BING_ID, song).equals(translated) && posts.size() == 1, "Keep scripts together for Bing");
        List<String> alternating = new ArrayList<>();
        for (int line = 0; line < 40; line++) alternating.addAll(List.of("Stay", "君が好き"));
        check(translatePosts(GOOGLE_ID, alternating).equals(alternating.stream().map(line -> "T:" + line).toList())
                && posts.size() == 2, "Group lines by script before filling requests");
        for (List<String> single : List.of(List.of("사랑해", "1, 2, 3", "너를"), List.of("カラオケ", "君が好き", "1・2・3"),
                List.of("Я люблю тебя", "100"), List.of("Like this", "1, 2, 3", "Te quiero, bébé"))) {
            translatePosts(GOOGLE_ID, single);
            check(posts.equals(List.of(String.join("\n", single))), "Lyrics in one script keep their request");
        }
        for (String line : List.of("사랑해", "Stay")) {
            translatePosts(GOOGLE_ID, Collections.nCopies(81, line));
            check(posts.size() == 3, "A long song in one script keeps its request count");
        }
        posts.clear();
        translateMetadataWithProvider(GOOGLE_ID, List.of("밤 산책", "Guest"), "ja");
        check(posts.equals(List.of("밤 산책\nGuest")), "Title and artist share a request");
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
        check(posts.equals(provider.equals(BING_ID) ? List.of("Lead\nEcho\n夕日\nHello")
                : List.of("Lead\nEcho\nHello", "夕日")), "Batch only translatable parts");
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
        int last = provider.equals(BING_ID) ? 24 : 39;
        List<String> batch = new ArrayList<>(Collections.nCopies(last, "Hello"));
        batch.add("Lead / (Echo)");
        check(translateWithProvider(provider, batch, "ko").values.get(last).equals("T:Lead / (T:Echo)")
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
        checkLimit(BING_ID, 1_000);
        checkLimit(GOOGLE_ID, 3_500);
        checkScripts();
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
        Reply refusal = new Reply(200, "{\"statusCode\":400}");
        check(rejectsOnce(BING_ID, refusal).endsWith("(400)"), "Report the status of a refused text");
        for (Reply reply : List.of(refusal, new Reply(200, result(BING_ID, "\n")))) {
            replies.add(reply);
            Result fallback = translate(List.of("Hello", "Bye"), "ko", true, true);
            check(fallback.providerId.equals(GOOGLE_ID) && fallback.values.equals(List.of("T:Hello", "T:Bye")),
                    "A refused or blank Bing result must allow Google fallback");
        }
        System.out.println("Keyless translation regression: " + checks + " checks passed");
    }
}
