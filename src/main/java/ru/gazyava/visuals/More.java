package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Сессия, пинг, последний удар, эмоции, оттенок экрана и эффект входа в мир. */
public final class More {
    static final List<long[]> emotes = new ArrayList<>();
    static int kills, deaths;
    private static long sessionStart, joinAt, lastHitAt;
    private static String lastHitText = "";
    private static boolean wasDead;
    private static int ticks, maxPing, shownMax;
    private static long maxAt;
    private static final int[][] TINTS = {{-1, -1}, {0xFF7A3C, 0xFF3C7A}, {0x2A3C9A, 0x6A2A9A}, {0x3CFFB0, 0x2A8CFF}};

    private More() {}

    static void reset() {
        sessionStart = 0;
        kills = deaths = 0;
        maxPing = shownMax = 0;
        wasDead = false;
        emotes.clear();
    }

    static void lastHit(String victim, float dmg) {
        lastHitText = String.format(Locale.ROOT, "−%.1f  %s", dmg, victim);
        lastHitAt = System.currentTimeMillis();
    }

    static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (sessionStart == 0) {
            sessionStart = joinAt = now;
        }
        boolean dead = mc.player.isDeadOrDying();
        if (dead && !wasDead) deaths++;
        wasDead = dead;
        if (GazyavaVisual.emoteKey != null)
            while (GazyavaVisual.emoteKey.consumeClick())
                if (Module.EMOTE.enabled && Compat.screen(mc) == null) emotes.add(new long[] {now});
        if (++ticks % 10 == 0 && mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) {
                int ping = info.getLatency();
                if (ping >= maxPing || now - maxAt > 30000) {
                    maxPing = ping;
                    maxAt = now;
                }
                shownMax = maxPing;
            }
        }
    }

    /** Под HUD: цветная дымка сверху. */
    static void under(GuiGraphicsExtractor g, Minecraft mc) {
        if (!Module.SKY_TINT.enabled) return;
        int w = g.guiWidth(), h = g.guiHeight(), m = Module.SKY_TINT.mode;
        int top = m == 0 ? Config.accent(0x38) : (0x38 << 24) | TINTS[m][0];
        int bot = m == 0 ? Config.accent(0x14) : (0x14 << 24) | TINTS[m][1];
        g.fillGradient(0, 0, w, h / 2, top, 0x00000000);
        g.fillGradient(0, h / 2, w, h, 0x00000000, bot);
    }

    private static void box(GuiGraphicsExtractor g, Minecraft mc, Layout l, boolean edit, String s, int color) {
        Component c = Hud.t(s);
        int w = mc.font.width(c) + 16;
        int[] at = l.place(g, w, 18);
        Hud.panel(g, at[0], at[1], w, 18);
        g.text(mc.font, c, at[0] + 8, at[1] + 4, Hud.fadeC(color), true);
    }

    static void hud(GuiGraphicsExtractor g, Minecraft mc, boolean edit) {
        long now = System.currentTimeMillis();
        if (Module.SESSION.enabled) {
            long sec = sessionStart == 0 ? 0 : (now - sessionStart) / 1000;
            String s = String.format(Locale.ROOT, "%d:%02d:%02d   У %d   С %d", sec / 3600, sec / 60 % 60, sec % 60, kills, deaths);
            box(g, mc, Layout.SESSION, edit, s, Hud.TEXT);
        }
        if (Module.SERVER.enabled) {
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            int ping = info == null ? 0 : info.getLatency();
            int color = ping < 80 ? 0xFF7CE0A0 : ping < 160 ? 0xFFFFD060 : 0xFFFF6B6B;
            box(g, mc, Layout.SERVER, edit, ping + " мс   макс " + shownMax, color);
        }
        Spawners.hud(g, mc, edit);
        Radar.hud(g, mc, edit);
        if (Module.LAST_HIT.enabled && (now - lastHitAt < 4000 || edit)) {
            box(g, mc, Layout.LASTHIT, edit, lastHitText.isEmpty() ? "−4.5  Игрок" : lastHitText, 0xFFFFC947);
        }
    }

    /** Поверх всего: плавное появление при входе в мир. */
    static void over(GuiGraphicsExtractor g, Minecraft mc) {
        if (!Module.JOIN_FX.enabled || joinAt == 0) return;
        long age = System.currentTimeMillis() - joinAt;
        if (age > 2200) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float fade = Math.max(0f, Math.min(1f, 1f - (age - 500) / 1500f));
        g.fill(0, 0, w, h, ((int) (255 * fade) << 24));
        float text = (float) Math.sin(Math.min(1f, age / 2200f) * Math.PI);
        int a = (int) (255 * Math.max(0f, Math.min(1f, text * 1.6f)));
        Component c = Hud.t("M I S E R Y   C L I E N T");
        g.text(mc.font, c, (w - mc.font.width(c)) / 2, h / 2 - 4, Hud.fadeC((a << 24) | 0xEDEDF0), true);
        int lw = (int) (mc.font.width(c) * Math.min(1f, age / 900f));
        g.fill((w - lw) / 2, h / 2 + 8, (w + lw) / 2, h / 2 + 9, Config.accent(a));
    }
}
