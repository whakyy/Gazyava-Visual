package ru.gazyava.visuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Текст песни с таймингами из открытой базы LRCLIB. */
final class Lyrics {
    record Line(double time, String text) {}

    static volatile List<Line> lines = List.of();
    static volatile boolean loading;
    private static volatile String key = "";
    private static final Pattern STAMP = Pattern.compile("^\\[(\\d+):(\\d+(?:\\.\\d+)?)\\](.*)$");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    /** Имя артиста из строки вида «Песня • Артист • Альбом • 3:12». */
    static String artist(String column) {
        for (String part : column.split("•")) {
            String p = part.trim();
            if (!p.isEmpty() && !p.matches("Песня|Видео|Song|Video|\\d+:\\d+")) return p;
        }
        return "";
    }

    static void want(String id, String title, String artist, int seconds) {
        if (id.equals(key)) return;
        key = id;
        lines = List.of();
        loading = true;
        Thread t = new Thread(() -> {
            List<Line> found = List.of();
            try {
                String name = title.replaceAll("\\([^)]*\\)|\\[[^]]*\\]", "").trim();
                found = find("track_name=" + enc(name) + "&artist_name=" + enc(artist), seconds);
                if (found.isEmpty()) found = find("q=" + enc((artist + " " + name).trim()), seconds);
            } catch (Exception e) {
                System.err.println("[MiseryClient] lyrics: " + e);
            }
            if (!id.equals(key)) return;
            lines = found;
            loading = false;
        }, "misery-lyrics");
        t.setDaemon(true);
        t.start();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    /** Из найденного берём текст с таймингами, ближайший по длине к треку. */
    private static List<Line> find(String query, int seconds) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("https://lrclib.net/api/search?" + query))
            .timeout(Duration.ofSeconds(12)).header("User-Agent", "MiseryClient").build();
        String body = HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
        String best = null;
        double off = 15; // другая версия песни с чужими таймингами не нужна
        for (var e : JsonParser.parseString(body).getAsJsonArray()) {
            JsonObject o = e.getAsJsonObject();
            if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) continue;
            double d = seconds <= 0 || !o.has("duration") || o.get("duration").isJsonNull() ? 0
                : Math.abs(o.get("duration").getAsDouble() - seconds);
            if (d < off) {
                off = d;
                best = o.get("syncedLyrics").getAsString();
            }
        }
        var out = new ArrayList<Line>();
        if (best != null)
            for (String row : best.split("\n")) {
                var m = STAMP.matcher(row.trim());
                if (m.matches())
                    out.add(new Line(Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2)), m.group(3).trim()));
            }
        return out;
    }
}
