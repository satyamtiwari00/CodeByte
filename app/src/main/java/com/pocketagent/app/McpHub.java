package com.pocketagent.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;

final class McpHub {
    interface Failure {
        void unavailable(Extensions.Connection connection, Exception error);
    }

    static final class Tool {
        final Extensions.Connection connector;
        final McpClient client;
        final String name;

        Tool(Extensions.Connection connector, McpClient client, String name) {
            this.connector = connector;
            this.client = client;
            this.name = name;
        }
    }

    final JSONObject catalog = new JSONObject();
    final Map<String, Tool> tools = new LinkedHashMap<>();
    private final List<McpClient> clients = new ArrayList<>();

    void discover(List<Extensions.Connection> connections, ApiTransport.RequestGroup group, Failure failure)
            throws Exception {
        for (int index = 0; index < connections.size(); index++) {
            group.check();
            Extensions.Connection connection = connections.get(index);
            try {
                McpClient client = connection.mcp(group);
                clients.add(client);
                JSONObject remote = Extensions.catalog(client.tools());
                java.util.Iterator<String> names = remote.keys();
                int added = 0;
                while (names.hasNext() && added < 16) {
                    String name = names.next();
                    String alias = alias(index, name);
                    JSONObject details = remote.getJSONObject(name)
                            .put("connector", connection.name).put("toolName", name);
                    catalog.put(alias, details);
                    if (catalog.toString().length() > 18_000) {
                        catalog.remove(alias);
                        break;
                    }
                    tools.put(alias, new Tool(connection, client, name));
                    added++;
                }
            } catch (Exception error) {
                group.check();
                failure.unavailable(connection, error);
            }
        }
    }

    static String alias(int connector, String toolName) {
        return "server" + (connector + 1) + ":" + toolName;
    }

    void close() {
        for (McpClient client : clients) client.close();
    }
}
