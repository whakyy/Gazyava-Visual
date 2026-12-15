package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Друзья и метки мира: хранение, сохранение в файл, уведомления о входе друзей. */
public final class Social {
    record Mark(String name, double x, double y, double z, String dim, String item) {}

    record Seen(String name, double x, double y, double z, String dim, float hp, float maxHp,
                List<ItemStack> items, String effects, long time, boolean live) {}

    static final java.util.Map<String, Seen> seen = new java.util.HashMap<>();
    static final net.minecraft.world.entity.EquipmentSlot[] SLOTS = {
        net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
        net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET,
        net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.OFFHAND};

    /** Что известно о друге: если он рядом, то живые данные, иначе последние виденные. */
    static Seen info(Minecraft mc, String name) {
        if (mc.level != null)
            for (var p : mc.level.players())
                if (p.getName().getString().equalsIgnoreCase(name) && p != mc.player) return capture(mc, p, true);
        return seen.get(name.toLowerCase(java.util.Locale.ROOT));
    }

    private static Seen capture(Minecraft mc, net.minecraft.world.entity.player.Player p, boolean live) {
        List<ItemStack> items = new ArrayList<>();
        for (var slot : SLOTS) items.add(p.getItemBySlot(slot).copy());
        StringBuilder fx = new StringBuilder();
        for (var e : p.getActiveEffects()) {
            if (fx.length() > 0) fx.append(", ");
            fx.append(e.getEffect().value().getDisplayName().getString());
            if (e.getAmplifier() > 0) fx.append(' ').append(e.getAmplifier() + 1);
        }
        return new Seen(p.getName().getString(), p.getX(), p.getY(), p.getZ(), mc.level.dimension().toString(),
            p.getHealth(), p.getMaxHealth(), items, fx.toString(), System.currentTimeMillis(), live);
    }

    static final List<String> friends = new ArrayList<>();
    static final List<Mark> marks = new ArrayList<>();
    static final Set<String> online = new HashSet<>();
    static final String[] ITEMS = {"diamond", "emerald", "gold", "redstone", "pearl", "book", "chest", "compass",
        "clock", "torch", "sword", "apple", "tnt", "obsidian", "crystal", "pickaxe"};
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-social.txt");
    private static boolean firstScan = true;

    static ItemStack stack(String key) {
        return new ItemStack(switch (key) {
            case "diamond" -> Items.DIAMOND;
            case "emerald" -> Items.EMERALD;
            case "gold" -> Items.GOLD_INGOT;
            case "redstone" -> Items.REDSTONE;
            case "pearl" -> Items.ENDER_PEARL;
            case "book" -> Items.BOOK;
            case "chest" -> Items.CHEST;
            case "compass" -> Items.COMPASS;
            case "clock" -> Items.CLOCK;
            case "torch" -> Items.TORCH;
            case "sword" -> Items.DIAMOND_SWORD;
            case "apple" -> Items.GOLDEN_APPLE;
            case "tnt" -> Items.TNT;
            case "obsidian" -> Items.OBSIDIAN;
            case "crystal" -> Items.END_CRYSTAL;
            default -> Items.DIAMOND_PICKAXE;
        });
    }

    /** Тиммейт: игрок из твоей команды (scoreboard team) или друг из списка. */
    static boolean isTeammate(net.minecraft.world.entity.player.Player p) {
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (me == null || p == me) return false;
        return me.isAlliedTo(p) || isFriend(p.getName().getString());
    }

    static boolean isFriend(String name) {
        for (String f : friends) if (f.equalsIgnoreCase(name)) return true;
        return false;
    }

    static boolean addFriend(String name) {
        name = clean(name);
        if (name.isEmpty() || isFriend(name)) return false;
        friends.add(name);
        save();
        return true;
    }

    static void removeFriend(String name) {
        friends.removeIf(f -> f.equalsIgnoreCase(name));
        save();
    }

    static void addMark(Mark m) {
        marks.add(m);
        Module.MARKS.enabled = true;
        save();
        Config.save();
    }

    static void removeMark(int i) {
        if (i >= 0 && i < marks.size()) marks.remove(i);
        save();
    }

    static String clean(String s) { return s.replaceAll("[\\t\\r\\n]", "").trim(); }

    static String dimName(String dim) {
        return dim.contains("the_nether") ? "Незер" : dim.contains("the_end") ? "Энд" : "Мир";
    }

    static boolean isOnline(String friend) {
        for (String n : online) if (n.equalsIgnoreCase(friend)) return true;
        return false;
    }

    /** Раз в секунду смотрим, кто из друзей в сети, и говорим, когда кто-то зашёл. */
    static void tick(Minecraft mc, int ticks) {
        if (ticks % 20 != 0) return;
        Set<String> now = new HashSet<>();
        if (mc.getConnection() != null)
            for (var info : mc.getConnection().getOnlinePlayers()) now.add(info.getProfile().name());
        for (String n : now)
            if (Module.FRIEND_JOIN.enabled && !firstScan && !online.contains(n) && isFriend(n)) Hud.notify("Друг " + n + " зашёл");
        if (mc.level != null)
            for (var p : mc.level.players())
                if (p != mc.player && isFriend(p.getName().getString()))
                    seen.put(p.getName().getString().toLowerCase(java.util.Locale.ROOT), capture(mc, p, false));
        online.clear();
        online.addAll(now);
        firstScan = false;
    }

    static void load() {
        friends.clear();
        marks.clear();
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                String[] p = line.split("\t");
                if (p[0].equals("F") && p.length >= 2) friends.add(p[1]);
                else if (p[0].equals("M") && p.length >= 7)
                    marks.add(new Mark(p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]), p[5], p[6]));
            }
        } catch (IOException | RuntimeException ignored) {
            // битый файл не должен ломать запуск
        }
    }

    static void save() {
        List<String> out = new ArrayList<>();
        for (String f : friends) out.add("F\t" + f);
        for (Mark m : marks) out.add("M\t" + m.name + "\t" + m.x + "\t" + m.y + "\t" + m.z + "\t" + m.dim + "\t" + m.item);
        try {
            Files.write(FILE, out);
        } catch (IOException ignored) {
            // не записалось — не страшно
        }
    }
}
