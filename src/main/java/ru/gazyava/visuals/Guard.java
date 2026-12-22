package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Автоливай: если рядом (до 100 блоков) появился другой игрок, сразу выходим с сервера.
 * Пока модуль включён, на этот сервер снова не пускает (выходит сразу после входа). Выключил модуль или .guard unlock: пускает.
 * Видны только игроки, которых сервер присылает клиенту (обычно до 48–128 блоков, зависит от сервера).
 */
final class Guard {
    private Guard() {}

    static final double RADIUS = 100;
    private static String locked;
    private static Object level;
    private static int grace;

    private static String server(Minecraft mc) {
        var s = mc.getCurrentServer();
        return s == null ? "single" : s.ip;
    }

    static void unlock() { locked = null; }

    static void tick(Minecraft mc) {
        if (!Module.GUARD.enabled) {
            locked = null;
            return;
        }
        if (!Module.AUTO_FARM.enabled) return; // работает только пока включён Автосбор
        if (mc.level == null || mc.player == null) {
            level = null;
            return;
        }
        // при заходе ничего не делаем, пока мир не загрузился и не прошло ~3 секунды игры
        if (mc.level != level) {
            level = mc.level;
            grace = 0;
        }
        if (grace < 60) {
            if (Compat.screen(mc) == null) grace++;
            return;
        }
        if (Module.GUARD.flagOn[1] && locked != null && locked.equals(server(mc))) {
            Hud.notify("Автоливай: вход на этот сервер заблокирован (.guard unlock)");
            mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
            return;
        }
        var near = new java.util.ArrayList<String>();
        for (var o : mc.level.players()) {
            if (o == mc.player || o.isSpectator()) continue;
            String name = o.getName().getString();
            if (Module.GUARD.flagOn[0] && Social.isFriend(name)) continue;
            double d = o.distanceTo(mc.player);
            if (d <= RADIUS) near.add(name + " (" + Math.round(d) + " блоков)");
        }
        if (!near.isEmpty()) trip(mc, near);
    }

    private static void trip(Minecraft mc, java.util.List<String> near) {
        locked = server(mc);
        Module.AUTO_FARM.enabled = false;
        Hud.notify("Автоливай: рядом " + String.join(", ", near));
        Tg.send("⚠ Автоливай: " + mc.getUser().getName() + " вышел с " + locked + "\nРядом были:\n" + String.join("\n", near));
        mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
    }
}
