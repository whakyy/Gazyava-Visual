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
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

public final class Hud {
    private static final Style[] FONTS = java.util.stream.IntStream.rangeClosed(1, 6)
        .mapToObj(i -> Style.EMPTY.withFont(new FontDescription.Resource(GazyavaVisual.id("ui" + i))))
        .toArray(Style[]::new);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();

        if (Module.LOW_HP.enabled && mc.player.getHealth() <= 6f) {
            g.fillGradient(0, 0, w, 24, 0x70FF4455, 0x00FF4455);
            g.fillGradient(0, h - 24, w, h, 0x00FF4455, 0x70FF4455);
        }
        Layout.newFrame();
        toasts(g, mc);
        boolean edit = Layout.editing();
        if (Module.WATERMARK.enabled) watermark(g, mc);

        LivingEntity target = mc.crosshairPickEntity instanceof LivingEntity living ? living : null;
        if (target == null && edit) target = mc.player;
        if (Module.TARGET.enabled && target != null) {
            int[] at = Layout.TARGET.place(g, 124, 30);
            int x = at[0], y = at[1];
            float part = Math.max(0f, Math.min(1f, target.getHealth() / target.getMaxHealth()));
            Component hp = t(String.format(Locale.ROOT, "%.0f hp", target.getHealth()));
            String name = target.getName().getString();
            while (!name.isEmpty() && mc.font.width(t(name)) > 70) name = name.substring(0, name.length() - 1);
            panel(g, x, y, 124, 30);
            g.text(mc.font, t(name), x + 8, y + 7, TEXT, false);
            g.text(mc.font, hp, x + 116 - mc.font.width(hp), y + 7, MUTED, false);
            g.fill(x + 8, y + 21, x + 116, y + 23, 0x30FFFFFF);
            g.fill(x + 8, y + 21, x + 8 + (int) (108 * part), y + 23, Config.accent(255));
        }

        if (Module.POTIONS.enabled) {
            List<String[]> rows = new ArrayList<>();
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                if (Effects.brightAdded && effect.getEffect().equals(MobEffects.NIGHT_VISION)) continue;
                String name = effect.getEffect().value().getDisplayName().getString()
                    + (effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "");
                int sec = effect.getDuration() / 20;
                rows.add(new String[] {name, effect.isInfiniteDuration() ? "∞"
                    : String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60)});
            }
            if (rows.isEmpty() && edit) rows.add(new String[] {"Зелья", "0:00"});
            if (!rows.isEmpty()) {
                int pw = 60;
                for (String[] r : rows) pw = Math.max(pw, mc.font.width(t(r[0])) + mc.font.width(t(r[1])) + 24);
                int[] at = Layout.POTIONS.place(g, pw, rows.size() * 17 - 2);
                int y = at[1];
                for (String[] r : rows) {
                    panel(g, at[0], y, pw, 15);
                    g.text(mc.font, t(r[0]), at[0] + 7, y + 3, TEXT, false);
                    g.text(mc.font, t(r[1]), at[0] + pw - 7 - mc.font.width(t(r[1])), y + 3, MUTED, false);
                    y += 17;
                }
            }
        }

        if (Module.ARMOR.enabled) {
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack stack : new ItemStack[] {
                    mc.player.getItemBySlot(EquipmentSlot.HEAD), mc.player.getItemBySlot(EquipmentSlot.CHEST),
                    mc.player.getItemBySlot(EquipmentSlot.LEGS), mc.player.getItemBySlot(EquipmentSlot.FEET),
                    mc.player.getMainHandItem()})
                if (!stack.isEmpty()) items.add(stack);
            if (!items.isEmpty() || edit) {
                int[] at = Layout.ARMOR.place(g, 61, Math.max(1, items.size()) * 22 - 2);
                if (items.isEmpty()) {
                    panel(g, at[0], at[1], 61, 20);
                    g.text(mc.font, t("Броня"), at[0] + 8, at[1] + 6, MUTED, false);
                }
                int y = at[1];
                for (ItemStack stack : items) {
                    String info = stack.isDamageableItem()
                        ? String.valueOf(stack.getMaxDamage() - stack.getDamageValue()) : "x" + stack.getCount();
                    panel(g, at[0], y, 61, 20);
                    g.item(stack, at[0] + 3, y + 2);
                    g.text(mc.font, t(info), at[0] + 23, y + 5, TEXT, false);
                    y += 22;
                }
            }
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

    private static String toast;
    private static long toastAt;

    static void notify(String text) {
        toast = text;
        toastAt = System.currentTimeMillis();
    }

    /** Всплывающее уведомление снизу справа: выезжает и уезжает. */
    static void toasts(GuiGraphicsExtractor g, Minecraft mc) {
        long age = System.currentTimeMillis() - toastAt;
        if (toast == null || age > 2200) return;
        float in = Math.min(1f, Math.min(age, 2200 - age) / 250f);
        float ease = 1f - (1f - in) * (1f - in) * (1f - in);
        int tw = mc.font.width(t(toast)) + 30;
        int x = g.guiWidth() - Math.round((tw + 6) * ease), y = g.guiHeight() - 58;
        panel(g, x, y, tw, 20);
        round(g, x + 8, y + 7, 6, 6, Config.accent(255));
        g.text(mc.font, t(toast), x + 20, y + 6, TEXT, false);
    }

    private static void watermark(GuiGraphicsExtractor g, Minecraft mc) {
        var net = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
        Component top = t("Gazyava Visual   •   " + mc.player.getName().getString()
            + String.format(Locale.ROOT, "   •   %.0f hp", mc.player.getHealth()));
        String info = mc.getFps() + " fps" + (net == null ? "" : "   " + net.getLatency() + " ms")
            + "   " + LocalTime.now().format(CLOCK)
            + String.format(Locale.ROOT, "   XYZ %.0f %.0f %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ())
            + "   " + mc.player.getDirection().getName()
            + String.format(Locale.ROOT, "   %.1f б/с", Math.sqrt(dx * dx + dz * dz) * 20);
        if (Module.DEATH.enabled && Effects.deathPos != null && mc.level != null
                && mc.level.dimension().equals(Effects.deathDimension))
            info += String.format(Locale.ROOT, "   смерть %.0f м (%.0f %.0f %.0f)",
                Math.sqrt(mc.player.distanceToSqr(Effects.deathPos)),
                Effects.deathPos.x, Effects.deathPos.y, Effects.deathPos.z);
        Component bottom = t(info);
        int width = Math.max(mc.font.width(top), mc.font.width(bottom)) + 56;
        int[] at = Layout.WATERMARK.place(g, width, 30);
        panel(g, at[0], at[1], width, 30);
        logo(g, at[0] + 6, at[1] + 4, 36, 22);
        g.text(mc.font, top, at[0] + 48, at[1] + 5, TEXT, false);
        g.text(mc.font, bottom, at[0] + 48, at[1] + 17, MUTED, false);
    }

    /** Поддерживаемые размеры: 36x22, 30x18, 110x68. */
    static void logo(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int s = scale();
        int pw = w * s, ph = h * s;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(1f / s, 1f / s);
        g.blit(RenderPipelines.GUI_TEXTURED, GazyavaVisual.id("textures/gui/logo_" + pw + "x" + ph + ".png"),
            0, 0, 0f, 0f, pw, ph, pw, ph);
        g.pose().popMatrix();
    }

    /** Текст нашим шрифтом. */
    static Component t(String text) {
        return Component.literal(text).withStyle(FONTS[scale() - 1]);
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

    static int scale() {
        return Math.max(1, Math.min(6, (int) Minecraft.getInstance().getWindow().getGuiScale()));
    }

    /** Скруглённый прямоугольник со сглаживанием: рисуется по настоящим пикселям экрана. */
    static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int s = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        int px = x * s, py = y * s, pw = w * s, ph = h * s;
        int r = Math.min(6 * s, Math.min(pw, ph) / 2);
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        g.fill(px, py + r, px + pw, py + ph - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(r * r - dy * dy);
            int full = (int) Math.ceil(inset);
            int soft = ((int) ((color >>> 24) * (full - inset)) << 24) | (color & 0xFFFFFF);
            for (int row : new int[] {py + i, py + ph - 1 - i}) {
                g.fill(px + full, row, px + pw - full, row + 1, color);
                if (full > 0 && (soft >>> 24) > 0) {
                    g.fill(px + full - 1, row, px + full, row + 1, soft);
                    g.fill(px + pw - full, row, px + pw - full + 1, row + 1, soft);
                }
            }
        }
        g.pose().popMatrix();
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
