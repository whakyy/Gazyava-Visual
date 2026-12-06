package ru.gazyava.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import net.fabricmc.loader.api.FabricLoader;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Пульт Спотифая: управляет приложением на телефоне через Web API (нужен Premium). Вход через PKCE. */
public final class SpotifyApi {
    public static final String REDIRECT = "http://127.0.0.1:8888/callback";
    private static final String SCOPE = "user-read-playback-state user-modify-playback-state user-read-currently-playing user-library-read";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-spotify.properties");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public static volatile String clientId = "", refresh = "";
    private static volatile String access = "";
    private static volatile long expires;
    private static volatile String verifier = "";
    private static HttpServer server;

    public static volatile String nowTitle = "", nowArtist = "";
    public static volatile boolean playing;
    public static volatile int volume = 50;
    public static volatile String message = "";

    private SpotifyApi() {}

    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Properties p = new Properties();
            try (var in = Files.newInputStream(FILE)) { p.load(in); }
            clientId = p.getProperty("client", "");
            refresh = p.getProperty("refresh", "");
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] spotify load: " + e);
        }
    }

    private static void save() {
        try {
            Properties p = new Properties();
            p.setProperty("client", clientId);
            p.setProperty("refresh", refresh);
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "Spotify"); }
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] spotify save: " + e);
        }
    }

    public static void setClient(String id) { clientId = id.trim(); refresh = ""; access = ""; save(); }
    public static boolean loggedIn() { return !refresh.isEmpty(); }

    public static void logout() { refresh = ""; access = ""; save(); }

    /** Адрес входа; заодно поднимает локальный приёмник ответа (если он доступен на этом устройстве). */
    public static String loginUrl() throws Exception {
        byte[] rnd = new byte[48];
        new SecureRandom().nextBytes(rnd);
        verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd);
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        startListener();
        return "https://accounts.spotify.com/authorize?response_type=code&client_id=" + enc(clientId)
            + "&redirect_uri=" + enc(REDIRECT) + "&scope=" + enc(SCOPE)
            + "&code_challenge_method=S256&code_challenge=" + challenge;
    }

    private static void startListener() {
        try {
            if (server != null) server.stop(0);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8888), 0);
            server.createContext("/callback", ex -> {
                String q = ex.getRequestURI().getQuery();
                byte[] page = "<html><body style='font-family:sans-serif'><h3>Готово. Вернись в игру.</h3></body></html>".getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                ex.sendResponseHeaders(200, page.length);
                try (var out = ex.getResponseBody()) { out.write(page); }
                if (q != null) finishLogin(q);
            });
            server.start();
        } catch (Throwable e) {
            System.err.println("[GazyavaVisual] spotify listener: " + e);
        }
    }

    /** Принимает адрес страницы после входа (или только code=...). */
    public static void finishLogin(String pasted) {
        Matcher m = Pattern.compile("code=([^&\\s]+)").matcher(pasted);
        if (!m.find()) { message = "В адресе нет code="; return; }
        String code = m.group(1);
        try {
            JsonObject r = tokenRequest("grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(REDIRECT)
                + "&client_id=" + enc(clientId) + "&code_verifier=" + enc(verifier));
            accept(r);
            message = "Вход выполнен";
        } catch (Throwable e) {
            message = "Не удалось войти: " + e.getMessage();
        }
        try { if (server != null) { server.stop(0); server = null; } } catch (Throwable ignored) {}
    }

    private static JsonObject tokenRequest(String form) throws Exception {
        HttpRequest rq = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
            .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> res = HTTP.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
        if (!o.has("access_token")) throw new IllegalStateException(o.has("error_description") ? o.get("error_description").getAsString() : "ошибка " + res.statusCode());
        return o;
    }

    private static void accept(JsonObject o) {
        access = o.get("access_token").getAsString();
        expires = System.currentTimeMillis() + o.get("expires_in").getAsLong() * 1000 - 60_000;
        if (o.has("refresh_token")) refresh = o.get("refresh_token").getAsString();
        save();
    }

    private static String token() throws Exception {
        if (access.isEmpty() || System.currentTimeMillis() > expires)
            accept(tokenRequest("grant_type=refresh_token&refresh_token=" + enc(refresh) + "&client_id=" + enc(clientId)));
        return access;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static HttpResponse<String> call(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("https://api.spotify.com/v1" + path))
            .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + token());
        HttpRequest.BodyPublisher pub = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        if (body != null) b.header("Content-Type", "application/json");
        HttpResponse<String> res = HTTP.send(b.method(method, pub).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() == 404 && res.body().contains("NO_ACTIVE_DEVICE")) message = "Открой Спотифай на телефоне и запусти любой трек";
        else if (res.statusCode() == 403) message = "Нужен Spotify Premium";
        else if (res.statusCode() >= 400 && res.statusCode() != 404) message = "Ошибка Спотифая " + res.statusCode();
        return res;
    }

    public static void refreshState() {
        try {
            HttpResponse<String> r = call("GET", "/me/player", null);
            if (r.statusCode() != 200 || r.body().isBlank()) return;
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
            if (o.has("device") && !o.get("device").isJsonNull() && o.getAsJsonObject("device").has("volume_percent")
                && !o.getAsJsonObject("device").get("volume_percent").isJsonNull())
                volume = o.getAsJsonObject("device").get("volume_percent").getAsInt();
            if (o.has("item") && !o.get("item").isJsonNull()) {
                JsonObject it = o.getAsJsonObject("item");
                nowTitle = it.get("name").getAsString();
                nowArtist = artists(it);
            }
        } catch (Throwable e) {
            System.err.println("[GazyavaVisual] spotify state: " + e);
        }
    }

    private static String artists(JsonObject t) {
        StringBuilder sb = new StringBuilder();
        for (JsonElement a : t.getAsJsonArray("artists")) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(a.getAsJsonObject().get("name").getAsString());
        }
        return sb.toString();
    }

    private static YandexMusic.Track track(JsonObject t) {
        return new YandexMusic.Track(t.get("uri").getAsString(), t.get("name").getAsString(), artists(t), t.get("duration_ms").getAsInt() / 1000);
    }

    public static List<YandexMusic.Track> search(String q) throws Exception {
        JsonObject o = JsonParser.parseString(call("GET", "/search?type=track&limit=30&q=" + enc(q), null).body()).getAsJsonObject();
        List<YandexMusic.Track> out = new ArrayList<>();
        if (o.has("tracks")) for (JsonElement e : o.getAsJsonObject("tracks").getAsJsonArray("items")) out.add(track(e.getAsJsonObject()));
        return out;
    }

    public static List<YandexMusic.Track> liked() throws Exception {
        JsonObject o = JsonParser.parseString(call("GET", "/me/tracks?limit=50", null).body()).getAsJsonObject();
        List<YandexMusic.Track> out = new ArrayList<>();
        if (o.has("items")) for (JsonElement e : o.getAsJsonArray("items")) out.add(track(e.getAsJsonObject().getAsJsonObject("track")));
        return out;
    }

    public static void play(String uri) {
        async(() -> {
            JsonObject body = new JsonObject();
            JsonArray uris = new JsonArray();
            uris.add(uri);
            body.add("uris", uris);
            call("PUT", "/me/player/play", body.toString());
            Thread.sleep(700);
            refreshState();
        });
    }

    public static void toggle() { async(() -> { call("PUT", playing ? "/me/player/pause" : "/me/player/play", null); playing = !playing; }); }
    public static void next() { async(() -> { call("POST", "/me/player/next", null); Thread.sleep(700); refreshState(); }); }
    public static void prev() { async(() -> { call("POST", "/me/player/previous", null); Thread.sleep(700); refreshState(); }); }
    public static void setVolume(int v) { volume = Math.max(0, Math.min(100, v)); int x = volume; async(() -> call("PUT", "/me/player/volume?volume_percent=" + x, null)); }

    private interface Job { void run() throws Exception; }

    private static void async(Job j) {
        Thread t = new Thread(() -> {
            try { j.run(); } catch (Throwable e) { message = "Ошибка: " + e.getClass().getSimpleName(); }
        }, "gazyava-spotify");
        t.setDaemon(true);
        t.start();
    }
}
