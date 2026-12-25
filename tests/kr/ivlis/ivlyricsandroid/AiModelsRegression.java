package kr.ivlis.ivlyricsandroid;

import com.sun.net.httpserver.HttpServer;
import org.json.JSONObject;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class AiModelsRegression {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    private static List<AiProviderModels.Model> parse(String provider, String json) throws Exception {
        return AiProviderModels.parse(provider, new JSONObject(json));
    }
    public static void main(String[] args) throws Exception {
        for (String provider : new String[]{"chatgpt", "groq", "openrouter", "pollinations", "paxsenix"}) {
            var models = parse(provider, "{\"data\":[{\"id\":\"text-model\"},{\"id\":\"text-model\"},{\"id\":\"whisper-large\"},{\"id\":\"text-embedding-3\"},{\"id\":\"\"}]}");
            check(models.size() == 1 && models.get(0).id.equals("text-model"), provider + " text filtering/deduplication");
        }
        // Perplexity's Agent API serves every listed model through /v1/agent; bare Sonar names are gone.
        var perplexity = parse("perplexity", "{\"object\":\"list\",\"data\":[{\"id\":\"openai/gpt-6-luna\",\"object\":\"model\"},{\"id\":\"sonar-pro\"},{\"id\":\"perplexity/sonar\",\"supported_endpoints\":[\"/v1/responses\"]},{\"id\":\"anthropic/claude-sonnet-5-5\",\"display_name\":\"Claude Sonnet 5.5\"},{\"id\":\"perplexity/sonar\"}]}");
        check(perplexity.size() == 3 && perplexity.stream().noneMatch(model -> model.id.equals("sonar-pro"))
                && perplexity.get(2).name.equals("Claude Sonnet 5.5"), "Perplexity keeps provider-prefixed Agent API models");
        check(AiProviderModels.endpoint("perplexity", "https://api.perplexity.ai", "").equals("https://api.perplexity.ai/v1/models")
                && AiProviderModels.endpoint("perplexity", "https://api.perplexity.ai/v1/", "").equals("https://api.perplexity.ai/v1/models"),
                "Perplexity models come from /v1/models, never the 404 /models");
        check(PerplexityAgentApi.normalizeModel("sonar-pro").equals("perplexity/sonar")
                && PerplexityAgentApi.normalizeModel(" ").equals("perplexity/sonar")
                && PerplexityAgentApi.normalizeModel("openai/gpt-6-luna").equals("openai/gpt-6-luna")
                && PerplexityAgentApi.normalizeModel("chatgpt", "gpt-6-luna").equals("gpt-6-luna"), "Retired Sonar ids become the Agent default");
        var gemini = parse("gemini", "{\"models\":[{\"name\":\"models/gemini-test\",\"displayName\":\"Test Gemini\",\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/embedding\",\"supportedGenerationMethods\":[\"embedContent\"]}]}");
        check(gemini.size() == 1 && gemini.get(0).id.equals("gemini-test") && gemini.get(0).name.equals("Test Gemini"), "Gemini resource prefix/name/capability");
        check(parse("claude", "{\"data\":[{\"id\":\"claude-test\",\"type\":\"model\",\"display_name\":\"Test Claude\"}]}").get(0).name.equals("Test Claude"), "Claude display name");
        check(parse("openrouter", "{\"data\":[{\"id\":\"image-only\",\"architecture\":{\"output_modalities\":[\"image\"]}},{\"id\":\"text-and-audio\",\"architecture\":{\"input_modalities\":[\"text\"],\"output_modalities\":[\"text\",\"audio\"]}}]}").size() == 1, "Capabilities override ID heuristic");
        var pollinations = parse("pollinations", "{\"data\":[{\"id\":\"anthropic/claude-test\",\"title\":\"Claude Test\",\"category\":\"text\",\"supported_endpoints\":[\"/v1/chat/completions\"]},{\"id\":\"openai/image\",\"category\":\"image\"},{\"id\":\"responses-only\",\"supported_endpoints\":[\"/v1/responses\"]}]}");
        check(pollinations.size() == 1 && pollinations.get(0).name.equals("Claude Test"), "Pollinations includes other providers and excludes other endpoints");
        check(parse("paxsenix", "{\"data\":[{\"id\":\"available\",\"status\":\"Available\",\"type\":\"chat.completions\",\"endpoint\":\"/v1/chat/completions\",\"modalities\":{\"input\":[\"text\"],\"output\":[\"text\"]}},{\"id\":\"down\",\"status\":\"Unavailable\"},{\"id\":\"image\",\"type\":\"images.generations\"}]}").size() == 1, "Paxsenix availability and endpoint");
        check(AiProviderModels.endpoint("pollinations", "https://example.test/v1/", "").equals("https://example.test/v1/models"), "Do not duplicate v1");
        check(AiProviderModels.endpoint("chatgpt", "https://proxy.test/api/v1/", "").equals("https://proxy.test/api/v1/models"), "Custom base URL");
        check(AiProviderModels.headers("gemini", "fixture").get("x-goog-api-key").equals("fixture"), "Gemini header");
        check(AiProviderModels.headers("claude", "fixture").get("anthropic-version").equals("2023-06-01"), "Claude version header");
        check(AiProviderModels.headers("pollinations", "token").get("Authorization").equals("Bearer token"), "Pollinations bearer");
        check(!AiProviderModels.headers("openrouter", "").containsKey("Authorization"), "Anonymous public catalog");
        try { AiProviderModels.fetch("perplexity", "https://api.perplexity.ai", ""); throw new AssertionError("Perplexity catalog without a key"); }
        catch (java.io.IOException expected) { check(expected.getMessage().contains("API key"), "Perplexity's catalog needs the key"); }
        try { parse("chatgpt", "{\"error\":{\"message\":\"failed\"}}"); throw new AssertionError("Invalid response accepted"); }
        catch (java.io.IOException expected) { checks++; }
        try { AiProviderModels.nextCursor("claude", new JSONObject("{\"has_more\":true}")); throw new AssertionError("Missing cursor accepted"); }
        catch (java.io.IOException expected) { checks++; }

        var method = PollinationsAuthClient.class.getDeclaredMethod("buildAuthorizeUrl", String.class);
        method.setAccessible(true);
        String authUrl = (String) method.invoke(new PollinationsAuthClient(), "AB CD");
        String query = URI.create(authUrl).getRawQuery();
        check(!query.contains("models=") && query.contains("user_code=AB+CD") && query.contains("budget=999"), "All-model login preserves device code and budget");

        AtomicInteger pages = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/models", exchange -> {
            int page = pages.incrementAndGet();
            check("fixture".equals(exchange.getRequestHeaders().getFirst("x-goog-api-key")), "Network auth header");
            String queryText = exchange.getRequestURI().getRawQuery();
            check(queryText.contains("pageSize=1000") && (page == 1 || queryText.contains("pageToken=next%2Fpage")), "Network pagination query");
            String response = page == 1
                    ? "{\"models\":[{\"name\":\"models/z\",\"supportedGenerationMethods\":[\"generateContent\"]}],\"nextPageToken\":\"next/page\"}"
                    : "{\"models\":[{\"name\":\"models/a\",\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/z\",\"supportedGenerationMethods\":[\"generateContent\"]}]}";
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/denied/models", exchange -> { exchange.sendResponseHeaders(401, -1); exchange.close(); });
        server.createContext("/v1/models", exchange -> {
            check("Bearer fixture".equals(exchange.getRequestHeaders().getFirst("Authorization")), "Perplexity catalog bearer");
            byte[] body = "{\"data\":[{\"id\":\"openai/gpt-6-luna\"},{\"id\":\"perplexity/kimi-k3\"},{\"id\":\"anthropic/claude-haiku-5-5\"},{\"id\":\"perplexity/sonar\"}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var catalog = AiProviderModels.fetch("gemini", base, "fixture");
            check(pages.get() == 2 && catalog.models.size() == 2 && catalog.models.get(0).id.equals("a"), "All pages merged, deduplicated and sorted");
            var agentModels = AiProviderModels.fetch("perplexity", base, "fixture").models.stream().map(model -> model.id).toList();
            check(agentModels.equals(List.of("perplexity/sonar", "perplexity/kimi-k3", "anthropic/claude-haiku-5-5", "openai/gpt-6-luna")),
                    "Perplexity default model first, then its own models, then the rest");
            try { AiProviderModels.fetch("chatgpt", base + "/denied", "fixture"); throw new AssertionError("401 accepted"); }
            catch (java.io.IOException expected) { check(expected.getMessage().contains("401"), "HTTP error propagated"); }
        } finally { server.stop(0); }
        deviceLogin();
        System.out.println("AI model regression: " + checks + " checks passed");
    }

    /** The user logs in with a browser on top of the app, where Android may cut off the app's network. */
    private static void deviceLogin() throws Exception {
        Object[] answer = new Object[1];
        java.net.URL.setURLStreamHandlerFactory(protocol -> !protocol.equals("https") ? null : new java.net.URLStreamHandler() {
            protected java.net.URLConnection openConnection(java.net.URL url) {
                return new java.net.HttpURLConnection(url) {
                    public void connect() { }
                    public void disconnect() { }
                    public boolean usingProxy() { return false; }
                    public java.io.OutputStream getOutputStream() { return new java.io.ByteArrayOutputStream(); }
                    public int getResponseCode() throws java.io.IOException {
                        if (answer[0] instanceof java.io.IOException failure) throw failure;
                        return Integer.parseInt(((String) answer[0]).substring(0, 3));
                    }
                    public java.io.InputStream getErrorStream() { return getInputStream(); }
                    public java.io.InputStream getInputStream() {
                        return new java.io.ByteArrayInputStream(((String) answer[0]).substring(4).getBytes(StandardCharsets.UTF_8));
                    }
                };
            }
        });
        PollinationsAuthClient client = new PollinationsAuthClient();
        answer[0] = "400 {\"error\":\"authorization_pending\"}";
        check(client.pollDeviceToken("code").pending && !client.pollDeviceToken("code").slowDown, "An open login is pending");
        answer[0] = "400 {\"error\":\"slow_down\"}";
        check(client.pollDeviceToken("code").slowDown, "The server can slow polling down");
        for (java.io.IOException failure : List.of(new java.net.UnknownHostException("Unable to resolve host"),
                new java.net.ConnectException("Network is unreachable"), new java.net.SocketException("Connection reset"),
                new java.net.SocketTimeoutException("timeout"))) {
            answer[0] = failure;
            check(client.pollDeviceToken("code").pending, "A lost connection does not end the login: " + failure);
        }
        answer[0] = "502 <html>Bad gateway</html>";
        check(client.pollDeviceToken("code").pending, "A gateway page does not end the login");
        answer[0] = "200 {\"access_token\":\"token\"}";
        check(client.pollDeviceToken("code").accessToken.equals("token"), "The login completes after a lost connection");
        for (String error : List.of("expired_token", "access_denied")) {
            answer[0] = "400 {\"error\":\"" + error + "\"}";
            try { client.pollDeviceToken("code"); throw new AssertionError(error + " accepted"); }
            catch (java.io.IOException expected) { check(expected.getMessage().equals(error), error + " ends the login"); }
        }
        answer[0] = new java.io.InterruptedIOException("thread interrupted");
        try { client.pollDeviceToken("code"); throw new AssertionError("Interruption ignored"); }
        catch (java.io.InterruptedIOException expected) { check(true, "A closed page ends the login"); }
    }
}
