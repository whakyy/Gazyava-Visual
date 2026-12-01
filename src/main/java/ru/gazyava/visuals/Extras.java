package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import ru.gazyava.visuals.mixin.BossAccessor;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;

/** Бинды, клавиши и CPS, хотбар, скорборд, босс-бар, обводка блока. */
public final class Extras {
    static String keyName(int key) {
        return key < 0 ? "нет" : InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString();
    }

    static void binds(Minecraft mc) {
        for (Module m : Module.values()) {
            if (m.bind < 0) continue;
            boolean down = InputConstants.isKeyDown(mc.getWindow(), m.bind);
            if (down && !m.held && mc.gui.screen() == null && mc.player != null) {
                m.enabled = !m.enabled;
                Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
                Config.save();
            }
            m.held = down;
        }
    }

    private static final ArrayDeque<Long> left = new ArrayDeque<>(), right = new ArrayDeque<>();
    private static boolean wasLeft, wasRight;

    static void hud(GuiGraphicsExtractor g, Minecraft mc, boolean edit) {
        long now = System.currentTimeMillis();
        boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
        if (l && !wasLeft) left.add(now);
        if (r && !wasRight) right.add(now);
        wasLeft = l;
        wasRight = r;
        left.removeIf(t -> now - t > 1000);
        right.removeIf(t -> now - t > 1000);
        if (Module.KEYS.enabled) {
            int[] at = Layout.KEYS.place(g, 64, 76);
            int x = at[0], y = at[1];
            key(g, mc, "W", x + 22, y, 20, mc.options.keyUp.isDown());
            key(g, mc, "A", x, y + 19, 20, mc.options.keyLeft.isDown());
            key(g, mc, "S", x + 22, y + 19, 20, mc.options.keyDown.isDown());
            key(g, mc, "D", x + 44, y + 19, 20, mc.options.keyRight.isDown());
            key(g, mc, "ЛКМ " + left.size(), x, y + 38, 31, l);
            key(g, mc, "ПКМ " + right.size(), x + 33, y + 38, 31, r);
            key(g, mc, "ПРЫЖОК", x, y + 57, 64, mc.options.keyJump.isDown());
        }
        if (Module.ONLINE.enabled) {
            Component c = Hud.t(Online.label());
            int w = mc.font.width(c) + 16;
            int[] at = Layout.ONLINE.place(g, w, 18);
            Hud.panel(g, at[0], at[1], w, 18);
            g.text(mc.font, c, at[0] + 8, at[1] + 4, Hud.TEXT, false);
        }
    }

    private static void key(GuiGraphicsExtractor g, Minecraft mc, String name, int x, int y, int w, boolean down) {
        if (down) Hud.round(g, x, y, w, 17, Config.accent(230));
        else Hud.panel(g, x, y, w, 17);
        Component c = Hud.t(name);
        g.text(mc.font, c, x + (w - mc.font.width(c)) / 2, y + 4, down ? 0xFF111117 : Hud.TEXT, false);
    }

    private static float slotX;
    private static long slotTime;

    static void hotbar(GuiGraphicsExtractor g, Minecraft mc) {
        var inv = mc.player.getInventory();
        int x = g.guiWidth() / 2 - 91, y = g.guiHeight() - 22, selected = inv.getSelectedSlot();
        long now = System.currentTimeMillis();
        slotX += (selected * 20 - slotX) * Math.min(1f, (now - slotTime) / 60f);
        slotTime = now;
        Hud.panel(g, x, y, 182, 21);
        Hud.round(g, x + Math.round(slotX) + 1, y + 1, 20, 19, Config.accent(90));
        g.fill(x + Math.round(slotX) + 6, y + 19, x + Math.round(slotX) + 16, y + 20, Config.accent(255));
        for (int i = 0; i < 9; i++) slot(g, mc, inv.getItem(i), x + 3 + i * 20, y + 2);
        ItemStack off = mc.player.getOffhandItem();
        if (!off.isEmpty()) {
            Hud.panel(g, x - 26, y, 22, 21);
            slot(g, mc, off, x - 23, y + 2);
        }
    }

    private static void slot(GuiGraphicsExtractor g, Minecraft mc, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        g.item(stack, x, y);
        g.itemDecorations(mc.font, stack, x, y);
    }

    static void scoreboard(GuiGraphicsExtractor g, Minecraft mc) {
        if (mc.level == null) return;
        Scoreboard board = mc.level.getScoreboard();
        Objective objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return;
        List<PlayerScoreEntry> rows = board.listPlayerScores(objective).stream().filter(e -> !e.isHidden())
            .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()).limit(15).toList();
        List<Component> names = rows.stream().<Component>map(e ->
            PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.owner()), e.ownerName())).toList();
        Component title = objective.getDisplayName();
        int w = mc.font.width(title) + 16;
        for (Component name : names) w = Math.max(w, mc.font.width(name) + 40);
        int h = 18 + rows.size() * 10;
        int[] at = Layout.SCOREBOARD.place(g, w, h);
        Hud.panel(g, at[0], at[1], w, h);
        g.fill(at[0] + 6, at[1] + 14, at[0] + w - 6, at[1] + 15, Config.accent(255));
        g.text(mc.font, title, at[0] + (w - mc.font.width(title)) / 2, at[1] + 4, Hud.TEXT, false);
        for (int i = 0; i < rows.size(); i++) {
            int y = at[1] + 17 + i * 10;
            g.text(mc.font, names.get(i), at[0] + 7, y, Hud.TEXT, false);
            String score = String.valueOf(rows.get(i).value());
            g.text(mc.font, score, at[0] + w - 7 - mc.font.width(score), y, Config.accent(255), false);
        }
    }

    static void bossBars(GuiGraphicsExtractor g, Minecraft mc) {
        int y = Module.COMPASS.enabled ? 52 : 6, x = g.guiWidth() / 2 - 91;
        for (var boss : ((BossAccessor) mc.gui.hud.getBossOverlay()).gazyava$events().values()) {
            Hud.panel(g, x, y, 182, 20);
            Component name = boss.getName();
            g.text(mc.font, name, g.guiWidth() / 2 - mc.font.width(name) / 2, y + 3, Hud.TEXT, false);
            g.fill(x + 6, y + 14, x + 176, y + 16, 0x30FFFFFF);
            g.fill(x + 6, y + 14, x + 6 + Math.round(170 * Math.max(0f, Math.min(1f, boss.getProgress()))), y + 16,
                Config.accent(255));
            y += 23;
            if (y > g.guiHeight() / 3) break;
        }
    }

    private static final double[] box = new double[6];
    private static boolean hasBox;
    private static long boxTime;

    static void blockOutline(Minecraft mc) {
        Module m = Module.BLOCK_OUTLINE;
        if (!m.enabled || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            hasBox = false;
            return;
        }
        var pos = hit.getBlockPos();
        var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
        if (shape.isEmpty()) return;
        var b = shape.bounds().move(pos).inflate(0.003);
        double[] to = {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
        long now = System.currentTimeMillis();
        double k = hasBox ? Math.min(1.0, (now - boxTime) / 70.0) : 1.0;
        boxTime = now;
        hasBox = true;
        for (int i = 0; i < 6; i++) box[i] += (to[i] - box[i]) * k;
        Fx.style(m, null);
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) != 0) continue;
                Vec3 a = corner(i), c = corner(i | bit);
                // ребро режем на части, чтобы не пропадало вплотную к камере
                for (int s = 0; s < 4; s++) {
                    Vec3 from = a.lerp(c, s / 4.0), end = a.lerp(c, (s + 1) / 4.0);
                    if (m.mode == 1) Fx.line(from, end, Config.accent(60), 7);
                    Fx.line(from, end, Config.accent(255), 2);
                }
            }
        }
    }

    private static Vec3 corner(int i) {
        return new Vec3(box[(i & 1) != 0 ? 3 : 0], box[(i & 2) != 0 ? 4 : 1], box[(i & 4) != 0 ? 5 : 2]);
    }

    /** Цвет неба и тумана 0xRRGGBB. */
    public static int skyColor() {
        return switch (Module.SKY.mode) {
            case 1 -> 0xE8845A;
            case 2 -> 0xE58AC4;
            case 3 -> 0x3FB892;
            case 4 -> 0x141A3C;
            default -> Config.accent(255) & 0xFFFFFF;
        };
    }
}
