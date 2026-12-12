package ph.markdave.breakkamuna;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tiny local-Wi-Fi buzzer server. The host phone runs it; players open http://<ip>:<port>/
 * in any phone browser on the same Wi-Fi or the host's hotspot. No internet needed.
 */
public class BuzzServer {
    static class Player { String id, name; int score; long seen; }
    static class Buzz { String id; long t; }

    private final byte[] page;
    private ServerSocket ss;
    private ExecutorService pool;
    private final Map<String, Player> players = new LinkedHashMap<>();
    private final List<Buzz> buzzes = new ArrayList<>();
    private final Set<String> blocked = new HashSet<>();
    private int round = 1;
    private boolean locked = false;
    private final Random rnd = new Random();

    public BuzzServer(byte[] playerPage) { this.page = playerPage; }

    /** Starts listening; returns the port, or -1 if no port was free. */
    public synchronized int start() {
        if (ss != null) return ss.getLocalPort();
        for (int p = 8080; p <= 8090; p++) {
            try { ss = new ServerSocket(p); break; } catch (Exception ignored) { }
        }
        if (ss == null) return -1;
        pool = Executors.newCachedThreadPool();
        final ServerSocket s = ss;
        new Thread(() -> {
            while (!s.isClosed()) {
                try { Socket c = s.accept(); pool.execute(() -> handle(c)); } catch (Exception e) { break; }
            }
        }).start();
        return ss.getLocalPort();
    }

    public synchronized void stop() {
        try { if (ss != null) ss.close(); } catch (Exception ignored) { }
        if (pool != null) pool.shutdownNow();
        ss = null; pool = null;
        players.clear(); buzzes.clear(); blocked.clear(); round = 1; locked = false;
    }

    /** Best Wi-Fi or hotspot IPv4 address of this phone, or null. */
    public static String findIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase();
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan") || n.contains("softap")) return a.getHostAddress();
                    if (fallback == null && !n.startsWith("rmnet")) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return fallback;
    }

    /**
     * Turns what a player scanned or typed (e.g. "192.168.43.1:8080" or "http://192.168.43.1:8080/")
     * into a buzzer address on the local network, or null if it isn't one.
     */
    public static String joinUrl(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("http://")) s = s.substring(7);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        String host = s; int port = 8080;
        int colon = s.indexOf(':');
        if (colon >= 0) {
            host = s.substring(0, colon);
            try { port = Integer.parseInt(s.substring(colon + 1)); } catch (Exception e) { return null; }
            if (port < 1 || port > 65535) return null;
        }
        String[] p = host.split("\\.");
        if (p.length != 4) return null;
        int[] o = new int[4];
        for (int i = 0; i < 4; i++) {
            try { o[i] = Integer.parseInt(p[i]); } catch (Exception e) { return null; }
            if (o[i] < 0 || o[i] > 255) return null;
        }
        boolean local = o[0] == 10 || (o[0] == 172 && o[1] >= 16 && o[1] <= 31) || (o[0] == 192 && o[1] == 168);
        return local ? "http://" + host + ":" + port + "/" : null;
    }

    // ---- host controls ----
    public synchronized void next() { round++; buzzes.clear(); blocked.clear(); locked = false; }
    public synchronized void lock(boolean b) { locked = b; }
    public synchronized void score(String id, int d) { Player p = players.get(id); if (p != null) p.score += d; }
    /** First buzzer answered wrong: they sit out this round, the next one becomes first. */
    public synchronized void wrong() { if (!buzzes.isEmpty()) blocked.add(buzzes.remove(0).id); }

    public synchronized String hostJson() {
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder("{\"round\":").append(round).append(",\"locked\":").append(locked).append(",\"players\":[");
        int i = 0;
        for (Player p : players.values()) {
            if (i++ > 0) b.append(',');
            b.append("{\"id\":\"").append(p.id).append("\",\"name\":").append(q(p.name)).append(",\"score\":").append(p.score)
             .append(",\"on\":").append(now - p.seen < 6000).append('}');
        }
        b.append("],\"buzz\":[");
        long t0 = buzzes.isEmpty() ? 0 : buzzes.get(0).t;
        for (int k = 0; k < buzzes.size(); k++) {
            Buzz z = buzzes.get(k); Player p = players.get(z.id);
            if (k > 0) b.append(',');
            b.append("{\"id\":\"").append(z.id).append("\",\"name\":").append(q(p == null ? "?" : p.name)).append(",\"ms\":").append((z.t - t0) / 1000000).append('}');
        }
        return b.append("]}").toString();
    }

    // ---- player side ----
    private synchronized String join(String name) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) name = "Player " + (players.size() + 1);
        if (name.length() > 16) name = name.substring(0, 16);
        if (players.size() >= 60) return "{\"error\":\"full\"}";
        String id;
        do { id = Integer.toString(100000 + rnd.nextInt(900000), 36); } while (players.containsKey(id));
        Player p = new Player(); p.id = id; p.name = name; p.seen = System.currentTimeMillis();
        players.put(id, p);
        return "{\"id\":\"" + id + "\"}";
    }

    private synchronized String buzz(String id) {
        Player p = players.get(id);
        if (p != null && !locked && !blocked.contains(id)) {
            boolean already = false;
            for (Buzz z : buzzes) if (z.id.equals(id)) { already = true; break; }
            if (!already) { Buzz z = new Buzz(); z.id = id; z.t = System.nanoTime(); buzzes.add(z); }
        }
        return state(id);
    }

    private synchronized String state(String id) {
        Player p = players.get(id);
        if (p == null) return "{\"gone\":true}";
        p.seen = System.currentTimeMillis();
        int pos = 0; long gap = 0;
        long t0 = buzzes.isEmpty() ? 0 : buzzes.get(0).t;
        for (int k = 0; k < buzzes.size(); k++) if (buzzes.get(k).id.equals(id)) { pos = k + 1; gap = (buzzes.get(k).t - t0) / 1000000; }
        Player f = buzzes.isEmpty() ? null : players.get(buzzes.get(0).id);
        return "{\"round\":" + round + ",\"locked\":" + locked + ",\"pos\":" + pos + ",\"gap\":" + gap
                + ",\"blocked\":" + blocked.contains(id) + ",\"first\":" + q(f == null ? "" : f.name)
                + ",\"name\":" + q(p.name) + ",\"score\":" + p.score + "}";
    }

    // ---- tiny HTTP ----
    private void handle(Socket c) {
        try (Socket s = c) {
            s.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null) return;
            String l;
            while ((l = in.readLine()) != null && !l.isEmpty()) { /* skip headers */ }
            String[] parts = line.split(" ");
            String target = parts.length > 1 ? parts[1] : "/";
            String path = target, query = "";
            int qi = target.indexOf('?');
            if (qi >= 0) { path = target.substring(0, qi); query = target.substring(qi + 1); }
            Map<String, String> qs = new HashMap<>();
            for (String kv : query.split("&")) {
                int e = kv.indexOf('=');
                if (e > 0) qs.put(kv.substring(0, e), URLDecoder.decode(kv.substring(e + 1), "UTF-8"));
            }
            byte[] body; String type = "application/json"; int code = 200;
            switch (path) {
                case "/": body = page; type = "text/html; charset=utf-8"; break;
                case "/join": body = join(qs.get("name")).getBytes(StandardCharsets.UTF_8); break;
                case "/buzz": body = buzz(qs.get("id")).getBytes(StandardCharsets.UTF_8); break;
                case "/state": body = state(qs.get("id")).getBytes(StandardCharsets.UTF_8); break;
                default: code = 404; body = "Not found".getBytes(StandardCharsets.UTF_8); type = "text/plain";
            }
            OutputStream o = s.getOutputStream();
            o.write(("HTTP/1.1 " + code + (code == 200 ? " OK" : " Not Found") + "\r\nContent-Type: " + type
                    + "\r\nContent-Length: " + body.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            o.write(body);
            o.flush();
        } catch (Exception ignored) { }
    }

    private static String q(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (char ch : v.toCharArray()) {
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch));
            else b.append(ch);
        }
        return b.append('"').toString();
    }
}
