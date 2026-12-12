package ru.gazyava.visuals;

import com.google.gson.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Прогноз погоды в Воронеже (open-meteo.com), обновляется раз в 10 минут. */
final class Weather {
    private Weather() {}

    record Day(String name, int code, int max, int min, int rain) {}
    record Data(int temp, int feels, int humidity, int wind, int code, List<Day> days) {}

    private static final String URL = "https://api.open-meteo.com/v1/forecast?latitude=51.67&longitude=39.18"
        + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code"
        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
        + "&timezone=Europe%2FMoscow&wind_speed_unit=ms";
    private static final String[] WEEK = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    static volatile Data data;
    static volatile boolean failed;
    private static volatile long triedAt;

    static void update(boolean force) {
        long now = System.currentTimeMillis();
        if (now - triedAt < (force ? 3_000 : data == null ? 60_000 : 600_000)) return;
        triedAt = now;
        Thread t = new Thread(() -> {
            try {
                HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).build(),
                    HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() != 200) throw new java.io.IOException("ошибка " + r.statusCode());
                data = parse(r.body());
                failed = false;
            } catch (Exception e) {
                failed = true;
                System.err.println("[MiseryClient] weather: " + e);
            }
        }, "misery-weather");
        t.setDaemon(true);
        t.start();
    }

    private static Data parse(String body) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        JsonObject c = root.getAsJsonObject("current"), d = root.getAsJsonObject("daily");
        List<Day> days = new ArrayList<>();
        for (int i = 0; i < d.getAsJsonArray("time").size(); i++) {
            LocalDate date = LocalDate.parse(d.getAsJsonArray("time").get(i).getAsString());
            days.add(new Day(i == 0 ? "Сегодня" : WEEK[date.getDayOfWeek().getValue() - 1] + " " + date.getDayOfMonth(),
                at(d, "weather_code", i), at(d, "temperature_2m_max", i), at(d, "temperature_2m_min", i),
                at(d, "precipitation_probability_max", i)));
        }
        return new Data(round(c.get("temperature_2m")), round(c.get("apparent_temperature")),
            round(c.get("relative_humidity_2m")), round(c.get("wind_speed_10m")), round(c.get("weather_code")), days);
    }

    private static int at(JsonObject o, String key, int i) { return round(o.getAsJsonArray(key).get(i)); }

    private static int round(JsonElement e) { return e == null || e.isJsonNull() ? 0 : Math.round(e.getAsFloat()); }

    static String degrees(int t) { return (t > 0 ? "+" : "") + t + "°"; }

    static String text(int code) {
        if (code == 0) return "Ясно";
        if (code <= 2) return "Облачно с прояснениями";
        if (code == 3) return "Пасмурно";
        if (code <= 48) return "Туман";
        if (code <= 57) return "Морось";
        if (code <= 67) return "Дождь";
        if (code <= 77) return "Снег";
        if (code <= 82) return "Ливень";
        if (code <= 86) return "Снегопад";
        return "Гроза";
    }

    static String icon(int code) {
        if (code <= 1) return "☀";
        if (code <= 48) return "☁";
        if (code <= 67 || code >= 80 && code <= 82) return "☂";
        if (code <= 86) return "❄";
        return "⚡";
    }

    static String chip() {
        update(false);
        Data d = data;
        return d == null ? "Воронеж: погода" : "Воронеж " + icon(d.code()) + " " + degrees(d.temp());
    }
}
