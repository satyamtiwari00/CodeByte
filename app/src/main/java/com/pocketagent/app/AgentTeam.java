package com.pocketagent.app;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

final class AgentTeam {
    interface Worker {
        String complete(String instructions) throws Exception;
    }

    interface Progress {
        void update(int done, int total, String role, boolean succeeded);
    }

    static JSONArray defaultRoles() throws Exception {
        return new JSONArray()
                .put(role("Planner", "Outline the smallest workable implementation and locate relevant code."))
                .put(role("Reviewer", "Identify likely regressions, edge cases, and concrete verification steps."))
                .put(role("Maintainer", "Check backward compatibility and how best to reuse the existing design."))
                .put(role("Test designer", "Suggest regression tests and concrete acceptance criteria."))
                .put(role("Mobile reviewer", "Check narrow screens, keyboard handling, and interrupted sessions."))
                .put(role("Accessibility reviewer", "Review touch targets, contrast, focus, and screen reader behavior."))
                .put(role("Performance reviewer", "Identify unnecessary work and suggest practical measurements."))
                .put(role("Data reviewer", "Check input validation, migration, and consistency when writes fail."))
                .put(role("Release reviewer", "Check deployment, configuration, and verification requirements."))
                .put(role("Documentation reviewer", "Check how a user discovers and completes the requested workflow."));
    }

    static JSONArray select(JSONArray configured, int count) throws Exception {
        JSONArray roles = new JSONArray();
        java.util.Set<String> names = new java.util.HashSet<>();
        JSONArray defaults = defaultRoles();
        for (JSONArray candidates : new JSONArray[]{configured, defaults}) {
            for (int i = 0; i < candidates.length() && roles.length() < count; i++) {
                JSONObject role = candidates.getJSONObject(i);
                if (names.add(role.getString("name").toLowerCase(java.util.Locale.ROOT))) roles.put(role);
            }
        }
        return roles;
    }

    private static JSONObject role(String label, String instructions) throws Exception {
        return new JSONObject().put("name", label).put("instructions", instructions);
    }

    static JSONArray run(JSONArray roles, Worker worker, Progress progress, ApiTransport.RequestGroup group)
            throws Exception {
        if (roles.length() < 1 || roles.length() > AgentWorkflow.MAX_WORKERS) throw new IllegalArgumentException("Select 1–10 agents");
        ExecutorService pool = Executors.newFixedThreadPool(roles.length());
        ExecutorCompletionService<Result> completed = new ExecutorCompletionService<>(pool);
        List<Result> ordered = new ArrayList<>();
        try {
            for (int i = 0; i < roles.length(); i++) {
                JSONObject role = roles.getJSONObject(i);
                int index = i;
                String label = role.getString("name");
                String instructions = role.getString("instructions");
                ordered.add(null);
                completed.submit(() -> {
                    group.check();
                    try {
                        return new Result(index, label, Extensions.clip(worker.complete(instructions), 2400), true);
                    } catch (Exception error) {
                        group.check();
                        return new Result(index, label, "Worker could not complete this task.", false);
                    }
                });
            }
            for (int i = 0; i < roles.length(); i++) {
                Result result = completed.take().get();
                group.check();
                ordered.set(result.index, result);
                progress.update(i + 1, roles.length(), result.name, result.succeeded);
            }
        } catch (ExecutionException error) {
            group.check();
            throw error;
        } finally {
            pool.shutdownNow();
        }
        JSONArray notes = new JSONArray();
        for (Result result : ordered) {
            notes.put(new JSONObject().put("agent", result.name).put("succeeded", result.succeeded)
                    .put("notes", result.notes));
        }
        return notes;
    }

    private static final class Result {
        final int index;
        final String name;
        final String notes;
        final boolean succeeded;

        Result(int index, String name, String notes, boolean succeeded) {
            this.index = index;
            this.name = name;
            this.notes = notes;
            this.succeeded = succeeded;
        }
    }

    private AgentTeam() {}
}
