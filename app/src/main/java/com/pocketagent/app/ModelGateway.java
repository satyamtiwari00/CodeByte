package com.pocketagent.app;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

final class ModelGateway {
    static final String[] FORMATS = {"OpenAI-compatible", "Anthropic Messages", "Gemini generateContent", "Custom JSON API", "OpenAI Responses"};

    static final String[] ADAPTERS = {"openai-chat", "anthropic-messages", "gemini-content", "custom-json", "openai-responses"};

    static boolean supportsStreaming(int format) {
        return format == 0 || format == 1 || format == 4;
    }

    static int adapterIndex(String id) throws IOException {
        for (int index = 0; index < ADAPTERS.length; index++) {
            if (ADAPTERS[index].equals(id)) return index;
        }
        throw new IOException("Unknown provider adapter: " + id);
    }

    static final class Profile {
        final int format;
        final String base;
        final String model;
        final String key;
        final boolean stream;
        final CustomAdapter custom;

        Profile(int format, String base, String model, String key, boolean stream) {
            this(format, base, model, key, stream, null);
        }

        Profile(int format, String base, String model, String key, boolean stream, CustomAdapter custom) {
            this.format = format >= 0 && format < FORMATS.length ? format : 0;
            this.base = base;
            this.model = model;
            this.key = key;
            this.stream = stream && supportsStreaming(this.format);
            this.custom = custom;
        }
    }

    static final class Request {
        final URI endpoint;
        final Map<String, String> headers;
        final JSONObject body;

        Request(URI endpoint, Map<String, String> headers, JSONObject body) {
            this.endpoint = endpoint;
            this.headers = headers;
            this.body = body;
        }
    }

    static String complete(Profile profile, JSONArray messages, ApiTransport.RequestGroup group,
                           IntConsumer progress) throws Exception {
        return complete(profile, messages, group, progress, null);
    }

    static String complete(Profile profile, JSONArray messages, ApiTransport.RequestGroup group,
                           IntConsumer progress, Consumer<String> preview) throws Exception {
        Request request = encode(profile, messages);
        return ApiTransport.request(request.endpoint, "POST", request.headers, request.body.toString(), group,
                (input, type, response) -> {
                    if (!ApiTransport.isEventStream(type)) {
                        JSONObject packet = new JSONObject(ApiTransport.utf8(input, 1_000_000));
                        return profile.format == 3 ? profile.custom.extract(packet) : extract(profile.format, packet);
                    }
                    return readStream(profile.format, input, group, progress, profile.stream ? preview : null);
                });
    }

    static String readStream(int format, InputStream input, ApiTransport.RequestGroup group,
                             IntConsumer progress, Consumer<String> preview) throws Exception {
        if (format == 3) throw new IOException("Custom providers must return JSON");
        StringBuilder result = new StringBuilder();
        long[] lastProgress = {0};
        long[] lastPreview = {0};
        String[] previous = {""};
        ApiTransport.events(input, group, event -> {
            if ("[DONE]".equals(event)) return true;
            JSONObject packet = new JSONObject(event);
            if (!packet.isNull("error") || "error".equals(packet.optString("type"))
                    || "response.failed".equals(packet.optString("type"))) {
                throw new IOException("Model stream returned an error");
            }
            String delta = streamText(format, packet);
            if (delta.isEmpty()) return false;
            result.append(delta);
            long now = System.nanoTime();
            if (lastProgress[0] == 0 || now - lastProgress[0] > 250_000_000L) {
                group.check();
                progress.accept(result.length());
                lastProgress[0] = now;
            }
            // Do not wait out the throttle on a short opening fragment such as "{".
            boolean findingStart = previous[0].isEmpty() && result.length() <= 128;
            if (preview != null && (findingStart || lastPreview[0] == 0
                    || now - lastPreview[0] > 250_000_000L)) {
                group.check();
                String summary = StreamingSummary.preview(result);
                if (!summary.equals(previous[0])) {
                    previous[0] = summary;
                    preview.accept(summary);
                }
                lastPreview[0] = now;
            }
            return false;
        });
        group.check();
        if (result.length() == 0) throw new IOException("Empty model response");
        return result.toString();
    }

    static Request encode(Profile profile, JSONArray messages) throws Exception {
        messages = imageMessages(profile.format, messages);
        String base = ApiTransport.https(profile.base).toString().replaceAll("/+$", "");
        if (profile.model.isEmpty() || profile.model.length() > 200) throw new IOException("Enter a model ID");
        if (profile.format == 3) {
            if (profile.custom == null) throw new IOException("Configure the custom JSON adapter");
            return profile.custom.encode(ApiTransport.https(profile.base), profile.model, profile.key, messages);
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("Accept", profile.stream ? "text/event-stream, application/json" : "application/json");
        JSONObject body = new JSONObject();
        if (profile.format == 0) {
            if (!profile.key.isEmpty()) headers.put("Authorization", "Bearer " + profile.key);
            URI endpoint = URI.create(base + "/chat/completions");
            String tokenLimit = "api.openai.com".equalsIgnoreCase(endpoint.getHost())
                    ? "max_completion_tokens" : "max_tokens";
            return new Request(endpoint, headers, body.put("model", profile.model).put("messages", messages)
                    .put(tokenLimit, 4096).put("stream", profile.stream));
        }

        if (profile.format == 4) {
            if (!profile.key.isEmpty()) headers.put("Authorization", "Bearer " + profile.key);
            return new Request(URI.create(base + "/responses"), headers, body.put("model", profile.model)
                    .put("input", messages).put("max_output_tokens", 4096).put("store", false)
                    .put("stream", profile.stream));
        }

        StringBuilder system = new StringBuilder();
        JSONArray turns = new JSONArray();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.getJSONObject(i);
            String role = message.getString("role");
            String content = message.optString("content", "");
            if ("system".equals(role)) {
                if (system.length() > 0) system.append("\n\n");
                system.append(content);
            } else if (profile.format == 1) {
                turns.put(message);
            } else {
                JSONArray parts = new JSONArray().put(new JSONObject().put("text", content));
                if (message.has("codebyte_gemini_image")) parts.put(new JSONObject().put("inline_data", message.getJSONObject("codebyte_gemini_image")));
                turns.put(new JSONObject().put("role", "assistant".equals(role) ? "model" : "user").put("parts", parts));
            }
        }
        if (profile.format == 1) {
            if (!profile.key.isEmpty()) headers.put("x-api-key", profile.key);
            headers.put("anthropic-version", "2023-06-01");
            if (system.length() > 0) body.put("system", system.toString());
            return new Request(URI.create(base + "/messages"), headers,
                    body.put("model", profile.model).put("messages", turns).put("max_tokens", 4096)
                            .put("stream", profile.stream));
        }
        String model = profile.model.startsWith("models/") ? profile.model.substring(7) : profile.model;
        if (!model.matches("[A-Za-z0-9_.-]+")) throw new IOException("Invalid Gemini model ID");
        if (!profile.key.isEmpty()) headers.put("x-goog-api-key", profile.key);
        if (system.length() > 0) {
            body.put("system_instruction", new JSONObject().put("parts",
                    new JSONArray().put(new JSONObject().put("text", system.toString()))));
        }
        return new Request(URI.create(base + "/models/" + model + ":generateContent"), headers,
                body.put("contents", turns).put("generationConfig", new JSONObject().put("maxOutputTokens", 4096)));
    }

    static JSONArray imageMessages(int format, JSONArray messages) throws Exception {
        JSONArray converted = new JSONArray();
        for (int i=0; i<messages.length(); i++) {
            JSONObject original=messages.getJSONObject(i);
            if (!original.has("codebyte_image")) { converted.put(original); continue; }
            String data=original.getString("codebyte_image"), mime=original.getString("codebyte_mime");
            String text=original.getString("content");
            if (format==0) {
                JSONArray parts=new JSONArray().put(new JSONObject().put("type","text").put("text",text))
                    .put(new JSONObject().put("type","image_url").put("image_url",new JSONObject().put("url","data:"+mime+";base64,"+data)));
                converted.put(new JSONObject().put("role","user").put("content",parts));
            } else if(format==4) {
                JSONArray parts=new JSONArray().put(new JSONObject().put("type","input_text").put("text",text))
                    .put(new JSONObject().put("type","input_image").put("image_url","data:"+mime+";base64,"+data));
                converted.put(new JSONObject().put("role","user").put("content",parts));
            } else if(format==1) {
                JSONArray parts=new JSONArray().put(new JSONObject().put("type","text").put("text",text))
                    .put(new JSONObject().put("type","image").put("source",new JSONObject().put("type","base64").put("media_type",mime).put("data",data)));
                converted.put(new JSONObject().put("role","user").put("content",parts));
            } else if(format==2) {
                converted.put(new JSONObject().put("role","user").put("content",text)
                    .put("codebyte_gemini_image",new JSONObject().put("mime_type",mime).put("data",data)));
            } else throw new IOException("This provider cannot send images");
        }
        return converted;
    }

    static String extract(int format, JSONObject packet) throws Exception {
        String content;
        if (format == 0) {
            content = packet.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    .optString("content", "");
        } else if (format == 1) {
            content = textParts(packet.optJSONArray("content"));
        } else if (format == 4) {
            content = responsesText(packet);
        } else {
            content = geminiText(packet);
        }
        if (content.isEmpty() || content.equals("null")) throw new IOException("Provider returned no text");
        return content;
    }

    static String streamText(int format, JSONObject packet) {
        if (format == 2) return geminiText(packet);
        if (format == 4) return "response.output_text.delta".equals(packet.optString("type"))
                ? text(packet, "delta") : "";
        if (format == 1) return "content_block_delta".equals(packet.optString("type"))
                ? text(packet.optJSONObject("delta"), "text") : "";
        JSONArray choices = packet.optJSONArray("choices");
        JSONObject first = choices == null ? null : choices.optJSONObject(0);
        return first == null ? "" : text(first.optJSONObject("delta"), "content");
    }

    private static String responsesText(JSONObject packet) {
        JSONArray output = packet.optJSONArray("output");
        StringBuilder text = new StringBuilder();
        if (output == null) return "";
        for (int i = 0; i < output.length(); i++) {
            JSONObject item = output.optJSONObject(i);
            if (item == null || !"message".equals(item.optString("type"))) continue;
            JSONArray parts = item.optJSONArray("content");
            if (parts == null) continue;
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.optJSONObject(index);
                if (part != null && "output_text".equals(part.optString("type"))) text.append(text(part, "text"));
            }
        }
        return text.toString();
    }

    private static String geminiText(JSONObject packet) {
        JSONArray candidates = packet.optJSONArray("candidates");
        JSONObject first = candidates == null ? null : candidates.optJSONObject(0);
        JSONObject content = first == null ? null : first.optJSONObject("content");
        return content == null ? "" : textParts(content.optJSONArray("parts"));
    }

    private static String textParts(JSONArray parts) {
        StringBuilder output = new StringBuilder();
        if (parts == null) return "";
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            if (part != null && !part.optBoolean("thought")) output.append(text(part, "text"));
        }
        return output.toString();
    }

    private static String text(JSONObject value, String key) {
        return value == null || value.isNull(key) ? "" : value.optString(key, "");
    }

    private ModelGateway() {}
}
