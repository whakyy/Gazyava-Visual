package ru.gazyava.visuals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    private static long introAt, lastRender;
    /** Размер плашек HUD: hudK действует, пока рисуем плашки, hudKInput нужен мыши в правке HUD. */
    static float hudK = 1f, hudKInput = 1f;

    /** Размер экрана в «виртуальных» точках плашек: при уменьшенном HUD он больше. */
    static int vw(GuiGraphicsExtractor g) { return Math.round(g.guiWidth() / hudK); }
    static int vh(GuiGraphicsExtractor g) { return Math.round(g.guiHeight() / hudK); }
    /** Насколько проявлен элемент HUD сейчас (1 — полностью). */
    static float fade = 1f;

    static int fadeC(int color) { return fade >= 1f ? color : Ui.alpha(color, fade); }

    /** Прогресс появления HUD, 0..1, с задержкой в миллисекундах; в правке HUD и без анимации всегда 1. */
    static float intro(float delayMs) {
        if (!Opt.HUD_INTRO.on() || Layout.editing()) return 1f;
        float t = (System.currentTimeMillis() - introAt - delayMs) / 520f;
        if (t >= 1f) return 1f;
        t = Math.max(0f, t);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (Minecraft.getInstance().player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastRender > 600) introAt = now; // HUD появился заново: вход в мир, снова включили F1
        lastRender = now;
        hudKInput = Opt.HUD_SIZE.range(0.5f, 1.25f);
        try {
            renderHud(g, delta);
        } finally {
            fade = 1f;
            hudK = 1f;
        }
    }

    private static void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();

        if (Module.LOW_HP.enabled && mc.player.getHealth() <= 6f) {
            g.fillGradient(0, 0, w, 24, 0x70FF4455, 0x00FF4455);
            g.fillGradient(0, h - 24, w, h, 0x00FF4455, 0x70FF4455);
        }
        Layout.newFrame();
        if (CameraControl.cinema()) {
            Fx.render(g, mc, delta.getGameTimeDeltaPartialTick(false));
            g.fill(0, 0, w, h / 10, 0xFF000000);
            g.fill(0, h - h / 10, w, h, 0xFF000000);
            logo(g, w - 44, h - h / 20 - 11, 36, 22);
            return;
        }
        Fx.render(g, mc, delta.getGameTimeDeltaPartialTick(false));
        More.under(g, mc);
        g.pose().pushMatrix();
        g.pose().scale(hudKInput, hudKInput);
        hudK = hudKInput;
        toasts(g, mc);
        boolean edit = Layout.editing();
        if (Module.WATERMARK.enabled) watermark(g, mc);
        else island(g, mc);
        if (Module.INFO_BAR.enabled) infoBar(g, mc);
        More.hud(g, mc, edit);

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
            g.text(mc.font, t(name), x + 8, y + 7, fadeC(TEXT), true);
            g.text(mc.font, hp, x + 116 - mc.font.width(hp), y + 7, fadeC(MUTED), true);
            g.fill(x + 8, y + 21, x + 116, y + 23, 0x30FFFFFF);
            // белый «шлейф» показывает только что снятое здоровье
            long now = System.currentTimeMillis();
            float dt = Math.min(1f, (now - barTime) / 120f);
            barTime = now;
            if (target.getId() != barTarget) {
                barTarget = target.getId();
                shownHp = lagHp = part;
            }
            shownHp += (part - shownHp) * dt;
            lagHp = Math.max(shownHp, lagHp + (part - lagHp) * dt * 0.25f);
            g.fill(x + 8, y + 21, x + 8 + Math.round(108 * lagHp), y + 23, 0xB0FFFFFF);
            g.fill(x + 8, y + 21, x + 8 + Math.round(108 * shownHp), y + 23, Config.accent(255));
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
                    g.text(mc.font, t(r[0]), at[0] + 7, y + 3, fadeC(TEXT), true);
                    g.text(mc.font, t(r[1]), at[0] + pw - 7 - mc.font.width(t(r[1])), y + 3, fadeC(MUTED), true);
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
                    g.text(mc.font, t("Броня"), at[0] + 8, at[1] + 6, fadeC(MUTED), true);
                }
                int y = at[1];
                for (ItemStack stack : items) {
                    String info = stack.isDamageableItem()
                        ? String.valueOf(stack.getMaxDamage() - stack.getDamageValue()) : "x" + stack.getCount();
                    panel(g, at[0], y, 61, 20);
                    g.item(stack, at[0] + 3, y + 2);
                    g.text(mc.font, t(info), at[0] + 23, y + 5, fadeC(TEXT), true);
                    y += 22;
                }
            }
        }

        if (Module.COMPASS.enabled) {
            int[] at = Layout.COMPASS.place(g, 160, 18);
            panel(g, at[0], at[1], 160, 18);
            String[] sides = {"Ю", "ЮЗ", "З", "СЗ", "С", "СВ", "В", "ЮВ"};
            float yaw = mc.player.getYRot();
            for (int i = 0; i < 24; i++) {
                float diff = ((i * 15 - yaw) % 360 + 540) % 360 - 180;
                if (Math.abs(diff) > 70) continue;
                int px = at[0] + 80 + Math.round(diff);
                if (i % 3 == 0) {
                    Component c = t(sides[i / 3]);
                    g.text(mc.font, c, px - mc.font.width(c) / 2, at[1] + 4, fadeC(i % 6 == 0 ? TEXT : MUTED), true);
                } else g.fill(px, at[1] + 7, px + 1, at[1] + 11, 0x60FFFFFF);
            }
            g.fill(at[0] + 80, at[1] + 15, at[0] + 81, at[1] + 18, Config.accent(255));
        }
        if (Module.TOTEMS.enabled) {
            int count = 0;
            for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (stack.is(Items.TOTEM_OF_UNDYING)) count += stack.getCount();
            }
            int[] at = Layout.TOTEMS.place(g, 44, 20);
            panel(g, at[0], at[1], 44, 20);
            boolean spin = Module.TOTEM_SPIN.enabled;
            if (spin) {
                float sx = (float) Math.cos(System.currentTimeMillis() / 450.0);
                sx = Math.copySign(Math.max(0.12f, Math.abs(sx)), sx);
                g.pose().pushMatrix();
                g.pose().translate(at[0] + 11, at[1] + 10);
                g.pose().scale(sx, 1f);
                g.pose().translate(-(at[0] + 11), -(at[1] + 10));
            }
            if (Module.TOTEMS.mode == 0) g.item(new ItemStack(Items.TOTEM_OF_UNDYING), at[0] + 3, at[1] + 2);
            else {
                int s = scale(), px = 16 * s;
                String skin = Module.TOTEMS.mode == 1 ? "hrumki" : Module.TOTEMS.mode == 2 ? "kiriki" : "gazyava";
                g.pose().pushMatrix();
                g.pose().translate(at[0] + 3, at[1] + 2);
                g.pose().scale(1f / s, 1f / s);
                g.blit(RenderPipelines.GUI_TEXTURED, GazyavaVisual.id("textures/gui/totem_" + skin + "_" + px + ".png"),
                    0, 0, 0f, 0f, px, px, px, px);
                g.pose().popMatrix();
            }
            if (spin) g.pose().popMatrix();
            g.text(mc.font, t("x" + count), at[0] + 23, at[1] + 5, fadeC(TEXT), true);
        }
        if (Module.COMBO.enabled && (Effects.combo > 0 || edit)) {
            Component c = t("Комбо x" + Effects.combo);
            int cw = mc.font.width(c) + 16;
            int[] at = Layout.COMBO.place(g, cw, 18);
            panel(g, at[0], at[1], cw, 18);
            g.text(mc.font, c, at[0] + 8, at[1] + 4, fadeC(TEXT), true);
        }
        if (Module.KILLFEED.enabled && (!Extras.feed.isEmpty() || edit)) {
            List<Extras.Line> lines = Extras.feed.isEmpty() ? List.of(new Extras.Line("−4.5  Игрок", 0xFFC947, 0), new Extras.Line("☠ Игрок", 0xFF5566, 0)) : Extras.feed;
            int fw = 90;
            for (Extras.Line l : lines) fw = Math.max(fw, mc.font.width(l.text()) + 14);
            int[] at = Layout.FEED.place(g, fw, lines.size() * 13 + 2);
            for (int i = 0; i < lines.size(); i++) {
                Extras.Line l = lines.get(i);
                panel(g, at[0], at[1] + i * 13, fw, 12);
                g.text(mc.font, t(l.text()), at[0] + 6, at[1] + i * 13 + 2, fadeC(0xFF000000 | l.color()), true);
            }
        }
        hudK = 1f;
        g.pose().popMatrix();
        More.over(g, mc);
        long popAge = System.currentTimeMillis() - Extras.popStart;
        if (Module.TOTEM_POP.enabled && popAge < 900) {
            float k = popAge / 900f;
            String skin = new String[] {"hrumki", "kiriki", "gazyava"}[Extras.popSkin - 1];
            float sc = 0.7f + 1.1f * (float) Math.sin(Math.min(1f, k * 1.3f) * Math.PI / 2);
            g.pose().pushMatrix();
            g.pose().translate(w / 2f, h / 2f - 10 - k * 18);
            float fit = 0.5f * sc * (1f - Math.max(0f, k - 0.7f) * 3f);
            g.pose().scale(fit, fit);
            g.blit(RenderPipelines.GUI_TEXTURED, GazyavaVisual.id("textures/gui/totem_" + skin + "_96.png"),
                -48, -48, 0f, 0f, 96, 96, 96, 96);
            g.pose().popMatrix();
        }
        long sinceHit = System.currentTimeMillis() - Fx.lastHit;
        if (Module.HIT_MARKER.enabled && sinceHit < 260) {
            int s = scale();
            float cx = w / 2f * s, cy = h / 2f * s, grow = sinceHit / 260f;
            int c = Config.accent((int) (255 * (1 - grow)));
            g.pose().pushMatrix();
            g.pose().scale(1f / s, 1f / s);
            if (Module.HIT_MARKER.mode == 1) {
                float r = (6 + grow * 6) * s;
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI / 20, b = (i + 1) * Math.PI / 20;
                    Fx.segment(g, cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r,
                        cx + (float) Math.cos(b) * r, cy + (float) Math.sin(b) * r, c, s * 0.7f);
                }
            } else {
                for (int i = 0; i < 4; i++) {
                    float dx = i % 2 == 0 ? 1 : -1, dy = i < 2 ? 1 : -1;
                    float a = (5 + grow * 3) * s, b = a + 4 * s;
                    if (Module.HIT_MARKER.mode == 0)
                        Fx.segment(g, cx + dx * a, cy + dy * a, cx + dx * b, cy + dy * b, c, s);
                    else {
                        Fx.segment(g, cx + dx * b, cy + dy * b, cx + dx * a, cy + dy * b, c, s);
                        Fx.segment(g, cx + dx * b, cy + dy * b, cx + dx * b, cy + dy * a, c, s);
                    }
                }
            }
            g.pose().popMatrix();
        }
        if (Module.DURABILITY.enabled) {
            ItemStack worst = null;
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (stack.isDamageableItem() && (stack.getMaxDamage() - stack.getDamageValue()) * 10 < stack.getMaxDamage())
                    worst = stack;
            }
            if (worst != null) {
                Component c = t("Почти сломано: " + worst.getHoverName().getString());
                int cw = mc.font.width(c) + 16;
                panel(g, (w - cw) / 2, h - 78, cw, 18);
                g.text(mc.font, c, (w - cw) / 2 + 8, h - 74, fadeC(0xFFFF8A8A), true);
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
    private static int barTarget;
    private static float shownHp, lagHp;
    private static long barTime;
    private static long toastAt;

    static void notify(String text) {
        toast = text;
        toastAt = System.currentTimeMillis();
    }

    /** Всплывающее уведомление снизу справа: выезжает и уезжает. */
    static void toasts(GuiGraphicsExtractor g, Minecraft mc) {
        long age = System.currentTimeMillis() - toastAt;
        if (!Opt.TOASTS.on() || toast == null || age > 2200) return;
        float in = Math.min(1f, Math.min(age, 2200 - age) / 250f);
        float ease = 1f - (1f - in) * (1f - in) * (1f - in);
        int tw = mc.font.width(t(toast)) + 30;
        int x = vw(g) - Math.round((tw + 6) * ease), y = vh(g) - 58;
        if (!Module.LITE_FX.enabled) Ui.glow(g, x + tw / 2f, y + 10, tw * 0.7f, Ui.alpha(Ui.soft(), 0.22f * ease));
        panel(g, x, y, tw, 20);
        round(g, x + 8, y + 7, 6, 6, Config.accent(255));
        g.text(mc.font, t(toast), x + 20, y + 6, fadeC(TEXT), true);
    }

    /** Плашка по центру сверху: название сервера, ниже FPS, пинг, время и TPS (по настройке сервера). */
    private static void infoBar(GuiGraphicsExtractor g, Minecraft mc) {
        var net = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        int ping = net == null ? 0 : net.getLatency();
        float tps = mc.level == null ? 20f : mc.level.tickRateManager().tickrate();
        String[] parts = {mc.getFps() + " FPS", ping + " ms", LocalTime.now().format(CLOCK), String.format(Locale.ROOT, "%.1f TPS", tps)};
        int good = 0xFF7CE0A0, mid = 0xFFFFD060, bad = 0xFFFF6B6B;
        int[] colors = {TEXT, ping < 80 ? good : ping < 160 ? mid : bad, TEXT, tps >= 19.5f ? good : mid};
        int gap = 16, total = gap * (parts.length - 1);
        int[] widths = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            widths[i] = mc.font.width(t(parts[i]));
            total += widths[i];
        }
        var server = mc.getCurrentServer();
        Component banner = server == null ? null : t("Вы играете на " + server.name + "!");
        int width = Math.max(total + 22, banner == null ? 0 : mc.font.width(banner) + 22);
        int height = banner == null ? 18 : 32;
        int[] at = Layout.INFO.place(g, width, height);
        panel(g, at[0], at[1], width, height);
        int y = at[1] + 5;
        if (banner != null) {
            g.text(mc.font, banner, at[0] + (width - mc.font.width(banner)) / 2, y, fadeC(Config.accent(255)), true);
            g.fill(at[0] + 12, at[1] + 16, at[0] + width - 12, at[1] + 17, Config.accent(110));
            y += 14;
        }
        int x = at[0] + (width - total) / 2;
        for (int i = 0; i < parts.length; i++) {
            g.text(mc.font, t(parts[i]), x, y, fadeC(colors[i]), true);
            x += widths[i];
            if (i < parts.length - 1) {
                g.fill(x + gap / 2, y, x + gap / 2 + 1, y + 8, 0x40FFFFFF);
                x += gap;
            }
        }
    }

    /** Без ватермарки: только песня и её текст. */
    private static void island(GuiGraphicsExtractor g, Minecraft mc) {
        int music = MusicBar.height();
        if (music <= 0) return;
        int[] at = Layout.WATERMARK.place(g, MusicBar.MIN_WIDTH, music);
        panel(g, at[0], at[1], MusicBar.MIN_WIDTH, music);
        MusicBar.draw(g, mc.font, at[0], at[1], MusicBar.MIN_WIDTH, music);
    }

    private static void watermark(GuiGraphicsExtractor g, Minecraft mc) {
        var net = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
        Component top = t("Misery Client   •   " + mc.player.getName().getString()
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
        int music = MusicBar.height();
        if (music > 0) width = Math.max(width, MusicBar.MIN_WIDTH);
        int[] at = Layout.WATERMARK.place(g, width, 30 + music);
        if (!Module.LITE_FX.enabled) Ui.glow(g, at[0] + width / 2f, at[1] + (30 + music) / 2f, width * 0.6f, Ui.alpha(Ui.soft(), 0.16f));
        panel(g, at[0], at[1], width, 30 + music);
        MusicBar.draw(g, mc.font, at[0], at[1] + 30, width, music);
        logo(g, at[0] + 6, at[1] + 4, 36, 22);
        g.text(mc.font, top, at[0] + 48, at[1] + 5, fadeC(TEXT), true);
        g.text(mc.font, bottom, at[0] + 48, at[1] + 17, fadeC(MUTED), true);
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

    /** Гладкий значок 10x10: картинка под точный размер экрана. */
    static void icon(GuiGraphicsExtractor g, int i, int x, int y, int color) {
        int s = scale(), p = 10 * s;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(1f / s, 1f / s);
        g.blit(RenderPipelines.GUI_TEXTURED, GazyavaVisual.id("textures/gui/icon_" + i + "_" + p + ".png"),
            0, 0, 0f, 0f, p, p, p, p, color);
        g.pose().popMatrix();
    }

    /** Текст нашим шрифтом. */
    static Component t(String text) {
        // одни и те же подписи рисуются каждый кадр: не создаём их заново
        int s = scale() - 1;
        if (TEXTS[s].size() > 800) TEXTS[s].clear();
        return TEXTS[s].computeIfAbsent(text, k -> Component.literal(k).withStyle(FONTS[s]));
    }

    @SuppressWarnings("unchecked")
    private static final java.util.Map<String, Component>[] TEXTS = new java.util.Map[] {new java.util.HashMap<>(),
        new java.util.HashMap<>(), new java.util.HashMap<>(), new java.util.HashMap<>(), new java.util.HashMap<>(), new java.util.HashMap<>()};

    /** Рисует свой прицел вместо ванильного. */
    static void crosshair(GuiGraphicsExtractor g) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2, c = Config.accent(255);
        int mode = Module.CROSSHAIR.mode;
        // после удара крест на миг разъезжается
        long since = System.currentTimeMillis() - Fx.lastHit;
        int gap = since < 180 ? Math.round(4 * (1 - since / 180f)) : 0;
        if (mode <= 1) {
            int len = mode == 0 ? 4 : 7;
            g.fill(x - len - 2 - gap, y, x - 2 - gap, y + 1, c);
            g.fill(x + 3 + gap, y, x + len + 3 + gap, y + 1, c);
            g.fill(x, y - len - 2 - gap, x + 1, y - 2 - gap, c);
            g.fill(x, y + 3 + gap, x + 1, y + len + 3 + gap, c);
        } else if (mode == 2) {
            g.fill(x - 1, y - 1, x + 2, y + 2, c);
        } else if (mode >= 4) {
            int s = scale();
            g.pose().pushMatrix();
            g.pose().scale(1f / s, 1f / s);
            float cx = (x + 0.5f) * s, cy = (y + 0.5f) * s;
            if (mode == 4) {
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI / 20, b = (i + 1) * Math.PI / 20;
                    Fx.segment(g, cx + (float) Math.cos(a) * 5 * s, cy + (float) Math.sin(a) * 5 * s,
                        cx + (float) Math.cos(b) * 5 * s, cy + (float) Math.sin(b) * 5 * s, c, s * 0.7f);
                }
                g.fill((int) cx - 1, (int) cy - 1, (int) cx + 1, (int) cy + 1, c);
            } else {
                Fx.segment(g, cx - 6 * s, cy + 4 * s, cx, cy, c, s);
                Fx.segment(g, cx, cy, cx + 6 * s, cy + 4 * s, c, s);
            }
            g.pose().popMatrix();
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
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        int s = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        int px = x * s, py = y * s, pw = w * s, ph = h * s;
        int r = Math.min(64, Math.min(6 * s, Math.min(pw, ph) / 2));
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        if (r < 2) g.fill(px, py, px + pw, py + ph, color);
        else {
            // 4 угла из готовой картинки + 3 заливки: вместо сотни полосок на каждый прямоугольник
            var id = corner(r);
            for (int i = 0; i < 4; i++) {
                int right = i & 1, down = i >> 1;
                g.blit(RenderPipelines.GUI_TEXTURED, id, px + right * (pw - r), py + down * (ph - r),
                    right * r, down * r, r, r, 2 * r, 2 * r, color);
            }
            g.fill(px + r, py, px + pw - r, py + r, color);
            g.fill(px, py + r, px + pw, py + ph - r, color);
            g.fill(px + r, py + ph - r, px + pw - r, py + ph, color);
        }
        g.pose().popMatrix();
    }

    private static final net.minecraft.resources.Identifier[] CORNERS = new net.minecraft.resources.Identifier[65];

    /** Белый сглаженный круг радиуса r, создаётся один раз. */
    private static net.minecraft.resources.Identifier corner(int r) {
        if (CORNERS[r] == null) {
            var image = new com.mojang.blaze3d.platform.NativeImage(2 * r, 2 * r, false);
            for (int y = 0; y < 2 * r; y++)
                for (int x = 0; x < 2 * r; x++) {
                    double a = Math.max(0, Math.min(1, r - Math.hypot(x + 0.5 - r, y + 0.5 - r) + 0.5));
                    image.setPixel(x, y, (int) (a * 255) << 24 | 0xFFFFFF);
                }
            var id = GazyavaVisual.id("corner/" + r);
            Minecraft.getInstance().getTextureManager().register(id,
                new net.minecraft.client.renderer.texture.DynamicTexture(() -> "corner", image));
            CORNERS[r] = id;
        }
        return CORNERS[r];
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        float dens = Opt.OPACITY.range(0.10f, 0.70f) * fade; // прозрачное стекло: чем меньше, тем прозрачнее
        int acc = Ui.soft() & 0xFFFFFF;
        boolean full = !Module.LITE_FX.enabled;
        int dark = mix(0xFF0E0F18, 0xFF000000 | acc, 0.10f) & 0xFFFFFF;
        // мягкий ореол: слои с общей прозрачностью, к краю плавно уходящие в ноль, это и есть «размытие»
        int layers = full ? 2 + Math.round(Opt.HUD_BLUR.value * 6) : 1;
        int each = Math.max(1, (int) (dens * 90 / layers));
        for (int i = layers; i >= 1; i--) round(g, x - i, y - i, w + 2 * i, h + 2 * i, each << 24 | dark);
        round(g, x - 1, y - 1, w + 2, h + 2, (int) (dens * 36) << 24 | 0xFFFFFF);
        round(g, x, y, w, h, (int) (dens * 150) << 24 | dark);
        if (h >= 12) g.fillGradient(x + 3, y + 2, x + w - 3, y + 2 + Math.max(3, h / 3), (int) (dens * 44) << 24 | 0xFFFFFF, 0x00FFFFFF);
        if (full && h >= 14) g.fillGradient(x + 4, y + h - 6, x + w - 4, y + h - 1, 0x00000000, (int) (dens * 36) << 24 | acc);
        g.fill(x + 6, y, x + w - 6, y + 1, (int) (dens * 80) << 24 | 0xFFFFFF);
        g.fill(x + 8, y + h - 1, x + w - 8, y + h, (int) (dens * 80) << 24 | acc);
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
