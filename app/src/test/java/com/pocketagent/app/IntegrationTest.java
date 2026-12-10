package com.pocketagent.app;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public final class IntegrationTest {
    @Test public void modelCatalogFiltersDuplicatesAndInvalidEntries() throws Exception {
        java.util.List<String> ids = ModelCatalog.parse("{\"data\":[{\"id\":\"z/model\"},{\"id\":\"a/model\"},{\"id\":\"a/model\"},{\"id\":\"\"},{}]}");
        org.junit.Assert.assertEquals(java.util.Arrays.asList("a/model", "z/model"), ids);
        try { ModelCatalog.parse("{\"error\":\"unauthorized\"}"); org.junit.Assert.fail("missing data"); }
        catch (java.io.IOException expected) { }
    }

    @Test public void modelCatalogSearchMatchesInsideProviderQualifiedIds() {
        List<String> ids = Arrays.asList("openai/gpt-4o", "meta-llama/llama-3.3-70b-instruct",
                "other/vision-llama");
        assertEquals(Arrays.asList("openai/gpt-4o"), ModelCatalog.search(ids, " GPT-4o "));
        assertEquals(Arrays.asList("meta-llama/llama-3.3-70b-instruct", "other/vision-llama"),
                ModelCatalog.search(ids, "llama"));
        assertEquals(Arrays.asList("meta-llama/llama-3.3-70b-instruct"), ModelCatalog.search(ids, "70b"));
        assertTrue(ModelCatalog.search(ids, "not-a-model").isEmpty());
        assertEquals(ids, ModelCatalog.search(ids, "   "));
    }

    @Test public void modelFormatsUseSeparateAuthenticationAndPayloads() throws Exception {
        JSONArray turns = new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", "system text"))
                .put(new JSONObject().put("role", "user").put("content", "question"));
        ModelGateway.Request openai = ModelGateway.encode(
                new ModelGateway.Profile(0, "https://provider.example/v1/", "chat", "key", true), turns);
        assertEquals("/v1/chat/completions", openai.endpoint.getPath());
        assertEquals("Bearer key", openai.headers.get("Authorization"));
        assertTrue(openai.body.getBoolean("stream"));
        assertEquals(2, openai.body.getJSONArray("messages").length());

        ModelGateway.Request claude = ModelGateway.encode(
                new ModelGateway.Profile(1, "https://provider.example/v1", "chat", "key", true), turns);
        assertEquals("/v1/messages", claude.endpoint.getPath());
        assertEquals("system text", claude.body.getString("system"));
        assertEquals("key", claude.headers.get("x-api-key"));
        assertFalse(claude.headers.containsKey("Authorization"));
        assertEquals(1, claude.body.getJSONArray("messages").length());

        ModelGateway.Request gemini = ModelGateway.encode(
                new ModelGateway.Profile(2, "https://provider.example/v1beta", "models/gemini-test", "key", false),
                turns);
        assertEquals("/v1beta/models/gemini-test:generateContent", gemini.endpoint.getPath());
        assertEquals("key", gemini.headers.get("x-goog-api-key"));
        assertNull(gemini.endpoint.getQuery());
        assertEquals("system text", gemini.body.getJSONObject("system_instruction")
                .getJSONArray("parts").getJSONObject(0).getString("text"));
    }

    @Test public void providerAndMcpParsersHandleResponseShapes() throws Exception {
        assertEquals("open", ModelGateway.extract(0, new JSONObject(
                "{\"choices\":[{\"message\":{\"content\":\"open\"}}]}")));
        assertEquals("claude", ModelGateway.extract(1, new JSONObject(
                "{\"content\":[{\"type\":\"thinking\",\"thinking\":\"internal\"},{\"type\":\"text\",\"text\":\"claude\"}]}")));
        assertEquals("gemini", ModelGateway.extract(2, new JSONObject(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"private\",\"thought\":true},{\"text\":\"gemini\"}]}}]}")));
        assertFalse(McpClient.matches(new JSONObject("{\"jsonrpc\":\"2.0\",\"id\":\"5\"}"), 5));
        assertTrue(McpClient.matches(new JSONObject("{\"jsonrpc\":\"2.0\",\"id\":5}"), 5));
    }

    @Test public void sseSupportsMultilineEventsAndStopsAtMatchingResult() throws Exception {
        String body = ":heartbeat\r\ndata: one\r\ndata: two\r\n\r\ndata: match\n\ndata: never\n\n";
        List<String> events = new ArrayList<>();
        ApiTransport.events(new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)),
                new ApiTransport.RequestGroup(), event -> {
                    events.add(event);
                    return event.equals("match");
                });
        assertEquals(Arrays.asList("one\ntwo", "match"), events);
    }

    @Test public void teamActuallyRunsInParallelAndPreservesRoleOrder() throws Exception {
        CountDownLatch workersStarted = new CountDownLatch(3);
        JSONArray result = AgentTeam.run(AgentTeam.select(new JSONArray(), 3), task -> {
            workersStarted.countDown();
            if (!workersStarted.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("serialized");
            return task;
        }, (done, total, name, succeeded) -> assertTrue(succeeded), new ApiTransport.RequestGroup());
        assertEquals("Planner", result.getJSONObject(0).getString("agent"));
        assertEquals("Reviewer", result.getJSONObject(1).getString("agent"));
        assertEquals("Maintainer", result.getJSONObject(2).getString("agent"));
    }

    @Test public void manifestDoesNotGrantExtraCapabilities() throws Exception {
        JSONObject parsed = HarnessManifest.parse("{\"version\":1,\"id\":\"demo\",\"name\":\"Demo\","
                + "\"instructions\":\"Review code\",\"command\":\"arbitrary\",\"token\":\"example\"}");
        assertFalse(parsed.has("command"));
        assertFalse(parsed.has("token"));
        try {
            ApiTransport.https("https://username@provider.example/api?key=oops");
            fail("credential-bearing endpoints must be rejected");
        } catch (java.io.IOException expected) {}
    }

    @Test public void customAdaptersMapTypedPromptAndNestedResponse() throws Exception {
        JSONObject config = new JSONObject().put("body", new JSONObject()
                .put("input", "${messages}").put("version", "${model}").put("system", "${system}"))
                .put("response", "/result/0/value~1text").put("authHeader", "X-API-Key");
        CustomAdapter adapter = new CustomAdapter(config);
        ModelGateway.Profile profile = new ModelGateway.Profile(3, "https://fixture.example/api/generate",
                "example-model", "fixture-key", false, adapter);
        JSONArray messages = new JSONArray().put(new JSONObject().put("role", "user").put("content", "Hi"));
        ModelGateway.Request request = ModelGateway.encode(profile, messages);
        assertEquals("/api/generate", request.endpoint.getPath());
        assertEquals("fixture-key", request.headers.get("X-API-Key"));
        assertEquals("example-model", request.body.getString("version"));
        assertEquals("Hi", request.body.getJSONArray("input").getJSONObject(0).getString("content"));
        assertEquals("answer", adapter.extract(new JSONObject("{\"result\":[{\"value/text\":\"answer\"}]}")));
    }

    @Test public void packagesNeverImportAuthenticationSecrets() throws Exception {
        JSONObject raw = new JSONObject("{\"version\":2,\"id\":\"fixture\",\"name\":\"Fixture\","
                + "\"providers\":[{\"name\":\"Model\",\"adapter\":\"openai-chat\",\"url\":\"https://example.org/v1\",\"key\":\"example-key\"}],"
                + "\"connectors\":[{\"name\":\"MCP fixture\",\"kind\":\"MCP\",\"url\":\"https://example.org/mcp\",\"token\":\"example-token\"}],"
                + "\"skills\":[{\"name\":\"Tests\",\"markdown\":\"Review tests carefully.\"}]}");
        JSONObject parsed = HarnessManifest.parse(raw.toString());
        assertEquals(1, parsed.getJSONArray("skills").length());
        assertFalse(parsed.toString().contains("example-key"));
        assertFalse(parsed.toString().contains("example-token"));
        assertEquals(parsed.toString(), HarnessManifest.parse(parsed.toString()).toString());
    }

    @Test public void skillFrontmatterCreatesAReusablePackage() throws Exception {
        JSONObject pack = HarnessManifest.skillPackage("---\nname: api-review\ndescription: Review API wrappers.\n---"
                + "\n\n# Review\nCheck error handling.", "");
        assertEquals("api-review", pack.getString("id"));
        assertTrue(pack.getJSONArray("skills").getJSONObject(0).getString("markdown").contains("# Review"));
    }

    @Test public void registryFiltersTemplatesAndDistinguishesCollidingToolNames() throws Exception {
        JSONObject payload = new JSONObject("{\"servers\":["
                + "{\"server\":{\"name\":\"example/one\",\"remotes\":[{\"type\":\"streamable-http\",\"url\":\"https://test.example/mcp\"}]}},"
                + "{\"server\":{\"name\":\"example/template\",\"remotes\":[{\"type\":\"streamable-http\",\"url\":\"https://{org}.example/mcp\"}]}},"
                + "{\"server\":{\"name\":\"example/legacy\",\"remotes\":[{\"type\":\"sse\",\"url\":\"https://test.example/sse\"}]}}]}");
        JSONArray result = McpRegistry.remotes(payload);
        assertEquals(1, result.length());
        assertEquals("https://test.example/mcp", result.getJSONObject(0).getString("url"));
        assertNotEquals(McpHub.alias(0, "lookup"), McpHub.alias(1, "lookup"));
    }


    @Test public void tenSpecialistsStartTogether() throws Exception {
        JSONArray roles = AgentTeam.select(new JSONArray(), 10);
        CountDownLatch started = new CountDownLatch(10);
        JSONArray result = AgentTeam.run(roles, instruction -> {
            started.countDown();
            if (!started.await(4, TimeUnit.SECONDS)) throw new IllegalStateException("Workers started serially");
            return "reviewed";
        }, (done, total, name, succeeded) -> {
            assertEquals(10, total);
            assertTrue(succeeded);
        }, new ApiTransport.RequestGroup());
        assertEquals(10, result.length());
        assertEquals("Documentation reviewer", result.getJSONObject(9).getString("agent"));
    }

    @Test public void pluginCanChooseWorkflowAndEditorBehavior() throws Exception {
        JSONObject plugin = HarnessManifest.parse("{\"version\":2,\"id\":\"mobile\",\"name\":\"Mobile\","
                + "\"workflows\":[{\"id\":\"review\",\"name\":\"Review\",\"workers\":10,\"toolRounds\":2}],"
                + "\"editors\":[{\"id\":\"large\",\"name\":\"Large\",\"fontSize\":20,\"wrap\":true,\"syntax\":false}]}");
        AgentWorkflow workflow = AgentWorkflow.parse(plugin.getJSONArray("workflows").getJSONObject(0));
        EditorProfile editor = EditorProfile.parse(plugin.getJSONArray("editors").getJSONObject(0));
        assertEquals(10, workflow.workers);
        assertEquals(2, workflow.toolRounds);
        assertEquals(20, editor.fontSize);
        assertTrue(editor.wrap);
        assertFalse(editor.syntax);
    }

    @Test public void responsesAdapterReadsTextAfterReasoningEntries() throws Exception {
        JSONArray messages = new JSONArray().put(new JSONObject().put("role", "user").put("content", "Hello"));
        ModelGateway.Request request = ModelGateway.encode(
                new ModelGateway.Profile(4, "https://provider.example/v1", "example-model", "fixture-key", true),
                messages);
        assertEquals("/v1/responses", request.endpoint.getPath());
        assertEquals("Bearer fixture-key", request.headers.get("Authorization"));
        assertFalse(request.body.getBoolean("store"));
        assertEquals("Hello", request.body.getJSONArray("input").getJSONObject(0).getString("content"));
        assertEquals("found", ModelGateway.extract(4, new JSONObject("{\"output\":[{\"type\":\"reasoning\"},"
                + "{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"found\"}]}]}")));
        assertEquals("sample", ModelGateway.streamText(4, new JSONObject()
                .put("type", "response.output_text.delta").put("delta", "sample")));
    }

    @Test public void explicitAppearanceOverridesSystemPreference() {
        assertSame(AstryxTokens.DARK, AstryxTokens.resolve("Dark", false));
        assertSame(AstryxTokens.LIGHT, AstryxTokens.resolve("Light", true));
        assertSame(AstryxTokens.DARK, AstryxTokens.resolve("System", true));
        assertSame(AstryxTokens.LIGHT, AstryxTokens.resolve("System", false));
    }

    @Test public void attachmentsUseProviderSpecificImageFormats() throws Exception {
        JSONArray messages = new JSONArray().put(new JSONObject().put("role", "user").put("content", "Describe")
                .put("codebyte_image", "YWJj").put("codebyte_mime", "image/png"));
        for (int format : new int[]{0, 1, 2, 4}) {
            ModelGateway.Profile profile = new ModelGateway.Profile(format, "https://example.org/v1", "model", "key", false);
            ModelGateway.Request request = ModelGateway.encode(profile, messages);
            String body = request.body.toString();
            assertTrue(body.contains("YWJj"));
            assertTrue(body.contains("image/png"));
            assertFalse(body.contains("codebyte_image"));
        }
    }

}
