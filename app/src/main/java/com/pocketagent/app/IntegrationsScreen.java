package com.pocketagent.app;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

final class IntegrationsScreen {
    interface Task<T> {
        T run(ApiTransport.RequestGroup group) throws Exception;
    }

    private final MainActivity activity;
    private final List<Extensions.Connection> connections = new ArrayList<>();
    private final List<JSONObject> plugins = new ArrayList<>();
    private String selectedMcp = "";
    private String selectedPlugin = "";
    private boolean team;
    private String attachedResult = "";

    IntegrationsScreen(MainActivity activity) {
        this.activity = activity;
        try {
            String stored = activity.loadSecret("extensions");
            if (stored.isEmpty()) return;
            JSONObject state = new JSONObject(stored);
            selectedMcp = state.optString("mcp");
            selectedPlugin = state.optString("plugin");
            team = state.optBoolean("team");
            JSONArray savedConnections = state.getJSONArray("connections");
            for (int i = 0; i < savedConnections.length(); i++) {
                connections.add(new Extensions.Connection(savedConnections.getJSONObject(i)));
            }
            JSONArray savedPlugins = state.getJSONArray("plugins");
            for (int i = 0; i < savedPlugins.length(); i++) {
                plugins.add(Extensions.plugin(savedPlugins.getJSONObject(i).toString()));
            }
        } catch (Exception error) {
            activity.toast("Saved integrations could not be loaded");
        }
    }

    private void save() {
        try {
            JSONArray connectionData = new JSONArray();
            for (Extensions.Connection connection : connections) connectionData.put(connection.json());
            activity.saveSecret("extensions", new JSONObject().put("mcp", selectedMcp)
                    .put("plugin", selectedPlugin).put("team", team).put("plugins", new JSONArray(plugins))
                    .put("connections", connectionData).toString());
        } catch (Exception error) {
            activity.toast("Could not save integrations");
        }
    }

    Extensions.Connection activeMcp() {
        for (Extensions.Connection connection : connections) {
            if (connection.kind.equals("MCP") && connection.name.equals(selectedMcp)) return connection;
        }
        return null;
    }

    JSONObject activePlugin() {
        for (JSONObject plugin : plugins) {
            if (plugin.optString("id").equals(selectedPlugin)) return plugin;
        }
        return null;
    }

    boolean teamEnabled() {
        return team;
    }

    String contextAttachment() {
        return attachedResult;
    }

    void clearAttachment() {
        attachedResult = "";
    }

    void show() {
        activity.page = "Tools";
        activity.shell();
        ScrollView scroll = new ScrollView(activity);
        LinearLayout contents = activity.vertical();
        scroll.addView(contents);
        activity.body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        contents.addView(activity.title("Integrations", 24));
        if (activity.busy) {
            contents.addView(activity.caption("An agent session is running. Return to Agent to stop it."));
            return;
        }
        Switch parallel = new Switch(activity);
        parallel.setText("Run parallel agents");
        parallel.setTextColor(activity.fg);
        parallel.setChecked(team);
        parallel.setOnCheckedChangeListener((button, enabled) -> {
            team = enabled;
            save();
        });
        contents.addView(parallel);
        contents.addView(activity.caption("Up to three parallel model calls, followed by one coordinator. Tool calls add further requests."));
        activity.gap(contents, 14);
        contents.addView(activity.title("Connectors", 18));
        for (int i = 0; i < connections.size(); i++) {
            int index = i;
            Extensions.Connection connection = connections.get(i);
            String label = connection.name + " · " + connection.kind;
            if (connection == activeMcp()) label += " · active";
            contents.addView(activity.button(label, () -> connectorActions(index)));
        }
        contents.addView(activity.button("Add MCP or REST connector", () -> editConnector(-1, false)));
        contents.addView(activity.button("Add GitHub repository connector", () -> editConnector(-1, true)));
        if (!attachedResult.isEmpty()) {
            contents.addView(activity.button("Clear attached connector result", () -> {
                clearAttachment();
                show();
            }));
        }
        activity.gap(contents, 14);
        contents.addView(activity.title("Plugins", 18));
        contents.addView(activity.caption("Import a JSON manifest for project instructions and agent roles."));
        for (int i = 0; i < plugins.size(); i++) {
            int index = i;
            JSONObject plugin = plugins.get(i);
            String label = plugin.optString("name") + (plugin == activePlugin() ? " · active" : "");
            contents.addView(activity.button(label, () -> pluginActions(index)));
        }
        contents.addView(activity.button("Add plugin manifest", () -> editPlugin(-1)));
    }

    private Spinner selector(String[] choices, int selection) {
        Spinner spinner = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selection);
        return spinner;
    }

    private void connectorActions(int index) {
        Extensions.Connection connection = connections.get(index);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (connection.kind.equals("MCP")) {
            boolean active = connection == activeMcp();
            labels.add(active ? "Disconnect from agent" : "Enable for agent");
            actions.add(() -> {
                selectedMcp = active ? "" : connection.name;
                save();
                show();
            });
            labels.add("Browse MCP tools");
            actions.add(() -> browseTools(connection));
        } else {
            labels.add("Send REST request");
            actions.add(() -> restRequest(connection));
        }
        labels.add("Edit connector");
        actions.add(() -> editConnector(index, false));
        labels.add("Remove connector");
        actions.add(() -> {
            if (connection == activeMcp()) selectedMcp = "";
            connections.remove(index);
            save();
            show();
        });
        new AlertDialog.Builder(activity).setTitle(connection.name)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> actions.get(which).run()).show();
    }

    private void editConnector(int index, boolean github) {
        if (index < 0 && connections.size() >= 16) {
            activity.toast("Connector limit reached");
            return;
        }
        Extensions.Connection existing = index < 0 ? null : connections.get(index);
        LinearLayout inputs = activity.vertical();
        Spinner kind = selector(new String[]{"MCP", "REST"},
                github || (existing != null && existing.kind.equals("REST")) ? 1 : 0);
        EditText name = activity.field(existing == null ? github ? "GitHub repository" : "" : existing.name, "Name");
        EditText url = activity.field(existing == null ? github ? "https://api.github.com/repos/" : ""
                : existing.url.toString(), github ? "GitHub API repository URL" : "HTTPS endpoint");
        EditText token = activity.field(existing == null ? "" : existing.token, "Optional bearer token");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        inputs.addView(kind);
        inputs.addView(name);
        inputs.addView(url);
        inputs.addView(token);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(inputs);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Connector").setView(scroll)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                Extensions.Connection connection = new Extensions.Connection(name.getText().toString().trim(),
                        (String) kind.getSelectedItem(), url.getText().toString(), token.getText().toString().trim());
                for (Extensions.Connection other : connections) {
                    if (other != existing && other.name.equalsIgnoreCase(connection.name)) {
                        throw new java.io.IOException("Choose a different connector name");
                    }
                }
                if (existing != null && existing == activeMcp()) {
                    selectedMcp = connection.kind.equals("MCP") ? connection.name : "";
                }
                if (index < 0) connections.add(connection);
                else connections.set(index, connection);
                save();
                dialog.dismiss();
                show();
            } catch (Exception error) {
                activity.toast(error.getMessage());
            }
        });
    }

    private void browseTools(Extensions.Connection connection) {
        request("Loading tools", group -> {
            McpClient client = connection.mcp(group);
            try {
                return client.tools();
            } finally {
                client.close();
            }
        }, tools -> {
            List<String> names = new ArrayList<>();
            tools.keys().forEachRemaining(names::add);
            Collections.sort(names);
            if (names.isEmpty()) {
                activity.toast("This server returned no supported tools");
                return;
            }
            new AlertDialog.Builder(activity).setTitle(connection.name + " tools")
                    .setItems(names.toArray(new String[0]), (dialog, which) ->
                            callTool(connection, tools.optJSONObject(names.get(which)))).show();
        });
    }

    private void callTool(Extensions.Connection connection, JSONObject tool) {
        String name = tool.optString("name");
        LinearLayout inputs = activity.vertical();
        inputs.addView(activity.caption(Extensions.clip(tool.optString("description"), 1500)));
        inputs.addView(activity.mono(Extensions.clip(tool.optJSONObject("inputSchema").toString(), 3000), 12));
        EditText argument = activity.field("{}", "Arguments JSON");
        inputs.addView(argument);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(inputs);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(name + " · " + connection.url.getHost())
                .setView(scroll).setPositiveButton("Send tool call", null).setNegativeButton("Cancel", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                JSONObject arguments = arguments(argument.getText().toString());
                dialog.dismiss();
                request("Calling MCP tool", group -> {
                    McpClient client = connection.mcp(group);
                    try {
                        if (!client.tools().has(name)) throw new java.io.IOException("Tool is no longer available");
                        return client.call(name, arguments).toString();
                    } finally {
                        client.close();
                    }
                }, this::showResult);
            } catch (Exception error) {
                activity.toast(error.getMessage());
            }
        });
    }

    private void restRequest(Extensions.Connection connection) {
        LinearLayout inputs = activity.vertical();
        inputs.addView(activity.caption(connection.url.toString()));
        Spinner method = selector(new String[]{"GET", "POST"}, 0);
        inputs.addView(method);
        EditText payload = activity.field("{}", "POST body as a JSON object");
        inputs.addView(payload);
        new AlertDialog.Builder(activity).setTitle(connection.name).setView(inputs)
                .setPositiveButton("Send request", (dialog, which) -> {
                    String verb = (String) method.getSelectedItem();
                    try {
                        JSONObject body = verb.equals("POST") ? arguments(payload.getText().toString()) : null;
                        request("Calling REST connector", group -> connection.request(verb, body, group), this::showResult);
                    } catch (Exception error) {
                        activity.toast(error.getMessage());
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private static JSONObject arguments(String text) throws Exception {
        if (text.length() > 24_000) throw new java.io.IOException("JSON input exceeds the size limit");
        return new JSONObject(text);
    }

    private void showResult(String result) {
        ScrollView scroll = new ScrollView(activity);
        TextView output = activity.mono(Extensions.clip(result, 24_000), 13);
        output.setTextIsSelectable(true);
        scroll.addView(output);
        new AlertDialog.Builder(activity).setTitle("Connector response").setView(scroll)
                .setPositiveButton("Attach to next prompt", (dialog, which) -> {
                    attachedResult = Extensions.clip(result, 12_000);
                    activity.home();
                }).setNegativeButton("Close", null).show();
    }

    private void pluginActions(int index) {
        JSONObject plugin = plugins.get(index);
        boolean active = plugin == activePlugin();
        String[] options = {active ? "Disable plugin" : "Enable plugin", "Edit manifest", "Remove plugin"};
        new AlertDialog.Builder(activity).setTitle(plugin.optString("name")).setItems(options,
                (dialog, which) -> {
                    if (which == 1) {
                        editPlugin(index);
                        return;
                    }
                    if (which == 0) selectedPlugin = active ? "" : plugin.optString("id");
                    else {
                        if (active) selectedPlugin = "";
                        plugins.remove(index);
                    }
                    save();
                    show();
                }).show();
    }

    private void editPlugin(int index) {
        if (index < 0 && plugins.size() >= 16) {
            activity.toast("Plugin limit reached");
            return;
        }
        JSONObject existing = index < 0 ? null : plugins.get(index);
        String sample = "{\n  \"version\": 1,\n  \"id\": \"code-review\",\n  \"name\": \"Code Review\",\n"
                + "  \"instructions\": \"Include a short manual verification checklist.\",\n"
                + "  \"roles\": [{\"name\": \"Reviewer\", \"instructions\": \"Check edge cases and regressions.\"}]\n}";
        String manifest = sample;
        if (existing != null) {
            try {
                manifest = existing.toString(2);
            } catch (Exception ignored) {}
        }
        EditText input = activity.field(manifest, "Plugin JSON");
        input.setMinLines(8);
        input.setMaxLines(18);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Plugin manifest").setView(input)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                JSONObject plugin = Extensions.plugin(input.getText().toString());
                String id = plugin.getString("id");
                for (JSONObject other : plugins) {
                    if (other != existing && other.optString("id").equals(id)) {
                        throw new java.io.IOException("A plugin with this ID already exists");
                    }
                }
                if (existing != null && existing == activePlugin()) selectedPlugin = id;
                if (index < 0) plugins.add(plugin);
                else plugins.set(index, plugin);
                save();
                dialog.dismiss();
                show();
            } catch (Exception error) {
                activity.toast(error.getMessage());
            }
        });
    }

    private <T> void request(String label, Task<T> task, Consumer<T> success) {
        ApiTransport.RequestGroup group = new ApiTransport.RequestGroup();
        AlertDialog progress = new AlertDialog.Builder(activity).setTitle(label).setMessage("Waiting for endpoint…")
                .setNegativeButton("Stop", (dialog, which) -> cancel(group)).setCancelable(false).show();
        new Thread(() -> {
            try {
                T result = task.run(group);
                activity.runOnUiThread(() -> {
                    if (activity.isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    success.accept(result);
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (activity.isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    activity.toast(error.getMessage());
                });
            }
        }, "codebyte-connector").start();
    }

    private static void cancel(ApiTransport.RequestGroup group) {
        new Thread(group::cancel, "codebyte-connector-stop").start();
    }
}
