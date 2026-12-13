package ru.gazyava.visuals;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Обмен косметикой между игроками с модом через общий канал ntfy.sh: ник и выбранные вещи. */
final class Share {
    /** Одна вещь: вид, размер, высота, цвет и был ли он выбран вручную. */
    record Item(int mode, float size, float height, int color, boolean custom) {}

    static final Module[] SHARED = {Module.HAT3D, Module.WINGS, Module.CAPE, Module.SCARF, Module.PET,
        Module.HALO, Module.ELYTRA};

    private record Look(Map<Module, Item> items, long time) {}

    private static final String URL = "https://ntfy.sh/misery-client-cosmetics-v1";
    private static final long HEARTBEAT = 30 * 60_000L, FRESH = 2 * 60 * 60L;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Map<String, Look> looks = new ConcurrentHashMap<>();

    private static String sent = "";
    private static long sentAt, polledAt;
    private static volatile String since = "2h";
    private static volatile boolean polling;

    static Item own(Module m) {
        int color = 0xFF000000 | Config.rgb(m.color < 0 ? Config.theme : m.color);
        return new Item(m.mode, m.size, m.height, color, m.color >= 0);
    }

    /** Что надето на игроке: у себя из настроек, у других из канала. */
    static Map<Module, Item> of(String name, boolean self) {
        if (self) {
            Map<Module, Item> items = new java.util.EnumMap<>(Module.class);
            for (Module m : SHARED) if (m.enabled) items.put(m, own(m));
            return items;
        }
        if (!Module.SHARE.enabled) return Map.of();
        Look look = looks.get(name.toLowerCase(Locale.ROOT));
        return look == null || System.currentTimeMillis() / 1000 - look.time > FRESH ? Map.of() : look.items;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || !Module.SHARE.enabled) {
            sent = "";
            return;
        }
        long now = System.currentTimeMillis();
        String message = encode(mc.player.getName().getString());
        if (!message.equals(sent) && now - sentAt > 15_000 || now - sentAt > HEARTBEAT) {
            sent = message;
            sentAt = now;
            HTTP.sendAsync(HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(message)).build(), HttpResponse.BodyHandlers.discarding())
                .whenComplete((r, error) -> {
                    // не дошло: повторить через минуту
                    if (error != null || r.statusCode() != 200) mc.execute(() -> {
                        sent = "";
                        sentAt = System.currentTimeMillis() + 45_000;
                    });
                });
        }
        if (!polling && now - polledAt > 20_000) {
            polledAt = now;
            polling = true;
            HTTP.sendAsync(HttpRequest.newBuilder(URI.create(URL + "/json?poll=1&since=" + since))
                    .timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofString())
                .whenComplete((r, error) -> {
                    if (error == null && r.statusCode() == 200) r.body().lines().forEach(Share::receive);
                    polling = false;
                });
        }
    }

    private static String encode(String name) {
        StringBuilder s = new StringBuilder("mc1|").append(name).append('|');
        for (Module m : SHARED) {
            if (!m.enabled) continue;
            Item i = own(m);
            s.append(m.name()).append(',').append(i.mode).append(',').append(i.size).append(',').append(i.height)
                .append(',').append(i.color).append(',').append(i.custom).append(';');
        }
        return s.toString();
    }

    /** Одна строка ответа ntfy. Канал открытый, поэтому всё проверяется, мусор пропускается. */
    private static void receive(String line) {
        try {
            var json = JsonParser.parseString(line).getAsJsonObject();
            if (!json.get("event").getAsString().equals("message")) return;
            since = json.get("id").getAsString();
            String[] parts = json.get("message").getAsString().split("\\|", -1);
            if (parts.length != 3 || !parts[0].equals("mc1") || !parts[1].matches("[A-Za-z0-9_]{1,16}")) return;
            Map<Module, Item> items = new java.util.EnumMap<>(Module.class);
            for (String piece : parts[2].split(";")) {
                String[] f = piece.split(",");
                if (f.length != 6) continue;
                for (Module m : SHARED) {
                    if (!m.name().equals(f[0])) continue;
                    int mode = Integer.parseInt(f[1]);
                    if (mode < 0 || mode >= m.modes.length) continue;
                    items.put(m, new Item(mode, unit(f[2]), unit(f[3]), Integer.parseInt(f[4]), Boolean.parseBoolean(f[5])));
                }
            }
            looks.put(parts[1].toLowerCase(Locale.ROOT), new Look(items, json.get("time").getAsLong()));
        } catch (RuntimeException e) {
            // чужое или битое сообщение
        }
    }

    private static float unit(String text) {
        float v = Float.parseFloat(text);
        return v >= 0f && v <= 1f ? v : 0.5f;
    }
}
