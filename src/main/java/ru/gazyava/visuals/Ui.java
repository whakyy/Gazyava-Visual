package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Общий вид всех экранов мода: анимированный фон, кнопки, карточки. */
final class Ui {
    static final String[] BACKGROUNDS = {"Тишина", "Дождь", "Волны", "Сетка", "Звёзды", "Туман", "Круги"};

    private Ui() {}

    /** Акцент меню: у белой темы мягкая лаванда, остальные чуть приглушены. */
    static int soft() {
        return Config.theme == 0 ? 0xFFA797F5 : Hud.mix(Config.accent(255), 0xFFB4B0C8, 0.25f);
    }

    static float easeBack(float t) {
        t = Math.max(0f, Math.min(1f, t)) - 1f;
        return 1f + 2.70158f * t * t * t + 1.70158f * t * t;
    }

    /** Шаг пружины: стремится к цели с лёгким перелётом. */
    static void spring(Module m, float target, float dt) {
        dt = Math.min(dt, 0.05f);
        float a = (target - m.spring) * 380f - m.springV * 22f;
        m.springV += a * dt;
        m.spring += m.springV * dt;
        if (Math.abs(target - m.spring) < 0.002f && Math.abs(m.springV) < 0.02f) { m.spring = target; m.springV = 0f; }
    }

    static int alpha(int color, float k) {
        int a = Math.round((color >>> 24) * Math.max(0f, Math.min(1f, k)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** Фон вне мира выбранного стиля; в мире просто затемнение. */
    static void bg(GuiGraphicsExtractor g, int w, int h, boolean inWorld) {
        if (inWorld) {
            g.fillGradient(0, 0, w, h, 0x70000000, 0xB0000000);
            orbs(g, w, h, 0.5f);
            return;
        }
        long t = System.currentTimeMillis();
        double a = t / 6500.0;
        float big = Math.max(w, h);
        int white = 0xFFFFFF;
        g.fillGradient(0, 0, w, h, 0xFF000000, 0xFF0D0D10);
        switch (Config.bg) {
            case 0 -> { // тихие белые пятна света на чёрном
                glow(g, (float) (w * (0.25 + 0.10 * Math.sin(a))), (float) (h * (0.30 + 0.12 * Math.cos(a * 0.8))), big * 0.55f, 0x2AFFFFFF);
                glow(g, (float) (w * (0.78 + 0.08 * Math.cos(a * 0.7))), (float) (h * (0.75 + 0.10 * Math.sin(a * 1.1))), big * 0.45f, 0x20FFFFFF);
            }
            case 1 -> { // тонкий дождь
                for (int i = 0; i < 70; i++) {
                    int len = 6 + i % 9;
                    int x = (i * 97 + i * i * 3) % Math.max(1, w);
                    int y = Math.floorMod((int) (t / (4 + i % 5 * 2)) + i * 53, h + 40) - 20;
                    g.fill(x, y, x + 1, y + len, ((18 + i % 5 * 12) << 24) | white);
                }
            }
            case 2 -> { // белые волны
                for (int layer = 0; layer < 3; layer++) {
                    int color = ((0x0C + layer * 6) << 24) | white;
                    for (int x = 0; x < w; x += 6) {
                        double s = Math.sin(x * (0.012 + layer * 0.006) + t / (1700.0 - layer * 300) + layer * 2);
                        int y = (int) (h * (0.62 + layer * 0.11) + s * (10 + layer * 4));
                        g.fill(x, y, x + 6, h, color);
                    }
                }
            }
            case 3 -> { // белая сетка в перспективе
                int horizon = (int) (h * 0.55);
                int line = 0x44FFFFFF;
                double shift = (t / 1400.0) % 1.0;
                for (int k = 0; k < 12; k++) {
                    double f = (k + shift) / 12.0;
                    int y = horizon + (int) (f * f * (h - horizon));
                    g.fill(0, y, w, y + 1, alpha(line, (float) f + 0.1f));
                }
                for (int j = -10; j <= 10; j++)
                    Fx.segment(g, w / 2f + j * 6, horizon, w / 2f + j * w / 9f, h, alpha(line, 0.8f), 1f);
                g.fillGradient(0, horizon - 2, w, horizon + 14, 0x24FFFFFF, 0x00000000);
            }
            case 4 -> {
                for (int i = 0; i < 80; i++) {
                    int x = (i * 977) % w, y = (i * 613 + i * i * 7) % h;
                    int al = 40 + (int) (90 * (1 + Math.sin(t / 700.0 + i * 1.7)) / 2);
                    Hud.round(g, x, y, 1 + i % 2, 1 + i % 2, (al << 24) | white);
                }
                double p = (t % 6000) / 6000.0;
                if (p < 0.25) {
                    float sx = (float) (w * (0.2 + p * 3)), sy = (float) (h * (0.1 + p * 1.4));
                    Fx.segment(g, sx, sy, sx - 26, sy - 11, 0xC0FFFFFF, 1.2f);
                }
            }
            case 5 -> { // серый туман: большие мягкие облака
                for (int i = 0; i < 5; i++) {
                    double ph = a * (0.6 + i * 0.17) + i * 1.9;
                    glow(g, (float) (w * (0.5 + 0.45 * Math.sin(ph))), (float) (h * (0.5 + 0.40 * Math.cos(ph * 0.83))), big * (0.35f + i * 0.05f), ((0x14 + i * 3) << 24) | white);
                }
            }
            default -> { // расходящиеся круги
                float cx = w / 2f, cy = h * 0.5f;
                for (int k = 0; k < 5; k++) {
                    double ph = ((t / 5200.0) + k / 5.0) % 1.0;
                    double r = ph * big * 0.75;
                    int col = alpha(0x66FFFFFF, (float) (1 - ph));
                    for (int s = 0; s < 72; s++) {
                        double a1 = s * Math.PI / 36, a2 = (s + 1) * Math.PI / 36;
                        Fx.segment(g, (float) (cx + Math.cos(a1) * r), (float) (cy + Math.sin(a1) * r),
                            (float) (cx + Math.cos(a2) * r), (float) (cy + Math.sin(a2) * r), col, 1f);
                    }
                }
            }
        }
        g.fillGradient(0, h - 40, w, h, 0x00000000, 0x90000000);
    }

    static final int ROW = 0xA01A1B2A, ROW_HI = 0xB4282A3E, ROW_ON = 0xC83A3F5C;
    private static net.minecraft.resources.Identifier glowTex;

    /** Мягкое светящееся пятно: радиальный градиент из одной картинки. */
    static void glow(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
        if ((color >>> 24) == 0 || radius < 2) return;
        if (glowTex == null) {
            int n = 128;
            var image = new com.mojang.blaze3d.platform.NativeImage(n, n, false);
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++) {
                    double d = Math.hypot(x + 0.5 - n / 2.0, y + 0.5 - n / 2.0) / (n / 2.0);
                    double a = Math.max(0, Math.min(1, 1 - d));
                    a = a * a * (3 - 2 * a);
                    image.setPixel(x, y, (int) (a * 255) << 24 | 0xFFFFFF);
                }
            var id = GazyavaVisual.id("glow");
            Minecraft.getInstance().getTextureManager().register(id,
                new net.minecraft.client.renderer.texture.DynamicTexture(() -> "glow", image));
            glowTex = id;
        }
        float k = radius * 2 / 128f;
        g.pose().pushMatrix();
        g.pose().translate(cx - radius, cy - radius);
        g.pose().scale(k, k);
        g.blit(RenderPipelines.GUI_TEXTURED, glowTex, 0, 0, 0f, 0f, 128, 128, 128, 128, color);
        g.pose().popMatrix();
    }

    /** Медленно плывущие цветные пятна: за стеклом они дают объём. */
    static void orbs(GuiGraphicsExtractor g, int w, int h, float k) {
        long t = System.currentTimeMillis();
        double a = t / 5200.0;
        int acc = Config.accent(255) & 0xFFFFFF;
        int alt = Hud.mix(0xFF000000 | acc, 0xFF4F7CFF, 0.55f) & 0xFFFFFF;
        int third = Hud.mix(0xFF000000 | acc, 0xFFE05AD8, 0.55f) & 0xFFFFFF;
        float big = Math.max(w, h);
        glow(g, (float) (w * (0.22 + 0.10 * Math.sin(a))), (float) (h * (0.30 + 0.14 * Math.cos(a * 0.8))), big * 0.55f, ((int) (0x58 * k) << 24) | acc);
        glow(g, (float) (w * (0.80 + 0.08 * Math.cos(a * 0.7))), (float) (h * (0.72 + 0.12 * Math.sin(a * 1.1))), big * 0.50f, ((int) (0x4C * k) << 24) | alt);
        glow(g, (float) (w * (0.55 + 0.18 * Math.sin(a * 0.5 + 2))), (float) (h * (0.10 + 0.10 * Math.cos(a * 0.9))), big * 0.34f, ((int) (0x3C * k) << 24) | third);
    }

    /** Стеклянная панель: мягкая тень, матовое тело, блик сверху, светлая кромка и редкий проблеск. */
    static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, float density) {
        int acc = soft() & 0xFFFFFF;
        int body = ((int) (0x70 + 0x70 * Math.max(0f, Math.min(1f, density))) << 24) | (Hud.mix(0xFF0C0D16, 0xFF000000 | acc, 0.10f) & 0xFFFFFF);
        Hud.round(g, x - 4, y - 1, w + 8, h + 8, 0x0C000000);
        Hud.round(g, x - 2, y, w + 4, h + 4, 0x16000000);
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, 0x30FFFFFF);
        Hud.round(g, x, y, w, h, body);
        g.fillGradient(x + 4, y + 3, x + w - 4, y + 3 + Math.max(6, h / 3), 0x2CFFFFFF, 0x00FFFFFF);
        g.fillGradient(x + 4, y + h - 16, x + w - 4, y + h - 3, 0x00000000, (0x1C << 24) | acc);
        g.fill(x + 7, y, x + w - 7, y + 1, 0xA0FFFFFF);
        g.fillGradient(x, y + 7, x + 1, y + h - 7, 0x80FFFFFF, 0x0CFFFFFF);
        g.fillGradient(x + w - 1, y + 7, x + w, y + h - 7, 0x30FFFFFF, 0x04FFFFFF);
        g.fill(x + 7, y + h - 1, x + w - 7, y + h, 0x1CFFFFFF);
        long t = System.currentTimeMillis();
        double phase = (t % 8000) / 8000.0;
        if (phase < 0.3 && w > 60 && h > 30) {
            float sx = (float) (x - 30 + (w + 60) * (phase / 0.3));
            g.enableScissor(x + 3, y + 2, x + w - 3, y + h - 2);
            Fx.segment(g, sx, y + h + 8, sx + h * 0.7f, y - 8, 0x12FFFFFF, 12f);
            g.disableScissor();
        }
    }

    /** Вдавленное стекло внутри панели: боковая колонка, группы. */
    static void inset(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, 0x16FFFFFF);
        Hud.round(g, x, y, w, h, 0x40000000);
        g.fill(x + 6, y, x + w - 6, y + 1, 0x1CFFFFFF);
    }

    /** Стеклянная плитка; on — насколько она «включена» (0..1), hover — наведение. */
    static void tile(GuiGraphicsExtractor g, int x, int y, int w, int h, float on, boolean hover) {
        int acc = soft() & 0xFFFFFF;
        int rim = on > 0.02f ? Hud.mix(hover ? 0x44FFFFFF : 0x24FFFFFF, (0x8C << 24) | acc, on) : hover ? 0x48FFFFFF : 0x22FFFFFF;
        int body = Hud.mix(hover ? ROW_HI : ROW, (0xC8 << 24) | (Hud.mix(0xFF1A1B2A, 0xFF000000 | acc, 0.34f) & 0xFFFFFF), on);
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, rim);
        Hud.round(g, x, y, w, h, body);
        if (h > 10) g.fillGradient(x + 3, y + 2, x + w - 3, y + Math.max(4, h / 2), hover ? 0x2CFFFFFF : 0x1CFFFFFF, 0x00FFFFFF);
        g.fill(x + 6, y, x + w - 6, y + 1, hover || on > 0.5f ? 0x70FFFFFF : 0x38FFFFFF);
    }

    /** Стеклянный переключатель 24x10; on — положение 0..1. */
    static void toggle(GuiGraphicsExtractor g, int x, int y, float on) { toggle(g, x, y, on, on); }

    static void toggle(GuiGraphicsExtractor g, int x, int y, float on, float knob) {
        on = Math.max(0f, Math.min(1f, on));
        knob = Math.max(-0.12f, Math.min(1.12f, knob));
        int acc = soft() & 0xFFFFFF;
        if (on > 0.05f) glow(g, x + 6 + 12 * on, y + 5, 15, ((int) (0x50 * on) << 24) | acc);
        Hud.round(g, x - 1, y - 1, 26, 12, Hud.mix(0x30FFFFFF, (0x90 << 24) | acc, on));
        Hud.round(g, x, y, 24, 10, Hud.mix(0xB0202234, 0xFF000000 | acc, on));
        g.fill(x + 5, y, x + 19, y + 1, 0x40FFFFFF);
        float squash = Math.min(1f, Math.abs(knob - on) * 6f); // при перелёте шарик чуть вытягивается
        Hud.round(g, x + 1 + Math.round(knob * 14) - Math.round(squash), y + 1, 8 + Math.round(squash * 2), 8, 0xFFF4F5FF);
    }

    static void button(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int h,
                       boolean hover, boolean primary, boolean danger) {
        int base = (danger ? 0xFFC85C6C : soft()) & 0xFFFFFF;
        boolean accent = primary || danger;
        Hud.round(g, x, y + 2, w, h, 0x34000000);
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, accent ? ((hover ? 0xB0 : 0x70) << 24) | base : hover ? 0x58FFFFFF : 0x2AFFFFFF);
        int body = accent ? ((hover ? 0xF4 : 0xD2) << 24) | base : hover ? Hud.mix(0xC0222438, (0xC0 << 24) | base, 0.30f) : 0xB41C1E2E;
        Hud.round(g, x, y, w, h, body);
        if (h > 8) g.fillGradient(x + 3, y + 2, x + w - 3, y + Math.max(4, h / 2), accent ? 0x3CFFFFFF : 0x22FFFFFF, 0x00FFFFFF);
        if (w > 12) g.fill(x + 6, y, x + w - 6, y + 1, accent ? 0x80FFFFFF : 0x44FFFFFF);
        var c = Hud.t(label);
        g.text(font, c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, accent ? 0xFF111117 : Hud.TEXT, false);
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
