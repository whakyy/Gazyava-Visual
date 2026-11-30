package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Друзья и метки координат; хранятся только на этом устройстве. */
final class Social {
    record Mark(String place, int x, int y, int z, String name) {}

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
            String[] p = line.split("\t", 5);
            if (p.length < 5) continue;
            try {
                marks.add(new Mark(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), p[4]));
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

    /** Есть ли игрок в списке текущего сервера. */
    static boolean online(String nick) {
        var net = Minecraft.getInstance().getConnection();
        return net != null && net.getOnlinePlayers().stream()
            .anyMatch(info -> nick.equalsIgnoreCase(info.getProfile().name()));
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
            if (!online(nick)) wasOnline.remove(nick);
            else if (wasOnline.add(nick)) Hud.notify(nick + " в сети");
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

    static void addMark(String name) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            Hud.notify("Сначала зайди в мир");
            return;
        }
        marks.add(new Mark(place(), player.getBlockX(), player.getBlockY(), player.getBlockZ(), name.replace('\t', ' ')));
        saveMarks();
    }

    static void removeMark(Mark mark) {
        marks.remove(mark);
        saveMarks();
    }

    private static void saveMarks() {
        write(MARKS_FILE, marks.stream()
            .map(m -> m.place + "\t" + m.x + "\t" + m.y + "\t" + m.z + "\t" + m.name).toList());
    }
}
