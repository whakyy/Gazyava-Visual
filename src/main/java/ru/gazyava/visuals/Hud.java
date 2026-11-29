package ru.gazyava.visuals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

public final class Hud {
    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();

        if (Module.VIGNETTE.enabled) edges(g, w, h, Config.color(0, 110));
        if (Module.LOW_HP.enabled && mc.player.getHealth() <= 6f) {
            int alpha = 60 + (int) (80 * Math.abs(Math.sin(System.currentTimeMillis() / 200.0)));
            edges(g, w, h, alpha << 24 | 0xFF0000);
        }
        if (Module.WATERMARK.enabled) {
            String s = "GAZYAVA VISUAL  |  " + mc.getFps() + " FPS";
            panel(g, 5, 5, mc.font.width(s) + 12, 17);
            wave(g, mc, s, 11, 10);
        }
        if (Module.INFO.enabled) {
            double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
            String[] lines = {
                String.format(Locale.ROOT, "XYZ %.0f %.0f %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ()),
                "Смотришь: " + mc.player.getDirection().getName(),
                String.format(Locale.ROOT, "Скорость %.1f б/с", Math.sqrt(dx * dx + dz * dz) * 20)
            };
            panel(g, 5, 27, 130, 38);
            for (int i = 0; i < lines.length; i++) g.text(mc.font, lines[i], 11, 31 + i * 11, 0xFFFFFFFF, true);
        }
        if (Module.ARRAY_LIST.enabled) {
            Module[] on = Arrays.stream(Module.values())
                .filter(m -> m.enabled && m != Module.ARRAY_LIST && m != Module.MENU_SNOW)
                .sorted(Comparator.comparingInt((Module m) -> mc.font.width(m.title)).reversed())
                .toArray(Module[]::new);
            for (int i = 0; i < on.length; i++) {
                int tw = mc.font.width(on[i].title), y = 4 + i * 12;
                g.fill(w - tw - 10, y, w - 3, y + 12, 0x90000000);
                g.fill(w - 3, y, w, y + 12, Config.color(i * 18, 255));
                g.text(mc.font, on[i].title, w - tw - 7, y + 2, Config.color(i * 18, 255), true);
            }
        }
        if (Module.KEYSTROKES.enabled) {
            int x = 6, y = h - 72;
            key(g, mc, mc.options.keyUp, "W", x + 22, y, 20);
            key(g, mc, mc.options.keyLeft, "A", x, y + 22, 20);
            key(g, mc, mc.options.keyDown, "S", x + 22, y + 22, 20);
            key(g, mc, mc.options.keyRight, "D", x + 44, y + 22, 20);
            key(g, mc, mc.options.keyJump, "___", x, y + 44, 64);
        }
        if (Module.TARGET.enabled && mc.crosshairPickEntity instanceof LivingEntity target) {
            int x = w / 2 + 14, y = h / 2 + 14;
            float part = Math.max(0f, Math.min(1f, target.getHealth() / target.getMaxHealth()));
            panel(g, x, y, 120, 34);
            g.text(mc.font, target.getName().getString(), x + 6, y + 6, 0xFFFFFFFF, true);
            g.fill(x + 6, y + 21, x + 114, y + 27, 0xFF303040);
            g.fill(x + 6, y + 21, x + 6 + (int) (108 * part), y + 27, Config.color(0, 255));
        }
        if (Module.CROSSHAIR.enabled && mc.gui.screen() == null) {
            double spin = System.currentTimeMillis() / 400.0;
            for (int i = 0; i < 4; i++) {
                double a = spin + i * Math.PI / 2;
                int x = w / 2 + (int) Math.round(Math.cos(a) * 9);
                int y = h / 2 + (int) Math.round(Math.sin(a) * 9);
                g.fill(x - 1, y - 1, x + 1, y + 1, Config.color(i * 90, 255));
            }
        }
    }

    private static void edges(GuiGraphicsExtractor g, int w, int h, int color) {
        int clear = color & 0x00FFFFFF;
        g.fillGradient(0, 0, w, 28, color, clear);
        g.fillGradient(0, h - 28, w, h, clear, color);
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xB00B0B14);
        for (int i = 0; i < w; i += 2)
            g.fill(x + i, y, x + Math.min(i + 2, w), y + 1, Config.color(i, 255));
    }

    static void wave(GuiGraphicsExtractor g, Minecraft mc, String s, int x, int y) {
        for (int i = 0; i < s.length(); i++) {
            String c = String.valueOf(s.charAt(i));
            g.text(mc.font, c, x, y, Config.color(i * 8, 255), true);
            x += mc.font.width(c);
        }
    }

    private static void key(GuiGraphicsExtractor g, Minecraft mc, KeyMapping key, String label, int x, int y, int w) {
        boolean down = key.isDown();
        g.fill(x, y, x + w, y + 20, down ? Config.color(x, 210) : 0x900B0B14);
        g.text(mc.font, label, x + (w - mc.font.width(label)) / 2, y + 6, 0xFFFFFFFF, true);
    }
}
