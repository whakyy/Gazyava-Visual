package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Игроки рядом: имя, расстояние и сторона света. Красным те, кто ближе радиуса Автоливая (100 блоков). */
final class Radar {
    private Radar() {}

    private record Row(String name, double dist, String dir, boolean friend) {}

    /** Самый далёкий игрок, которого сервер когда-либо присылал в этом мире: за ним сервер игроков не показывает. */
    private static double maxSeen;
    private static Object world;

    static void hud(GuiGraphicsExtractor g, Minecraft mc, boolean edit) {
        if (!Module.RADAR.enabled || mc.player == null || mc.level == null) return;
        if (world != mc.level) {
            world = mc.level;
            maxSeen = 0;
        }
        List<Row> rows = new ArrayList<>();
        for (var o : mc.level.players()) {
            if (o == mc.player) continue;
            double d = o.distanceTo(mc.player);
            maxSeen = Math.max(maxSeen, d);
            String name = o.getName().getString();
            rows.add(new Row(name, d, dir(mc, o.getX() - mc.player.getX(), o.getZ() - mc.player.getZ()), Social.isFriend(name)));
        }
        rows.sort(Comparator.comparingDouble(Row::dist));
        if (rows.isEmpty() && edit) rows.add(new Row("Игрок", 80, "С", false));
        List<String> text = new ArrayList<>();
        text.add("Игроки рядом: " + rows.size());
        for (int i = 0; i < Math.min(6, rows.size()); i++) {
            Row r = rows.get(i);
            text.add(r.name + "  " + Math.round(r.dist) + "м  " + r.dir);
        }
        if (rows.isEmpty()) text.add("никого не видно");
        if (maxSeen > 0) text.add("сервер показывает до ~" + Math.round(maxSeen) + "м");
        int w = 0;
        for (String s : text) w = Math.max(w, mc.font.width(Hud.t(s)));
        w += 16;
        int h = text.size() * 11 + 7;
        int[] at = Layout.RADAR.place(g, w, h);
        Hud.panel(g, at[0], at[1], w, h);
        for (int i = 0; i < text.size(); i++) {
            int color = Hud.MUTED;
            if (i == 0) color = Hud.TEXT;
            else if (i - 1 < rows.size()) {
                Row r = rows.get(i - 1);
                color = r.friend ? 0xFF55FF77 : r.dist <= Guard.RADIUS ? 0xFFFF5555 : Hud.TEXT;
            }
            g.text(mc.font, Hud.t(text.get(i)), at[0] + 8, at[1] + 4 + i * 11, Hud.fadeC(color), true);
        }
    }

    private static String dir(Minecraft mc, double dx, double dz) {
        String[] n = {"В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ", "С", "СВ"};
        int i = (int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4));
        return n[((i % 8) + 8) % 8];
    }
}
