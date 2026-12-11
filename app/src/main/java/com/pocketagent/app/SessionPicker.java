package com.pocketagent.app;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.List;

final class SessionPicker {
    private final MainActivity app;
    SessionPicker(MainActivity app) { this.app = app; }

    void show() {
        LinearLayout box = app.vertical();
        box.setPadding(app.dp(16), 0, app.dp(16), 0);
        EditText query = app.field("", "Search chat titles or messages");
        query.setSingleLine(true);
        box.addView(query);
        ListView list = new ListView(app);
        list.setEmptyView(app.caption("No matching chats"));
        int height = Math.min(app.dp(320), app.getResources().getDisplayMetrics().heightPixels / 3);
        box.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        box.addView(list.getEmptyView());
        boolean[] archived = {false};
        List<ChatSessions.Chat> visible = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(app, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        Runnable refresh = () -> {
            visible.clear();
            visible.addAll(app.sessions.search(query.getText().toString(), archived[0]));
            adapter.setNotifyOnChange(false);
            adapter.clear();
            for (ChatSessions.Chat chat : visible) {
                adapter.add(chat.title + (chat == app.sessions.active() ? "  ✓" : ""));
            }
            adapter.notifyDataSetChanged();
        };
        Button toggle = app.button("Show archived", () -> {});
        toggle.setOnClickListener(view -> {
            archived[0] = !archived[0];
            toggle.setText(archived[0] ? "Show active" : "Show archived");
            refresh.run();
        });
        box.addView(toggle);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refresh.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        AlertDialog picker = new AlertDialog.Builder(app).setTitle("Chats").setView(box)
                .setPositiveButton("New chat", (d, w) -> app.newChat())
                .setNegativeButton("Close", null).create();
        list.setOnItemClickListener((parent, view, i, id) -> actions(picker, visible.get(i)));
        refresh.run();
        picker.show();
    }

    private void actions(AlertDialog picker, ChatSessions.Chat chat) {
        String[] entries = {chat.archived ? "Restore and open" : "Open", "Rename",
                chat.archived ? "Restore" : "Archive", "Fork chat", "Fork before a message", "Delete permanently"};
        new AlertDialog.Builder(app).setTitle(chat.title).setItems(entries, (d, i) -> {
            if (i == 0) apply(picker, () -> {
                app.sessions.archive(chat, false);
                app.sessions.open(chat);
            });
            else if (i == 1) {
                EditText field = app.field(chat.title, "Chat title");
                field.setSingleLine(true);
                new AlertDialog.Builder(app).setTitle("Rename chat").setView(field)
                        .setPositiveButton("Save", (dialog, w) -> {
                            String title = field.getText().toString().trim();
                            if (title.isEmpty() || title.length() > 100) app.toast("Use 1–100 characters");
                            else apply(picker, () -> chat.title = title);
                        }).setNegativeButton("Cancel", null).show();
            } else if (i == 2) apply(picker, () -> app.sessions.archive(chat, !chat.archived));
            else if (i == 3) {
                picker.dismiss();
                app.forkChat(chat);
            }
            else if (i == 4) selectForkPoint(picker, chat);
            else new AlertDialog.Builder(app).setTitle("Delete chat permanently?")
                    .setMessage("This removes the messages and draft for “" + chat.title + "”. This cannot be undone.")
                    .setPositiveButton("Delete", (dialog, w) -> apply(picker, () -> app.sessions.remove(chat)))
                    .setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    private void selectForkPoint(AlertDialog picker, ChatSessions.Chat chat) {
        if (chat.messages.length() == 0) {
            app.toast("This chat has no messages. Use Fork chat to copy it.");
            return;
        }
        String[] messages = new String[chat.messages.length()];
        for (int i = 0; i < messages.length; i++) {
            org.json.JSONObject message = chat.messages.optJSONObject(i);
            String role = message != null && "user".equals(message.optString("role")) ? "You" : "CodeByte";
            String content = message == null ? "" : message.optString("content");
            content = Extensions.clip(content, 240).replace('\n', ' ').replace('\r', ' ').trim();
            messages[i] = (i + 1) + ". " + role + ": " + content;
        }
        new AlertDialog.Builder(app).setTitle("Fork before which message?")
                .setItems(messages, (dialog, index) ->
                        new AlertDialog.Builder(app).setTitle("Fork chat?")
                                .setMessage("The selected message and all later messages stay only in the original chat.")
                                .setPositiveButton("Fork", (confirmation, which) -> {
                                    picker.dismiss();
                                    app.forkChatBefore(chat, index);
                                })
                                .setNegativeButton("Cancel", null).show())
                .setNegativeButton("Cancel", null).show();
    }

    private void apply(AlertDialog picker, MainActivity.ChatChange change) {
        picker.dismiss();
        app.changeChat(change);
    }
}
