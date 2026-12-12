package ru.gazyava.visuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Смена аккаунта в игре: локальные (без лицензии) и Microsoft со входом по коду. */
public final class Accounts {
    record Acc(String type, String name, String uuid, String refresh) {
        boolean ms() { return type.equals("ms"); }
    }

    static final List<Acc> list = new ArrayList<>();
    static String clientId = "";
    static volatile String message = "", code = "", link = "";
    static volatile boolean busy;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-accounts.txt");
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String SCOPE = "XboxLive.signin offline_access";

    private Accounts() {}

    static void load() {
        list.clear();
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                String[] p = line.split("\t", -1);
                if (p.length == 2 && p[0].equals("client")) clientId = p[1];
                else if (p.length == 4) list.add(new Acc(p[0], p[1], p[2], p[3]));
            }
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] accounts load: " + e);
        }
    }

    static void save() {
        List<String> out = new ArrayList<>();
        out.add("client\t" + clientId);
        for (Acc a : list) out.add(a.type + "\t" + a.name + "\t" + a.uuid + "\t" + a.refresh);
        try {
            Files.write(FILE, out);
        } catch (Exception e) {
            System.err.println("[GazyavaVisual] accounts save: " + e);
        }
    }

    static String current() {
        return Minecraft.getInstance().getUser().getName();
    }

    static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    static boolean addLocal(String name) {
        name = Social.clean(name);
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            message = "Ник: 3–16 символов, латиница, цифры и _";
            return false;
        }
        for (Acc a : list) if (a.name.equalsIgnoreCase(name) && !a.ms()) return false;
        list.add(new Acc("local", name, offlineUuid(name).toString(), ""));
        save();
        return true;
    }

    static void remove(int i) {
        if (i >= 0 && i < list.size()) list.remove(i);
        save();
    }

    private static void apply(String name, UUID id, String token) {
        User user = new User(name, id, token, Optional.empty(), Optional.empty());
        ((ru.gazyava.visuals.mixin.MinecraftAccessor) Minecraft.getInstance()).gazyava$setUser(user);
    }

    /** Переключиться на аккаунт из списка. Для Microsoft токен обновляется в фоне. */
    static void use(Acc a) {
        if (busy) return;
        if (!a.ms()) {
            apply(a.name, UUID.fromString(a.uuid), "0");
            message = "Аккаунт: " + a.name + " (локальный)";
            return;
        }
        run("Вхожу как " + a.name + "…", () -> {
            JsonObject t = post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", form(
                "client_id", clientId, "grant_type", "refresh_token", "refresh_token", a.refresh, "scope", SCOPE));
            if (!t.has("access_token")) throw new IllegalStateException("Сессия устарела, войди заново");
            finish(t.get("access_token").getAsString(), t.has("refresh_token") ? t.get("refresh_token").getAsString() : a.refresh, a);
        });
    }

    /** Вход через Microsoft по коду: показываем код и ссылку, ждём подтверждения. */
    static void loginMicrosoft() {
        if (busy) return;
        if (clientId.isEmpty()) {
            message = "Сначала вставь Client ID приложения Azure";
            return;
        }
        run("Запрашиваю код…", () -> {
            JsonObject d = post("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
                form("client_id", clientId, "scope", SCOPE));
            if (!d.has("device_code")) throw new IllegalStateException(d.has("error_description")
                ? d.get("error_description").getAsString().split("\n")[0] : "Не получен код");
            code = d.get("user_code").getAsString();
            link = d.get("verification_uri").getAsString();
            message = "Открой ссылку, введи код и подтверди вход";
            long end = System.currentTimeMillis() + d.get("expires_in").getAsLong() * 1000;
            long wait = Math.max(3, d.get("interval").getAsLong()) * 1000;
            while (System.currentTimeMillis() < end) {
                Thread.sleep(wait);
                JsonObject t = post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", form(
                    "client_id", clientId, "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                    "device_code", d.get("device_code").getAsString()));
                if (t.has("access_token")) {
                    code = "";
                    message = "Проверяю аккаунт…";
                    finish(t.get("access_token").getAsString(), t.has("refresh_token") ? t.get("refresh_token").getAsString() : "", null);
                    return;
                }
                String err = t.has("error") ? t.get("error").getAsString() : "";
                if (!err.equals("authorization_pending") && !err.equals("slow_down")) throw new IllegalStateException("Вход отменён или код истёк");
            }
            throw new IllegalStateException("Время кода вышло");
        });
    }

    private interface Job { void go() throws Exception; }

    private static void run(String start, Job job) {
        busy = true;
        message = start;
        Thread t = new Thread(() -> {
            try {
                job.go();
            } catch (IllegalStateException e) {
                message = e.getMessage();
            } catch (Exception e) {
                message = "Ошибка входа: " + e.getClass().getSimpleName();
            } finally {
                busy = false;
                code = "";
            }
        }, "gazyava-account");
        t.setDaemon(true);
        t.start();
    }

    private static void finish(String msAccess, String msRefresh, Acc existing) throws Exception {
        JsonObject xbl = json("https://user.auth.xboxlive.com/user/authenticate",
            "{\"Properties\":{\"AuthMethod\":\"RPS\",\"SiteName\":\"user.auth.xboxlive.com\",\"RpsTicket\":\"d=" + msAccess
                + "\"},\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}", null);
        JsonObject xsts = json("https://xsts.auth.xboxlive.com/xsts/authorize",
            "{\"Properties\":{\"SandboxId\":\"RETAIL\",\"UserTokens\":[\"" + xbl.get("Token").getAsString()
                + "\"]},\"RelyingParty\":\"rp://api.minecraftservices.com/\",\"TokenType\":\"JWT\"}", null);
        if (!xsts.has("Token")) throw new IllegalStateException("У этого Microsoft-аккаунта нет Xbox-профиля");
        String uhs = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
        JsonObject mc = json("https://api.minecraftservices.com/authentication/login_with_xbox",
            "{\"identityToken\":\"XBL3.0 x=" + uhs + ";" + xsts.get("Token").getAsString() + "\"}", null);
        if (!mc.has("access_token")) throw new IllegalStateException("Minecraft не принял вход");
        String token = mc.get("access_token").getAsString();
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
            .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
        JsonObject prof = JsonParser.parseString(r.body()).getAsJsonObject();
        if (!prof.has("id")) throw new IllegalStateException("На аккаунте нет лицензии Minecraft Java");
        String raw = prof.get("id").getAsString();
        UUID id = UUID.fromString(raw.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
        String name = prof.get("name").getAsString();
        if (existing != null) list.remove(existing);
        list.removeIf(a -> a.ms() && a.uuid.equals(id.toString()));
        list.add(new Acc("ms", name, id.toString(), msRefresh));
        save();
        Minecraft.getInstance().execute(() -> apply(name, id, token));
        message = "Аккаунт: " + name + " (Microsoft)";
    }

    private static String form(String... kv) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) sb.append('&');
            sb.append(URLEncoder.encode(kv[i], StandardCharsets.UTF_8)).append('=').append(URLEncoder.encode(kv[i + 1], StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static JsonObject post(String url, String body) throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString());
        return JsonParser.parseString(r.body()).getAsJsonObject();
    }

    private static JsonObject json(String url, String body, String bearer) throws Exception {
        var b = HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json").header("Accept", "application/json");
        if (bearer != null) b.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> r = HTTP.send(b.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        return JsonParser.parseString(r.body()).getAsJsonObject();
    }
}
