package ru.gazyava.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Клиент Яндекс Музыки (неофициальный API): поиск, «Мне нравится» и ссылка на mp3. Нужен OAuth-токен. */
public final class YandexMusic {
    public record Track(String id, String title, String artist, int seconds) {}

    private static final String BASE = "https://api.music.yandex.net";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-music.properties");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    public static final String LOGIN_URL = "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d";

    public static volatile String token = "";
    private static volatile String uid = "";

    private YandexMusic() {}

    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Properties p = new Properties();
            try (var in = Files.newInputStream(FILE)) { p.load(in); }
            token = p.getProperty("token", "");
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] music load: " + e);
        }
    }

    public static void saveToken(String t) {
        // принимает и просто токен, и целую ссылку после входа (access_token=...)
        Matcher m = Pattern.compile("access_token=([^&\\s]+)").matcher(t);
        token = (m.find() ? m.group(1) : t).trim();
        uid = "";
        try {
            Properties p = new Properties();
            p.setProperty("token", token);
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "Yandex Music token"); }
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] music save: " + e);
        }
    }

    private static HttpRequest.Builder req(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
            .header("Authorization", "OAuth " + token)
            .header("X-Yandex-Music-Client", "YandexMusicAndroid/24023231")
            .header("User-Agent", "Yandex-Music-API");
    }

    private static String get(String url) throws Exception {
        return HTTP.send(req(url).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
    }

    private static Track parse(JsonObject t) {
        StringBuilder artists = new StringBuilder();
        if (t.has("artists")) for (JsonElement a : t.getAsJsonArray("artists")) {
            if (!artists.isEmpty()) artists.append(", ");
            artists.append(a.getAsJsonObject().get("name").getAsString());
        }
        String title = t.get("title").getAsString();
        if (t.has("version") && !t.get("version").isJsonNull()) title += " (" + t.get("version").getAsString() + ")";
        int sec = t.has("durationMs") ? t.get("durationMs").getAsInt() / 1000 : 0;
        return new Track(t.get("id").getAsString(), title, artists.toString(), sec);
    }

    public static List<Track> search(String text) throws Exception {
        String body = get(BASE + "/search?type=track&page=0&text=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
        List<Track> out = new ArrayList<>();
        JsonObject tracks = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("result").getAsJsonObject("tracks");
        if (tracks == null) return out;
        for (JsonElement e : tracks.getAsJsonArray("results")) {
            out.add(parse(e.getAsJsonObject()));
            if (out.size() >= 30) break;
        }
        return out;
    }

    public static List<Track> likes() throws Exception {
        if (uid.isEmpty()) {
            JsonObject r = JsonParser.parseString(get(BASE + "/account/status")).getAsJsonObject().getAsJsonObject("result");
            uid = r.getAsJsonObject("account").get("uid").getAsString();
        }
        JsonObject lib = JsonParser.parseString(get(BASE + "/users/" + uid + "/likes/tracks")).getAsJsonObject()
            .getAsJsonObject("result").getAsJsonObject("library");
        StringBuilder ids = new StringBuilder();
        int n = 0;
        for (JsonElement e : lib.getAsJsonArray("tracks")) {
            if (n++ >= 60) break;
            if (!ids.isEmpty()) ids.append(',');
            ids.append(e.getAsJsonObject().get("id").getAsString());
        }
        List<Track> out = new ArrayList<>();
        if (ids.isEmpty()) return out;
        HttpRequest post = req(BASE + "/tracks").header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("track-ids=" + ids)).build();
        String body = HTTP.send(post, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
        JsonArray arr = JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("result");
        for (JsonElement e : arr) out.add(parse(e.getAsJsonObject()));
        return out;
    }

    /** Скачивает mp3 трека целиком. */
    public static byte[] download(String id) throws Exception {
        JsonArray infos = JsonParser.parseString(get(BASE + "/tracks/" + id + "/download-info")).getAsJsonObject().getAsJsonArray("result");
        String infoUrl = null;
        int best = -1;
        for (JsonElement e : infos) {
            JsonObject o = e.getAsJsonObject();
            if (!"mp3".equals(o.get("codec").getAsString())) continue;
            int br = o.get("bitrateInKbps").getAsInt();
            if (br <= 192 && br > best) { best = br; infoUrl = o.get("downloadInfoUrl").getAsString(); }
        }
        if (infoUrl == null) throw new IllegalStateException("нет mp3");
        String xml = get(infoUrl);
        String host = tag(xml, "host"), path = tag(xml, "path"), ts = tag(xml, "ts"), s = tag(xml, "s");
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] sign = md.digest(("XGRlBW9FXlekgbPrRHuSiA" + path.substring(1) + s).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : sign) hex.append(String.format("%02x", b));
        String url = "https://" + host + "/get-mp3/" + hex + "/" + ts + path;
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90)).GET().build(),
            HttpResponse.BodyHandlers.ofByteArray()).body();
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + name + ">([^<]*)</" + name + ">").matcher(xml);
        if (!m.find()) throw new IllegalStateException("ответ без " + name);
        return m.group(1);
    }

    public static ByteArrayInputStream stream(byte[] data) { return new ByteArrayInputStream(data); }
}
