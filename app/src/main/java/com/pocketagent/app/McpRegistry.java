package com.pocketagent.app;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.json.JSONArray;
import org.json.JSONObject;

final class McpRegistry {
    static JSONArray search(String query, ApiTransport.RequestGroup group) throws Exception {
        URI endpoint = URI.create("https://registry.modelcontextprotocol.io/v0.1/servers"
                + "?version=latest&limit=40&search=" + URLEncoder.encode(query, StandardCharsets.UTF_8.name()));
        return ApiTransport.request(endpoint, "GET", Collections.singletonMap("Accept", "application/json"),
                null, group, (input, type, response) ->
                        remotes(new JSONObject(ApiTransport.utf8(input, 800_000))));
    }

    static JSONArray remotes(JSONObject payload) throws Exception {
        JSONArray records = payload.getJSONArray("servers");
        JSONArray result = new JSONArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < records.length() && result.length() < 35; i++) {
            JSONObject entry = records.getJSONObject(i).optJSONObject("server");
            if (entry == null) continue;
            JSONArray remotes = entry.optJSONArray("remotes");
            if (remotes == null) continue;
            for (int j = 0; j < remotes.length(); j++) {
                JSONObject remote = remotes.getJSONObject(j);
                if (!"streamable-http".equals(remote.optString("type"))) continue;
                String url = remote.optString("url");
                String id = entry.optString("name");
                if (url.contains("{") || url.contains("}") || id.isEmpty()) continue;
                try {
                    ApiTransport.https(url);
                    String title = entry.optString("title", id);
                    title = title.length() > 48 ? title.substring(0, 48) : title;
                    String header = "Authorization";
                    JSONArray fields = remote.optJSONArray("headers");
                    if (fields != null && fields.length() == 1) {
                        header = CustomAdapter.checkedHeader(fields.getJSONObject(0).optString("name", header));
                    }
                    if (!seen.add(url)) continue;
                    result.put(new JSONObject().put("name", title).put("url", url).put("kind", "MCP")
                            .put("authHeader", header).put("description",
                                    Extensions.clip(entry.optString("description"), 400))
                            .put("registryName", id));
                    break;
                } catch (java.io.IOException ignored) {
                    // An HTTPS endpoint without URL variables is required by the Android client.
                }
            }
        }
        return result;
    }

    private McpRegistry() {}
}
