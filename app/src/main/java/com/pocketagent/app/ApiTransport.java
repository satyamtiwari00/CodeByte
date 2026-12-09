package com.pocketagent.app;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class ApiTransport {
    interface Reader<T> {
        T read(InputStream body, String contentType, HttpURLConnection response) throws Exception;
    }

    interface EventReader {
        boolean read(String event) throws Exception;
    }

    static final class RequestGroup {
        private final Set<HttpURLConnection> active = new HashSet<>();
        private boolean stopped;

        synchronized void attach(HttpURLConnection connection) throws IOException {
            check();
            active.add(connection);
        }

        synchronized void detach(HttpURLConnection connection) {
            active.remove(connection);
        }

        synchronized void check() throws IOException {
            if (stopped || Thread.currentThread().isInterrupted()) throw new IOException("Request stopped");
        }

        void cancel() {
            HttpURLConnection[] connections;
            synchronized (this) {
                stopped = true;
                connections = active.toArray(new HttpURLConnection[0]);
            }
            for (HttpURLConnection connection : connections) connection.disconnect();
        }
    }

    static URI https(String value) throws IOException {
        return https(value, false);
    }

    static URI https(String value, boolean allowQuery) throws IOException {
        try {
            URI uri = URI.create(value.trim());
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getFragment() == null && (allowQuery || uri.getRawQuery() == null)) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {}
        throw new IOException("Enter a complete HTTPS URL without credentials, a query or a fragment");
    }

    static <T> T request(URI uri, String method, Map<String, String> headers, String body,
                         RequestGroup group, Reader<T> reader) throws Exception {
        https(uri.toString(), true);
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        try {
            group.attach(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(75_000);
            connection.setRequestMethod(method);
            for (Map.Entry<String, String> header : headers.entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new HttpError(status);
            try (InputStream input = connection.getInputStream()) {
                return reader.read(input, connection.getContentType(), connection);
            }
        } finally {
            group.detach(connection);
            connection.disconnect();
        }
    }

    static final class HttpError extends IOException {
        final int status;

        HttpError(int status) {
            super("Endpoint returned HTTP " + status);
            this.status = status;
        }
    }

    static String utf8(InputStream input, int maximum) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maximum) throw new IOException("Response exceeds the size limit");
            output.write(buffer, 0, count);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }

    static boolean isEventStream(String contentType) {
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("text/event-stream");
    }

    static void events(InputStream input, RequestGroup group, EventReader eventReader) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        eventLines(reader, group, eventReader);
    }

    private static void eventLines(BufferedReader reader, RequestGroup group, EventReader eventReader)
            throws Exception {
        StringBuilder data = new StringBuilder();
        StringBuilder line = new StringBuilder();
        int total = 0;
        long deadline = System.nanoTime() + 120_000_000_000L;
        boolean carriageReturn = false;
        int current;
        while ((current = reader.read()) != -1) {
            group.check();
            if (++total > 1_000_000 || System.nanoTime() > deadline) {
                throw new IOException("Stream exceeds the length or time limit");
            }
            if (current == '\n' && carriageReturn) {
                carriageReturn = false;
                continue;
            }
            carriageReturn = current == '\r';
            if (current != '\n' && current != '\r') {
                line.append((char) current);
                continue;
            }
            if (line.length() == 0 && data.length() > 0) {
                if (eventReader.read(data.substring(0, data.length() - 1))) return;
                data.setLength(0);
            } else if (line.indexOf("data:") == 0 || line.toString().equals("data")) {
                int start = Math.min(5, line.length());
                if (start < line.length() && line.charAt(start) == ' ') start++;
                data.append(line, start, line.length()).append('\n');
            }
            line.setLength(0);
        }
        if (data.length() > 0) eventReader.read(data.substring(0, data.length() - 1));
    }

    private ApiTransport() {}
}
