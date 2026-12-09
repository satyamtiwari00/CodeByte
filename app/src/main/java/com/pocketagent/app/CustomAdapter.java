package com.pocketagent.app;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class CustomAdapter {
    private final JSONObject body;
    private final String response;
    private final String header;
    private final String prefix;

    CustomAdapter(JSONObject config) throws Exception {
        if (config == null || config.toString().length() > 14_000) throw new IOException("Invalid adapter");
        body = config.getJSONObject("body");
        response = config.getString("response");
        header = checkedHeader(config.optString("authHeader", "Authorization"));
        prefix = config.optString("authPrefix", header.equalsIgnoreCase("Authorization") ? "Bearer " : "");
        if (!response.startsWith("/") || response.length() > 240 || response.matches(".*~(?![01]).*")
                || prefix.length() > 24 || !prefix.matches("[A-Za-z0-9 _.-]*")) {
            throw new IOException("Invalid response pointer or credential prefix");
        }
        JSONArray fixture = new JSONArray().put(new JSONObject().put("role", "user").put("content", "hello"));
        render(body, "example", fixture, "", "hello", 0);
    }

    JSONObject json() throws Exception {
        return new JSONObject().put("body", body).put("response", response)
                .put("authHeader", header).put("authPrefix", prefix);
    }

    ModelGateway.Request encode(URI endpoint, String model, String token, JSONArray messages) throws Exception {
        StringBuilder system = new StringBuilder();
        StringBuilder dialogue = new StringBuilder();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.getJSONObject(i);
            String role = message.getString("role");
            String content = message.getString("content");
            if ("system".equals(role)) system.append(content).append('\n');
            dialogue.append(role).append(": ").append(content).append("\n\n");
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("Accept", "application/json");
        if (!token.isEmpty()) headers.put(header, prefix + token);
        return new ModelGateway.Request(endpoint, headers,
                (JSONObject) render(body, model, messages, system.toString(), dialogue.toString(), 0));
    }

    String extract(JSONObject value) throws Exception {
        Object cursor = value;
        for (String raw : response.substring(1).split("/", -1)) {
            String part = raw.replace("~1", "/").replace("~0", "~");
            if (cursor instanceof JSONObject) cursor = ((JSONObject) cursor).get(part);
            else if (cursor instanceof JSONArray && part.matches("0|[1-9][0-9]{0,8}")) {
                cursor = ((JSONArray) cursor).get(Integer.parseInt(part));
            } else {
                throw new IOException("Response does not match the configured JSON pointer");
            }
        }
        if (!(cursor instanceof String) || ((String) cursor).isEmpty()) {
            throw new IOException("Configured response pointer must identify nonempty text");
        }
        return (String) cursor;
    }

    private static Object render(Object node, String model, JSONArray messages, String system, String prompt,
                                 int depth) throws Exception {
        if (depth > 12) throw new IOException("Adapter template has too many nested fields");
        if (node instanceof JSONObject) {
            JSONObject source = (JSONObject) node;
            JSONObject result = new JSONObject();
            java.util.Iterator<String> keys = source.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                result.put(key, render(source.get(key), model, messages, system, prompt, depth + 1));
            }
            return result;
        }
        if (node instanceof JSONArray) {
            JSONArray source = (JSONArray) node;
            JSONArray result = new JSONArray();
            for (int i = 0; i < source.length(); i++) {
                result.put(render(source.get(i), model, messages, system, prompt, depth + 1));
            }
            return result;
        }
        if (!(node instanceof String)) return node;
        switch ((String) node) {
            case "${model}": return model;
            case "${messages}": return messages;
            case "${system}": return system;
            case "${prompt}": return prompt;
            default:
                if (((String) node).startsWith("${")) throw new IOException("Unknown adapter placeholder");
                return node;
        }
    }

    static String checkedHeader(String value) throws IOException {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("authorization") || lower.matches("x-[a-z0-9-]{1,64}")
                || lower.equals("context7_api_key") || lower.equals("api-key")) {
            return value;
        }
        throw new IOException("Use Authorization or an API-key header beginning with X-");
    }
}
