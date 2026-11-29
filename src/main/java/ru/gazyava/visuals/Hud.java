package ru.gazyava.visuals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Hud {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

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
            String name = "Gazyava Visual";
            String stats = mc.getFps() + " fps" + (net == null ? "" : "   " + net.getLatency() + " ms")
                + "   " + LocalTime.now().format(CLOCK);
            int nw = mc.font.width(name), total = nw + mc.font.width(stats) + 40;
            int x = (w - total) / 2;
            panel(g, x, 5, total, 21);
            round(g, x + 8, 12, 7, 7, Config.accent(255));
            g.text(mc.font, name, x + 20, 12, TEXT, false);
            g.fill(x + nw + 26, 10, x + nw + 27, 21, 0x40FFFFFF);
            g.text(mc.font, stats, x + nw + 33, 12, MUTED, false);
        }
        if (Module.INFO.enabled) {
            double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
            String[] lines = {
                String.format(Locale.ROOT, "XYZ %.0f %.0f %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ()),
                "Смотришь: " + mc.player.getDirection().getName(),
                String.format(Locale.ROOT, "Скорость %.1f б/с", Math.sqrt(dx * dx + dz * dz) * 20)
            };
            panel(g, 5, 5, 130, 40);
            for (int i = 0; i < lines.length; i++) g.text(mc.font, lines[i], 11, 10 + i * 11, i == 0 ? TEXT : MUTED, false);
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
                if (Effects.brightAdded && effect.getEffect().equals(MobEffects.NIGHT_VISION)) continue;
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
            panel(g, (w - dw) / 2, 32, dw, 15);
            g.text(mc.font, s, (w - dw) / 2 + 6, 36, TEXT, false);
        }
        if (Module.ARMOR.enabled) {
            ItemStack[] items = {
                mc.player.getItemBySlot(EquipmentSlot.HEAD), mc.player.getItemBySlot(EquipmentSlot.CHEST),
                mc.player.getItemBySlot(EquipmentSlot.LEGS), mc.player.getItemBySlot(EquipmentSlot.FEET),
                mc.player.getMainHandItem()
            };
            int y = h - 24;
            for (ItemStack stack : items) {
                if (stack.isEmpty()) continue;
                String info = stack.isDamageableItem()
                    ? String.valueOf(stack.getMaxDamage() - stack.getDamageValue()) : "x" + stack.getCount();
                panel(g, w - 66, y, 61, 20);
                g.item(stack, w - 63, y + 2);
                g.text(mc.font, info, w - 43, y + 6, TEXT, false);
                y -= 22;
            }
        }
        if (Module.PLAYER_CARD.enabled) {
            String name = mc.player.getName().getString();
            String hp = String.format(Locale.ROOT, "%.0f hp", mc.player.getHealth());
            int cw = Math.max(100, mc.font.width(name) + mc.font.width(hp) + 28);
            float part = Math.max(0f, Math.min(1f, mc.player.getHealth() / mc.player.getMaxHealth()));
            panel(g, 5, h - 36, cw, 30);
            g.text(mc.font, name, 13, h - 29, TEXT, false);
            g.text(mc.font, hp, cw - 3 - mc.font.width(hp), h - 29, MUTED, false);
            g.fill(13, h - 15, cw - 3, h - 13, 0x30FFFFFF);
            g.fill(13, h - 15, 13 + (int) ((cw - 16) * part), h - 13, Config.accent(255));
        }
        if (Module.SCOPE.enabled && mc.player.isScoping() && mc.options.getCameraType().isFirstPerson()) {
            int cx = w / 2, cy = h / 2, line = Config.accent(200);
            g.fill(cx - 60, cy, cx - 4, cy + 1, line);
            g.fill(cx + 5, cy, cx + 61, cy + 1, line);
            g.fill(cx, cy - 60, cx + 1, cy - 4, line);
            g.fill(cx, cy + 5, cx + 1, cy + 61, line);
            for (int i = 1; i <= 4; i++) g.fill(cx - 4, cy + i * 12, cx + 5, cy + i * 12 + 1, line);
        }
    }

    /** Рисует свой прицел вместо ванильного. */
    static void crosshair(GuiGraphicsExtractor g) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2, c = Config.accent(255);
        int mode = Module.CROSSHAIR.mode;
        if (mode <= 1) {
            int len = mode == 0 ? 4 : 7;
            g.fill(x - len - 2, y, x - 2, y + 1, c);
            g.fill(x + 3, y, x + len + 3, y + 1, c);
            g.fill(x, y - len - 2, x + 1, y - 2, c);
            g.fill(x, y + 3, x + 1, y + len + 3, c);
        } else if (mode == 2) {
            g.fill(x - 1, y - 1, x + 2, y + 2, c);
        } else {
            g.fill(x - 4, y - 4, x + 5, y - 3, c);
            g.fill(x - 4, y + 4, x + 5, y + 5, c);
            g.fill(x - 4, y - 3, x - 3, y + 4, c);
            g.fill(x + 4, y - 3, x + 5, y + 4, c);
        }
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
}
