package com.pocketagent.app;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

final class HarnessManifest {
    static JSONObject parse(String source) throws Exception {
        if (source.length() > 48_000) throw new IOException("Manifest is too large");
        JSONObject raw = new JSONObject(source);
        int version = raw.optInt("version");
        if (version == 1) return Extensions.legacyPlugin(source);
        String id = raw.getString("id");
        if (version != 2 || !id.matches("[a-z][a-z0-9-]{0,39}")) {
            throw new IOException("Use manifest version 2 and a lowercase plugin ID");
        }
        String name = label(raw.getString("name"), 60);
        String instructions = raw.optString("instructions").trim();
        if (instructions.length() > 4000) throw new IOException("Plugin instructions exceed 4,000 characters");
        JSONArray validatedRoles = Extensions.roles(array(raw, "roles", AgentWorkflow.MAX_WORKERS));

        JSONArray providers = new JSONArray();
        JSONArray entries = array(raw, "providers", 16);
        for (int i = 0; i < entries.length(); i++) providers.put(provider(entries.getJSONObject(i)));

        JSONArray connectors = new JSONArray();
        entries = array(raw, "connectors", 8);
        for (int i = 0; i < entries.length(); i++) connectors.put(connector(entries.getJSONObject(i)));

        JSONArray skills = new JSONArray();
        entries = array(raw, "skills", 8);
        Set<String> skillNames = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject skill = entries.getJSONObject(i);
            String skillName = label(skill.getString("name"), 64);
            if (!skillNames.add(skillName)) throw new IOException("Skill names must be unique");
            String markdown = skill.getString("markdown").trim();
            if (markdown.isEmpty() || markdown.length() > 12_000) throw new IOException("Invalid skill text");
            skills.put(new JSONObject().put("name", skillName).put("markdown", markdown));
        }
        JSONArray workflows = new JSONArray();
        entries = array(raw, "workflows", 6);
        Set<String> workflowIds = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            AgentWorkflow workflow = AgentWorkflow.parse(entries.getJSONObject(i));
            if (!workflowIds.add(workflow.id)) throw new IOException("Workflow IDs must be unique");
            workflows.put(workflow.json());
        }
        JSONArray editors = new JSONArray();
        entries = array(raw, "editors", 6);
        Set<String> editorIds = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            EditorProfile editor = EditorProfile.parse(entries.getJSONObject(i));
            if (!editorIds.add(editor.id)) throw new IOException("Editor profile IDs must be unique");
            editors.put(editor.json());
        }
        if (providers.length() + connectors.length() + skills.length() + validatedRoles.length() + workflows.length() + editors.length() == 0
                && instructions.isEmpty()) throw new IOException("Add a provider, connector, skill or agent role");
        return new JSONObject().put("version", version).put("id", id).put("name", name)
                .put("instructions", instructions).put("roles", validatedRoles)
                .put("providers", providers).put("connectors", connectors).put("skills", skills).put("workflows", workflows).put("editors", editors);
    }

    static JSONObject provider(JSONObject raw) throws Exception {
        String adapter = raw.getString("adapter");
        int format = ModelGateway.adapterIndex(adapter);
        String endpoint = ApiTransport.https(raw.getString("url")).toString();
        String model = raw.optString("model").trim();
        if (model.length() > 200) throw new IOException("Model ID exceeds 200 characters");
        JSONObject provider = new JSONObject().put("name", label(raw.getString("name"), 64))
                .put("url", endpoint).put("adapter", adapter).put("model", model)
                .put("stream", ModelGateway.supportsStreaming(format) && raw.optBoolean("stream", true));
        if (format == 3) provider.put("custom", new CustomAdapter(raw.getJSONObject("custom")).json());
        return provider;
    }

    static JSONObject connector(JSONObject raw) throws Exception {
        String name = label(raw.getString("name"), 48);
        String kind = raw.getString("kind");
        String authHeader = raw.optString("authHeader", "Authorization");
        return new Extensions.Connection(name, kind, raw.getString("url"), "", authHeader).json();
    }

    static JSONObject skillPackage(String source, String fallbackName) throws Exception {
        String input = source.replace("\r\n", "\n").trim();
        if (input.length() > 12_000 || input.isEmpty()) throw new IOException("Use a Markdown skill under 12,000 characters");
        String name = fallbackName.trim();
        if (input.startsWith("---\n")) {
            int end = input.indexOf("\n---\n", 4);
            if (end >= 0) {
                for (String line : input.substring(4, end).split("\n")) {
                    if (line.startsWith("name:")) name = line.substring(5).trim();
                }
            }
        }
        if (name.isEmpty()) throw new IOException("Enter a name or include a name in the skill frontmatter");
        String stem = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (stem.isEmpty() || !Character.isLetter(stem.charAt(0))) stem = "skill-" + stem;
        if (stem.length() > 40) stem = stem.substring(0, 40);
        return parse(new JSONObject().put("version", 2).put("id", stem).put("name", name)
                .put("skills", new JSONArray().put(new JSONObject().put("name", name).put("markdown", input)))
                .toString());
    }

    private static String label(String value, int maximum) throws IOException {
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maximum || trimmed.matches("(?s).*[\\p{Cntrl}].*")) {
            throw new IOException("Invalid plugin or capability name");
        }
        return trimmed;
    }

    private static JSONArray array(JSONObject raw, String key, int maximum) throws Exception {
        JSONArray values = raw.has(key) ? raw.getJSONArray(key) : new JSONArray();
        if (values.length() > maximum) throw new IOException("Too many entries in " + key);
        return values;
    }

    private HarnessManifest() {}
}
