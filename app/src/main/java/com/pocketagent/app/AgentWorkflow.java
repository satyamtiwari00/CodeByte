package com.pocketagent.app;

import java.io.IOException;
import org.json.JSONObject;

final class AgentWorkflow {
    static final int MAX_WORKERS = 10;
    static final int MAX_TOOL_ROUNDS = 4;
    static final AgentWorkflow STANDARD = new AgentWorkflow("standard", "Standard", 3, 4, "");

    final String id;
    final String name;
    final int workers;
    final int toolRounds;
    final String guidance;

    private AgentWorkflow(String id, String name, int workers, int toolRounds, String guidance) {
        this.id = id;
        this.name = name;
        this.workers = workers;
        this.toolRounds = toolRounds;
        this.guidance = guidance;
    }

    static AgentWorkflow parse(JSONObject source) throws Exception {
        String id = source.getString("id");
        String name = source.getString("name").trim();
        int workers = source.getInt("workers");
        int toolRounds = source.getInt("toolRounds");
        String guidance = source.optString("guidance").trim();
        if (!id.matches("[a-z][a-z0-9-]{0,39}") || name.isEmpty() || name.length() > 64
                || workers < 0 || workers > MAX_WORKERS || toolRounds < 0 || toolRounds > MAX_TOOL_ROUNDS
                || guidance.length() > 3000) throw new IOException("Invalid agent workflow settings");
        return new AgentWorkflow(id, name, workers, toolRounds, guidance);
    }

    JSONObject json() throws Exception {
        return new JSONObject().put("id", id).put("name", name).put("workers", workers)
                .put("toolRounds", toolRounds).put("guidance", guidance);
    }
}
