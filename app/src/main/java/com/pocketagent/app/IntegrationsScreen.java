package com.pocketagent.app;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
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
    private final Set<String> selectedMcp = new LinkedHashSet<>();
    private final Set<String> selectedPlugins = new LinkedHashSet<>();
    private final Set<String> enabledSkills = new LinkedHashSet<>();
    private JSONObject starter;
    private int workers;
    private String workflowKey = "";
    private String editorKey = "";
    private String attachedResult = "";

    IntegrationsScreen(MainActivity activity) {
        this.activity = activity;
        try (java.io.InputStream input = activity.getAssets().open("codebyte-starter.json")) {
            starter = HarnessManifest.parse(ApiTransport.utf8(input, 48_000));
        } catch (Exception error) {
            activity.toast("Bundled catalog could not be loaded");
        }
        try {
            String stored = activity.loadSecret("extensions");
            if (stored.isEmpty()) return;
            JSONObject state = new JSONObject(stored);
            restoreSelection(selectedMcp, state.optJSONArray("mcpServers"), state.optString("mcp"));
            restoreSelection(selectedPlugins, state.optJSONArray("activePlugins"), state.optString("plugin"));
            restoreSelection(enabledSkills, state.optJSONArray("skills"), "");
            int savedWorkers = state.optInt("workers", state.optBoolean("team") ? 3 : 0);
            workers = Math.min(AgentWorkflow.MAX_WORKERS, Math.max(0, savedWorkers));
            workflowKey = state.optString("workflow");
            editorKey = state.optString("editor");
            JSONArray savedConnections = state.getJSONArray("connections");
            for (int i = 0; i < savedConnections.length(); i++) {
                connections.add(new Extensions.Connection(savedConnections.getJSONObject(i)));
            }
            JSONArray savedPlugins = state.getJSONArray("plugins");
            for (int i = 0; i < savedPlugins.length(); i++) {
                plugins.add(HarnessManifest.parse(savedPlugins.getJSONObject(i).toString()));
            }
        } catch (Exception error) {
            activity.toast("Saved integrations could not be loaded");
        }
    }

    private boolean save() {
        try {
            JSONArray connectionData = new JSONArray();
            for (Extensions.Connection connection : connections) connectionData.put(connection.json());
            activity.saveSecret("extensions", new JSONObject().put("mcpServers", new JSONArray(selectedMcp))
                    .put("activePlugins", new JSONArray(selectedPlugins)).put("skills", new JSONArray(enabledSkills))
                    .put("workers", workers).put("workflow", workflowKey).put("editor", editorKey).put("plugins", new JSONArray(plugins))
                    .put("connections", connectionData).toString());
            return true;
        } catch (Exception error) {
            activity.toast("Could not save integrations");
            return false;
        }
    }

    private static void restoreSelection(Set<String> target, JSONArray values, String legacy) {
        if (values == null) {
            if (!legacy.isEmpty()) target.add(legacy);
            return;
        }
        for (int i = 0; i < values.length(); i++) {
            String value = values.optString(i);
            if (!value.isEmpty()) target.add(value);
        }
    }

    List<Extensions.Connection> activeMcp() {
        List<Extensions.Connection> active = new ArrayList<>();
        for (Extensions.Connection connection : connections) {
            if (connection.kind.equals("MCP") && selectedMcp.contains(connection.name)) active.add(connection);
        }
        return active;
    }

    List<JSONObject> capabilities(String kind) {
        List<JSONObject> values = new ArrayList<>();
        if (starter != null) addCapabilities(values, starter, kind);
        for (JSONObject plugin : plugins) addCapabilities(values, plugin, kind);
        return values;
    }

    private static void addCapabilities(List<JSONObject> values, JSONObject plugin, String kind) {
        JSONArray capabilities = plugin.optJSONArray(kind);
        if (capabilities == null) return;
        for (int i = 0; i < capabilities.length(); i++) values.add(capabilities.optJSONObject(i));
    }

    List<JSONObject> packages() {
        List<JSONObject> available = new ArrayList<>();
        if (starter != null) available.add(starter);
        available.addAll(plugins);
        return available;
    }

    private static String skillId(JSONObject plugin, JSONObject skill) {
        return plugin.optString("id") + ":" + skill.optString("name");
    }

    String activeGuidance() {
        StringBuilder guidance = new StringBuilder();
        for (JSONObject plugin : packages()) {
            String instructions = plugin.optString("instructions");
            if (!instructions.isEmpty() && selectedPlugins.contains(plugin.optString("id"))) {
                guidance.append("\nPlugin ").append(plugin.optString("name")).append(": ").append(instructions);
            }
            JSONArray skills = plugin.optJSONArray("skills");
            if (skills == null) continue;
            for (int i = 0; i < skills.length(); i++) {
                JSONObject skill = skills.optJSONObject(i);
                if (enabledSkills.contains(skillId(plugin, skill))) {
                    guidance.append("\nSkill ").append(skill.optString("name")).append(": ")
                            .append(Extensions.clip(skill.optString("markdown"), 6000));
                }
            }
        }
        return Extensions.clip(guidance.toString(), 16_000);
    }

    JSONArray activeRoles() {
        JSONArray roles = new JSONArray();
        for (JSONObject plugin : plugins) {
            if (!selectedPlugins.contains(plugin.optString("id"))) continue;
            JSONArray supplied = plugin.optJSONArray("roles");
            if (supplied == null) continue;
            for (int i = 0; i < supplied.length() && roles.length() < AgentWorkflow.MAX_WORKERS; i++) roles.put(supplied.optJSONObject(i));
        }
        return roles;
    }

    EditorProfile editor() {
        for (JSONObject plugin : packages()) {
            JSONArray entries = plugin.optJSONArray("editors");
            if (entries == null) continue;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (!editorKey.equals(capabilityKey(plugin, entry))) continue;
                try { return EditorProfile.parse(entry); }
                catch (Exception ignored) { return EditorProfile.STANDARD; }
            }
        }
        return EditorProfile.STANDARD;
    }

    void chooseEditor() {
        List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        keys.add("");
        labels.add("Standard");
        for (JSONObject plugin : packages()) {
            JSONArray entries = plugin.optJSONArray("editors");
            if (entries == null) continue;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                keys.add(capabilityKey(plugin, entry));
                labels.add(entry.optString("name"));
            }
        }
        new AlertDialog.Builder(activity).setTitle("Editor profile")
                .setSingleChoiceItems(labels.toArray(new String[0]), Math.max(0, keys.indexOf(editorKey)), (dialog, which) -> {
                    editorKey = keys.get(which);
                    save();
                    dialog.dismiss();
                    activity.files();
                }).setNegativeButton("Cancel", null).show();
    }

    int workerCount() {
        return workers;
    }

    AgentWorkflow workflow() {
        for (JSONObject plugin : packages()) {
            JSONArray entries = plugin.optJSONArray("workflows");
            if (entries == null) continue;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (!workflowKey.equals(capabilityKey(plugin, entry))) continue;
                try { return AgentWorkflow.parse(entry); }
                catch (Exception ignored) { return AgentWorkflow.STANDARD; }
            }
        }
        return AgentWorkflow.STANDARD;
    }

    private static String capabilityKey(JSONObject plugin, JSONObject definition) {
        return plugin.optString("id") + ":" + definition.optString("id");
    }

    private void chooseWorkflow() {
        List<String> labels = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        List<AgentWorkflow> workflows = new ArrayList<>();
        labels.add("Standard");
        keys.add("");
        workflows.add(AgentWorkflow.STANDARD);
        for (JSONObject plugin : packages()) {
            JSONArray entries = plugin.optJSONArray("workflows");
            if (entries == null) continue;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                try {
                    AgentWorkflow workflow = AgentWorkflow.parse(entry);
                    labels.add(workflow.name + " · " + workflow.workers + " specialists");
                    keys.add(capabilityKey(plugin, entry));
                    workflows.add(workflow);
                } catch (Exception ignored) {}
            }
        }
        new AlertDialog.Builder(activity).setTitle("Choose workflow").setItems(labels.toArray(new String[0]),
                (dialog, which) -> {
                    workflowKey = keys.get(which);
                    workers = workflows.get(which).workers;
                    save();
                    show();
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseWorkers() {
        String[] numbers = new String[AgentWorkflow.MAX_WORKERS + 1];
        numbers[0] = "Off · use coordinator only";
        for (int i = 1; i < numbers.length; i++) numbers[i] = Integer.toString(i);
        new AlertDialog.Builder(activity).setTitle("Parallel specialists")
                .setSingleChoiceItems(numbers, workers, (dialog, which) -> {
                    workers = which;
                    save();
                    dialog.dismiss();
                    show();
                }).setNegativeButton("Cancel", null).show();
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
        contents.addView(activity.button("CodeByte on GitHub", this::codeByteOnGitHub));
        contents.addView(activity.button("Browse connector catalog", this::browseConnectors));
        contents.addView(activity.button("Skills library", this::skills));
        contents.addView(activity.title("Agent team", 18));
        contents.addView(activity.button("Workflow · " + workflow().name, this::chooseWorkflow));
        contents.addView(activity.button("Parallel specialists · " + workers, this::chooseWorkers));
        contents.addView(activity.caption("Specialists run together. The coordinator reviews their results. Each worker uses a model request."));
        activity.gap(contents, 14);
        contents.addView(activity.title("Connectors", 18));
        for (int i = 0; i < connections.size(); i++) {
            int index = i;
            Extensions.Connection connection = connections.get(i);
            String label = connection.name + " · " + connection.kind;
            if (selectedMcp.contains(connection.name)) label += " · active";
            contents.addView(activity.button(label, () -> connectorActions(index)));
        }
        contents.addView(activity.button("Add MCP or REST connector", () -> editConnector(-1, null)));
        if (!attachedResult.isEmpty()) {
            contents.addView(activity.button("Clear attached connector result", () -> {
                clearAttachment();
                show();
            }));
        }
        activity.gap(contents, 14);
        contents.addView(activity.title("Plugins", 18));
        contents.addView(activity.caption("Packages can add providers, connectors, skills, roles and workflows."));
        for (int i = 0; i < plugins.size(); i++) {
            int index = i;
            JSONObject plugin = plugins.get(i);
            String label = plugin.optString("name") + (selectedPlugins.contains(plugin.optString("id")) ? " · active" : "");
            contents.addView(activity.button(label, () -> pluginActions(index)));
        }
        contents.addView(activity.button("Add plugin manifest", () -> editPlugin(-1)));
        contents.addView(activity.button("Import plugin or SKILL.md file", () -> activity.pickExtension()));
    }

    private int codeByteIndex() {
        for (int i = 0; i < connections.size(); i++) if (connections.get(i).codeByteScoped()) return i;
        return -1;
    }

    void codeByteOnGitHub() {
        if (activity.busy) { activity.toast("Stop the current request first"); return; }
        int index = codeByteIndex();
        boolean active = index >= 0 && selectedMcp.contains(connections.get(index).name);
        boolean imported = activity.projectDirectory(CodeByteRepo.PROJECT).isDirectory();
        String[] options = {active ? "Manage GitHub connection" : "Connect GitHub read only",
                imported ? "Open local CodeByte project" : "Import public CodeByte source"};
        new AlertDialog.Builder(activity).setTitle("CodeByte on GitHub")
                .setItems(options, (dialog, selected) -> {
                    if (selected == 0) {
                        if (active) connectorActions(index);
                        else configureCodeByte(index);
                    } else if (imported) activity.switchProject(CodeByteRepo.PROJECT);
                    else confirmCodeByteImport();
                }).setNegativeButton("Close", null).show();
    }

    private void configureCodeByte(int index) {
        Extensions.Connection existing = index >= 0 ? connections.get(index) : null;
        if (existing == null && connections.size() >= 16) { activity.toast("Connector limit reached"); return; }
        if (!selectedMcp.contains(CodeByteRepo.CONNECTOR) && selectedMcp.size() >= 4) {
            activity.toast("Disable an MCP server before adding GitHub");
            return;
        }
        EditText secret = activity.field(existing == null ? "" : existing.token, "Fine-grained GitHub token");
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Connect GitHub read only")
                .setMessage("Use a short-lived token scoped to satyamtiwari00/CodeByte with read-only access. "
                        + "CodeByte keeps it separate from the model. Do not paste it into chat.")
                .setView(secret).setPositiveButton("Save and enable", null).setNegativeButton("Cancel", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                String token = secret.getText().toString().trim();
                if (token.isEmpty()) throw new java.io.IOException("Enter a GitHub token");
                for (Extensions.Connection other : connections) {
                    if (other != existing && other.name.equalsIgnoreCase(CodeByteRepo.CONNECTOR))
                        throw new java.io.IOException("Remove the conflicting connector name first");
                }
                Extensions.Connection connection = new Extensions.Connection(
                        CodeByteRepo.CONNECTOR, "MCP", CodeByteRepo.MCP, token);
                boolean previouslyActive = selectedMcp.contains(connection.name);
                if (index < 0) connections.add(connection);
                else connections.set(index, connection);
                selectedMcp.add(connection.name);
                if (!save()) {
                    if (!previouslyActive) selectedMcp.remove(connection.name);
                    if (index < 0) connections.remove(connection);
                    else connections.set(index, existing);
                    return;
                }
                dialog.dismiss();
                show();
            } catch (Exception error) {
                activity.toast(error.getMessage());
            }
        });
    }

    private void confirmCodeByteImport() {
        new AlertDialog.Builder(activity).setTitle("Import public CodeByte source")
                .setMessage("Download the current main branch ZIP from GitHub into a new codebyte-source project. "
                        + "Existing projects are not overwritten. No token is sent.")
                .setPositiveButton("Download", (dialog, which) -> importCodeByte())
                .setNegativeButton("Cancel", null).show();
    }

    private void importCodeByte() {
        java.io.File destination = activity.projectDirectory(CodeByteRepo.PROJECT);
        if (destination.exists()) {
            activity.switchProject(CodeByteRepo.PROJECT);
            return;
        }
        java.io.File[] projects = activity.projectRoot.listFiles();
        if (projects != null && projects.length >= activity.MAX_PROJECTS) {
            activity.toast("Project limit reached");
            return;
        }
        request("Importing CodeByte source", group -> {
            java.io.File stage = java.nio.file.Files.createTempDirectory(activity.getCacheDir().toPath(),
                    "codebyte-import-").toFile();
            boolean success = false;
            try {
                ApiTransport.request(ApiTransport.https(CodeByteRepo.ZIP), "GET",
                        java.util.Collections.emptyMap(), null, group, (input, type, response) -> {
                            CodeByteRepo.extract(input, stage, group);
                            return null;
                        });
                group.check();
                success = true;
                return stage;
            } finally {
                if (!success) CodeByteRepo.discard(stage);
            }
        }, stage -> {
            try {
                java.nio.file.Files.move(stage.toPath(), destination.toPath());
                activity.switchProject(CodeByteRepo.PROJECT);
                activity.toast("Source imported. Type /codebyte to draft a review.");
            } catch (Exception error) {
                CodeByteRepo.discard(stage);
                activity.toast("Could not create the project. Existing files were not overwritten.");
            }
        });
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
            boolean active = selectedMcp.contains(connection.name);
            labels.add(active ? "Disconnect from agent" : "Enable for agent");
            actions.add(() -> {
                if (active) selectedMcp.remove(connection.name);
                else if (selectedMcp.size() < 4) selectedMcp.add(connection.name);
                else {
                    activity.toast("Enable up to four MCP servers at a time");
                    return;
                }
                save();
                show();
            });
            labels.add("Browse MCP tools");
            actions.add(() -> browseTools(connection));
            if (!connection.codeByteScoped()) {
                labels.add("Browse MCP prompts");
                actions.add(() -> browseMcpContext(connection, true));
                labels.add("Browse MCP resources");
                actions.add(() -> browseMcpContext(connection, false));
            }
        } else {
            labels.add("Send REST request");
            actions.add(() -> restRequest(connection));
        }
        labels.add("Edit connector");
        actions.add(() -> {
            if (connection.codeByteScoped()) configureCodeByte(index);
            else editConnector(index, null);
        });
        labels.add("Remove connector");
        actions.add(() -> {
            selectedMcp.remove(connection.name);
            connections.remove(index);
            save();
            show();
        });
        new AlertDialog.Builder(activity).setTitle(connection.name)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> actions.get(which).run()).show();
    }

    private void editConnector(int index, JSONObject preset) {
        if (index < 0 && connections.size() >= 16) {
            activity.toast("Connector limit reached");
            return;
        }
        Extensions.Connection existing = index < 0 ? null : connections.get(index);
        LinearLayout inputs = activity.vertical();
        JSONObject fields = preset == null ? new JSONObject() : preset;
        Spinner kind = selector(new String[]{"MCP", "REST"},
                (existing == null ? fields.optString("kind") : existing.kind).equals("REST") ? 1 : 0);
        EditText name = activity.field(existing == null ? fields.optString("name") : existing.name, "Name");
        EditText url = activity.field(existing == null ? fields.optString("url") : existing.url.toString(), "HTTPS endpoint");
        EditText header = activity.field(existing == null ? fields.optString("authHeader", "Authorization")
                : existing.authHeader, "Credential header");
        EditText token = activity.field(existing == null ? "" : existing.token, "Optional API key or bearer token");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        inputs.addView(kind);
        inputs.addView(name);
        inputs.addView(url);
        inputs.addView(header);
        inputs.addView(token);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(inputs);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Connector").setView(scroll)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                Extensions.Connection connection = new Extensions.Connection(name.getText().toString().trim(),
                        (String) kind.getSelectedItem(), url.getText().toString(), token.getText().toString().trim(),
                        header.getText().toString().trim());
                if (existing != null && !connection.token.isEmpty() && connection.token.equals(existing.token)
                        && !connection.url.getRawAuthority().equalsIgnoreCase(existing.url.getRawAuthority())) {
                    token.setText("");
                    throw new java.io.IOException("Enter the credentials for the new endpoint");
                }
                for (Extensions.Connection other : connections) {
                    if (other != existing && other.name.equalsIgnoreCase(connection.name)) {
                        throw new java.io.IOException("Choose a different connector name");
                    }
                }
                if (existing != null && selectedMcp.remove(existing.name) && connection.kind.equals("MCP")) {
                    selectedMcp.add(connection.name);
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
        String initial = "{}";
        if (connection.codeByteScoped()) {
            try { initial = CodeByteRepo.example(name).toString(); } catch (Exception ignored) {}
        }
        EditText argument = activity.field(initial, "Arguments JSON");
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
        String id = plugin.optString("id");
        boolean active = selectedPlugins.contains(id);
        String[] options = {active ? "Disable agent guidance and roles" : "Enable agent guidance and roles",
                "Edit manifest", "Remove plugin"};
        new AlertDialog.Builder(activity).setTitle(plugin.optString("name")).setItems(options,
                (dialog, which) -> {
                    if (which == 1) {
                        editPlugin(index);
                        return;
                    }
                    if (which == 0 && !active) selectedPlugins.add(id);
                    else selectedPlugins.remove(id);
                    if (which == 2) {
                        enabledSkills.removeIf(skill -> skill.startsWith(id + ":"));
                        plugins.remove(index);
                        if (editorKey.startsWith(id + ":")) editorKey = "";
                        if (workflowKey.startsWith(id + ":")) {
                            workflowKey = "";
                            workers = 0;
                        }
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
                JSONObject plugin = HarnessManifest.parse(input.getText().toString());
                String id = plugin.getString("id");
                for (JSONObject other : plugins) {
                    if (other != existing && other.optString("id").equals(id)) {
                        throw new java.io.IOException("A plugin with this ID already exists");
                    }
                }
                if (starter != null && starter.optString("id").equals(id)) {
                    throw new java.io.IOException("This plugin ID is reserved");
                }
                if (existing != null && selectedPlugins.remove(existing.optString("id"))) selectedPlugins.add(id);
                if (existing != null && !existing.optString("id").equals(id)) {
                    String oldId = existing.optString("id") + ":";
                    enabledSkills.removeIf(skill -> skill.startsWith(oldId));
                }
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

    private void browseConnectors() {
        List<JSONObject> choices = capabilities("connectors");
        String[] names = new String[choices.size() + 1];
        names[0] = "Search the public MCP Registry";
        for (int i = 0; i < choices.size(); i++) names[i + 1] = choices.get(i).optString("name");
        new AlertDialog.Builder(activity).setTitle("Connector catalog").setItems(names, (dialog, which) -> {
            if (which == 0) registrySearch();
            else editConnector(-1, choices.get(which - 1));
        }).show();
    }

    private void registrySearch() {
        EditText query = activity.field("", "Server name or keyword");
        query.setSingleLine(true);
        new AlertDialog.Builder(activity).setTitle("Search MCP Registry").setView(query)
                .setMessage("Only your search term goes to the public registry. Review a community server before adding it.")
                .setPositiveButton("Search", (dialog, which) -> {
                    String term = query.getText().toString().trim();
                    if (term.length() > 100) {
                        activity.toast("Use a shorter search term");
                        return;
                    }
                    request("Searching registry", group -> McpRegistry.search(term, group), results -> {
                        String[] names = new String[results.length()];
                        for (int i = 0; i < names.length; i++) {
                            JSONObject entry = results.optJSONObject(i);
                            names[i] = entry.optString("name") + "\n" + entry.optString("registryName");
                        }
                        if (names.length == 0) {
                            activity.toast("No compatible HTTPS MCP endpoints found");
                            return;
                        }
                        new AlertDialog.Builder(activity).setTitle("Registry results")
                                .setItems(names, (list, selected) -> previewConnector(results.optJSONObject(selected)))
                                .setNegativeButton("Close", null).show();
                    });
                }).setNegativeButton("Cancel", null).show();
    }

    private void previewConnector(JSONObject entry) {
        new AlertDialog.Builder(activity).setTitle(entry.optString("name"))
                .setMessage(entry.optString("url") + "\n\n" + entry.optString("description"))
                .setPositiveButton("Configure", (dialog, which) -> editConnector(-1, entry))
                .setNegativeButton("Cancel", null).show();
    }

    private void browseMcpContext(Extensions.Connection connection, boolean prompt) {
        request(prompt ? "Loading MCP prompts" : "Loading MCP resources", group -> {
            McpClient client = connection.mcp(group);
            try {
                return prompt ? client.prompts() : client.resources();
            } finally {
                client.close();
            }
        }, items -> {
            List<String> ids = new ArrayList<>();
            items.keys().forEachRemaining(ids::add);
            Collections.sort(ids);
            if (ids.isEmpty()) {
                activity.toast(prompt ? "No MCP prompts available" : "No MCP resources available");
                return;
            }
            String[] labels = ids.stream().map(id -> {
                JSONObject item = items.optJSONObject(id);
                return item.optString("title", item.optString("name", id));
            }).toArray(String[]::new);
            new AlertDialog.Builder(activity).setTitle(connection.name + (prompt ? " prompts" : " resources"))
                    .setItems(labels, (dialog, which) ->
                            requestMcpContext(connection, ids.get(which), items.optJSONObject(ids.get(which)), prompt))
                    .setNegativeButton("Close", null).show();
        });
    }

    private void requestMcpContext(Extensions.Connection connection, String id, JSONObject entry, boolean prompt) {
        LinearLayout form = activity.vertical();
        form.addView(activity.caption(connection.url.toString()));
        form.addView(activity.caption(Extensions.clip(entry.optString("description"), 1200)));
        if (!prompt) form.addView(activity.mono(id, 13));
        EditText input = activity.field("{}", "Prompt arguments as JSON");
        if (prompt) {
            JSONArray arguments = entry.optJSONArray("arguments");
            if (arguments != null) {
                JSONObject sample = new JSONObject();
                for (int i = 0; i < arguments.length(); i++) {
                    JSONObject item = arguments.optJSONObject(i);
                    if (item != null && item.optBoolean("required")) {
                        try {
                            sample.put(item.getString("name"), "");
                        } catch (Exception ignored) {}
                    }
                }
                input.setText(sample.toString());
            }
            form.addView(input);
        }
        new AlertDialog.Builder(activity).setTitle(prompt ? id : "Read resource").setView(form)
                .setPositiveButton(prompt ? "Get prompt" : "Read", (dialog, which) -> {
                    try {
                        JSONObject args = prompt ? arguments(input.getText().toString()) : new JSONObject();
                        for (java.util.Iterator<String> keys = args.keys(); keys.hasNext();) {
                            if (!(args.get(keys.next()) instanceof String)) {
                                throw new java.io.IOException("MCP prompt arguments must be text values");
                            }
                        }
                        request("Reading MCP content", group -> {
                            McpClient client = connection.mcp(group);
                            try {
                                return (prompt ? client.getPrompt(id, args) : client.readResource(id)).toString();
                            } finally {
                                client.close();
                            }
                        }, this::showResult);
                    } catch (Exception error) {
                        activity.toast(error.getMessage());
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void skills() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (JSONObject plugin : packages()) {
            JSONArray skills = plugin.optJSONArray("skills");
            if (skills == null) continue;
            for (int i = 0; i < skills.length(); i++) {
                JSONObject skill = skills.optJSONObject(i);
                String id = skillId(plugin, skill);
                labels.add(skill.optString("name") + (enabledSkills.contains(id) ? " · enabled" : ""));
                actions.add(() -> inspectSkill(id, skill));
            }
        }
        new AlertDialog.Builder(activity).setTitle("Skills library").setItems(labels.toArray(new String[0]),
                (dialog, which) -> actions.get(which).run()).setPositiveButton("Paste SKILL.md",
                (dialog, which) -> pasteSkill("")).setNeutralButton("Import file",
                (dialog, which) -> activity.pickExtension()).setNegativeButton("Close", null).show();
    }

    private void inspectSkill(String id, JSONObject skill) {
        boolean enabled = enabledSkills.contains(id);
        ScrollView scroll = new ScrollView(activity);
        TextView text = activity.text(skill.optString("markdown"), 15);
        text.setTextIsSelectable(true);
        scroll.addView(text);
        new AlertDialog.Builder(activity).setTitle(skill.optString("name")).setView(scroll)
                .setPositiveButton(enabled ? "Disable" : "Enable for chat", (dialog, which) -> {
                    if (enabled) enabledSkills.remove(id);
                    else if (enabledSkills.size() < 8) enabledSkills.add(id);
                    else {
                        activity.toast("Enable up to eight skills at a time");
                        return;
                    }
                    save();
                    skills();
                }).setNegativeButton("Close", null).show();
    }

    private void pasteSkill(String contents) {
        LinearLayout form = activity.vertical();
        EditText name = activity.field("", "Name if missing from the file");
        EditText markdown = activity.field(contents, "SKILL.md instructions");
        markdown.setMinLines(7);
        markdown.setMaxLines(15);
        form.addView(name);
        form.addView(markdown);
        new AlertDialog.Builder(activity).setTitle("Add Markdown skill").setView(form)
                .setPositiveButton("Review", (dialog, which) -> {
                    try {
                        reviewImport(HarnessManifest.skillPackage(markdown.getText().toString(), name.getText().toString()));
                    } catch (Exception error) {
                        activity.toast(error.getMessage());
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    void importText(String source) {
        try {
            if (source.trim().startsWith("{")) reviewImport(HarnessManifest.parse(source));
            else pasteSkill(source);
        } catch (Exception error) {
            activity.toast(error.getMessage());
        }
    }

    private void reviewImport(JSONObject plugin) throws Exception {
        StringBuilder details = new StringBuilder("This package supplies the following capabilities. Configure credentials separately.");
        for (String kind : new String[]{"providers", "connectors", "skills", "roles", "workflows", "editors"}) {
            JSONArray entries = plugin.optJSONArray(kind);
            if (entries == null) continue;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                details.append("\n\n").append(kind).append(" · ").append(entry.optString("name"));
                if (entry.has("url")) details.append("\n").append(entry.getString("url"));
            }
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(activity.text(details.toString(), 14));
        new AlertDialog.Builder(activity).setTitle("Install " + plugin.getString("name")).setView(scroll)
                .setPositiveButton("Install", (dialog, which) -> {
                    try {
                        addPackage(plugin);
                        show();
                    } catch (Exception error) {
                        activity.toast(error.getMessage());
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void addPackage(JSONObject plugin) throws Exception {
        String id = plugin.getString("id");
        if (plugins.size() >= 24) throw new java.io.IOException("Plugin limit reached");
        for (JSONObject existing : packages()) {
            if (id.equals(existing.optString("id"))) throw new java.io.IOException("A package with this ID already exists");
        }
        plugins.add(plugin);
        save();
    }

    <T> void request(String label, Task<T> task, Consumer<T> success) {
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
