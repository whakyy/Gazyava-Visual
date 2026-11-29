package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

public final class Config {
    public static final String[] THEMES = {"Радуга", "Киберпанк", "Лава", "Океан", "Токсик"};
    private static final int[][] COLORS = {
        {}, {0xFF2BD6, 0x22E5FF}, {0xFF3B1F, 0xFFC72B}, {0x2B6BFF, 0x2BFFD0}, {0x7CFF2B, 0xE8FF2B}
    };
    public static int theme = 0;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual.properties");

    /** Цвет темы: offset сдвигает волну, alpha 0..255. */
    public static int color(int offset, int alpha) {
        float t = (System.currentTimeMillis() % 4000L) / 4000f + offset / 360f;
        t -= (float) Math.floor(t);
        int rgb;
        if (theme == 0) {
            rgb = java.awt.Color.HSBtoRGB(t, 0.75f, 1f) & 0xFFFFFF;
        } else {
            float k = 1f - Math.abs(t * 2f - 1f);
            rgb = mix(COLORS[theme][0], COLORS[theme][1], k);
        }
        return (alpha << 24) | rgb;
    }

    private static int mix(int a, int b, float k) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return r << 16 | g << 8 | bl;
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(FILE)) {
            p.load(in);
            for (Module m : Module.values())
                m.enabled = Boolean.parseBoolean(p.getProperty(m.name(), String.valueOf(m.enabled)));
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), THEMES.length);
        } catch (IOException | NumberFormatException e) {
            System.err.println("[GazyavaVisual] config load: " + e);
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Module m : Module.values()) p.setProperty(m.name(), String.valueOf(m.enabled));
        p.setProperty("theme", String.valueOf(theme));
        try (OutputStream out = Files.newOutputStream(FILE)) {
            p.store(out, "Gazyava Visual");
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] config save: " + e);
        }
    }
}
