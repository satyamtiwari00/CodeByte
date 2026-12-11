package com.pocketagent.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Local conversation state, independent of the provider context window. */
final class ChatSessions {
    static final class Chat {
        final String id;
        String title;
        boolean archived;
        String draft;
        String providerProfileId = "";
        final JSONArray messages;

        Chat(String id, String title, boolean archived, String draft, JSONArray messages) {
            this.id = id;
            this.title = title;
            this.archived = archived;
            this.draft = draft;
            this.messages = messages;
        }
    }

    final List<Chat> chats = new ArrayList<>();
    private String activeId;

    static ChatSessions migrate(String legacy) throws JSONException {
        ChatSessions result = new ChatSessions();
        JSONArray messages = new JSONArray(legacy);
        Chat first = new Chat(UUID.randomUUID().toString(),
                messages.length() == 0 ? "New chat" : "Previous chat", false, "", messages);
        result.chats.add(first);
        result.activeId = first.id;
        return result;
    }

    static ChatSessions read(String json) throws JSONException {
        JSONObject data = new JSONObject(json);
        if (data.getInt("version") != 1) throw new JSONException("Unknown chat format");
        ChatSessions result = new ChatSessions();
        JSONArray rows = data.getJSONArray("chats");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = row.getString("id");
            if (result.find(id) != null) throw new JSONException("Duplicate chat ID");
            Chat chat = new Chat(id, row.getString("title"), row.getBoolean("archived"),
                    row.getString("draft"), row.getJSONArray("messages"));
            if (!row.isNull("providerProfileId")) chat.providerProfileId = row.getString("providerProfileId");
            result.chats.add(chat);
        }
        result.activeId = data.getString("active");
        if (result.active() == null || result.active().archived) throw new JSONException("Invalid active chat");
        return result;
    }

    String encode() throws JSONException {
        JSONArray rows = new JSONArray();
        for (Chat chat : chats) {
            rows.put(new JSONObject().put("id", chat.id).put("title", chat.title)
                    .put("archived", chat.archived).put("draft", chat.draft).put("messages", chat.messages)
                    .put("providerProfileId", chat.providerProfileId));
        }
        return new JSONObject().put("version", 1).put("active", activeId).put("chats", rows).toString();
    }

    Chat active() { return find(activeId); }

    Chat find(String id) {
        for (Chat chat : chats) if (chat.id.equals(id)) return chat;
        return null;
    }

    Chat create() {
        Chat chat = new Chat(UUID.randomUUID().toString(), "New chat", false, "", new JSONArray());
        chats.add(0, chat);
        activeId = chat.id;
        return chat;
    }

    /** Fork a persisted transcript; unsent drafts and attachments stay with the source. */
    Chat fork(Chat source) throws JSONException {
        return forkBefore(source, source.messages.length());
    }

    Chat forkBefore(Chat source, int messageIndex) throws JSONException {
        if (find(source.id) != source) throw new IllegalArgumentException("Unknown source chat");
        if (messageIndex < 0 || messageIndex > source.messages.length())
            throw new IllegalArgumentException("Invalid fork point");
        JSONArray messages = new JSONArray();
        for (int i = 0; i < messageIndex; i++) messages.put(source.messages.get(i));
        String prefix = "Fork of ";
        int end = Math.min(source.title.length(), 100 - prefix.length());
        if (end > 0 && end < source.title.length()
                && Character.isHighSurrogate(source.title.charAt(end - 1))) end--;
        Chat copy = new Chat(UUID.randomUUID().toString(), prefix + source.title.substring(0, end),
                false, "", new JSONArray(messages.toString()));
        copy.providerProfileId = source.providerProfileId;
        chats.add(0, copy);
        activeId = copy.id;
        return copy;
    }

    void open(Chat chat) {
        if (!chat.archived) activeId = chat.id;
    }

    void archive(Chat chat, boolean archived) {
        chat.archived = archived;
        if (archived) replaceActiveIfNeeded(chat);
    }

    void remove(Chat chat) {
        chats.remove(chat);
        replaceActiveIfNeeded(chat);
    }

    private void replaceActiveIfNeeded(Chat previous) {
        if (!previous.id.equals(activeId)) return;
        for (Chat chat : chats) {
            if (!chat.archived) {
                activeId = chat.id;
                return;
            }
        }
        create();
    }

    List<Chat> search(String query, boolean archived) {
        List<Chat> result = new ArrayList<>();
        String needle = query.trim().toLowerCase(Locale.ROOT);
        for (Chat chat : chats) {
            if (chat.archived != archived) continue;
            if (contains(chat.title, needle)) {
                result.add(chat);
                continue;
            }
            for (int i = 0; i < chat.messages.length(); i++) {
                JSONObject message = chat.messages.optJSONObject(i);
                if (message != null && contains(message.optString("content"), needle)) {
                    result.add(chat);
                    break;
                }
            }
        }
        return result;
    }

    private static boolean contains(String value, String needle) {
        return value.toLowerCase(Locale.ROOT).contains(needle);
    }
}
