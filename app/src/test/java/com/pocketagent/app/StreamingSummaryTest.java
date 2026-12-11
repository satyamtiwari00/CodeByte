package com.pocketagent.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class StreamingSummaryTest {
    @Test public void decodesPartialStringAndHidesLaterFields() {
        assertEquals("Hello", StreamingSummary.preview("{\"summary\":\"Hello"));
        assertEquals("A", StreamingSummary.preview("{\"summary\":\"A\\uD83"));
        assertEquals("A", StreamingSummary.preview("{\"summary\":\"A\\uD83D"));
        assertEquals("A🚀\n\"B\"", StreamingSummary.preview(
                "{\"summary\":\"A\\uD83D\\uDE80\\n\\\"B\\\"\",\"edits\":[{\"content\":\"private\"}]}"));
        assertEquals("line", StreamingSummary.preview("```json\n{ \"summary\" : \"line"));
    }

    @Test public void ignoresToolAndOtherFieldsEvenWhenTheyContainSummary() {
        assertEquals("", StreamingSummary.preview(
                "{\"tool\":{\"summary\":\"not the response\",\"arguments\":{\"token\":\"hidden\"}}}"));
        assertEquals("", StreamingSummary.preview("{\"edits\":[{\"content\":\"hidden\"}],\"summary\":\"wait\"}"));
        assertEquals("", StreamingSummary.preview("{\"summary\": {\"secret\":\"hidden\"}}"));
        assertEquals("", StreamingSummary.preview("{\"summary\":\"invalid\\q"));
        assertEquals("", StreamingSummary.preview("Plain text is displayed only after the response completes."));
    }

    @Test public void previewIsBounded() {
        String preview = StreamingSummary.preview("{\"summary\":\"" + "x".repeat(5_000));
        assertEquals(4_001, preview.length());
        assertTrue(preview.endsWith("…"));
    }

    @Test public void transportEmitsSummaryAndReturnsCompleteStructuredReply() throws Exception {
        String prefix = "{\"summary\":\"First part";
        String suffix = " and done\",\"edits\":[{\"content\":\"never streamed\"}]}";
        List<String> preview = new ArrayList<>();
        String full = ModelGateway.readStream(0, bytes(packet("{") + packet(prefix.substring(1)) + packet(suffix) + "data: [DONE]\n\n"),
                new ApiTransport.RequestGroup(), count -> {}, preview::add);
        assertFalse(preview.isEmpty());
        assertEquals("First part", preview.get(0));
        for (String item : preview) assertFalse(item.contains("never streamed"));
        assertEquals(prefix + suffix, full);
    }

    @Test public void otherSupportedStreamingFormatsEmitOnlyVisibleSummary() throws Exception {
        String first = "{\"summary\":\"First";
        String rest = " and done\"}";
        JSONObject[] initial = {
            new JSONObject().put("type", "content_block_delta")
                    .put("delta", new JSONObject().put("text", first)),
            new JSONObject().put("type", "response.output_text.delta").put("delta", first)
        };
        JSONObject[] tail = {
            new JSONObject().put("type", "content_block_delta")
                    .put("delta", new JSONObject().put("text", rest)),
            new JSONObject().put("type", "response.output_text.delta").put("delta", rest)
        };
        int[] formats = {1, 4};
        for (int i = 0; i < formats.length; i++) {
            List<String> previews = new ArrayList<>();
            String actual = ModelGateway.readStream(formats[i],
                    bytes("data: " + initial[i] + "\n\ndata: " + tail[i] + "\n\n"),
                    new ApiTransport.RequestGroup(), count -> {}, previews::add);
            assertEquals(first + rest, actual);
            assertFalse(previews.isEmpty());
            assertEquals("First", previews.get(0));
        }
    }

    @Test public void transportToolResponseDoesNotEmitPreview() throws Exception {
        String tool = "{\"tool\":{\"name\":\"list_files\",\"argument\":\"\"}}";
        String full = ModelGateway.readStream(0, bytes(packet(tool) + "data: [DONE]\n\n"),
                new ApiTransport.RequestGroup(), count -> {}, partial -> fail("Tool must not stream"));
        assertEquals(tool, full);
    }

    @Test public void transportCancellationDoesNotReturnAFinalReply() throws Exception {
        ApiTransport.RequestGroup group = new ApiTransport.RequestGroup();
        List<String> previews = new ArrayList<>();
        assertThrows(IOException.class, () -> ModelGateway.readStream(0,
                bytes(packet("{\"summary\":\"Started") + packet(" ended\"}")), group,
                count -> {}, partial -> { previews.add(partial); group.cancel(); }));
        assertEquals(List.of("Started"), previews);
    }

    @Test public void providerFailureDoesNotReturnAFinalReply() throws Exception {
        List<String> previews = new ArrayList<>();
        assertThrows(IOException.class, () -> ModelGateway.readStream(0,
                bytes(packet("{\"summary\":\"Started") + "data: {\"error\":\"provider detail\"}\n\n"),
                new ApiTransport.RequestGroup(), count -> {}, previews::add));
        assertEquals(List.of("Started"), previews);
    }

    private static String packet(String delta) throws Exception {
        return "data: " + new JSONObject().put("choices", new JSONArray().put(new JSONObject()
                .put("delta", new JSONObject().put("content", delta)))) + "\n\n";
    }

    private static ByteArrayInputStream bytes(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
