package com.emsi.backend;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App {
    private static final Instant START_TIME = Instant.now();
    private static final AtomicLong ID_SEQ = new AtomicLong(0);
    private static final Map<Long, TaskItem> TASKS = new ConcurrentHashMap<>();

    public static class TaskItem {
        public final long id;
        public final String title;
        public final String repo;
        public String status;
        public final String createdAt;

        public TaskItem(long id, String title, String repo, String status, String createdAt) {
            this.id = id;
            this.title = title;
            this.repo = repo;
            this.status = status;
            this.createdAt = createdAt;
        }

        public String toJson() {
            return "{\"id\":" + id
                + ",\"title\":\"" + escapeJson(title) + "\""
                + ",\"repo\":\"" + escapeJson(repo) + "\""
                + ",\"status\":\"" + escapeJson(status) + "\""
                + ",\"createdAt\":\"" + escapeJson(createdAt) + "\"}";
        }
    }

    static {
        seedDefaults();
    }

    public static void seedDefaults() {
        TASKS.clear();
        ID_SEQ.set(0);
        addTask("Build Docker image Nginx", "tp-devops-frontend-repo", "DEPLOYED");
        addTask("Build Maven JAR & JRE image", "tp-devops-backend-repo", "DEPLOYED");
        addTask("Orchestrate stack via Compose", "tp-devops-infra-deploy-repo", "IN_PROGRESS");
    }

    public static TaskItem addTask(String title, String repo, String status) {
        long id = ID_SEQ.incrementAndGet();
        TaskItem item = new TaskItem(id, title, repo, status, Instant.now().toString());
        TASKS.put(id, item);
        return item;
    }

    public static TaskItem cycleStatus(long id) {
        TaskItem item = TASKS.get(id);
        if (item == null) return null;
        if ("PENDING".equals(item.status)) item.status = "IN_PROGRESS";
        else if ("IN_PROGRESS".equals(item.status)) item.status = "DEPLOYED";
        else item.status = "PENDING";
        return item;
    }

    public static boolean deleteTask(long id) {
        return TASKS.remove(id) != null;
    }

    public static String listTasksJson() {
        List<TaskItem> list = new ArrayList<>(TASKS.values());
        list.sort((a, b) -> Long.compare(a.id, b.id));
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(list.get(i).toJson());
        }
        sb.append("]");
        return sb.toString();
    }

    public static String getHealthPayload() {
        long uptimeSec = Math.max(0, Instant.now().getEpochSecond() - START_TIME.getEpochSecond());
        return "{\"status\":\"UP\",\"service\":\"backend\",\"uptimeSeconds\":" + uptimeSec + "}";
    }

    public static String getInfoPayload() {
        String dbHost = System.getenv("DB_HOST") != null ? System.getenv("DB_HOST") : "db";
        return "{\"app\":\"emsi-devops-backend\",\"version\":\"2.0.0\",\"dbHost\":\"" + escapeJson(dbHost) + "\",\"taskCount\":" + TASKS.size() + "}";
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static String extractJsonField(String json, String field) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1).trim() : "";
    }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static long parseQueryId(String query) {
        if (query == null) return -1;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=");
            if (kv.length == 2 && "id".equals(kv[0])) {
                try { return Long.parseLong(kv[1]); } catch (NumberFormatException ignored) {}
            }
        }
        return -1;
    }

    private static void sendJson(HttpExchange ex, int status, String body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            return;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/api/health", ex -> sendJson(ex, 200, getHealthPayload()));
        server.createContext("/api/info", ex -> sendJson(ex, 200, getInfoPayload()));
        server.createContext("/api/tasks", ex -> {
            String method = ex.getRequestMethod().toUpperCase();
            if ("OPTIONS".equals(method)) {
                sendJson(ex, 204, "");
                return;
            }
            if ("GET".equals(method)) {
                sendJson(ex, 200, listTasksJson());
                return;
            }
            if ("POST".equals(method)) {
                String body = readBody(ex);
                String title = extractJsonField(body, "title");
                String repo = extractJsonField(body, "repo");
                String status = extractJsonField(body, "status");
                if (title.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"title is required\"}");
                    return;
                }
                if (repo.isEmpty()) repo = "general";
                if (status.isEmpty()) status = "PENDING";
                TaskItem created = addTask(title, repo, status);
                sendJson(ex, 201, created.toJson());
                return;
            }
            if ("PUT".equals(method)) {
                long id = parseQueryId(ex.getRequestURI().getRawQuery());
                TaskItem updated = cycleStatus(id);
                if (updated == null) {
                    sendJson(ex, 404, "{\"error\":\"task not found\"}");
                } else {
                    sendJson(ex, 200, updated.toJson());
                }
                return;
            }
            if ("DELETE".equals(method)) {
                long id = parseQueryId(ex.getRequestURI().getRawQuery());
                if (deleteTask(id)) {
                    sendJson(ex, 200, "{\"deleted\":true,\"id\":" + id + "}");
                } else {
                    sendJson(ex, 404, "{\"error\":\"task not found\"}");
                }
                return;
            }
            sendJson(ex, 405, "{\"error\":\"method not allowed\"}");
        });

        server.setExecutor(null);
        System.out.println("Backend v2.0.0 started on port " + port);
        server.start();
    }
}
