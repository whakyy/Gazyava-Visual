package ru.gazyava.visuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Спавнеры вокруг: поиск среди загруженных чанков (то, что прислал сервер), контуры, стрелки и плашка-трекер. */
final class Spawners {
    record Hit(BlockPos pos, boolean trial, double dist) {}

    /** Ближайшие первыми. */
    static final List<Hit> found = new ArrayList<>();
    private static long lastScan;

    static int radius() { return Math.round(Opt.SPAWNER_RADIUS.range(64f, 256f)); }

    /** Пересчёт раз в 0.5 с: дёшево даже на 256 блоков. */
    static void scan(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastScan < 500) return;
        lastScan = now;
        found.clear();
        if (mc.level == null || mc.player == null) return;
        int r = radius();
        double r2 = (double) r * r;
        var me = mc.player.position();
        int cx = mc.player.blockPosition().getX() >> 4, cz = mc.player.blockPosition().getZ() >> 4;
        int cr = r / 16 + 1;
        for (int x = cx - cr; x <= cx + cr; x++) {
            for (int z = cz - cr; z <= cz + cr; z++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values()) {
                    var state = be.getBlockState();
                    boolean spawner = state.is(Blocks.SPAWNER), trial = state.is(Blocks.TRIAL_SPAWNER);
                    if (!spawner && !trial) continue;
                    BlockPos p = be.getBlockPos();
                    double d2 = center(p).distanceToSqr(me);
                    if (d2 <= r2) found.add(new Hit(p.immutable(), trial, Math.sqrt(d2)));
                }
            }
        }
        found.sort((a, b) -> Double.compare(a.dist, b.dist));
    }

    static Vec3 center(BlockPos p) { return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    static void clear() { found.clear(); lastScan = 0; }

    /** Трекер: сколько найдено и пять ближайших с координатами. */
    static void hud(GuiGraphicsExtractor g, Minecraft mc, boolean edit) {
        if (!Module.SPAWNER_ESP.on(2) || mc.player == null) return;
        scan(mc);
        List<String> rows = new ArrayList<>();
        rows.add("Спавнеры: " + found.size() + "   радиус " + radius());
        for (int i = 0; i < Math.min(5, found.size()); i++) {
            Hit h = found.get(i);
            rows.add(Math.round(h.dist) + "м  " + dir(mc, h.pos) + "  " + h.pos.getX() + " " + h.pos.getY() + " " + h.pos.getZ()
                + (h.trial ? "  (испыт.)" : ""));
        }
        if (found.isEmpty() && edit) rows.add("120м  С  100 64 -200");
        int w = 0;
        for (String s : rows) w = Math.max(w, mc.font.width(Hud.t(s)));
        w += 16;
        int h = rows.size() * 11 + 7;
        int[] at = Layout.SPAWNERS.place(g, w, h);
        Hud.panel(g, at[0], at[1], w, h);
        for (int i = 0; i < rows.size(); i++) {
            g.text(mc.font, Hud.t(rows.get(i)), at[0] + 8, at[1] + 4 + i * 11, Hud.fadeC(i == 0 ? Hud.TEXT : 0xFFD9B8FF), true);
        }
    }

    /** Сторона света от игрока до точки: С, СВ, В... */
    private static String dir(Minecraft mc, BlockPos p) {
        double dx = p.getX() + 0.5 - mc.player.getX(), dz = p.getZ() + 0.5 - mc.player.getZ();
        String[] n = {"В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ", "С", "СВ"};
        int i = (int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4));
        return n[((i % 8) + 8) % 8];
    }
}
