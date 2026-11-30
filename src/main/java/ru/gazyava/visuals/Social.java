package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Друзья и метки координат; хранятся только на этом устройстве. */
final class Social {
    record Mark(String place, int x, int y, int z, String name, String item) {}

    private static final Path DIR = FabricLoader.getInstance().getConfigDir();
    private static final Path FRIENDS_FILE = DIR.resolve("gazyavavisual-friends.txt");
    private static final Path MARKS_FILE = DIR.resolve("gazyavavisual-marks.txt");
    static final List<String> friends = new ArrayList<>(read(FRIENDS_FILE));
    private static final List<Mark> marks = new ArrayList<>();
    private static final Set<String> wasOnline = new HashSet<>();
    private static Object connection;
    private static int ticks;

    static {
        for (String line : read(MARKS_FILE)) {
            String[] p = line.split("\t", 6);
            if (p.length < 5) continue;
            try {
                marks.add(new Mark(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), p[4],
                    p.length > 5 ? p[5] : "minecraft:compass"));
            } catch (NumberFormatException e) {
                System.err.println("[GazyavaVisual] bad mark: " + line);
            }
        }
    }

    private static List<String> read(Path file) {
        try {
            return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] read: " + e);
            return List.of();
        }
    }

    private static void write(Path file, List<String> lines) {
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Hud.notify("Не удалось сохранить");
        }
    }

    static void addFriend(String nick) {
        if (!nick.matches("\\.?\\w{2,16}")) {
            Hud.notify("Это не похоже на ник");
            return;
        }
        if (friends.stream().anyMatch(nick::equalsIgnoreCase)) return;
        friends.add(nick);
        write(FRIENDS_FILE, friends);
    }

    static void removeFriend(String nick) {
        friends.remove(nick);
        write(FRIENDS_FILE, friends);
    }

    /** Пинг игрока на текущем сервере или -1, если его там нет. */
    static int ping(String nick) {
        var net = Minecraft.getInstance().getConnection();
        if (net == null) return -1;
        for (var info : net.getOnlinePlayers())
            if (nick.equalsIgnoreCase(info.getProfile().name())) return Math.max(0, info.getLatency());
        return -1;
    }

    static boolean online(String nick) { return ping(nick) >= 0; }

    static boolean isFriend(String nick) { return friends.stream().anyMatch(nick::equalsIgnoreCase); }

    /** Остальные игроки сервера, которых можно добавить в друзья. */
    static List<String> others() {
        Minecraft mc = Minecraft.getInstance();
        var net = mc.getConnection();
        if (net == null || mc.player == null) return List.of();
        String self = mc.player.getGameProfile().name();
        return net.getOnlinePlayers().stream().map(info -> info.getProfile().name())
            .filter(n -> n.matches("\\.?\\w{2,16}") && !n.equalsIgnoreCase(self) && !isFriend(n))
            .sorted(String.CASE_INSENSITIVE_ORDER).limit(100).toList();
    }

    /** Раз в секунду сообщает, что друг зашёл на сервер. */
    static void tick(Minecraft mc) {
        if (++ticks % 20 != 0) return;
        Object now = mc.getConnection();
        boolean fresh = now != connection;
        if (fresh) {
            connection = now;
            wasOnline.clear();
            ticks = -80; // даём списку игроков загрузиться
            return;
        }
        for (String nick : friends) {
            if (!online(nick)) {
                if (wasOnline.remove(nick)) Hud.notify(nick + " вышел");
            } else if (wasOnline.add(nick)) Hud.notify(nick + " в сети");
        }
    }

    private static String place() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "";
        var server = mc.getCurrentServer();
        return (server == null ? "local" : server.ip) + " " + mc.level.dimension();
    }

    /** Метки текущего сервера и измерения. */
    static List<Mark> marks() {
        String here = place();
        return marks.stream().filter(m -> m.place.equals(here)).toList();
    }

    /** Создаёт метку в этом мире и измерении или заменяет old. */
    static void saveMark(Mark old, String name, int x, int y, int z, String item) {
        Mark mark = new Mark(old == null ? place() : old.place, x, y, z, name.replace('\t', ' '), item);
        int index = old == null ? -1 : marks.indexOf(old);
        if (index < 0) marks.add(mark);
        else marks.set(index, mark);
        saveMarks();
    }

    static void removeMark(Mark mark) {
        marks.remove(mark);
        saveMarks();
    }

    private static void saveMarks() {
        write(MARKS_FILE, marks.stream()
            .map(m -> m.place + "\t" + m.x + "\t" + m.y + "\t" + m.z + "\t" + m.name + "\t" + m.item).toList());
    }
}
