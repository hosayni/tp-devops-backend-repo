package com.emsi.backend;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class App {
    public static String getHealthPayload() {
        return "{\"status\":\"UP\",\"service\":\"backend\"}";
    }

    public static String getInfoPayload() {
        String dbHost = System.getenv("DB_HOST") != null ? System.getenv("DB_HOST") : "db";
        return "{\"app\":\"emsi-devops-backend\",\"version\":\"1.0.0\",\"dbHost\":\"" + dbHost + "\"}";
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/health", ex -> sendJson(ex, 200, getHealthPayload()));
        server.createContext("/api/info", ex -> sendJson(ex, 200, getInfoPayload()));
        server.setExecutor(null);
        System.out.println("Backend server started on port " + port);
        server.start();
    }
}
