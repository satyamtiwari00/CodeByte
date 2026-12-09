package com.pocketagent.app;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Discovery for providers exposing the OpenAI-compatible models endpoint. */
final class ModelCatalog {
    static List<String> parse(String json) throws Exception {
        JSONArray data = new JSONObject(json).optJSONArray("data");
        if (data == null) throw new java.io.IOException("Provider did not return a model list");
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < data.length() && ids.size() < 3000; i++) {
            JSONObject model = data.optJSONObject(i);
            if (model == null) continue;
            String id = model.optString("id", "").trim();
            if (!id.isEmpty() && id.length() <= 256 && !id.contains("\n") && !id.contains("\r")) ids.add(id);
        }
        ArrayList<String> result = new ArrayList<>(ids);
        Collections.sort(result, String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    static List<String> fetch(String base, String key, ApiTransport.RequestGroup group) throws Exception {
        URI clean = ApiTransport.https(base);
        String normalized = clean.toString().replaceAll("/+$", "");
        if (key.length() > 4096 || key.contains("\n") || key.contains("\r"))
            throw new java.io.IOException("Invalid API key");
        Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Accept", "application/json");
        if (!key.isEmpty()) headers.put("Authorization", "Bearer " + key);
        return ApiTransport.request(ApiTransport.https(normalized + "/models"), "GET", headers, null, group,
                (body, type, response) -> parse(ApiTransport.utf8(body, 4_000_000)));
    }

    private ModelCatalog() {}
}
