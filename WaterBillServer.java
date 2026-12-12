package com.waterbill;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.waterbill.config.DatabaseConfig;
import com.waterbill.dao.DatabaseManager;
import com.waterbill.model.Bill;
import com.waterbill.model.Connection;
import com.waterbill.model.Payment;
import com.waterbill.model.Reading;
import com.waterbill.model.SlabCharge;
import com.waterbill.service.WaterBillService;
import com.waterbill.util.JsonUtil;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Lightweight embedded HTTP server powered by {@link HttpServer}.
 * Serves the REST API (/api/*) and the static frontend (frontend/*).
 */
public class WaterBillServer {

    private final WaterBillService service;
    private final Path frontendDir;

    public WaterBillServer(WaterBillService service, Path frontendDir) {
        this.service = service;
        this.frontendDir = frontendDir;
    }

    public static void main(String[] args) throws IOException {
        int port = DatabaseConfig.getServerPort();
        WaterBillService service = new WaterBillService();

        service.warmUpCaches();
        if (service.isDemoMode()) {
            System.out.println("[DEMO] MySQL unavailable (" + service.getDemoReason() + ").");
            System.out.println("       Running with built-in sample data & warmed HashTable caches.");
        } else {
            System.out.println("[OK] Connected to MySQL (" + DatabaseConfig.getDatabaseName() + ") and warmed HashTable caches.");
        }

        Path frontendDir = Paths.get("frontend").toAbsolutePath().normalize();
        WaterBillServer app = new WaterBillServer(service, frontendDir);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", app::handleApi);
        server.createContext("/", app::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("=================================================================");
        System.out.println("  Water Bill Management System running at http://localhost:" + port);
        System.out.println("  Frontend directory: " + frontendDir);
        System.out.println("=================================================================");
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange.getResponseHeaders());
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorMap("Method not allowed"));
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        if (rawPath == null || rawPath.equals("/")) {
            rawPath = "/index.html";
        }

        String cleanRelative = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        Path target = frontendDir.resolve(cleanRelative).normalize();
        if (!target.startsWith(frontendDir) || !Files.exists(target) || Files.isDirectory(target)) {
            target = frontendDir.resolve("index.html");
        }

        if (!Files.exists(target)) {
            sendText(exchange, 404, "text/plain", "Frontend file not found: " + rawPath);
            return;
        }

        byte[] bytes = Files.readAllBytes(target);
        String contentType = detectContentType(target.getFileName().toString());
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void handleApi(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange.getResponseHeaders());
        String method = exchange.getRequestMethod().toUpperCase();
        if ("OPTIONS".equals(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());

        try {
            if ("GET".equals(method) && "/api/health".equals(path)) {
                handleHealth(exchange);
                return;
            }

            if ("GET".equals(method) && "/api/dashboard".equals(path)) {
                sendJson(exchange, 200, service.getDashboardSummary());
                return;
            }

            if ("GET".equals(method) && "/api/cache/stats".equals(path)) {
                sendJson(exchange, 200, service.getCacheStatsPayload());
                return;
            }

            if ("GET".equals(method) && "/api/cache/lookup".equals(path)) {
                handleCacheLookup(exchange, query);
                return;
            }

            if ("DELETE".equals(method) && "/api/cache/evict".equals(path)) {
                String table = query.getOrDefault("table", "");
                int id = Integer.parseInt(query.getOrDefault("id", "0"));
                service.evictFromCache(table, id);
                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("evicted", true);
                resp.put("table", table);
                resp.put("id", id);
                resp.put("caches", service.getCacheStatsPayload());
                sendJson(exchange, 200, resp);
                return;
            }

            if ("/api/connections".equals(path)) {
                if ("GET".equals(method)) {
                    List<Connection> list = service.getAllConnections();
                    List<Map<String, Object>> dtoList = new ArrayList<>();
                    for (Connection c : list) {
                        dtoList.add(connectionToMap(c));
                    }
                    sendJson(exchange, 200, dtoList);
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, Object> body = readJsonBody(exchange);
                    Connection created = service.registerConnection(
                        JsonUtil.getString(body, "consumerName"),
                        JsonUtil.getString(body, "address"),
                        JsonUtil.getString(body, "connectionType"),
                        JsonUtil.getString(body, "status")
                    );
                    sendJson(exchange, 201, connectionToMap(created));
                    return;
                }
            }

            if (path.startsWith("/api/connections/")) {
                String tail = path.substring("/api/connections/".length());
                if (tail.endsWith("/latest-reading") && "GET".equals(method)) {
                    int id = Integer.parseInt(tail.replace("/latest-reading", ""));
                    int latest = service.getLatestReadingValue(id);
                    Map<String, Object> resp = new LinkedHashMap<>();
                    resp.put("connectionId", id);
                    resp.put("previousReading", latest);
                    sendJson(exchange, 200, resp);
                    return;
                }
                if (tail.endsWith("/status") && ("PATCH".equals(method) || "PUT".equals(method) || "POST".equals(method))) {
                    int id = Integer.parseInt(tail.replace("/status", ""));
                    Map<String, Object> body = readJsonBody(exchange);
                    Connection updated = service.updateConnectionStatus(id, JsonUtil.getString(body, "status"));
                    sendJson(exchange, 200, connectionToMap(updated));
                    return;
                }
                if ("GET".equals(method) && !tail.contains("/")) {
                    int id = Integer.parseInt(tail);
                    WaterBillService.LookupResult<Connection> res = service.lookupConnectionById(id);
                    if (res.getValue() == null) {
                        sendJson(exchange, 404, errorMap("Connection #" + id + " not found"));
                        return;
                    }
                    Map<String, Object> resp = new LinkedHashMap<>();
                    resp.put("connection", connectionToMap(res.getValue()));
                    resp.put("cacheHit", res.isCacheHit());
                    resp.put("bucketIndex", res.getBucketIndex());
                    resp.put("elapsedNanos", res.getElapsedNanos());
                    sendJson(exchange, 200, resp);
                    return;
                }
            }

            if ("/api/readings".equals(path)) {
                if ("GET".equals(method)) {
                    List<Reading> list = service.getAllReadings();
                    List<Map<String, Object>> dtoList = new ArrayList<>();
                    for (Reading r : list) {
                        dtoList.add(readingToMap(r));
                    }
                    sendJson(exchange, 200, dtoList);
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, Object> body = readJsonBody(exchange);
                    int connectionId = JsonUtil.getInt(body, "connectionId");
                    int currentReading = JsonUtil.getInt(body, "currentReading");
                    String dateStr = JsonUtil.getString(body, "readingDate");
                    LocalDate date = (dateStr != null && !dateStr.isBlank()) ? LocalDate.parse(dateStr) : LocalDate.now();

                    WaterBillService.ReadingBillResult result =
                        service.recordReadingAndGenerateBill(connectionId, currentReading, date);

                    Map<String, Object> resp = new LinkedHashMap<>();
                    resp.put("reading", readingToMap(result.getReading()));
                    resp.put("bill", billToMap(result.getBill()));
                    sendJson(exchange, 201, resp);
                    return;
                }
            }

            if ("/api/bills".equals(path) && "GET".equals(method)) {
                String status = query.getOrDefault("status", "ALL");
                List<Bill> bills = service.getAllBills(status);
                List<Map<String, Object>> dtoList = new ArrayList<>();
                for (Bill b : bills) {
                    dtoList.add(billToMap(b));
                }
                sendJson(exchange, 200, dtoList);
                return;
            }

            if (path.startsWith("/api/bills/") && "GET".equals(method)) {
                int id = Integer.parseInt(path.substring("/api/bills/".length()));
                WaterBillService.LookupResult<Bill> res = service.lookupBillById(id);
                if (res.getValue() == null) {
                    sendJson(exchange, 404, errorMap("Bill #" + id + " not found"));
                    return;
                }
                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("bill", billToMap(res.getValue()));
                resp.put("cacheHit", res.isCacheHit());
                resp.put("bucketIndex", res.getBucketIndex());
                resp.put("elapsedNanos", res.getElapsedNanos());
                sendJson(exchange, 200, resp);
                return;
            }

            if ("/api/payments".equals(path)) {
                if ("GET".equals(method)) {
                    List<Payment> payments = service.getAllPayments();
                    List<Map<String, Object>> dtoList = new ArrayList<>();
                    for (Payment p : payments) {
                        dtoList.add(paymentToMap(p));
                    }
                    sendJson(exchange, 200, dtoList);
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, Object> body = readJsonBody(exchange);
                    int billId = JsonUtil.getInt(body, "billId");
                    double amountPaid = JsonUtil.getDouble(body, "amountPaid");
                    String mode = JsonUtil.getString(body, "paymentMode");
                    String dateStr = JsonUtil.getString(body, "paymentDate");
                    LocalDate date = (dateStr != null && !dateStr.isBlank()) ? LocalDate.parse(dateStr) : LocalDate.now();

                    Payment payment = service.processPayment(billId, amountPaid, date, mode);
                    sendJson(exchange, 201, paymentToMap(payment));
                    return;
                }
            }

            sendJson(exchange, 404, errorMap("Endpoint not found: " + method + " " + path));
        } catch (IllegalArgumentException | IllegalStateException e) {
            sendJson(exchange, 400, errorMap(e.getMessage()));
        } catch (SQLException e) {
            sendJson(exchange, 500, errorMap("Database error: " + e.getMessage()));
        } catch (Exception e) {
            sendJson(exchange, 500, errorMap("Server error: " + e.getMessage()));
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("database", DatabaseConfig.getDatabaseName());
        resp.put("host", DatabaseConfig.getHost() + ":" + DatabaseConfig.getPort());
        resp.put("demoMode", service.isDemoMode());
        try (java.sql.Connection db = DatabaseManager.getConnection()) {
            boolean valid = db != null && db.isValid(2);
            resp.put("connected", valid);
            resp.put("status", valid ? "UP" : (service.isDemoMode() ? "DEMO" : "DOWN"));
            sendJson(exchange, 200, resp);
        } catch (SQLException e) {
            resp.put("connected", false);
            resp.put("status", service.isDemoMode() ? "DEMO" : "DOWN");
            resp.put("error", e.getMessage());
            sendJson(exchange, 200, resp);
        }
    }

    private void handleCacheLookup(HttpExchange exchange, Map<String, String> query) throws IOException, SQLException {
        String table = query.getOrDefault("table", "connections");
        int id = Integer.parseInt(query.getOrDefault("id", "0"));
        if (id <= 0) {
            throw new IllegalArgumentException("Please provide a positive numeric id");
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("table", table);
        resp.put("id", id);

        if ("connections".equalsIgnoreCase(table)) {
            WaterBillService.LookupResult<Connection> res = service.lookupConnectionById(id);
            resp.put("found", res.getValue() != null);
            resp.put("cacheHit", res.isCacheHit());
            resp.put("bucketIndex", res.getBucketIndex());
            resp.put("elapsedNanos", res.getElapsedNanos());
            resp.put("record", res.getValue() != null ? connectionToMap(res.getValue()) : null);
        } else if ("bills".equalsIgnoreCase(table)) {
            WaterBillService.LookupResult<Bill> res = service.lookupBillById(id);
            resp.put("found", res.getValue() != null);
            resp.put("cacheHit", res.isCacheHit());
            resp.put("bucketIndex", res.getBucketIndex());
            resp.put("elapsedNanos", res.getElapsedNanos());
            resp.put("record", res.getValue() != null ? billToMap(res.getValue()) : null);
        } else {
            throw new IllegalArgumentException("table must be 'connections' or 'bills'");
        }
        resp.put("caches", service.getCacheStatsPayload());
        sendJson(exchange, 200, resp);
    }

    private Map<String, Object> connectionToMap(Connection c) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("connectionId", c.getConnectionId());
        map.put("consumerName", c.getConsumerName());
        map.put("address", c.getAddress());
        map.put("connectionType", c.getConnectionType());
        map.put("status", c.getStatus());
        map.put("fixedCharge", c.getFixedCharge());
        map.put("tariffDescription", c.getTariffDescription());
        return map;
    }

    private Map<String, Object> readingToMap(Reading r) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("readingId", r.getReadingId());
        map.put("connectionId", r.getConnectionId());
        map.put("consumerName", r.getConsumerName());
        map.put("connectionType", r.getConnectionType());
        map.put("previousReading", r.getPreviousReading());
        map.put("currentReading", r.getCurrentReading());
        map.put("unitsConsumed", r.getUnitsConsumed());
        map.put("readingDate", r.getReadingDate().toString());
        return map;
    }

    private Map<String, Object> billToMap(Bill b) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("billId", b.getBillId());
        map.put("connectionId", b.getConnectionId());
        map.put("readingId", b.getReadingId());
        map.put("consumerName", b.getConsumerName());
        map.put("connectionType", b.getConnectionType());
        map.put("unitsConsumed", b.getUnitsConsumed());
        map.put("amount", b.getAmount());
        map.put("dueDate", b.getDueDate().toString());
        map.put("status", b.getStatus());

        List<Map<String, Object>> slabs = new ArrayList<>();
        for (SlabCharge s : b.getSlabBreakdown()) {
            Map<String, Object> sMap = new LinkedHashMap<>();
            sMap.put("label", s.getLabel());
            sMap.put("units", s.getUnits());
            sMap.put("ratePerUnit", s.getRatePerUnit());
            sMap.put("charge", s.getCharge());
            sMap.put("fixedCharge", s.isFixedCharge());
            slabs.add(sMap);
        }
        map.put("slabBreakdown", slabs);
        return map;
    }

    private Map<String, Object> paymentToMap(Payment p) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("paymentId", p.getPaymentId());
        map.put("billId", p.getBillId());
        map.put("connectionId", p.getConnectionId());
        map.put("consumerName", p.getConsumerName());
        map.put("amountPaid", p.getAmountPaid());
        map.put("paymentDate", p.getPaymentDate().toString());
        map.put("paymentMode", p.getPaymentMode());
        return map;
    }

    private Map<String, Object> readJsonBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseObject(raw);
        }
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return map;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private Map<String, Object> errorMap(String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("error", message != null ? message : "Unknown error");
        return map;
    }

    private void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        String json = JsonUtil.stringify(payload);
        sendText(exchange, statusCode, "application/json; charset=utf-8", json);
    }

    private void sendText(HttpExchange exchange, int statusCode, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private String detectContentType(String filename) {
        if (filename.endsWith(".html")) return "text/html; charset=utf-8";
        if (filename.endsWith(".css")) return "text/css; charset=utf-8";
        if (filename.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (filename.endsWith(".json")) return "application/json; charset=utf-8";
        if (filename.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }
}
