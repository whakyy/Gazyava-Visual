package ru.gazyava.visuals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

public final class Hud {
    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();

        if (Module.LOW_HP.enabled && mc.player.getHealth() <= 6f) {
            g.fillGradient(0, 0, w, 24, 0x70FF4455, 0x00FF4455);
            g.fillGradient(0, h - 24, w, h, 0x00FF4455, 0x70FF4455);
        }
        if (Module.WATERMARK.enabled) {
            var net = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            String name = "Gazyava";
            String stats = mc.getFps() + " fps" + (net == null ? "" : "  " + net.getLatency() + " ms");
            int nw = mc.font.width(name);
            panel(g, 5, 5, nw + mc.font.width(stats) + 26, 17);
            g.text(mc.font, name, 12, 10, TEXT, false);
            g.fill(nw + 18, 9, nw + 19, 18, 0x40FFFFFF);
            g.text(mc.font, stats, nw + 25, 10, MUTED, false);
        }
        if (Module.INFO.enabled) {
            double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
            String[] lines = {
                String.format(Locale.ROOT, "XYZ %.0f %.0f %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ()),
                "Смотришь: " + mc.player.getDirection().getName(),
                String.format(Locale.ROOT, "Скорость %.1f б/с", Math.sqrt(dx * dx + dz * dz) * 20)
            };
            panel(g, 5, 27, 130, 40);
            for (int i = 0; i < lines.length; i++) g.text(mc.font, lines[i], 11, 32 + i * 11, i == 0 ? TEXT : MUTED, false);
        }
        if (Module.ARRAY_LIST.enabled) {
            Module[] on = Arrays.stream(Module.values())
                .filter(m -> m.enabled && m != Module.ARRAY_LIST)
                .sorted(Comparator.comparingInt((Module m) -> mc.font.width(m.title)).reversed())
                .toArray(Module[]::new);
            for (int i = 0; i < on.length; i++) {
                int tw = mc.font.width(on[i].title), y = 5 + i * 13;
                panel(g, w - tw - 15, y, tw + 10, 12);
                g.text(mc.font, on[i].title, w - tw - 10, y + 2, TEXT, false);
            }
        }
        if (Module.KEYSTROKES.enabled) {
            int x = 6, y = h - 100;
            KEYS[0].draw(g, mc, mc.options.keyUp.isDown(), "W", x + 22, y, 20, 20);
            KEYS[1].draw(g, mc, mc.options.keyLeft.isDown(), "A", x, y + 22, 20, 20);
            KEYS[2].draw(g, mc, mc.options.keyDown.isDown(), "S", x + 22, y + 22, 20, 20);
            KEYS[3].draw(g, mc, mc.options.keyRight.isDown(), "D", x + 44, y + 22, 20, 20);
            KEYS[4].draw(g, mc, mc.options.keyAttack.isDown(), "ЛКМ", x, y + 44, 31, 24);
            KEYS[5].draw(g, mc, mc.options.keyUse.isDown(), "ПКМ", x + 33, y + 44, 31, 24);
            KEYS[6].draw(g, mc, mc.options.keyJump.isDown(), "", x, y + 70, 64, 14);
        }
        if (Module.TARGET.enabled && mc.crosshairPickEntity instanceof LivingEntity target) {
            int x = w / 2 + 14, y = h / 2 + 14;
            float part = Math.max(0f, Math.min(1f, target.getHealth() / target.getMaxHealth()));
            String hp = String.format(Locale.ROOT, "%.0f hp", target.getHealth());
            String name = mc.font.plainSubstrByWidth(target.getName().getString(), 74);
            panel(g, x, y, 124, 30);
            g.text(mc.font, name, x + 8, y + 7, TEXT, false);
            g.text(mc.font, hp, x + 116 - mc.font.width(hp), y + 7, MUTED, false);
            g.fill(x + 8, y + 21, x + 116, y + 23, 0x30FFFFFF);
            g.fill(x + 8, y + 21, x + 8 + (int) (108 * part), y + 23, Config.accent(255));
        }
        int rightY = h / 2 - 20;
        if (Module.POTIONS.enabled) {
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                String name = effect.getEffect().value().getDisplayName().getString()
                    + (effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "");
                int sec = effect.getDuration() / 20;
                String time = effect.isInfiniteDuration() ? "∞" : String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
                int pw = mc.font.width(name) + mc.font.width(time) + 22;
                panel(g, w - pw - 5, rightY, pw, 15);
                g.text(mc.font, name, w - pw + 2, rightY + 4, TEXT, false);
                g.text(mc.font, time, w - 12 - mc.font.width(time), rightY + 4, MUTED, false);
                rightY += 17;
            }
        }
        if (Module.DEATH.enabled && Effects.deathPos != null && mc.level != null
                && mc.level.dimension().equals(Effects.deathDimension)) {
            String s = String.format(Locale.ROOT, "Смерть: %.0f м  (%.0f %.0f %.0f)",
                Math.sqrt(mc.player.distanceToSqr(Effects.deathPos)),
                Effects.deathPos.x, Effects.deathPos.y, Effects.deathPos.z);
            int dw = mc.font.width(s) + 12;
            panel(g, (w - dw) / 2, 28, dw, 15);
            g.text(mc.font, s, (w - dw) / 2 + 6, 32, TEXT, false);
        }
        if (Module.CROSSHAIR.enabled && mc.gui.screen() == null)
            g.fill(w / 2 - 1, h / 2 - 1, w / 2 + 1, h / 2 + 1, Config.accent(255));
    }

    static final int TEXT = 0xFFEDEDF0, MUTED = 0xFF9A9AA4;

    /** Прямоугольник со скруглёнными углами (радиус 3), без наложения слоёв. */
    static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 3, y, x + w - 3, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, color);
        g.fill(x, y + 3, x + w, y + h - 3, color);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, color);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, color);
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        round(g, x, y, w, h, 0xC0111117);
    }

    static int mix(int a, int b, float k) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int from = a >>> shift & 255, to = b >>> shift & 255;
            out |= (int) (from + (to - from) * k) << shift;
        }
        return out;
    }

    private static final Key[] KEYS = {new Key(), new Key(), new Key(), new Key(), new Key(), new Key(), new Key()};

    /** Клавиша с плавной подсветкой и счётчиком нажатий за секунду. */
    private static final class Key {
        private float press;
        private boolean wasDown;
        private long last = System.currentTimeMillis();
        private final ArrayDeque<Long> clicks = new ArrayDeque<>();

        void draw(GuiGraphicsExtractor g, Minecraft mc, boolean down, String label, int x, int y, int w, int h) {
            long now = System.currentTimeMillis();
            press += ((down ? 1f : 0f) - press) * Math.min(1f, (now - last) / 60f);
            last = now;
            if (down && !wasDown) clicks.add(now);
            wasDown = down;
            while (!clicks.isEmpty() && now - clicks.peek() > 1000) clicks.poll();

            round(g, x, y, w, h, mix(0xA0111117, Config.accent(235), press));
            int color = mix(TEXT, 0xFF111117, press);
            if (label.isEmpty()) {
                g.fill(x + 18, y + h / 2, x + w - 18, y + h / 2 + 1, color);
                return;
            }
            boolean mouse = h == 24;
            g.text(mc.font, label, x + (w - mc.font.width(label)) / 2, y + (mouse ? 4 : 6), color, false);
            if (mouse) {
                String cps = clicks.size() + " cps";
                g.pose().pushMatrix();
                g.pose().translate(x + w / 2f, y + 15);
                g.pose().scale(0.65f, 0.65f);
                g.text(mc.font, cps, -mc.font.width(cps) / 2, 0, color, false);
                g.pose().popMatrix();
            }
        }
    }
}
