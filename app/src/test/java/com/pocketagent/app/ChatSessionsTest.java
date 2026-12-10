package com.pocketagent.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChatSessionsTest {
    @Test public void migratesLegacyHistoryWithoutTruncationAndPreservesDrafts() throws Exception {
        JSONArray legacy = new JSONArray();
        for (int i = 0; i < 80; i++) {
            legacy.put(new JSONObject().put("role", "user").put("content", "legacy " + i));
        }
        ChatSessions chats = ChatSessions.migrate(legacy.toString());
        String original = chats.active().id;
        chats.active().draft = "unfinished original";
        ChatSessions.Chat next = chats.create();
        next.draft = "unfinished new";
        ChatSessions reloaded = ChatSessions.read(chats.encode());
        assertEquals(next.id, reloaded.active().id);
        assertEquals("unfinished new", reloaded.active().draft);
        assertEquals(0, reloaded.active().messages.length());
        ChatSessions.Chat previous = reloaded.find(original);
        reloaded.open(previous);
        assertEquals("unfinished original", reloaded.active().draft);
        assertEquals(legacy.toString(), reloaded.active().messages.toString());
        assertEquals(1, reloaded.search("LEGACY 79", false).size());
    }

    @Test public void archiveRestoreRenameAndDeleteSurviveReload() throws Exception {
        ChatSessions chats = ChatSessions.migrate("[]");
        ChatSessions.Chat first = chats.active();
        first.title = "Roadmap";
        chats.archive(first, true);
        assertNotEquals(first.id, chats.active().id);
        assertEquals(0, chats.search("road", false).size());
        assertEquals(first, chats.search("road", true).get(0));
        ChatSessions reloaded = ChatSessions.read(chats.encode());
        ChatSessions.Chat archived = reloaded.find(first.id);
        reloaded.open(archived);
        assertNotEquals(first.id, reloaded.active().id);
        reloaded.archive(archived, false);
        reloaded.open(archived);
        assertEquals("Roadmap", reloaded.active().title);
        reloaded.remove(archived);
        assertNull(ChatSessions.read(reloaded.encode()).find(first.id));
        reloaded.remove(reloaded.active());
        assertNotNull(reloaded.active());
    }

    @Test(expected = JSONException.class) public void invalidActiveSessionDoesNotSilentlyResetData() throws Exception {
        ChatSessions.read("{\"version\":1,\"active\":\"missing\",\"chats\":[]}");
    }
}
