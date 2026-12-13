package ru.gazyava.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** YouTube Music: поиск, плейлисты по ссылке, очередь, избранное и мини-плеер поверх игры. */
final class Music {
    record Song(String id, String title, String artist) {}

    static final List<Song> favorites = new ArrayList<>();
    static List<Song> queue = new ArrayList<>();
    static int index = -1;
    static boolean shuffle;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("misery-music.txt");
    private static final Pattern LIST = Pattern.compile("[?&]list=([A-Za-z0-9_-]+)");
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36";

    static void play(List<Song> list, int i) {
        if (i < 0 || i >= list.size()) return;
        queue = new ArrayList<>(list);
        index = i;
        Video.play(queue.get(i).id(), 0, true);
    }

    static Song now() {
        Video v = Video.current;
        return v != null && v.music && index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    static void step(int delta) {
        if (queue.isEmpty()) return;
        int next = shuffle && queue.size() > 1
            ? (index + 1 + (int) (Math.random() * (queue.size() - 1))) % queue.size()
            : Math.floorMod(index + delta, queue.size());
        play(queue, next);
    }

    static void tick() {
        Video v = Video.current;
        if (v != null && v.music && v.ended) step(1);
    }

    // ---------- поиск ----------

    /** Ссылка на плейлист или ролик либо название песни. Долгий запрос — звать не из потока игры. */
    static List<Song> search(String query) throws Exception {
        var list = LIST.matcher(query);
        if (list.find()) return request("browse", "browseId", "VL" + list.group(1), null);
        String id = YouTube.id(query);
        if (id != null && query.contains("/")) return List.of(new Song(id, "Трек по ссылке", ""));
        var found = request("search", "query", query, "EgWKAQIIAWoMEA4QChADEAQQCRAF"); // только песни
        return found.isEmpty() ? request("search", "query", query, null) : found;
    }

    private static List<Song> request(String method, String key, String value, String params) throws Exception {
        String version = "1.20261201.01.00";
        JsonObject client = new JsonObject(), context = new JsonObject(), body = new JsonObject();
        client.addProperty("clientName", "WEB_REMIX");
        client.addProperty("clientVersion", version);
        client.addProperty("hl", "ru");
        context.add("client", client);
        body.add("context", context);
        body.addProperty(key, value);
        if (params != null) body.addProperty("params", params);
        var out = new ArrayList<Song>();
        walk(YouTube.post(method, body, UA, 67, version, null), out);
        return out;
    }

    private static void walk(JsonElement e, List<Song> out) {
        if (e.isJsonArray()) for (var x : e.getAsJsonArray()) walk(x, out);
        if (!e.isJsonObject()) return;
        for (var entry : e.getAsJsonObject().entrySet()) {
            if (!entry.getKey().equals("musicResponsiveListItemRenderer")) walk(entry.getValue(), out);
            else {
                JsonObject row = entry.getValue().getAsJsonObject();
                String id = videoId(row.has("playlistItemData") ? row.get("playlistItemData") : row);
                if (id != null) out.add(new Song(id, column(row, 0), column(row, 1)));
            }
        }
    }

    private static String videoId(JsonElement e) {
        if (e.isJsonObject()) {
            var o = e.getAsJsonObject();
            if (o.has("videoId")) return o.get("videoId").getAsString();
            for (var entry : o.entrySet()) {
                String id = videoId(entry.getValue());
                if (id != null) return id;
            }
        } else if (e.isJsonArray())
            for (var x : e.getAsJsonArray()) {
                String id = videoId(x);
                if (id != null) return id;
            }
        return null;
    }

    private static String column(JsonObject row, int i) {
        try {
            JsonArray runs = row.getAsJsonArray("flexColumns").get(i).getAsJsonObject()
                .getAsJsonObject("musicResponsiveListItemFlexColumnRenderer").getAsJsonObject("text").getAsJsonArray("runs");
            var s = new StringBuilder();
            for (var r : runs) s.append(r.getAsJsonObject().get("text").getAsString());
            return s.toString().replace('\t', ' ').replace('\n', ' ');
        } catch (RuntimeException e) {
            return "";
        }
    }

    // ---------- избранное ----------

    static boolean isFavorite(Song s) { return favorites.stream().anyMatch(f -> f.id().equals(s.id())); }

    static void toggle(Song s) {
        if (!favorites.removeIf(f -> f.id().equals(s.id()))) favorites.add(s);
        try {
            Files.write(FILE, favorites.stream().map(f -> f.id() + "\t" + f.title() + "\t" + f.artist()).toList());
        } catch (IOException ignored) {
            // не записалось — не страшно
        }
    }

    static void load() {
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                String[] p = line.split("\t", -1);
                if (p.length >= 3) favorites.add(new Song(p[0], p[1], p[2]));
            }
        } catch (IOException ignored) {
            // нет файла — нет избранного
        }
    }

    // ---------- мини-плеер ----------

    private static final int W = 160, H = 30;
    private static int x = 8, y = 8;
    private static boolean drag, shown;
    private static double grabX, grabY;

    static void panel(GuiGraphicsExtractor g, Video v) {
        Minecraft mc = Minecraft.getInstance();
        shown = !Module.WATERMARK.enabled || Layout.editing() || Compat.screen(mc) instanceof YouTubeScreen;
        if (!shown) return;
        if (drag) {
            x = (int) (mc.mouseHandler.getScaledXPos(mc.getWindow()) - grabX);
            y = (int) (mc.mouseHandler.getScaledYPos(mc.getWindow()) - grabY);
            if (Compat.screen(mc) == null) drag = false;
        }
        x = Math.max(0, Math.min(x, g.guiWidth() - W));
        y = Math.max(0, Math.min(y, g.guiHeight() - H));
        Hud.round(g, x, y, W, H, 0xE8111117);
        Song s = now();
        String name = s == null || s.title().startsWith("Трек по") ? v.title : s.title();
        g.text(mc.font, Hud.t(Ui.fit(mc.font, v.status.isEmpty() ? "♫ " + name : v.status, W - 10)), x + 5, y + 4, Hud.TEXT, false);
        String[] keys = {"⏮", v.paused ? "▶" : "⏸", "⏭", "-", "+", "✕"};
        for (int i = 0; i < 6; i++) g.text(mc.font, keys[i], x + 6 + i * 14, y + 17, Config.accent(255), false);
        var time = Hud.t(time(v.clock) + " / " + time(v.length));
        g.text(mc.font, time, x + W - 4 - mc.font.width(time), y + 17, Hud.MUTED, false);
        if (v.length > 0) g.fill(x + 4, y + H - 2, x + 4 + (int) ((W - 8) * Math.min(1, v.clock / v.length)), y + H - 1, Config.accent(255));
    }

    static String time(double seconds) {
        int s = (int) seconds;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    static boolean press(double mx, double my) {
        Video v = Video.current;
        if (!shown || v == null || mx < x || mx >= x + W || my < y || my >= y + H) return false;
        if (my >= y + 14 && mx >= x + 4 && mx < x + 4 + 6 * 14) control((int) (mx - x - 4) / 14);
        else {
            drag = true;
            grabX = mx - x;
            grabY = my - y;
        }
        return true;
    }

    /** 0 назад, 1 пауза, 2 вперёд, 3 тише, 4 громче, 5 выключить. */
    static void control(int button) {
        Video v = Video.current;
        switch (button) {
            case 0 -> step(-1);
            case 1 -> { if (v != null) v.paused = !v.paused; }
            case 2 -> step(1);
            case 3 -> Video.volume = Math.max(0, Video.volume - 0.1f);
            case 4 -> Video.volume = Math.min(1, Video.volume + 0.1f);
            default -> Video.close();
        }
    }

    static void release() { drag = false; }
}
