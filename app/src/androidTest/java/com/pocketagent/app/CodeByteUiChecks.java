package com.pocketagent.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises real app views without any API keys, network, or production test hooks. */
public final class CodeByteUiChecks extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Intent launch = new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            MainActivity app = (MainActivity) startActivitySync(launch);
            verifyReview(app);
            onUi(() -> verifyPreview(app));
            verifyModelBinding(app);
            result.putString("stream", "CodeByte UI checks passed");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void verifyReview(MainActivity app) throws Throwable {
        String path = "codebyte-qa-review.txt";
        File file = app.safe(path);
        File backup = new File(app.getFilesDir(), "edit-backups/" + app.projectId + "/" + path);
        JSONArray edits = new JSONArray().put(new JSONObject().put("path", path)
                .put("content", "Keep\nAfter\n"));
        try {
            onUi(() -> {
                app.write(file, "Keep\nBefore\n");
                AlertDialog dialog = app.review(edits, 0);
                require(dialog != null, "Review dialog absent");
                View tree = dialog.getWindow().getDecorView();
                require(findText(tree, "Approve edit: " + path) != null, "Review did not use a relative path");
                require(findText(tree, "− Before\n+ After") != null, "Compact diff is not visible");
                TextView toggle = findText(tree, "Show full contents");
                require(toggle != null, "Full-content toggle missing");
                toggle.performClick();
                require(findText(tree, "CURRENT FILE\nKeep\nBefore") != null, "Full contents unavailable");
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
            });
            waitForIdleSync();
            onUi(() -> {
                require("Keep\nAfter\n".equals(app.read(file)), "Apply did not write the exact proposal (backup present: " + backup.exists() + ")");
                require("Keep\nBefore\n".equals(app.read(backup)), "Original backup missing");
                JSONArray stale = new JSONArray().put(new JSONObject().put("path", path).put("content", "Stale"));
                AlertDialog dialog = app.review(stale, 0);
                require(dialog != null, "Stale-edit fixture dialog missing");
                app.write(file, "Concurrent edit");
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
            });
            onUi(() -> {
                require("Concurrent edit".equals(app.read(file)), "Stale proposal overwrote a newer file");
                require("Keep\nBefore\n".equals(app.read(backup)), "Stale proposal overwrote the backup");
            });
        } finally {
            file.delete();
            backup.delete();
        }
    }

    private void verifyModelBinding(MainActivity app) throws Throwable {
        String savedChats = app.sessions.encode();
        String savedProviders = app.loadSecret("providers");
        JSONObject alpha = mockProfile("alpha", "Alpha", "https://alpha.invalid/v1", "small");
        JSONObject beta = mockProfile("beta", "Beta", "https://beta.invalid/v1", "large");
        try {
            onUi(() -> {
                seedProfiles(app, alpha, beta);
                app.sessions.active().providerProfileId = "";
                app.home();
                require("small".equals(app.modelProfile().model), "Default model missing");
                AlertDialog dialog = app.providers.chooseSavedProfile();
                require(dialog != null, "Chat model picker missing");
                android.widget.ListView models = dialog.getListView();
                require(models.getCount() == 4, "Expected default, two providers and management");
                // Select Beta through the picker, not through a direct session write.
                models.performItemClick(models.getChildAt(2), 2, models.getItemIdAtPosition(2));
            });
            waitForIdleSync();
            onUi(() -> {
                require("beta".equals(app.chatProviderProfileId()), "Pinned provider ID missing");
                require("https://beta.invalid/v1".equals(app.modelProfile().base), "Chat routed to the wrong endpoint");
                String original = app.sessions.active().id;
                app.loadChats();
                require("beta".equals(app.chatProviderProfileId()), "Pin not persisted to storage");
                app.newChat();
                require("small".equals(app.modelProfile().model), "New chat did not use app default");
                app.changeChat(() -> app.sessions.open(app.sessions.find(original)));
                seedProfiles(app, alpha);
                app.home();
                require(app.modelProfile().base.isEmpty(), "Removed pin silently fell back to another provider");
                app.prompt.setText("This fixture must not send");
                app.runAgent();
                require(!app.busy && app.activeSession == null, "Missing pin started a model request");
            });
        } finally {
            onUi(() -> {
                app.saveSecret("providers", savedProviders);
                app.providers = new ProviderSettings(app);
                app.sessions = ChatSessions.read(savedChats);
                app.writeChats();
                app.bindChat();
                app.home();
            });
        }
    }

    private static JSONObject mockProfile(String id, String name, String url, String model) throws Exception {
        return new JSONObject().put("id", id).put("name", name).put("url", url).put("model", model)
                .put("adapter", ModelGateway.ADAPTERS[0]).put("stream", false);
    }

    private static void seedProfiles(MainActivity app, JSONObject... profiles) throws Exception {
        JSONArray list = new JSONArray();
        for (JSONObject profile : profiles) list.put(profile);
        app.saveSecret("providers", new JSONObject().put("selected", "alpha").put("profiles", list).toString());
        app.providers = new ProviderSettings(app);
    }

    @FunctionalInterface private interface UiCheck { void run() throws Exception; }

    private void onUi(UiCheck check) throws Throwable {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try { check.run(); } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() != null) throw failure.get();
    }

    private static void verifyPreview(MainActivity app) {
        app.busy = true;
        app.showStreamPreview("Incremental UI sentinel");
        require(app.streamPreview.getVisibility() == View.VISIBLE
                && app.streamPreview.getText().toString().contains("Incremental UI sentinel"),
                "Assistant preview not shown");
        app.showStreamPreview("");
        app.busy = false;
        require(app.streamPreview.getVisibility() == View.GONE, "Partial preview remained visible");
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView && ((TextView)view).getText().toString().contains(text)) return (TextView)view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView match = findText(group.getChildAt(i), text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
