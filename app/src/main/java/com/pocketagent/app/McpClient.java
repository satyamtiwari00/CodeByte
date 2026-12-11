package com.pocketagent.app;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class McpClient {
    private static final String VERSION = "2025-06-18";
    private final URI endpoint;
    private final String token;
    private final String authHeader;
    private final ApiTransport.RequestGroup group;
    private final boolean codeByteScoped;
    private int sequence;
    private String session;
    private String version;
    private JSONObject capabilities;

    McpClient(String endpoint, String token, ApiTransport.RequestGroup group) throws IOException {
        this(endpoint, "Authorization", token, group);
    }

    McpClient(String endpoint, String authHeader, String token, ApiTransport.RequestGroup group) throws IOException {
        this(endpoint, authHeader, token, group, false);
    }

    McpClient(String endpoint, String authHeader, String token, ApiTransport.RequestGroup group,
              boolean codeByteScoped) throws IOException {
        this.endpoint = ApiTransport.https(endpoint);
        this.codeByteScoped = codeByteScoped;
        this.authHeader = CustomAdapter.checkedHeader(authHeader);
        this.token = token;
        this.group = group;
    }

    JSONObject tools() throws Exception {
        return listing("tools", "name");
    }

    JSONObject prompts() throws Exception {
        return codeByteScoped ? new JSONObject() : listing("prompts", "name");
    }

    JSONObject resources() throws Exception {
        return codeByteScoped ? new JSONObject() : listing("resources", "uri");
    }

    private JSONObject listing(String kind, String key) throws Exception {
        if (version == null) initialise();
        JSONObject items = new JSONObject();
        if (capabilities.optJSONObject(kind) == null) return items;
        String cursor = "";
        for (int page = 0; page < 8; page++) {
            JSONObject result = rpc(kind + "/list", cursor.isEmpty() ? new JSONObject()
                    : new JSONObject().put("cursor", cursor));
            JSONArray entries = result.getJSONArray(kind);
            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.getJSONObject(i);
                String id = item.getString(key);
                if (codeByteScoped && !CodeByteRepo.allowedTool(id)) continue;
                int maximum = kind.equals("resources") ? 1024 : 128;
                if (!id.isEmpty() && id.length() <= maximum
                        && (!kind.equals("tools") || item.optJSONObject("inputSchema") != null)) {
                    items.put(id, item);
                    if (items.length() == 48) return items;
                }
            }
            String next = result.optString("nextCursor", "");
            if (next.isEmpty() || next.equals(cursor)) break;
            cursor = next;
        }
        return items;
    }

    JSONObject getPrompt(String name, JSONObject arguments) throws Exception {
        if (codeByteScoped) throw new IOException("Prompts are disabled for this connector");
        if (version == null) initialise();
        return rpc("prompts/get", new JSONObject().put("name", name).put("arguments", arguments));
    }

    JSONObject readResource(String uri) throws Exception {
        if (codeByteScoped) throw new IOException("Resources are disabled for this connector");
        if (version == null) initialise();
        return rpc("resources/read", new JSONObject().put("uri", uri));
    }

    JSONObject call(String name, JSONObject arguments) throws Exception {
        if (codeByteScoped) CodeByteRepo.checkCall(name, arguments);
        if (version == null) initialise();
        return rpc("tools/call", new JSONObject().put("name", name).put("arguments", arguments));
    }

    void close() {
        if (session == null) return;
        try {
            ApiTransport.request(endpoint, "DELETE", headers(), null, group, (body, type, response) -> null);
        } catch (Exception ignored) {
            // Session termination is optional on the server.
        }
    }

    private void initialise() throws Exception {
        JSONObject result = rpc("initialize", new JSONObject().put("protocolVersion", VERSION)
                .put("capabilities", new JSONObject()).put("clientInfo",
                        new JSONObject().put("name", "CodeByte").put("version", "0.5")));
        String negotiatedVersion = result.getString("protocolVersion");
        if (!VERSION.equals(negotiatedVersion) && !"2025-03-26".equals(negotiatedVersion)
                && !"2025-11-25".equals(negotiatedVersion)) {
            throw new IOException("Unsupported MCP protocol version: " + negotiatedVersion);
        }
        capabilities = result.getJSONObject("capabilities");
        version = negotiatedVersion;
        send(new JSONObject().put("jsonrpc", "2.0").put("method", "notifications/initialized"), 0);
    }

    private JSONObject rpc(String method, JSONObject parameters) throws Exception {
        int id = ++sequence;
        JSONObject message = new JSONObject().put("jsonrpc", "2.0").put("id", id)
                .put("method", method).put("params", parameters);
        JSONObject reply = send(message, id);
        if (reply.has("error")) {
            JSONObject error = reply.getJSONObject("error");
            throw new IOException("MCP " + method + " failed (" + error.optInt("code") + ")");
        }
        return reply.getJSONObject("result");
    }

    private Map<String, String> headers() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Accept", "application/json, text/event-stream");
        Extensions.addCredential(headers, authHeader, token);
        if (codeByteScoped) {
            headers.put("X-MCP-Readonly", "true");
            headers.put("X-MCP-Tools", CodeByteRepo.TOOL_HEADER);
        }
        if (session != null) headers.put("Mcp-Session-Id", session);
        if (version != null) headers.put("MCP-Protocol-Version", version);
        return headers;
    }

    private JSONObject send(JSONObject request, int id) throws Exception {
        return ApiTransport.request(endpoint, "POST", headers(), request.toString(), group,
                (input, type, response) -> {
                    if ("initialize".equals(request.optString("method"))) {
                        String receivedSession = response.getHeaderField("Mcp-Session-Id");
                        if (receivedSession != null && !receivedSession.matches("[!-~]{1,1024}")) {
                            throw new IOException("Invalid MCP session identifier");
                        }
                        session = receivedSession;
                    }
                    if (id == 0) return null;
                    if (!ApiTransport.isEventStream(type)) {
                        JSONObject json = new JSONObject(ApiTransport.utf8(input, 1_000_000));
                        if (matches(json, id)) return json;
                        throw new IOException("MCP response ID did not match");
                    }
                    JSONObject[] reply = {null};
                    ApiTransport.events(input, group, event -> {
                        JSONObject json = new JSONObject(event);
                        if (!matches(json, id)) return false;
                        reply[0] = json;
                        return true;
                    });
                    if (reply[0] == null) throw new IOException("MCP stream closed before its response");
                    return reply[0];
                });
    }

    static boolean matches(JSONObject packet, int id) {
        Object value = packet.opt("id");
        return "2.0".equals(packet.optString("jsonrpc")) && value instanceof Number
                && ((Number) value).doubleValue() == id;
    }
}
