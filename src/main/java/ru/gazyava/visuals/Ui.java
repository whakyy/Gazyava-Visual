package ru.gazyava.visuals;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Общий вид всех экранов мода: анимированный фон, кнопки, карточки. */
final class Ui {
    static final String[] BACKGROUNDS = {"Огни", "Волны", "Сетка", "Звёзды", "Градиент"};

    private Ui() {}

    /** Акцент меню: у белой темы мягкая лаванда, остальные чуть приглушены. */
    static int soft() {
        return Config.theme == 0 ? 0xFFA797F5 : Hud.mix(Config.accent(255), 0xFFB4B0C8, 0.25f);
    }

    static int alpha(int color, float k) {
        int a = Math.round((color >>> 24) * Math.max(0f, Math.min(1f, k)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** Фон вне мира выбранного стиля; в мире просто затемнение. */
    static void bg(GuiGraphicsExtractor g, int w, int h, boolean inWorld) {
        if (inWorld) {
            g.fillGradient(0, 0, w, h, 0x90000000, 0xC8000000);
            return;
        }
        long t = System.currentTimeMillis();
        int acc = Config.accent(255) & 0xFFFFFF;
        g.fillGradient(0, 0, w, h, 0xFF0B0B10, 0xFF15121F);
        g.fillGradient(0, 0, w, h / 2, (0x14 << 24) | acc, 0x00000000);
        // мягкие цветные пятна, медленно плывут по фону
        for (int i = 0; i < 3; i++) {
            int cx = (int) (w * (0.5 + 0.4 * Math.sin(t / (5200.0 + i * 1900) + i * 2.1)));
            int cy = (int) (h * (0.5 + 0.38 * Math.cos(t / (6100.0 + i * 1300) + i)));
            for (int r = 5; r >= 1; r--) Hud.round(g, cx - r * 16, cy - r * 10, r * 32, r * 20, (0x06 << 24) | acc);
        }
        switch (Config.bg) {
            case 0 -> {
                for (int i = 0; i < 30; i++) {
                    int size = 2 + i % 3;
                    int x = Math.floorMod(i * 131 + (int) (t / (90 + i % 5 * 25)), w + 20) - 10;
                    int y = h - Math.floorMod(i * 79 + (int) (t / (60 + i % 7 * 15)), h + 20) + 10;
                    int a = 20 + (int) (30 * (1 + Math.sin(t / 900.0 + i)));
                    Hud.round(g, x, y, size, size, (a << 24) | 0xFFFFFF);
                }
            }
            case 1 -> {
                for (int layer = 0; layer < 3; layer++) {
                    int color = ((0x12 + layer * 6) << 24) | acc;
                    for (int x = 0; x < w; x += 6) {
                        double s = Math.sin(x * (0.012 + layer * 0.006) + t / (1700.0 - layer * 300) + layer * 2);
                        int y = (int) (h * (0.62 + layer * 0.11) + s * (10 + layer * 4));
                        g.fill(x, y, x + 6, h, color);
                    }
                }
            }
            case 2 -> {
                int horizon = (int) (h * 0.55);
                int line = (0x50 << 24) | acc;
                double shift = (t / 1400.0) % 1.0;
                for (int k = 0; k < 12; k++) {
                    double f = (k + shift) / 12.0;
                    int y = horizon + (int) (f * f * (h - horizon));
                    g.fill(0, y, w, y + 1, alpha(line, (float) f + 0.1f));
                }
                for (int j = -10; j <= 10; j++)
                    Fx.segment(g, w / 2f + j * 6, horizon, w / 2f + j * w / 9f, h, alpha(line, 0.8f), 1f);
                g.fillGradient(0, horizon - 2, w, horizon + 14, (0x30 << 24) | acc, 0x00000000);
            }
            case 3 -> {
                for (int i = 0; i < 80; i++) {
                    int x = (i * 977) % w, y = (i * 613 + i * i * 7) % h;
                    int a = 40 + (int) (90 * (1 + Math.sin(t / 700.0 + i * 1.7)) / 2);
                    g.fill(x, y, x + 1 + i % 2, y + 1 + i % 2, (a << 24) | 0xFFFFFF);
                }
                double p = (t % 6000) / 6000.0;
                if (p < 0.25) {
                    float sx = (float) (w * (0.2 + p * 3)), sy = (float) (h * (0.1 + p * 1.4));
                    Fx.segment(g, sx, sy, sx - 26, sy - 11, (0xC0 << 24) | 0xFFFFFF, 1.2f);
                }
            }
            default -> g.fillGradient(0, h / 2, w, h, 0x00000000, (0x30 << 24) | acc);
        }
        g.fillGradient(0, h - 40, w, h, 0x00000000, 0x90000000);
    }

    static void button(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int h,
                       boolean hover, boolean primary, boolean danger) {
        int base = danger ? 0xFFC85C6C : soft();
        int color = primary || danger ? (hover ? base : alpha(base, 0.85f)) : (hover ? Hud.mix(0xFF2A2839, base, 0.3f) : 0xFF242232);
        Hud.round(g, x, y + 1, w, h, 0x38000000);
        Hud.round(g, x, y, w, h, color);
        if (w > 12) g.fill(x + 6, y + 1, x + w - 6, y + 2, 0x18FFFFFF);
        var c = Hud.t(label);
        g.text(font, c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, primary || danger ? 0xFF111117 : Hud.TEXT, false);
    }

    /** Буква на цветном круге: «аватар» сервера или мира. */
    static void avatar(GuiGraphicsExtractor g, Font font, String name, int x, int y, int size) {
        int hue = Math.floorMod(name.toLowerCase().hashCode(), 360);
        int rgb = java.awt.Color.HSBtoRGB(hue / 360f, 0.55f, 0.85f) & 0xFFFFFF;
        Hud.round(g, x, y, size, size, 0xFF000000 | rgb);
        g.fillGradient(x + 1, y + 1, x + size - 1, y + size / 2, 0x40FFFFFF, 0x00FFFFFF);
        String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase();
        var c = Hud.t(letter);
        g.text(font, c, x + (size - font.width(c)) / 2, y + (size - 8) / 2, 0xFF111117, false);
    }

    private static final java.util.Map<String, String> FITTED = new java.util.HashMap<>();

    static String fit(Font font, String s, int maxW) {
        if (FITTED.size() > 600) FITTED.clear();
        return FITTED.computeIfAbsent(Hud.scale() + ":" + maxW + ":" + s, k -> cut(font, s, maxW));
    }

    private static String cut(Font font, String s, int maxW) {
        if (font.width(Hud.t(s)) <= maxW) return s;
        while (s.length() > 1 && font.width(Hud.t(s + "…")) > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    static String ago(long millis) {
        if (millis <= 0) return "не запускался";
        LocalDate d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
        long days = LocalDate.now().toEpochDay() - d.toEpochDay();
        if (days <= 0) return "сегодня";
        if (days == 1) return "вчера";
        if (days < 31) return days + " дн. назад";
        if (days < 365) return days / 30 + " мес. назад";
        return days / 365 + " г. назад";
    }
}
