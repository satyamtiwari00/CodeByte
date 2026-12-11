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

    @Test public void forkCopiesTranscriptWithoutSharingMessagesOrDraft() throws Exception {
        ChatSessions chats = ChatSessions.migrate("[]");
        ChatSessions.Chat source = chats.active();
        source.title = "Roadmap";
        source.draft = "private unfinished draft";
        source.messages.put(new JSONObject().put("role", "user").put("content", "Original"));
        chats.archive(source, true);
        ChatSessions.Chat fork = chats.fork(source);
        assertNotEquals(source.id, fork.id);
        assertEquals("Fork of Roadmap", fork.title);
        assertFalse(fork.archived);
        assertEquals("", fork.draft);
        assertEquals(source.messages.toString(), fork.messages.toString());
        fork.messages.getJSONObject(0).put("content", "Changed in fork");
        fork.messages.put(new JSONObject().put("role", "assistant").put("content", "Fork reply"));
        ChatSessions reloaded = ChatSessions.read(chats.encode());
        assertEquals(fork.id, reloaded.active().id);
        assertEquals(2, reloaded.active().messages.length());
        ChatSessions.Chat savedSource = reloaded.find(source.id);
        assertTrue(savedSource.archived);
        assertEquals("private unfinished draft", savedSource.draft);
        assertEquals(1, savedSource.messages.length());
        assertEquals("Original", savedSource.messages.getJSONObject(0).getString("content"));
    }

    @Test public void forkBeforeKeepsOnlyEarlierMessages() throws Exception {
        ChatSessions chats = ChatSessions.migrate("[]");
        ChatSessions.Chat source = chats.active();
        for (int i = 0; i < 4; i++) source.messages.put(new JSONObject().put("content", "message " + i));
        ChatSessions.Chat fork = chats.forkBefore(source, 2);
        assertEquals(2, fork.messages.length());
        assertEquals("message 1", fork.messages.getJSONObject(1).getString("content"));
        assertEquals(4, source.messages.length());
        assertEquals(fork.id, ChatSessions.read(chats.encode()).active().id);
        assertEquals(0, chats.forkBefore(source, 0).messages.length());
    }

    @Test public void invalidForkPointLeavesActiveChatUnchanged() throws Exception {
        ChatSessions chats = ChatSessions.migrate("[]");
        ChatSessions.Chat source = chats.active();
        try {
            chats.forkBefore(source, 1);
            fail("Should reject an index past the last message");
        } catch (IllegalArgumentException expected) {
            assertSame(source, chats.active());
            assertEquals(1, chats.chats.size());
        }
    }

    @Test public void chatModelPinsSurviveRestartAndForkButDoNotLeakToNewChats() throws Exception {
        ChatSessions sessions = ChatSessions.migrate("[]");
        ChatSessions.Chat source = sessions.active();
        assertEquals("", source.providerProfileId);
        source.providerProfileId = "provider-a";
        ChatSessions.Chat second = sessions.create();
        assertEquals("", second.providerProfileId);
        second.providerProfileId = "provider-b";
        ChatSessions loaded = ChatSessions.read(sessions.encode());
        assertEquals("provider-b", loaded.active().providerProfileId);
        ChatSessions.Chat fork = loaded.fork(loaded.find(source.id));
        assertEquals("provider-a", fork.providerProfileId);
        fork.providerProfileId = "";
        assertEquals("provider-a", loaded.find(source.id).providerProfileId);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cannotForkAChatFromAnotherProject() throws Exception {
        ChatSessions project = ChatSessions.migrate("[]");
        project.fork(ChatSessions.migrate("[]").active());
    }

    @Test(expected = JSONException.class) public void invalidActiveSessionDoesNotSilentlyResetData() throws Exception {
        ChatSessions.read("{\"version\":1,\"active\":\"missing\",\"chats\":[]}");
    }
}
