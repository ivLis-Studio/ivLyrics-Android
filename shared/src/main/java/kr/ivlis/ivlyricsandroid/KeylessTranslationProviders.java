package kr.ivlis.ivlyricsandroid;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Translation-only, keyless web providers used before the selected AI provider. */
final class KeylessTranslationProviders {
    static final String BING_ID = "bing-translate";
    static final String GOOGLE_ID = "google-translate";
    static final String BING_LABEL = "Bing Translate";
    static final String GOOGLE_LABEL = "Google Translate";

    private static final int REQUEST_TIMEOUT_MS = 15_000;
    // Bing refuses more than 1,000 characters. It also answers with an empty body after about 10 seconds,
    // and 40 lines of Japanese or Chinese come close to that.
    private static final Service BING = new Service(KeylessTranslationProviders::translateBingText, 25, 1_000, false);
    // Google detects one language per request and returns lines in another one unchanged, such as the
    // English lines of a Korean song.
    private static final Service GOOGLE = new Service(KeylessTranslationProviders::translateGoogleText, 40, 3_500, true);
    private static final Pattern BLANK = Pattern.compile("[\\s\\p{Z}]*");
    private static final Pattern LYRIC_TEXT = Pattern.compile("[\\p{L}\\p{N}]");
    private static final Pattern LATIN = Pattern.compile("\\p{IsLatin}");
    private static final Pattern OTHER_SCRIPT = Pattern.compile("(?!\\p{IsLatin})\\p{L}");
    private static final Pattern SECTION = Pattern.compile("[\\s\\p{Z}]*\\[[^\\]\\r\\n]+][\\s\\p{Z}]*");
    private static final Pattern BACKING_VOCAL = Pattern.compile(
            "([\\s\\p{Z}]*[(（][\\s\\p{Z}]*)([^()（）\\r\\n]+?)([\\s\\p{Z}]*[)）][\\s\\p{Z}]*)"
    );
    // Use the same app identity on the translator page and on both translation requests.
    private static final String USER_AGENT = "ivLyrics-Android/1";

    // Salt-rotated 16-bit packing keeps service routes out of plain-text source.
    private static final String GOOGLE_ENDPOINT = unpack(0x47, 51, new int[]{
            0x728b, 0x2045, 0xed59, 0xef8e, 0x6685, 0xcd63, 0x9527,
            0x49fd, 0x2fc1, 0xe34a, 0xa1f4, 0x5cb4, 0x0377, 0xd52e,
            0xd8f8, 0x57b4, 0xd52b, 0xc674, 0x10b0, 0x4ce0, 0x8632,
            0xd38c, 0x69d8, 0x6107, 0x8d63, 0xc100
    });
    private static final String BING_ORIGIN = unpack(0x6d, 20, new int[]{
            0x58a1, 0x0a6f, 0xc773, 0xc5a4, 0x4faa,
            0xf109, 0xae08, 0x6cc4, 0x4ea6, 0xc162
    });
    private static final String BING_TRANSLATOR_PATH = unpack(0x31, 11, new int[]{
            0x43fd, 0x5022, 0x8666, 0xdab6, 0x10ee, 0xa800
    });
    private static final String BING_TRANSLATE_PATH = unpack(0x52, 27, new int[]{
            0x209e, 0x3552, 0xea18, 0xa6d8, 0x6696, 0xdc6e, 0xc061,
            0x54ef, 0x099f, 0xe344, 0xb2e5, 0x44a8, 0x4a23, 0x8f00
    });

    private static final Object BING_CONFIG_LOCK = new Object();
    private static BingConfig bingConfig;

    private KeylessTranslationProviders() {
    }

    static Result translate(
            List<String> texts,
            String targetLanguage,
            boolean bingEnabled,
            boolean googleEnabled
    ) throws Exception {
        Exception lastError = null;
        if (bingEnabled) {
            try {
                return new Result(
                        translateBatched(texts, targetLanguage, BING),
                        BING_ID,
                        BING_LABEL
                );
            } catch (Exception error) {
                lastError = error;
            }
        }
        if (googleEnabled) {
            try {
                return new Result(
                        translateBatched(texts, targetLanguage, GOOGLE),
                        GOOGLE_ID,
                        GOOGLE_LABEL
                );
            } catch (Exception error) {
                lastError = error;
            }
        }
        if (lastError != null) {
            throw lastError;
        }
        throw new ProviderException("error.keyless_none_enabled", "No keyless translation provider is enabled");
    }

    static Result translateWithProvider(
            String providerId,
            List<String> texts,
            String targetLanguage
    ) throws Exception {
        if (BING_ID.equals(providerId)) {
            return new Result(
                    translateBatched(texts, targetLanguage, BING),
                    BING_ID,
                    BING_LABEL
            );
        }
        if (GOOGLE_ID.equals(providerId)) {
            return new Result(
                    translateBatched(texts, targetLanguage, GOOGLE),
                    GOOGLE_ID,
                    GOOGLE_LABEL
            );
        }
        throw new IOException("Unknown keyless translation provider: " + providerId);
    }

    static Result translateMetadataWithProvider(
            String providerId,
            List<String> texts,
            String targetLanguage
    ) throws Exception {
        if (BING_ID.equals(providerId)) {
            return new Result(
                    translateBatched(texts, targetLanguage, BING, false),
                    BING_ID,
                    BING_LABEL
            );
        }
        if (GOOGLE_ID.equals(providerId)) {
            return new Result(
                    translateBatched(texts, targetLanguage, GOOGLE, false),
                    GOOGLE_ID,
                    GOOGLE_LABEL
            );
        }
        throw new IOException("Unknown keyless translation provider: " + providerId);
    }

    private record TranslationRow(String prefix, String[] parts, String suffix) {
        String render() {
            return prefix + String.join(" / ", parts) + suffix;
        }
    }

    /** A translator, the most it gets in one request and whether Latin lines need requests of their own. */
    private record Service(TextTranslator translator, int maxLines, int maxCharacters, boolean separateScripts) {}

    private static List<String> translateBatched(
            List<String> source,
            String targetLanguage,
            Service service
    ) throws Exception {
        return translateBatched(source, targetLanguage, service, true);
    }

    private static List<String> translateBatched(
            List<String> source,
            String targetLanguage,
            Service service,
            boolean preserveLyricsStructure
    ) throws Exception {
        if (source == null || source.isEmpty()) return Collections.emptyList();
        // Translate only vocal text. Keeping markers, separators and blank slots locally prevents
        // the provider from merging them into adjacent lines or silently dropping a backing vocal.
        List<TranslationRow> rows = new ArrayList<>(source.size());
        List<String> pending = new ArrayList<>();
        List<Consumer<String>> destinations = new ArrayList<>();
        for (String line : source) {
            // Parentheses may wrap the entire duet or just one of its voices.
            Matcher outer = BACKING_VOCAL.matcher(line);
            boolean wrapped = preserveLyricsStructure && outer.matches();
            String text = wrapped ? outer.group(2) : line;
            String[] parts = preserveLyricsStructure ? text.split(" / ", -1) : new String[]{text};
            rows.add(wrapped ? new TranslationRow(outer.group(1), parts, outer.group(3))
                    : new TranslationRow("", parts, ""));
            if (preserveLyricsStructure && SECTION.matcher(text).matches()) continue;
            for (int index = 0; index < parts.length; index++) {
                String part = parts[index];
                if (BLANK.matcher(part).matches()) continue;
                if (preserveLyricsStructure && (SECTION.matcher(part).matches()
                        || !LYRIC_TEXT.matcher(part).find())) continue;
                int column = index;
                Matcher backing = BACKING_VOCAL.matcher(part);
                if (preserveLyricsStructure && backing.matches()) {
                    String prefix = backing.group(1);
                    String suffix = backing.group(3);
                    pending.add(backing.group(2));
                    destinations.add(value -> parts[column] = prefix + value + suffix);
                } else {
                    pending.add(part);
                    destinations.add(value -> parts[column] = value);
                }
            }
        }
        int latinCount = preserveLyricsStructure && service.separateScripts() ? moveLatinFirst(pending, destinations) : 0;
        int start = 0;
        while (start < pending.size()) {
            int end = start;
            int characterCount = 0;
            int groupEnd = start < latinCount ? latinCount : pending.size();
            while (end < groupEnd && end - start < service.maxLines()) {
                int nextLength = pending.get(end).length() + (end > start ? 1 : 0);
                if (end > start && characterCount + nextLength > service.maxCharacters()) {
                    break;
                }
                characterCount += nextLength;
                end++;
            }
            List<String> translated = characterCount > service.maxCharacters()
                    ? Collections.singletonList(translateLongLine(pending.get(start), targetLanguage, service))
                    : translateAligned(pending.subList(start, end), targetLanguage, service.translator());
            for (int index = 0; index < translated.size(); index++) {
                destinations.get(start + index).accept(translated.get(index));
            }
            start = end;
        }
        List<String> output = new ArrayList<>(rows.size());
        for (TranslationRow row : rows) output.add(row.render());
        return output;
    }

    /** Moves lines without another script to the front, each with its destination, and returns their number. */
    private static int moveLatinFirst(List<String> lines, List<Consumer<String>> destinations) {
        // A line of digits has no script, so on its own it must not cost a Korean song another request.
        if (lines.stream().noneMatch(line -> LATIN.matcher(line).find() && !OTHER_SCRIPT.matcher(line).find())) return 0;
        int count = 0;
        for (int index = 0; index < lines.size(); index++) {
            if (OTHER_SCRIPT.matcher(lines.get(index)).find()) continue;
            lines.add(count, lines.remove(index));
            destinations.add(count++, destinations.remove(index));
        }
        return count;
    }

    /** Sends a line above the limit in pieces, each cut after a space when one lies in its second half. */
    private static String translateLongLine(String line, String targetLanguage, Service service) throws Exception {
        List<String> translated = new ArrayList<>();
        String remaining = line;
        while (!remaining.isEmpty()) {
            int end = Math.min(remaining.length(), service.maxCharacters());
            if (end < remaining.length()) {
                // Keep a UTF-16 surrogate pair together.
                if (Character.isHighSurrogate(remaining.charAt(end - 1))) end--;
                int space = Math.max(remaining.lastIndexOf(' ', end - 1), remaining.lastIndexOf('\t', end - 1));
                if (space >= end / 2) end = space + 1;
            }
            String piece = remaining.substring(0, end).trim();
            remaining = remaining.substring(end);
            if (BLANK.matcher(piece).matches()) continue;
            translated.addAll(translateAligned(Collections.singletonList(piece), targetLanguage, service.translator()));
        }
        return String.join(" ", translated);
    }

    private static List<String> translateAligned(
            List<String> lines,
            String targetLanguage,
            TextTranslator translator
    ) throws Exception {
        String translatedText = translator.translate(joinLines(lines), targetLanguage).replace("\r\n", "\n").replace('\r', '\n');
        String[] split = translatedText.split("\n", -1);
        int count = split.length;
        if (count == lines.size() + 1 && split[count - 1].isEmpty()) {
            count--;
        }
        if (count == lines.size()) {
            List<String> output = new ArrayList<>(lines.size());
            for (int index = 0; index < count; index++) {
                if (BLANK.matcher(split[index]).matches()) break;
                output.add(split[index]);
            }
            if (output.size() == count) return output;
        }
        if (lines.size() == 1) {
            return Collections.singletonList(translatedText.replace('\n', ' ').trim());
        }

        // A merged paragraph ending in a newline can have the expected count but an empty last row.
        int middle = (lines.size() + 1) / 2;
        List<String> output = new ArrayList<>(lines.size());
        output.addAll(translateAligned(lines.subList(0, middle), targetLanguage, translator));
        output.addAll(translateAligned(lines.subList(middle, lines.size()), targetLanguage, translator));
        return output;
    }

    // Fail before attempting paragraph repair. A wholly empty reply is a provider failure,
    // so splitting a 40-line batch into 79 requests would only delay the next provider.
    private static String requireTranslation(Object value, String provider) throws ProviderException {
        if (!(value instanceof String) || BLANK.matcher((String) value).matches()) {
            throw new ProviderException("error.provider_unexpected_response_format",
                    provider + " response has no translation text", provider);
        }
        return (String) value;
    }

    private static String translateGoogleText(String text, String targetLanguage) throws Exception {
        String body = form(Map.of(
                "client", "gtx",
                "sl", "auto",
                "tl", normalizeGoogleLanguage(targetLanguage),
                "dt", "t",
                "q", text
        ));
        HttpResponse response = request(
                GOOGLE_ENDPOINT,
                "POST",
                Map.of("Accept", "application/json",
                        "Content-Type", "application/x-www-form-urlencoded;charset=UTF-8"),
                body
        );
        if (response.status < 200 || response.status >= 300) {
            throw new HttpStatusException(response.status, GOOGLE_LABEL, "Google Translate request failed");
        }
        JSONArray root = jsonArray(response.body, GOOGLE_LABEL);
        JSONArray segments = root.optJSONArray(0);
        if (segments == null) {
            throw new ProviderException("error.provider_unexpected_response_format",
                    "Google Translate response has no translated segments", GOOGLE_LABEL);
        }
        StringBuilder translated = new StringBuilder();
        for (int index = 0; index < segments.length(); index++) {
            JSONArray segment = segments.optJSONArray(index);
            Object value = segment == null ? null : segment.opt(0);
            if (!(value instanceof String) || ((String) value).isEmpty()) {
                throw new ProviderException("error.provider_unexpected_response_format",
                        "Google Translate returned an invalid segment", GOOGLE_LABEL);
            }
            translated.append((String) value);
        }
        return requireTranslation(translated.toString(), GOOGLE_LABEL);
    }

    private static String translateBingText(String text, String targetLanguage) throws Exception {
        String language = normalizeBingLanguage(targetLanguage);
        for (int attempt = 0; ; attempt++) {
            BingConfig config = ensureBingConfig();
            try {
                return postBingTranslation(config, text, language);
            } catch (HttpStatusException error) {
                if (error.status != 401 && error.status != 403) throw error;
                synchronized (BING_CONFIG_LOCK) {
                    // A concurrent lyrics or metadata request may already have replaced it.
                    if (bingConfig == config) bingConfig = null;
                }
                if (attempt > 0) throw error;
            }
        }
    }

    private static BingConfig ensureBingConfig() throws Exception {
        synchronized (BING_CONFIG_LOCK) {
            if (bingConfig == null || bingConfig.expired()) {
                bingConfig = fetchBingConfig();
            }
            return bingConfig;
        }
    }

    private static BingConfig fetchBingConfig() throws Exception {
        HttpResponse response = request(
                BING_ORIGIN + BING_TRANSLATOR_PATH,
                "GET",
                Map.of("Accept", "text/html,application/xhtml+xml"),
                null
        );
        if (response.status < 200 || response.status >= 300) {
            throw new HttpStatusException(response.status, BING_LABEL, "Bing translator configuration failed");
        }

        String ig = firstGroup(response.body, "IG:\\s*\\\"([^\\\"]+)\\\"");
        String iid = firstGroup(response.body, "data-iid=\\\"([^\\\"]+)\\\"");
        String tupleText = firstGroup(response.body, "params_AbusePreventionHelper\\s*=\\s*(\\[[^]]+])");
        if (ig.isEmpty() || iid.isEmpty() || tupleText.isEmpty()) {
            throw new ProviderException("error.provider_unavailable_format",
                    "Bing translator page has no IG, IID or abuse-prevention parameters", BING_LABEL);
        }
        JSONArray tuple = jsonArray(tupleText, BING_LABEL);
        long key = tuple.optLong(0, -1L);
        String token = tuple.optString(1, "");
        long expiryInterval = tuple.optLong(2, 600_000L);
        if (key < 0 || token.isEmpty()) {
            throw new ProviderException("error.provider_unavailable_format",
                    "Bing translator configuration has no usable key or token", BING_LABEL);
        }

        String finalOrigin = BING_ORIGIN;
        URL finalUrl = response.finalUrl;
        URL canonical = new URL(BING_ORIGIN);
        if (finalUrl != null
                && "https".equalsIgnoreCase(finalUrl.getProtocol())
                && (finalUrl.getHost().equalsIgnoreCase(canonical.getHost())
                || finalUrl.getHost().toLowerCase(Locale.ROOT).endsWith("." + canonical.getHost().toLowerCase(Locale.ROOT)))) {
            finalOrigin = finalUrl.getProtocol() + "://" + finalUrl.getAuthority();
        }
        return new BingConfig(
                ig,
                iid,
                key,
                token,
                Math.max(60_000L, expiryInterval),
                System.currentTimeMillis(),
                response.cookieHeader,
                finalOrigin
        );
    }

    private static String postBingTranslation(BingConfig config, String text, String targetLanguage) throws Exception {
        int sequence;
        synchronized (config) {
            sequence = ++config.count;
        }
        // BING_TRANSLATE_PATH already ends in '&'. This is a translator page session.
        String endpoint = config.origin + BING_TRANSLATE_PATH
                + "IG=" + encode(config.ig)
                + "&IID=" + encode(config.iid)
                + "&SFX=" + sequence;
        String body = form(Map.of(
                "fromLang", "auto-detect",
                "text", text,
                "token", config.token,
                "key", String.valueOf(config.key),
                "to", targetLanguage,
                "tryFetchingGenderDebiasedTranslations", "false"
        ));
        java.util.LinkedHashMap<String, String> headers = new java.util.LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
        headers.put("Referer", config.origin + BING_TRANSLATOR_PATH);
        headers.put("Origin", config.origin);
        if (!config.cookieHeader.isEmpty()) {
            headers.put("Cookie", config.cookieHeader);
        }
        HttpResponse response = request(endpoint, "POST", headers, body);
        validateBingResponse(response);
        JSONArray root = jsonArray(response.body, BING_LABEL);
        JSONObject first = root.optJSONObject(0);
        JSONArray translations = first == null ? null : first.optJSONArray("translations");
        JSONObject translation = translations == null ? null : translations.optJSONObject(0);
        return requireTranslation(translation == null ? null : translation.opt("text"), BING_LABEL);
    }

    private static void validateBingResponse(HttpResponse response) throws ProviderException {
        // Bing can report an expired session or a refused text inside an HTTP 200 object. Never
        // refresh a session for a CAPTCHA or quota error, even if a 401 or 403 accompanies it.
        int status = response.status;
        if (response.body.trim().startsWith("{")) {
            try {
                JSONObject error = new JSONObject(response.body);
                if (error.optBoolean("ShowCaptcha") || error.optBoolean("showCaptcha")) {
                    throw new ProviderException("error.provider_unavailable_format",
                            "Bing Translate requested a CAPTCHA", BING_LABEL);
                }
                int code = error.optInt("StatusCode", error.optInt("statusCode", 0));
                if (code == 429 || (status >= 200 && status < 300 && code >= 400)) {
                    status = code;
                }
            } catch (JSONException malformed) {
                // Fall through to the HTTP status or the normal array validation.
            }
        }
        if (status < 200 || status >= 300) {
            throw new HttpStatusException(status, BING_LABEL, "Bing Translate request failed");
        }
    }

    /** Parses a JSON array; anything else is the provider's unexpected answer, not a translation. */
    private static JSONArray jsonArray(String source, String providerLabel) throws ProviderException {
        try {
            return new JSONArray(source);
        } catch (JSONException invalid) {
            ProviderException failure = new ProviderException("error.provider_unexpected_response_format",
                    providerLabel + " response is not a JSON array: " + invalid.getMessage(), providerLabel);
            failure.initCause(invalid);
            throw failure;
        }
    }

    private static HttpResponse request(
            String endpoint,
            String method,
            Map<String, String> headers,
            String body
    ) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setConnectTimeout(REQUEST_TIMEOUT_MS);
        connection.setReadTimeout(REQUEST_TIMEOUT_MS);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestMethod(method);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        for (Map.Entry<String, String> header : headers.entrySet()) {
            connection.setRequestProperty(header.getKey(), header.getValue());
        }
        try {
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return new HttpResponse(status, read(stream), cookiesFrom(connection.getHeaderFields()), connection.getURL());
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder body = new StringBuilder();
            char[] buffer = new char[8_192];
            int read;
            while ((read = reader.read(buffer)) >= 0) {
                body.append(buffer, 0, read);
            }
            return body.toString();
        }
    }

    private static String cookiesFrom(Map<String, List<String>> headers) {
        List<String> cookies = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey() == null || !"set-cookie".equalsIgnoreCase(entry.getKey())) {
                continue;
            }
            for (String value : entry.getValue()) {
                if (value == null || value.isEmpty()) continue;
                int semicolon = value.indexOf(';');
                cookies.add(semicolon < 0 ? value.trim() : value.substring(0, semicolon).trim());
            }
        }
        return String.join("; ", cookies);
    }

    private static String firstGroup(String source, String expression) {
        Matcher matcher = Pattern.compile(expression).matcher(source == null ? "" : source);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String form(Map<String, String> values) {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (body.length() > 0) body.append('&');
            body.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return body.toString();
    }

    static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException("UTF-8 encoding is unavailable", impossible);
        }
    }

    private static String joinLines(List<String> lines) {
        return String.join("\n", lines);
    }

    private static String normalizeGoogleLanguage(String language) {
        String normalized = language == null ? "en" : language.trim().replace('_', '-');
        return normalized.isEmpty() ? "en" : normalized;
    }

    private static String normalizeBingLanguage(String language) {
        String normalized = normalizeGoogleLanguage(language);
        if ("zh-CN".equalsIgnoreCase(normalized) || "zh-Hans".equalsIgnoreCase(normalized)) return "zh-Hans";
        if ("zh-TW".equalsIgnoreCase(normalized) || "zh-Hant".equalsIgnoreCase(normalized)) return "zh-Hant";
        if ("pt-PT".equalsIgnoreCase(normalized)) return "pt-PT";
        int dash = normalized.indexOf('-');
        return dash > 0 ? normalized.substring(0, dash).toLowerCase(Locale.ROOT) : normalized.toLowerCase(Locale.ROOT);
    }

    private static String unpack(int seed, int length, int[] words) {
        StringBuilder value = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            int packed = words[index >> 1];
            int masked = (packed >>> (index % 2 == 0 ? 8 : 0)) & 0xff;
            int lane = (seed ^ ((index + 1) * 0x5d) ^ (index << 1)) & 0xff;
            value.append((char) (masked ^ lane));
        }
        return value.toString();
    }

    interface TextTranslator {
        String translate(String text, String targetLanguage) throws Exception;
    }

    static final class Result {
        final List<String> values;
        final String providerId;
        final String providerLabel;

        Result(List<String> values, String providerId, String providerLabel) {
            this.values = Collections.unmodifiableList(new ArrayList<>(values));
            this.providerId = providerId;
            this.providerLabel = providerLabel;
        }
    }

    private static final class BingConfig {
        final String ig;
        final String iid;
        final long key;
        final String token;
        final long expiryInterval;
        final long fetchedAt;
        final String cookieHeader;
        final String origin;
        int count;

        BingConfig(
                String ig,
                String iid,
                long key,
                String token,
                long expiryInterval,
                long fetchedAt,
                String cookieHeader,
                String origin
        ) {
            this.ig = ig;
            this.iid = iid;
            this.key = key;
            this.token = token;
            this.expiryInterval = expiryInterval;
            this.fetchedAt = fetchedAt;
            this.cookieHeader = cookieHeader == null ? "" : cookieHeader;
            this.origin = origin;
        }

        boolean expired() {
            return System.currentTimeMillis() - fetchedAt >= Math.max(1_000L, expiryInterval - 30_000L);
        }
    }

    private static final class HttpResponse {
        final int status;
        final String body;
        final String cookieHeader;
        final URL finalUrl;

        HttpResponse(int status, String body, String cookieHeader, URL finalUrl) {
            this.status = status;
            this.body = body == null ? "" : body;
            this.cookieHeader = cookieHeader == null ? "" : cookieHeader;
            this.finalUrl = finalUrl;
        }
    }

    /**
     * A provider failure worded for the user by an i18n key and its format arguments; the message keeps
     * the technical detail for logs.
     */
    static class ProviderException extends IOException {
        private final String key;
        private final Object[] arguments;

        ProviderException(String key, String detail, Object... arguments) {
            super(detail);
            this.key = key;
            this.arguments = arguments;
        }

        String userMessage(String uiLang) {
            return String.format(Locale.ROOT, AppI18n.t(uiLang, key), arguments);
        }
    }

    private static final class HttpStatusException extends ProviderException {
        final int status;

        HttpStatusException(int status, String providerLabel, String message) {
            super("error.provider_http_format", message + " (" + status + ")", providerLabel, status);
            this.status = status;
        }
    }
}
