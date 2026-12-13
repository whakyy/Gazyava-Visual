package ru.gazyava.visuals;

import com.google.gson.JsonElement;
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

/** Текст песни: LRCLIB, субтитры ролика и YouTube Music — что найдётся первым. */
final class Lyrics {
    record Line(double time, String text) {}

    static volatile List<Line> lines = List.of();
    static volatile boolean loading;
    /** Откуда взят текст — показываем на экране караоке. */
    static volatile String source = "";
    private record Found(List<Line> lines, String source) {}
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
        source = "";
        loading = true;
        Thread t = new Thread(() -> {
            Found found = search(id, title, artist, seconds);
            if (!id.equals(key)) return;
            lines = found.lines;
            source = found.source;
            loading = false;
        }, "misery-lyrics");
        t.setDaemon(true);
        t.start();
    }

    private interface Step { Found get() throws Exception; }

    /** От точного к приблизительному: сначала тексты с таймингами, потом без них. */
    private static Found search(String id, String title, String artist, int seconds) {
        String name = title.replaceAll("\\([^)]*\\)|\\[[^]]*\\]", "")
            .replaceAll("(?i)\\b(feat|ft|prod)\\b\\.?.*", "").replaceAll("(?i)official.*|клип.*", "").trim();
        String[] plain = {null};
        JsonObject[] info = {null};
        Step[] steps = {
            () -> new Found(synced("track_name=" + enc(name) + "&artist_name=" + enc(artist), seconds, plain), "LRCLIB"),
            () -> new Found(synced("q=" + enc((artist + " " + name).trim()), seconds, plain), "LRCLIB"),
            () -> new Found(spread(genius(name, artist), seconds), "Genius"),
            () -> new Found(captions(info[0] = YouTube.info(id), false), "субтитры ролика"),
            () -> new Found(plain[0] == null ? List.of() : spread(plain[0], seconds), "LRCLIB · тайминги примерные"),
            () -> new Found(spread(musicText(id), seconds), "YouTube Music · тайминги примерные"),
            () -> new Found(captions(info[0], true), "автосубтитры, возможны ошибки")};
        for (Step step : steps) {
            try {
                Found found = step.get();
                if (!found.lines.isEmpty()) return found;
            } catch (Exception e) {
                System.err.println("[MiseryClient] lyrics: " + e);
            }
        }
        return new Found(List.of(), "");
    }

    private static final String BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36";

    private static String web(String url) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12)).header("User-Agent", BROWSER).build();
        var reply = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (reply.statusCode() != 200) throw new java.io.IOException(URI.create(url).getHost() + " HTTP " + reply.statusCode());
        return reply.body();
    }

    /** Только буквы и цифры — чтобы сравнивать названия. */
    private static String key(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** Текст со страницы Genius. Берём только песню с тем же названием, чтобы не показать чужую. */
    private static String genius(String name, String artist) throws Exception {
        String found = web("https://genius.com/api/search/multi?q=" + enc((artist + " " + name).trim()));
        String want = key(name);
        for (var section : JsonParser.parseString(found).getAsJsonObject().getAsJsonObject("response").getAsJsonArray("sections"))
            for (var hit : section.getAsJsonObject().getAsJsonArray("hits")) {
                JsonObject o = hit.getAsJsonObject();
                if (!o.get("type").getAsString().equals("song")) continue;
                JsonObject song = o.getAsJsonObject("result");
                String title = key(song.get("title").getAsString());
                if (!want.isEmpty() && !title.isEmpty() && (title.contains(want) || want.contains(title)))
                    return page(web(song.get("url").getAsString()));
            }
        return "";
    }

    /** Достаёт строки из блоков data-lyrics-container; служебные вставки и пометки вроде [Припев] выбрасываем. */
    static String page(String html) {
        var out = new StringBuilder();
        var tags = Pattern.compile("<(/?)([a-zA-Z0-9]+)([^>]*)>");
        for (int at = html.indexOf("data-lyrics-container=\"true\""); at >= 0; at = html.indexOf("data-lyrics-container=\"true\"", at + 1)) {
            int from = html.indexOf('>', at) + 1, last = from, depth = 1, skip = 0;
            var m = tags.matcher(html);
            for (boolean more = m.find(from); more && depth > 0; more = m.find()) {
                if (skip == 0) out.append(html, last, m.start());
                last = m.end();
                String tag = m.group(2).toLowerCase(java.util.Locale.ROOT);
                if (tag.equals("br")) out.append('\n');
                if (!tag.equals("div")) continue;
                if (m.group(1).isEmpty()) {
                    depth++;
                    if (skip == 0 && m.group(3).contains("data-exclude-from-selection")) skip = depth;
                } else {
                    if (depth == skip) skip = 0;
                    depth--;
                }
            }
            out.append('\n');
        }
        var text = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(out.toString())
            .replaceAll(r -> java.util.regex.Matcher.quoteReplacement(
                Character.toString(Integer.parseInt(r.group(2), r.group(1).isEmpty() ? 10 : 16))));
        return text.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .replaceAll("\\[[^]]*\\]", "");
    }

    private static List<Line> captions(JsonObject player, boolean auto) throws Exception {
        if (player == null || !player.has("captions")) return List.of();
        var tracks = player.getAsJsonObject("captions").getAsJsonObject("playerCaptionsTracklistRenderer").getAsJsonArray("captionTracks");
        String url = null;
        for (var e : tracks) {
            JsonObject t = e.getAsJsonObject();
            boolean asr = t.has("kind") && t.get("kind").getAsString().equals("asr");
            if (asr != auto) continue;
            if (url == null || t.get("languageCode").getAsString().startsWith("ru")) url = t.get("baseUrl").getAsString();
        }
        if (url == null) return List.of();
        url = url.replaceAll("&fmt=[^&]*", "") + "&fmt=json3";
        var reply = Net.fetch(url, "GET", java.util.Map.of(), null);
        var out = new ArrayList<Line>();
        for (var e : JsonParser.parseString(new String(reply.body(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("events")) {
            JsonObject event = e.getAsJsonObject();
            if (!event.has("segs")) continue;
            var text = new StringBuilder();
            for (var seg : event.getAsJsonArray("segs")) text.append(seg.getAsJsonObject().get("utf8").getAsString());
            String row = text.toString().replaceAll("\\[[^]]*\\]|♪", " ").replaceAll("\\s+", " ").trim();
            if (!row.isEmpty()) out.add(new Line(event.get("tStartMs").getAsDouble() / 1000, row));
        }
        return out.size() < 4 ? List.of() : out;
    }

    /** Вкладка «Текст» в YouTube Music. */
    private static String musicText(String id) throws Exception {
        JsonObject next = new JsonObject();
        next.addProperty("videoId", id);
        String browse = string(music("next", next), "browseId", "MPLY");
        if (browse == null) return "";
        JsonObject body = new JsonObject();
        body.addProperty("browseId", browse);
        JsonElement shelf = find(music("browse", body), "musicDescriptionShelfRenderer");
        if (shelf == null) return "";
        var text = new StringBuilder();
        for (var run : shelf.getAsJsonObject().getAsJsonObject("description").getAsJsonArray("runs"))
            text.append(run.getAsJsonObject().get("text").getAsString());
        return text.toString();
    }

    private static JsonObject music(String method, JsonObject body) throws Exception {
        String version = "1.20261201.01.00";
        JsonObject client = new JsonObject(), context = new JsonObject();
        client.addProperty("clientName", "WEB_REMIX");
        client.addProperty("clientVersion", version);
        client.addProperty("hl", "ru");
        context.add("client", client);
        body.add("context", context);
        return YouTube.post(method, body, "Mozilla/5.0", 67, version, null);
    }

    private static JsonElement find(JsonElement e, String name) {
        if (e.isJsonObject() && e.getAsJsonObject().has(name)) return e.getAsJsonObject().get(name);
        Iterable<JsonElement> inside = e.isJsonArray() ? e.getAsJsonArray()
            : e.isJsonObject() ? e.getAsJsonObject().asMap().values() : List.of();
        for (JsonElement x : inside) {
            JsonElement found = find(x, name);
            if (found != null) return found;
        }
        return null;
    }

    private static String string(JsonElement e, String name, String prefix) {
        if (e.isJsonObject() && e.getAsJsonObject().has(name) && e.getAsJsonObject().get(name).getAsString().startsWith(prefix))
            return e.getAsJsonObject().get(name).getAsString();
        Iterable<JsonElement> inside = e.isJsonArray() ? e.getAsJsonArray()
            : e.isJsonObject() ? e.getAsJsonObject().asMap().values() : List.of();
        for (JsonElement x : inside) {
            String found = string(x, name, prefix);
            if (found != null) return found;
        }
        return null;
    }

    /** Таймингов нет: раскладываем строки по длине песни, длинным — больше времени. */
    static List<Line> spread(String text, int seconds) {
        var rows = java.util.Arrays.stream(text.split("\n")).map(String::trim).filter(r -> !r.isEmpty()).toList();
        if (rows.isEmpty() || seconds <= 0) return List.of();
        double total = rows.stream().mapToInt(r -> r.length() + 12).sum();
        double at = seconds * 0.07, room = seconds * 0.88; // вступление и концовка обычно без слов
        var out = new ArrayList<Line>();
        for (String row : rows) {
            out.add(new Line(at, row));
            at += room * (row.length() + 12) / total;
        }
        return out;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    /** Из найденного берём текст с таймингами, ближайший по длине к треку. */
    private static List<Line> synced(String query, int seconds, String[] plain) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("https://lrclib.net/api/search?" + query))
            .timeout(Duration.ofSeconds(12)).header("User-Agent", "MiseryClient").build();
        String body = HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
        String best = null;
        double off = 15; // другая версия песни с чужими таймингами не нужна
        for (var e : JsonParser.parseString(body).getAsJsonArray()) {
            JsonObject o = e.getAsJsonObject();
            boolean close = seconds <= 0 || !o.has("duration") || o.get("duration").isJsonNull()
                || Math.abs(o.get("duration").getAsDouble() - seconds) < 20;
            if (plain[0] == null && close && o.has("plainLyrics") && !o.get("plainLyrics").isJsonNull())
                plain[0] = o.get("plainLyrics").getAsString();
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
