package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;

/** Команды из игрового чата (на сервер не уходят): .route add / undo / clear, .guard unlock. */
final class Cmd {
    private Cmd() {}

    /** true: сообщение наше, на сервер не отправляем. */
    static boolean command(String msg) {
        String m = msg.trim().replaceFirst("^\\.\\s+", "."); // телефон любит вставлять пробел
        String low = m.toLowerCase(java.util.Locale.ROOT); // и большие буквы
        if (low.startsWith(".aura")) {
            AttackAura.command(m.substring(5).trim());
            return true;
        }
        if (low.startsWith(".tg")) {
            Tg.command(m.substring(3).trim());
            return true;
        }
        if (low.startsWith(".route")) {
            route(m.substring(6).trim());
            return true;
        }
        if (low.equals(".guard unlock")) {
            Guard.unlock();
            Hud.notify("Автоливай: вход разрешён");
            return true;
        }
        return false;
    }

    private static void route(String a) {
        var mc = Minecraft.getInstance();
        if (a.equals("add") && mc.player != null) {
            Route.points.add(mc.player.blockPosition());
            Route.save();
            Hud.notify("Точка " + Route.points.size() + " добавлена");
        } else if (a.equals("undo") && !Route.points.isEmpty()) {
            Route.points.remove(Route.points.size() - 1);
            Route.save();
            Hud.notify("Точек: " + Route.points.size());
        } else if (a.equals("clear")) {
            Route.points.clear();
            Route.save();
            Hud.notify("Маршрут очищен");
        } else {
            Hud.notify("Точек: " + Route.points.size() + ". .route add / undo / clear. Включи галочку «Маршрут» в Автосборе");
        }
    }
}
