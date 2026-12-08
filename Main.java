import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public class Main {
    private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
    private static final String DATA_FILE = "medicines.txt";
    private static final String USERS_FILE = "users.txt";

    private static final Map<String, String> USERS = new ConcurrentHashMap<>();
    private static final Map<String, String> activeSessions = new ConcurrentHashMap<>();

    private static MedicineService medicineService;
    private static AlertService alertService;

    public static void main(String[] args) throws IOException {
        loadUsers();
        medicineService = new MedicineService(DATA_FILE);
        alertService = new AlertService();

        alertService.startBackgroundMonitor(medicineService, 60_000,
                summary -> System.out.println("[TIMER MONITOR] " + summary));

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
        server.setExecutor(Executors.newCachedThreadPool());

        server.createContext("/", Main::handleIndex);
        server.createContext("/manifest.json", Main::handleManifest);
        server.createContext("/sw.js", Main::handleServiceWorker);
        server.createContext("/icon-192.png", ex -> sendPng(ex, 192));
        server.createContext("/icon-512.png", ex -> sendPng(ex, 512));
        server.createContext("/api/login", Main::handleLogin);
        server.createContext("/api/register", Main::handleRegister);
        server.createContext("/api/logout", Main::handleLogout);
        server.createContext("/api/me", Main::handleMe);
        server.createContext("/api/medicines", Main::handleMedicines);
        server.createContext("/api/medicines/update", Main::handleUpdateMedicine);
        server.createContext("/api/medicines/delete", Main::handleDeleteMedicine);
        server.createContext("/api/alerts", Main::handleAlerts);
        server.start();

        System.out.println("====================================================");
        System.out.println("  MEDICINE EXPIRY ALERT MOBILE & WEB APP STARTED!   ");
        System.out.println("====================================================");
        System.out.println("Open on THIS Laptop : http://localhost:" + PORT);
        printPhoneUrls();
        System.out.println("====================================================");
    }

    private static synchronized void loadUsers() {
        Path path = Path.of(USERS_FILE);
        if (Files.exists(path)) {
            try {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    String[] parts = line.split("\\|", 2);
                    if (parts.length == 2 && !parts[0].isBlank())
                        USERS.put(parts[0], parts[1]);
                }
            } catch (IOException ignored) {
            }
        }
    }

    private static synchronized void saveUsers() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : USERS.entrySet())
            sb.append(entry.getKey()).append("|").append(entry.getValue()).append("\n");
        try {
            Files.writeString(Path.of(USERS_FILE), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static void printPhoneUrls() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual())
                    continue;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress())
                        System.out.println("Open on YOUR PHONE  : http://" + addr.getHostAddress() + ":" + PORT);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void handleIndex(HttpExchange ex) throws IOException {
        Path p = Path.of("index.html");
        if (!Files.exists(p)) {
            sendResponse(ex, 404, "text/plain; charset=UTF-8", "index.html not found.");
            return;
        }
        sendResponse(ex, 200, "text/html; charset=UTF-8", Files.readString(p, StandardCharsets.UTF_8));
    }

    private static void handleManifest(HttpExchange ex) throws IOException {
        String manifest = "{"
                + "\"name\":\"Medicine Expiry Alert\","
                + "\"short_name\":\"MedAlert\","
                + "\"start_url\":\"/\","
                + "\"display\":\"standalone\","
                + "\"background_color\":\"#f1f5f9\","
                + "\"theme_color\":\"#1e3a8a\","
                + "\"icons\":["
                + "{\"src\":\"/icon-192.png\",\"sizes\":\"192x192\",\"type\":\"image/png\"},"
                + "{\"src\":\"/icon-512.png\",\"sizes\":\"512x512\",\"type\":\"image/png\"}"
                + "]}";
        sendResponse(ex, 200, "application/manifest+json; charset=UTF-8", manifest);
    }

    private static void handleServiceWorker(HttpExchange ex) throws IOException {
        String sw = "self.addEventListener('install', e => self.skipWaiting());"
                + "self.addEventListener('activate', e => self.clients.claim());"
                + "self.addEventListener('fetch', e => {});";
        sendResponse(ex, 200, "application/javascript; charset=UTF-8", sw);
    }

    private static void sendPng(HttpExchange ex, int size) throws IOException {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(30, 58, 138));
        g.fillRoundRect(0, 0, size, size, size / 4, size / 4);
        g.setColor(Color.WHITE);
        int armW = size / 5;
        int armL = (int) (size * 0.56);
        int cx = size / 2, cy = size / 2;
        g.fillRoundRect(cx - armW / 2, cy - armL / 2, armW, armL, armW / 3, armW / 3);
        g.fillRoundRect(cx - armL / 2, cy - armW / 2, armL, armW, armW / 3, armW / 3);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        byte[] bytes = baos.toByteArray();
        ex.getResponseHeaders().set("Content-Type", "image/png");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void handleLogin(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        if (USERS.isEmpty()) {
            sendJson(ex, 401, "{\"error\":\"No account registered yet. Please create an account first.\"}");
            return;
        }
        Map<String, String> form = parseFormBody(ex);
        String user = form.getOrDefault("username", "").trim();
        String pass = form.getOrDefault("password", "").trim();
        if (USERS.containsKey(user) && USERS.get(user).equals(pass)) {
            String token = UUID.randomUUID().toString();
            activeSessions.put(token, user);
            sendJson(ex, 200, "{\"token\":\"" + token + "\",\"username\":\"" + escapeJson(user) + "\"}");
        } else {
            sendJson(ex, 401, "{\"error\":\"Invalid username or password\"}");
        }
    }

    private static void handleRegister(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        Map<String, String> form = parseFormBody(ex);
        String user = form.getOrDefault("username", "").trim();
        String pass = form.getOrDefault("password", "").trim();
        if (user.length() < 3 || user.contains("|")) {
            sendJson(ex, 400, "{\"error\":\"Username must be at least 3 characters.\"}");
            return;
        }
        if (pass.length() < 4 || pass.contains("|")) {
            sendJson(ex, 400, "{\"error\":\"Password must be at least 4 characters.\"}");
            return;
        }
        synchronized (USERS) {
            if (USERS.containsKey(user)) {
                sendJson(ex, 400, "{\"error\":\"Username '" + escapeJson(user) + "' already exists.\"}");
                return;
            }
            USERS.put(user, pass);
            saveUsers();
        }
        String token = UUID.randomUUID().toString();
        activeSessions.put(token, user);
        sendJson(ex, 200, "{\"token\":\"" + token + "\",\"username\":\"" + escapeJson(user) + "\"}");
    }

    private static void handleLogout(HttpExchange ex) throws IOException {
        String token = extractToken(ex);
        if (token != null)
            activeSessions.remove(token);
        sendJson(ex, 200, "{\"message\":\"Logged out\"}");
    }

    private static void handleMe(HttpExchange ex) throws IOException {
        String user = authenticate(ex);
        if (user == null) {
            sendJson(ex, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }
        sendJson(ex, 200, "{\"username\":\"" + escapeJson(user) + "\"}");
    }

    private static void handleMedicines(HttpExchange ex) throws IOException {
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }
        String method = ex.getRequestMethod().toUpperCase();
        if ("GET".equals(method)) {
            String q = getQueryParam(ex.getRequestURI().getRawQuery(), "q");
            List<Medicine> list = (q == null || q.isBlank()) ? medicineService.getAllMedicines()
                    : medicineService.searchMedicines(q);
            List<Medicine> all = medicineService.getAllMedicines();

            StringBuilder json = new StringBuilder();
            json.append("{\"summary\":{\"total\":").append(all.size())
                    .append(",\"expired\":").append(alertService.countByStatus(all, AlertService.AlertStatus.EXPIRED))
                    .append(",\"nearExpiry\":")
                    .append(alertService.countByStatus(all, AlertService.AlertStatus.NEAR_EXPIRY))
                    .append(",\"safe\":").append(alertService.countByStatus(all, AlertService.AlertStatus.SAFE))
                    .append("},\"medicines\":[");

            LocalDate today = LocalDate.now();
            for (int i = 0; i < list.size(); i++) {
                Medicine m = list.get(i);
                if (i > 0)
                    json.append(",");
                json.append("{\"name\":\"").append(escapeJson(m.getName()))
                        .append("\",\"batchNo\":\"").append(escapeJson(m.getBatchNo()))
                        .append("\",\"quantity\":").append(m.getQuantity())
                        .append(",\"mfgDate\":\"").append(m.getManufactureDate().format(Medicine.DATE_FORMAT))
                        .append("\",\"expDate\":\"").append(m.getExpiryDate().format(Medicine.DATE_FORMAT))
                        .append("\",\"purpose\":\"").append(escapeJson(m.getPurpose()))
                        .append("\",\"status\":\"").append(alertService.evaluateStatus(m).name())
                        .append("\",\"statusMessage\":\"").append(escapeJson(alertService.getDetailedStatusMessage(m)))
                        .append("\",\"days\":").append(ChronoUnit.DAYS.between(today, m.getExpiryDate())).append("}");
            }
            json.append("]}");
            sendJson(ex, 200, json.toString());
        } else if ("POST".equals(method)) {
            try {
                Map<String, String> form = parseFormBody(ex);
                medicineService.addMedicine(new Medicine(
                        form.getOrDefault("name", ""),
                        form.getOrDefault("batchNo", ""),
                        Integer.parseInt(form.getOrDefault("quantity", "").trim()),
                        LocalDate.parse(form.getOrDefault("mfgDate", "").trim(), Medicine.DATE_FORMAT),
                        LocalDate.parse(form.getOrDefault("expDate", "").trim(), Medicine.DATE_FORMAT),
                        form.getOrDefault("purpose", "")));
                sendJson(ex, 200, "{\"message\":\"Medicine added!\"}");
            } catch (NumberFormatException e) {
                sendJson(ex, 400, "{\"error\":\"Quantity must be a valid number.\"}");
            } catch (DateTimeParseException e) {
                sendJson(ex, 400, "{\"error\":\"Dates must be in yyyy-MM-dd format.\"}");
            } catch (IllegalArgumentException e) {
                sendJson(ex, 400, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        } else {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
        }
    }

    private static void handleUpdateMedicine(HttpExchange ex) throws IOException {
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try {
            Map<String, String> form = parseFormBody(ex);
            medicineService.updateMedicine(
                    form.getOrDefault("batchNo", ""),
                    form.getOrDefault("name", ""),
                    Integer.parseInt(form.getOrDefault("quantity", "").trim()),
                    LocalDate.parse(form.getOrDefault("mfgDate", "").trim(), Medicine.DATE_FORMAT),
                    LocalDate.parse(form.getOrDefault("expDate", "").trim(), Medicine.DATE_FORMAT),
                    form.getOrDefault("purpose", ""));
            sendJson(ex, 200, "{\"message\":\"Medicine updated!\"}");
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Quantity must be a valid number.\"}");
        } catch (DateTimeParseException e) {
            sendJson(ex, 400, "{\"error\":\"Dates must be in yyyy-MM-dd format.\"}");
        } catch (IllegalArgumentException e) {
            sendJson(ex, 400, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private static void handleDeleteMedicine(HttpExchange ex) throws IOException {
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        Map<String, String> form = parseFormBody(ex);
        if (medicineService.deleteMedicine(form.getOrDefault("batchNo", "")))
            sendJson(ex, 200, "{\"message\":\"Medicine deleted.\"}");
        else
            sendJson(ex, 404, "{\"error\":\"Medicine not found.\"}");
    }

    private static void handleAlerts(HttpExchange ex) throws IOException {
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }
        sendJson(ex, 200, "{\"report\":\""
                + escapeJson(alertService.buildAlertReport(medicineService.getAllMedicines())) + "\"}");
    }

    private static String authenticate(HttpExchange ex) {
        String token = extractToken(ex);
        return token != null ? activeSessions.get(token) : null;
    }

    private static String extractToken(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        return (auth != null && auth.startsWith("Bearer ")) ? auth.substring(7).trim() : null;
    }

    private static Map<String, String> parseFormBody(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> map = new HashMap<>();
        if (body.isBlank())
            return map;
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2)
                map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return map;
    }

    private static String getQueryParam(String rawQuery, String key) {
        if (rawQuery == null || rawQuery.isBlank())
            return null;
        for (String pair : rawQuery.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && URLDecoder.decode(kv[0], StandardCharsets.UTF_8).equals(key))
                return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
        }
        return null;
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        sendResponse(ex, status, "application/json; charset=UTF-8", json);
    }

    private static void sendResponse(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
