package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Бот в Telegram: при выходе по Автоливаю присылает ники игроков рядом. Токен и чат хранятся только в файле конфига.
 * Настройка из игрового чата (на сервер не уходит): .tg token ТОКЕН, написать боту /start, .tg start, .tg test.
 */
final class Tg {
    private Tg() {}

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-tg.properties");
    private static String token = "", chat = "";

    static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Properties p = new Properties();
            try (var in = Files.newInputStream(FILE)) { p.load(in); }
            token = p.getProperty("token", "");
            chat = p.getProperty("chat", "");
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] tg load: " + e);
        }
    }

    private static void save() {
        Properties p = new Properties();
        p.setProperty("token", token);
        p.setProperty("chat", chat);
        try (var out = Files.newOutputStream(FILE)) { p.store(out, "Misery Client Telegram"); }
        catch (IOException e) { System.err.println("[GazyavaVisual] tg save: " + e); }
    }

    static boolean ready() { return !token.isEmpty() && !chat.isEmpty(); }

    // ---------- отправка ----------

    static void send(String text) {
        if (!ready()) return;
        String t = token, c = chat;
        Thread th = new Thread(() -> {
            try {
                call(t, "sendMessage", "chat_id=" + enc(c) + "&text=" + enc(text));
            } catch (IOException e) {
                toast("Telegram: не отправилось (" + e.getMessage() + ")");
            }
        }, "misery-tg");
        th.setDaemon(true);
        th.start();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static void toast(String s) { Minecraft.getInstance().execute(() -> Hud.notify(s)); }

    private static String call(String tok, String method, String form) throws IOException {
        String url = "https://api.telegram.org/bot" + tok + "/" + method;
        byte[] body = form.getBytes(StandardCharsets.UTF_8);
        try { // сначала через встроенный обход блокировок, потом обычным способом
            var r = Net.fetch(url, "POST", Map.of("Content-Type", "application/x-www-form-urlencoded"), body);
            String s = new String(r.body(), StandardCharsets.UTF_8);
            if (r.status() == 200) return s;
            throw new IOException("HTTP " + r.status());
        } catch (IOException first) {
            var con = (java.net.HttpURLConnection) java.net.URI.create(url).toURL().openConnection();
            con.setConnectTimeout(10_000);
            con.setReadTimeout(15_000);
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (var out = con.getOutputStream()) { out.write(body); }
            if (con.getResponseCode() != 200) throw new IOException("HTTP " + con.getResponseCode());
            try (var in = con.getInputStream()) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        }
    }

    // ---------- настройка: .tg ----------

    static void command(String a) {
        if (a.startsWith("token ")) {
            token = a.substring(6).trim();
            chat = "";
            save();
            Hud.notify("Токен сохранён. Напиши боту /start и введи .tg start");
        } else if (a.equals("start")) {
            if (token.isEmpty()) { Hud.notify("Сначала .tg token ТОКЕН"); return; }
            String t = token;
            Hud.notify("Ищу твой чат с ботом…");
            Thread th = new Thread(() -> {
                try {
                    String r = call(t, "getUpdates", "limit=20");
                    Matcher mt = Pattern.compile("\"chat\"\\s*:\\s*\\{\\s*\"id\"\\s*:\\s*(-?\\d+)").matcher(r);
                    String id = null;
                    while (mt.find()) id = mt.group(1);
                    if (id == null) { toast("Боту ещё никто не писал. Нажми /start у бота и повтори .tg start"); return; }
                    String found = id;
                    Minecraft.getInstance().execute(() -> {
                        chat = found;
                        save();
                        Hud.notify("Чат найден");
                    });
                    send("✅ Misery Client подключён. Напишу, из-за кого сработал Автоливай.");
                } catch (IOException e) {
                    toast("Telegram: " + e.getMessage());
                }
            }, "misery-tg");
            th.setDaemon(true);
            th.start();
        } else if (a.equals("test")) {
            if (!ready()) { Hud.notify("Не настроено: .tg token ТОКЕН, потом .tg start"); return; }
            send("Проверка связи из Misery Client");
            Hud.notify("Тест отправлен");
        } else if (a.equals("off")) {
            token = "";
            chat = "";
            save();
            Hud.notify("Telegram отвязан");
        } else {
            Hud.notify(ready() ? "Telegram подключён (.tg test, .tg off)" : "Telegram: .tg token ТОКЕН, затем /start боту и .tg start");
        }
    }
}
