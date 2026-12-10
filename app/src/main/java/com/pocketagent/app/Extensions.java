package com.pocketagent.app;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class Extensions {
    static final class Connection {
        final String name;
        final String kind;
        final URI url;
        final String token;
        final String authHeader;

        Connection(String name, String kind, String url, String token) throws IOException {
            this(name, kind, url, token, "Authorization");
        }

        Connection(String name, String kind, String url, String token, String authHeader) throws IOException {
            if (name.length() > 48 || name.trim().isEmpty() || name.matches("(?s).*[\\p{Cntrl}].*")) {
                throw new IOException("Enter a connector name (1–48 characters)");
            }
            if (!kind.equals("MCP") && !kind.equals("REST")) throw new IOException("Invalid connector type");
            if (token.length() > 4096 || token.contains("\n") || token.contains("\r")) {
                throw new IOException("Invalid bearer token");
            }
            this.name = name.trim();
            this.kind = kind;
            this.url = ApiTransport.https(url, kind.equals("REST"));
            this.token = token;
            this.authHeader = CustomAdapter.checkedHeader(authHeader);
        }

        Connection(JSONObject json) throws Exception {
            this(json.getString("name"), json.getString("kind"), json.getString("url"), json.optString("token"), json.optString("authHeader", "Authorization"));
        }

        boolean codeByteScoped() {
            return kind.equals("MCP") && name.equals(CodeByteRepo.CONNECTOR)
                    && url.toString().equals(CodeByteRepo.MCP) && authHeader.equalsIgnoreCase("Authorization");
        }

        JSONObject json() throws Exception {
            return new JSONObject().put("name", name).put("kind", kind).put("url", url.toString()).put("token", token).put("authHeader", authHeader);
        }

        McpClient mcp(ApiTransport.RequestGroup group) throws IOException {
            return new McpClient(url.toString(), authHeader, token, group, codeByteScoped());
        }

        String request(String method, JSONObject data, ApiTransport.RequestGroup group) throws Exception {
            if (!kind.equals("REST") || !(method.equals("GET") || method.equals("POST"))) {
                throw new IOException("Unsupported connector request");
            }
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Accept", "application/json, text/plain");
            addCredential(headers, authHeader, token);
            if (data != null) headers.put("Content-Type", "application/json");
            return ApiTransport.request(url, method, headers, data == null ? null : data.toString(), group,
                    (input, type, response) -> ApiTransport.utf8(input, 200_000));
        }
    }

    static void addCredential(Map<String, String> headers, String header, String token) {
        if (!token.isEmpty()) {
            headers.put(header, header.equalsIgnoreCase("Authorization") ? "Bearer " + token : token);
        }
    }

    static JSONObject catalog(JSONObject tools) throws Exception {
        JSONObject catalog = new JSONObject();
        java.util.Iterator<String> names = tools.keys();
        while (names.hasNext()) {
            String name = names.next();
            JSONObject tool = tools.getJSONObject(name);
            JSONObject item = new JSONObject().put("description", clip(tool.optString("description"), 400));
            JSONObject schema = tool.getJSONObject("inputSchema");
            if (schema.toString().length() <= 4000) item.put("inputSchema", schema);
            catalog.put(name, item);
            if (catalog.toString().length() > 18_000) {
                catalog.remove(name);
                break;
            }
        }
        return catalog;
    }

    static JSONObject legacyPlugin(String source) throws Exception {
        if (source.length() > 20_000) throw new IOException("Plugin manifest exceeds the size limit");
        JSONObject raw = new JSONObject(source);
        String id = raw.getString("id");
        String name = raw.getString("name").trim();
        String instructions = raw.optString("instructions").trim();
        if (raw.optInt("version") != 1 || !id.matches("[a-z][a-z0-9-]{0,39}")
                || name.isEmpty() || name.length() > 60 || instructions.length() > 4000) {
            throw new IOException("Invalid plugin ID, name, instructions or version");
        }
        JSONArray roles = raw.has("roles") ? raw.getJSONArray("roles") : new JSONArray();
        if (roles.length() > 3 || (roles.length() == 0 && instructions.isEmpty())) {
            throw new IOException("Supply instructions or up to three roles");
        }
        return new JSONObject().put("version", 1).put("id", id).put("name", name)
                .put("instructions", instructions).put("roles", roles(roles));
    }

    static JSONArray roles(JSONArray supplied) throws Exception {
        java.util.Set<String> names = new java.util.HashSet<>();
        JSONArray result = new JSONArray();
        for (int i = 0; i < supplied.length(); i++) {
            JSONObject role = supplied.getJSONObject(i);
            String label = role.getString("name").trim();
            String task = role.getString("instructions").trim();
            if (label.isEmpty() || label.length() > 40 || task.isEmpty() || task.length() > 2000
                    || !names.add(label.toLowerCase(java.util.Locale.ROOT))) {
                throw new IOException("Each role requires a unique name and instructions");
            }
            result.put(new JSONObject().put("name", label).put("instructions", task));
        }
        return result;
    }

    static String clip(String input, int length) {
        return input.length() <= length ? input : input.substring(0, length) + "\n[truncated by CodeByte]";
    }

    private Extensions() {}
}
