package com.pocketagent.app;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

final class ProviderSettings {
    private final MainActivity app;
    private final List<JSONObject> profiles = new ArrayList<>();
    private String selected = "";
    private boolean child;

    ProviderSettings(MainActivity app) {
        this.app = app;
        try {
            String stored = app.loadSecret("providers");
            if (!stored.isEmpty()) {
                JSONObject data = new JSONObject(stored);
                selected = data.optString("selected");
                JSONArray values = data.getJSONArray("profiles");
                for (int i = 0; i < values.length(); i++) profiles.add(values.getJSONObject(i));
                return;
            }
            android.content.SharedPreferences old = app.getPreferences(0);
            String url = old.getString("base", "");
            if (url.isEmpty()) return;
            String model = old.getString("model", "");
            int oldFormat = Math.max(0, Math.min(2, old.getInt("modelFormat", 0)));
            JSONObject migrated = new JSONObject().put("id", UUID.randomUUID().toString())
                    .put("name", "Previous model settings").put("url", url)
                    .put("adapter", ModelGateway.ADAPTERS[oldFormat]).put("model", model)
                    .put("key", app.loadSecret("")).put("stream", old.getBoolean("stream", true));
            profiles.add(migrated);
            selected = migrated.getString("id");
            save();
        } catch (Exception error) {
            app.toast("Could not load saved providers");
        }
    }

    private void save() throws Exception {
        app.saveSecret("providers", new JSONObject().put("selected", selected)
                .put("profiles", new JSONArray(profiles)).toString());
    }

    private JSONObject findProfile(String id) {
        for (JSONObject item : profiles) {
            if (item.optString("id").equals(id)) return item;
        }
        return null;
    }

    // An explicitly pinned ID never falls back to another endpoint if it disappears.
    ModelGateway.Profile forChat(String pinnedId) {
        JSONObject item = findProfile(pinnedId.isEmpty() ? selected : pinnedId);
        if (item != null) {
            try { return profile(item); } catch (Exception ignored) {}
        }
        return new ModelGateway.Profile(0, "", "", "", false);
    }

    String profileLabel(String pinnedId) {
        JSONObject item = findProfile(pinnedId.isEmpty() ? selected : pinnedId);
        return item == null ? "" : item.optString("name");
    }

    private static ModelGateway.Profile profile(JSONObject item) throws Exception {
        int format = ModelGateway.adapterIndex(item.getString("adapter"));
        CustomAdapter custom = format == 3 ? new CustomAdapter(item.getJSONObject("custom")) : null;
        return new ModelGateway.Profile(format, item.getString("url"), item.getString("model"),
                item.optString("key"), item.optBoolean("stream", true), custom);
    }

    private LinearLayout screen(String heading, boolean childScreen) {
        child = childScreen;
        app.page = "Settings";
        app.shell();
        if (childScreen) app.body.addView(app.button("‹ Settings", this::show));
        app.body.addView(app.title(heading, 26));
        ScrollView scroll = new ScrollView(app);
        scroll.setFillViewport(true);
        LinearLayout contents = app.vertical();
        contents.setPadding(0, app.dp(6), 0, app.dp(12));
        scroll.addView(contents);
        app.body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return contents;
    }

    boolean back() {
        if (!child) return false;
        show();
        return true;
    }

    void show() {
        LinearLayout contents = screen("Settings", false);
        contents.addView(app.title("Appearance", 17));
        LinearLayout options = app.horizontal();
        for (String label : new String[]{"System", "Light", "Dark"}) {
            boolean active = app.appearance.equals(label);
            android.widget.Button choice = app.button(label, () -> app.changeAppearance(label));
            choice.setContentDescription(label + (active ? " theme selected" : " theme"));
            choice.setSelected(active);
            choice.setEnabled(!app.busy);
            if (active) {
                choice.setTextColor(app.accent);
                choice.setBackground(app.shape(app.palette.selected, app.line, 12));
            }
            app.addWeighted(options, choice, label.equals("Dark") ? 0 : 5);
        }
        contents.addView(options);
        app.gap(contents, 18);
        contents.addView(app.title("Privacy", 19));
        contents.addView(app.caption("Your selected provider receives prompts, recent chat, attached files, and up to 40,000 characters of project context. Enabled tools may request more project data."));
        Switch confirm = new Switch(app);
        confirm.setText("Confirm before each message");
        confirm.setTextColor(app.fg);
        confirm.setChecked(app.getPreferences(0).getBoolean("confirmModelSend", false));
        confirm.setEnabled(!app.busy);
        confirm.setOnCheckedChangeListener((button, checked) ->
                app.getPreferences(0).edit().putBoolean("confirmModelSend", checked).apply());
        contents.addView(confirm);
        app.gap(contents, 18);
        contents.addView(app.title("Model providers", 19));
        if (app.busy) {
            contents.addView(app.caption("Stop the running session to change providers or appearance."));
            return;
        }
        for (JSONObject item : profiles) {
            boolean active = item.optString("id").equals(selected);
            android.widget.Button row = app.button(item.optString("name") + (active ? " · active" : "")
                    + "\n" + item.optString("model"), () -> profileActions(item));
            row.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            row.setMinLines(2);
            contents.addView(row);
            app.gap(contents, 6);
        }
        contents.addView(app.primary("Browse provider presets", this::presets));
        app.gap(contents, 7);
        contents.addView(app.button("Add custom provider", () -> edit(null, null)));
        contents.addView(app.caption("API keys are stored separately for each profile."));
        app.gap(contents, 18);
        contents.addView(app.title("Agent workflows", 19));
        contents.addView(app.button("Configure workflows", app.integrations::show));
    }

    private void presets() {
        LinearLayout contents = screen("Provider presets", true);
        EditText search = app.field("", "Search providers");
        search.setSingleLine(true);
        contents.addView(search);
        app.gap(contents, 8);
        LinearLayout results = app.vertical();
        contents.addView(results);
        List<JSONObject> presets = app.integrations.capabilities("providers");
        Runnable filter = () -> {
            String query = search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            results.removeAllViews();
            for (JSONObject provider : presets) {
                String name = provider.optString("name");
                if (!name.toLowerCase(java.util.Locale.ROOT).contains(query)) continue;
                android.widget.Button row = app.button(name, () -> edit(null, provider));
                row.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                results.addView(row);
                app.gap(results, 6);
            }
            if (results.getChildCount() == 0) results.addView(app.caption("No providers match"));
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { filter.run(); }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        filter.run();
    }

    AlertDialog chooseSavedProfile() {
        if (app.busy) { app.toast("Stop the current request before switching models"); return null; }
        if (app.sessions == null) { app.toast("Saved chats are unavailable"); return null; }
        String pinned = app.chatProviderProfileId();
        if (profiles.isEmpty() && pinned.isEmpty()) { show(); return null; }
        ArrayList<String> ids = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        ids.add("");
        String currentDefault = profileLabel("");
        labels.add("Use app default" + (currentDefault.isEmpty() ? "" : " · " + currentDefault)
                + (pinned.isEmpty() ? " ✓" : ""));
        for (JSONObject item : profiles) {
            String id = item.optString("id");
            if (id.isEmpty()) continue;
            ids.add(id);
            labels.add(item.optString("name") + " · " + item.optString("model")
                    + (id.equals(pinned) ? " ✓" : ""));
        }
        labels.add("Manage providers and defaults");
        String chatId = app.sessions.active().id;
        return new AlertDialog.Builder(app).setTitle("Choose a model for this chat")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which == ids.size()) { show(); return; }
                    if (app.sessions == null || !chatId.equals(app.sessions.active().id)) return;
                    String id = ids.get(which);
                    app.changeChat(() -> app.sessions.active().providerProfileId = id);
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseModel(List<String> models, EditText target) {
        if (models.isEmpty()) { app.toast("No models returned. Enter a model ID manually."); return; }
        LinearLayout content = app.vertical();
        content.setPadding(app.dp(16), 0, app.dp(16), 0);
        EditText search = app.field("", "Search model IDs");
        search.setSingleLine(true);
        content.addView(search);
        android.widget.ListView list = new android.widget.ListView(app);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(app, android.R.layout.simple_list_item_1, new ArrayList<>(models));
        list.setAdapter(adapter);
        content.addView(list, new LinearLayout.LayoutParams(-1, app.dp(360)));
        AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Choose a model")
                .setView(content).setNegativeButton("Cancel", null).create();
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                List<String> matches = ModelCatalog.search(models, text);
                adapter.setNotifyOnChange(false);
                adapter.clear();
                adapter.addAll(matches);
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        list.setOnItemClickListener((parent, view, index, id) -> {
            String selectedId = adapter.getItem(index);
            if (selectedId != null) target.setText(selectedId);
            dialog.dismiss();
        });
        dialog.show();
    }

    private void profileActions(JSONObject item) {
        new AlertDialog.Builder(app).setTitle(item.optString("name"))
                .setItems(new String[]{"Set as app default", "Edit profile", "Test connection", "Remove profile"},
                        (dialog, which) -> {
                            if (which == 1) {
                                edit(item, item);
                                return;
                            }
                            if (which == 2) {
                                test(item);
                                return;
                            }
                            String oldSelection = selected;
                            int oldIndex = profiles.indexOf(item);
                            try {
                                if (which == 0) selected = item.getString("id");
                                else {
                                    profiles.remove(item);
                                    if (selected.equals(item.optString("id"))) selected = "";
                                }
                                save();
                                show();
                            } catch (Exception error) {
                                selected = oldSelection;
                                if (oldIndex >= 0 && !profiles.contains(item)) profiles.add(oldIndex, item);
                                app.toast("Could not update saved providers");
                            }
                        }).show();
    }

    void edit(JSONObject existing, JSONObject preset) {
        if (existing == null && profiles.size() >= 24) {
            app.toast("Provider profile limit reached");
            return;
        }
        JSONObject fields = preset == null ? new JSONObject() : preset;
        LinearLayout form = screen("Provider profile", true);
        Spinner format = new Spinner(app);
        ArrayAdapter<String> adapters = new ArrayAdapter<>(app, android.R.layout.simple_spinner_item, ModelGateway.FORMATS);
        adapters.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        format.setAdapter(adapters);
        try {
            format.setSelection(ModelGateway.adapterIndex(fields.optString("adapter", "openai-chat")));
        } catch (Exception ignored) {}
        EditText name = app.field(fields.optString("name"), "Profile name");
        EditText url = app.field(fields.optString("url"), "HTTPS API base URL");
        EditText model = app.field(fields.optString("model"), "Model ID");
        EditText token = app.field(existing == null ? "" : existing.optString("key"), "API key, if required");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Switch stream = new Switch(app);
        stream.setText("Stream responses");
        stream.setTextColor(app.fg);
        stream.setChecked(fields.optBoolean("stream", true));
        String sample = "{\"body\":{\"model\":\"${model}\",\"messages\":\"${messages}\"},"
                + "\"response\":\"/choices/0/message/content\"}";
        JSONObject custom = fields.optJSONObject("custom");
        EditText template = app.field(custom == null ? sample : custom.toString(), "Custom adapter JSON");
        template.setMinLines(4);
        form.addView(app.caption("Profile name"));
        form.addView(name);
        form.addView(app.caption("Model ID"));
        form.addView(model);
        form.addView(app.button("Browse available models", () -> {
            try {
                int adapter = format.getSelectedItemPosition();
                if (adapter != 0 && adapter != 4) {
                    app.toast("Model browsing supports OpenAI-compatible providers. Enter the ID manually.");
                    return;
                }
                String endpoint = url.getText().toString().trim();
                String credential = token.getText().toString().trim();
                java.net.URI destination = ApiTransport.https(endpoint);
                if (existing != null && !credential.isEmpty() && credential.equals(existing.optString("key"))
                        && !destination.getRawAuthority().equalsIgnoreCase(
                        ApiTransport.https(existing.getString("url")).getRawAuthority())) {
                    token.setText("");
                    throw new java.io.IOException("Enter the credentials for the new endpoint");
                }
                app.integrations.request("Loading models", group -> ModelCatalog.fetch(endpoint, credential, group),
                        models -> chooseModel(models, model));
            } catch (Exception error) { app.toast(error.getMessage()); }
        }));
        form.addView(app.caption("Model availability and pricing depend on your provider. You can also enter an ID manually."));
        form.addView(app.caption("API key"));
        form.addView(token);
        app.gap(form, 10);
        LinearLayout connection = app.vertical();
        connection.setVisibility(preset == null || existing != null ? View.VISIBLE : View.GONE);
        form.addView(app.button("Connection details", () -> connection.setVisibility(
                connection.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)));
        form.addView(connection);
        connection.addView(app.caption("API adapter"));
        connection.addView(format);
        connection.addView(app.caption("HTTPS endpoint"));
        connection.addView(url);
        connection.addView(stream);
        connection.addView(template);
        format.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                url.setHint(index == 3 ? "Full HTTPS POST endpoint" : "HTTPS API base URL");
                template.setVisibility(index == 3 ? View.VISIBLE : View.GONE);
                stream.setVisibility(ModelGateway.supportsStreaming(index) ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        app.gap(form, 12);
        form.addView(app.primary("Save and use", () -> {
            try {
                int mode = format.getSelectedItemPosition();
                String endpoint = url.getText().toString().trim();
                String modelId = model.getText().toString().trim();
                String credential = token.getText().toString().trim();
                if (modelId.isEmpty()) throw new java.io.IOException("Enter an available model ID");
                if (credential.length() > 4096 || credential.contains("\r") || credential.contains("\n")) {
                    throw new java.io.IOException("Invalid API key");
                }
                if (existing != null && !credential.isEmpty() && credential.equals(existing.optString("key"))
                        && !ApiTransport.https(endpoint).getRawAuthority()
                        .equalsIgnoreCase(ApiTransport.https(existing.getString("url")).getRawAuthority())) {
                    token.setText("");
                    throw new java.io.IOException("Enter the credentials for the new endpoint");
                }
                JSONObject raw = new JSONObject().put("name", name.getText().toString().trim())
                        .put("adapter", ModelGateway.ADAPTERS[mode]).put("url", endpoint)
                        .put("model", modelId).put("stream", stream.isChecked());
                if (mode == 3) {
                    String config = template.getText().toString();
                    if (config.length() > 14_000) throw new java.io.IOException("Adapter exceeds the size limit");
                    raw.put("custom", new JSONObject(config));
                }
                JSONObject item = HarnessManifest.provider(raw).put("key", credential).put("id",
                        existing == null ? UUID.randomUUID().toString() : existing.getString("id"));
                String prior = selected;
                int slot = existing == null ? profiles.size() : profiles.indexOf(existing);
                if (existing == null) profiles.add(item);
                else profiles.set(slot, item);
                try {
                    if (selected.isEmpty() && existing == null && profiles.size() == 1)
                        selected = item.getString("id");
                    save();
                } catch (Exception error) {
                    selected = prior;
                    if (existing == null) profiles.remove(slot);
                    else profiles.set(slot, existing);
                    throw error;
                }
                show();
            } catch (Exception error) {
                app.toast(error.getMessage());
            }
        }));
    }

    private void test(JSONObject item) {
        new AlertDialog.Builder(app).setTitle("Test " + item.optString("name"))
                .setMessage("Send a short test message to " + item.optString("url") + "? Provider limits and charges may apply.")
                .setPositiveButton("Send test", (dialog, which) ->
                        app.integrations.request("Testing provider", group -> ModelGateway.complete(profile(item),
                                new JSONArray().put(app.msg("user", "Reply with OK.")), group, ignored -> {}),
                                reply -> new AlertDialog.Builder(app).setTitle("Provider responded")
                                        .setMessage(Extensions.clip(reply, 800)).setPositiveButton("Done", null).show()))
                .setNegativeButton("Cancel", null).show();
    }
}
