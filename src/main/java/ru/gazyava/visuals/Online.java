package ru.gazyava.visuals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/** Счётчик «сколько игроков с модом». Работает только при включённом модуле. Ник и UUID не отправляются. */
final class Online {
    /** Адрес сервера из папки server/. Пусто — сервер ещё не запущен. */
    private static final String SERVER = "";
    private static final String SESSION = UUID.randomUUID().toString();
    private static HttpClient client;
    private static long last;
    private static volatile int count = -1;
    private static volatile boolean failed;

    static void tick() {
        long now = System.currentTimeMillis();
        if (!Module.ONLINE.enabled || SERVER.isEmpty() || now - last < 60_000) return;
        last = now;
        if (client == null) client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var request = HttpRequest.newBuilder(URI.create(SERVER + "/ping?id=" + SESSION))
            .timeout(Duration.ofSeconds(60)).header("User-Agent", "GazyavaVisual").build();
        client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                if (error == null && response.statusCode() == 200) {
                    count = Integer.parseInt(response.body().trim());
                    failed = false;
                } else failed = true;
            } catch (NumberFormatException e) {
                failed = true;
            }
        });
    }

    static String label() {
        if (SERVER.isEmpty()) return "Онлайн: сервер не подключён";
        if (failed) return "Онлайн: нет связи";
        return count < 0 ? "Онлайн: …" : "Онлайн с модом: " + count;
    }
}
