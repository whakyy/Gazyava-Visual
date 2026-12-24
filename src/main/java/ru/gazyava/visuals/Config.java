package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

public final class Config {
    public static final String[] THEMES = {"Белый", "Голубой", "Мята", "Лаванда", "Персик", "Красный", "Золото", "Фиолет", "Свой"};
    private static final int[] COLORS = {0xE8E8EC, 0x8AB4F8, 0x8FD8B8, 0xB9A7F0, 0xF2B391, 0xFF5A6A, 0xF5C451, 0x9D6BFF};
    public static int theme = 0, bg = 0;
    static final java.util.Set<String> favServers = new java.util.LinkedHashSet<>();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-v2.properties");

    /** Акцент темы, alpha 0..255. */
    public static int accent(int alpha) {
        return (alpha << 24) | rgb(override >= 0 ? override : theme);
    }

    /** Цвет отдельного эффекта на время его отрисовки; -1 — цвет темы. */
    static int override = -1;

    static int rgb(int index) {
        return index < COLORS.length ? COLORS[index] : hsb(Opt.HUE.value);
    }

    static int hsb(float hue) {
        return java.awt.Color.HSBtoRGB(hue, Opt.SAT.value, 1f) & 0xFFFFFF;
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(FILE)) {
            p.load(in);
            apply(p);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[GazyavaVisual] config load: " + e);
        }
    }

    /** Применяет настройки; бросает NumberFormatException на битых значениях. */
    static void apply(Properties p) {
            for (Module m : Module.values())
                m.enabled = Boolean.parseBoolean(p.getProperty(m.name(), String.valueOf(m.enabled)));
            for (Module m : Module.values())
                if (m.modes.length > 0)
                    m.mode = Math.floorMod(Integer.parseInt(p.getProperty(m.name() + ".mode", "0")), m.modes.length);
            for (Module m : Module.values()) {
                String f = p.getProperty(m.name() + ".flags", "");
                if (m.flags.length > 0 && f.length() == m.flags.length)
                    for (int i = 0; i < f.length(); i++) m.flagOn[i] = f.charAt(i) == '1';
            }
            for (Layout l : Layout.values()) {
                l.fx = Float.parseFloat(p.getProperty(l.name() + ".x", String.valueOf(l.fx)));
                l.fy = Float.parseFloat(p.getProperty(l.name() + ".y", String.valueOf(l.fy)));
            }
            for (Opt o : Opt.values())
                o.value = Math.max(0f, Math.min(1f,
                    Float.parseFloat(p.getProperty("opt." + o.name(), String.valueOf(o.def)))));
            for (Module m : Module.values()) {
                m.size = Float.parseFloat(p.getProperty(m.name() + ".size", String.valueOf(m.size)));
                m.height = Float.parseFloat(p.getProperty(m.name() + ".height", "0.5"));
                int c = Integer.parseInt(p.getProperty(m.name() + ".color", "-1"));
                m.color = c >= -1 && c < THEMES.length ? c : -1;
            }
            migrate(p);
            bg = Math.floorMod(Integer.parseInt(p.getProperty("menuBg", "0")), Ui.BACKGROUNDS.length);
            favServers.clear();
            for (String n : p.getProperty("favServers", "").split(",")) if (!n.isEmpty()) favServers.add(n);
            favorites.clear();
            for (String n : p.getProperty("favorites", "").split(",")) if (!n.isEmpty()) favorites.add(n);
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
    }

    /** Старые отдельные модули стали галочками внутри одного. */
    private static void migrate(Properties p) {
        if (Boolean.parseBoolean(p.getProperty("AUTO_MELON", "false")) && !p.containsKey("AUTO_FARM.migrated")) {
            Module.AUTO_FARM.enabled = true;
            Module.AUTO_FARM.mode = 1;
        }
        if (!p.containsKey("TEAM") && (p.containsKey("TEAM_OUTLINE") || p.containsKey("TEAM_ARMOR"))) {
            boolean outline = Boolean.parseBoolean(p.getProperty("TEAM_OUTLINE", "false"));
            boolean armor = Boolean.parseBoolean(p.getProperty("TEAM_ARMOR", "false"));
            Module.TEAM.enabled = outline || armor;
            Module.TEAM.flagOn[0] = outline;
            Module.TEAM.flagOn[1] = armor;
            int c = Integer.parseInt(p.getProperty("TEAM_OUTLINE.color", "-1"));
            Module.TEAM.color = c >= -1 && c < THEMES.length ? c : -1;
        }
        if (!p.containsKey("SWAP") && (p.containsKey("SWAP_TOTEM") || p.containsKey("SWAP_ELYTRA"))) {
            boolean totem = Boolean.parseBoolean(p.getProperty("SWAP_TOTEM", "false"));
            boolean elytra = Boolean.parseBoolean(p.getProperty("SWAP_ELYTRA", "false"));
            Module.SWAP.enabled = totem || elytra;
            Module.SWAP.flagOn[0] = totem;
            Module.SWAP.flagOn[1] = elytra;
        }
    }

    public static void save() {
        Properties p = snapshot();
        try (OutputStream out = Files.newOutputStream(FILE)) {
            p.store(out, "Misery Client");
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] config save: " + e);
        }
    }

    static final java.util.Set<String> favorites = new java.util.LinkedHashSet<>();

    static Properties snapshot() {
        Properties p = new Properties();
        for (Module m : Module.values()) p.setProperty(m.name(), String.valueOf(m.enabled));
        for (Module m : Module.values()) p.setProperty(m.name() + ".mode", String.valueOf(m.mode));
        for (Layout l : Layout.values()) {
            p.setProperty(l.name() + ".x", String.valueOf(l.fx));
            p.setProperty(l.name() + ".y", String.valueOf(l.fy));
        }
        for (Opt o : Opt.values()) p.setProperty("opt." + o.name(), String.valueOf(o.value));
        for (Module m : Module.values()) {
            if (m.flags.length == 0) continue;
            StringBuilder bits = new StringBuilder();
            for (boolean on : m.flagOn) bits.append(on ? '1' : '0');
            p.setProperty(m.name() + ".flags", bits.toString());
        }
        for (Module m : Module.values()) {
            if (!m.styled() && m != Module.ATTACK_AURA) continue;
            p.setProperty(m.name() + ".size", String.valueOf(m.size));
            p.setProperty(m.name() + ".height", String.valueOf(m.height));
            p.setProperty(m.name() + ".color", String.valueOf(m.color));
        }
        p.setProperty("theme", String.valueOf(theme));
        p.setProperty("menuBg", String.valueOf(bg));
        p.setProperty("favServers", String.join(",", favServers));
        p.setProperty("favorites", String.join(",", favorites));
        return p;
    }
}
