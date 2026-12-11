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
