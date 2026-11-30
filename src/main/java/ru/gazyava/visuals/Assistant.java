package ru.gazyava.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** «Вась AI»: чат с любым OpenAI-совместимым сервисом. Ключ игрок вводит сам. */
final class Assistant {
    record Msg(String role, String text) {} // role: user, assistant или info (в запрос не уходит)

    static final List<Msg> messages = new ArrayList<>();
    static boolean waiting;
    private static final String DEFAULT_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String DEFAULT_MODEL = "openai/gpt-oss-20b";
    // отдельный файл: ключ не должен попадать в конфиги, которыми делятся
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-vasai.properties");
    private static final Properties settings = new Properties();
    private static final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    static {
        if (Files.exists(FILE)) {
            try (InputStream in = Files.newInputStream(FILE)) {
                settings.load(in);
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("[GazyavaVisual] ai load: " + e);
            }
        }
        info("Привет! Я Вась AI.");
        if (key().isEmpty())
            info("Нужен ключ. Бесплатный: console.groq.com. Потом напиши /key ТВОЙ_КЛЮЧ");
    }

    private static String key() { return settings.getProperty("key", ""); }

    private static void info(String text) { messages.add(new Msg("info", text)); }

    private static void save() {
        try (OutputStream out = Files.newOutputStream(FILE)) {
            settings.store(out, "Vas AI - do not share this file");
        } catch (IOException e) {
            info("Не удалось сохранить настройки");
        }
    }

    static void send(String text) {
        if (text.startsWith("/")) {
            command(text);
            return;
        }
        if (waiting) return;
        if (key().isEmpty()) {
            info("Сначала напиши /key ТВОЙ_КЛЮЧ");
            return;
        }
        messages.add(new Msg("user", text));
        while (messages.size() > 60) messages.remove(0);

        JsonArray history = new JsonArray();
        history.add(json("system", "Ты Вась AI, помощник внутри мода Gazyava Visual для Minecraft. "
            + "Отвечай по-русски, коротко, простым текстом без разметки."));
        List<Msg> talk = messages.stream().filter(m -> !m.role.equals("info")).toList();
        for (Msg m : talk.subList(Math.max(0, talk.size() - 10), talk.size())) history.add(json(m.role, m.text));
        JsonObject body = new JsonObject();
        body.addProperty("model", settings.getProperty("model", DEFAULT_MODEL));
        body.add("messages", history);

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(settings.getProperty("url", DEFAULT_URL)))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "GazyavaVisual/2.6.1")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + key())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        } catch (IllegalArgumentException e) {
            info("Неверный адрес или ключ");
            return;
        }
        waiting = true;
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .whenComplete((response, error) -> Minecraft.getInstance().execute(() -> answer(response, error)));
    }

    private static void answer(HttpResponse<String> response, Throwable error) {
        waiting = false;
        if (error != null) {
            info("Нет связи с сервисом");
            return;
        }
        int status = response.statusCode();
        if (status != 200) {
            info(status == 403 ? "403: сервис отказал в доступе. Возможно, он не работает в твоей стране или сети. Другой сервис: /url"
                : status == 401 ? "Ключ не подошёл" : status == 429 ? "Слишком часто, подожди немного"
                : "Ошибка сервиса " + status + (status == 404 ? " (проверь /model и /url)" : ""));
            return;
        }
        try {
            String text = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("choices")
                .get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString().trim();
            messages.add(new Msg("assistant", text.length() > 2000 ? text.substring(0, 2000) : text));
        } catch (RuntimeException e) {
            info("Сервис прислал непонятный ответ");
        }
    }

    private static JsonObject json(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private static void command(String line) {
        String[] parts = line.split("\\s+", 2);
        String value = parts.length > 1 ? parts[1].trim() : "";
        switch (parts[0]) {
            case "/key" -> {
                settings.setProperty("key", value);
                save();
                info(value.isEmpty() ? "Ключ удалён" : "Ключ сохранён");
            }
            case "/model" -> {
                if (value.isEmpty()) settings.remove("model");
                else settings.setProperty("model", value);
                save();
                info("Модель: " + settings.getProperty("model", DEFAULT_MODEL));
            }
            case "/url" -> {
                if (!value.isEmpty() && !value.startsWith("https://")) {
                    info("Адрес должен начинаться с https://");
                    return;
                }
                if (value.isEmpty()) settings.remove("url");
                else settings.setProperty("url", value);
                settings.remove("key"); // старый ключ не отправляем на новый адрес
                save();
                info("Адрес изменён. Введи ключ заново: /key");
            }
            case "/clear" -> messages.clear();
            default -> info("Команды: /key /model /url /clear");
        }
    }
}
