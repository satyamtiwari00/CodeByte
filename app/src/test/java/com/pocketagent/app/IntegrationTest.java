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
        JSONArray result = AgentTeam.run(AgentTeam.defaultRoles(), task -> {
            workersStarted.countDown();
            if (!workersStarted.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("serialized");
            return task;
        }, (done, total, name, succeeded) -> assertTrue(succeeded), new ApiTransport.RequestGroup());
        assertEquals("Planner", result.getJSONObject(0).getString("agent"));
        assertEquals("Reviewer", result.getJSONObject(1).getString("agent"));
        assertEquals("Maintainer", result.getJSONObject(2).getString("agent"));
    }

    @Test public void manifestDoesNotGrantExtraCapabilities() throws Exception {
        JSONObject parsed = Extensions.plugin("{\"version\":1,\"id\":\"demo\",\"name\":\"Demo\","
                + "\"instructions\":\"Review code\",\"command\":\"arbitrary\",\"token\":\"example\"}");
        assertFalse(parsed.has("command"));
        assertFalse(parsed.has("token"));
        try {
            ApiTransport.https("https://username@provider.example/api?key=oops");
            fail("credential-bearing endpoints must be rejected");
        } catch (java.io.IOException expected) {}
    }
}
