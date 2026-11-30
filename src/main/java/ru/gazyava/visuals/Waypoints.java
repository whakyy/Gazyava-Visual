package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Метки и подписи друзей поверх мира. */
final class Waypoints {
    static ItemStack stack(String id) {
        Identifier key = Identifier.tryParse(id);
        ItemStack stack = key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key));
        return stack.isEmpty() ? new ItemStack(Items.COMPASS) : stack;
    }

    static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** Свой цвет из настроек, иначе зелёный. */
    private static int friendColor() {
        int c = Module.FRIEND_TAGS.color;
        return 0xFF000000 | (c < 0 ? 0x6BE58A : Config.rgb(c));
    }

    /** Друг, которого и так видно: невидимых, присевших и скрытых за стеной не выделяем. */
    private static boolean visibleFriend(Minecraft mc, Player other) {
        return other != mc.player && !other.isInvisible() && !other.isCrouching()
            && Social.isFriend(other.getGameProfile().name()) && mc.player.hasLineOfSight(other);
    }

    /** Кольцо под ногами и вращающийся ромб над головой. */
    static void friendShapes(Minecraft mc, float partial, long now) {
        Module m = Module.FRIEND_TAGS;
        if (!m.enabled || mc.level == null) return;
        int color = friendColor(), glow = color & 0x00FFFFFF | 0x50000000;
        for (var other : mc.level.players()) {
            if (!visibleFriend(mc, other)) continue;
            Vec3 feet = other.getPosition(partial);
            Fx.style(m, feet);
            if (m.mode != 1) {
                Fx.ring(feet.add(0, 0.05, 0), 0.65, 48, 0, glow, 10);
                Fx.ring(feet.add(0, 0.05, 0), 0.65, 48, 0, color, 3);
            }
            if (m.mode != 2) {
                Vec3 c = feet.add(0, other.getBbHeight() + 0.55 + Math.sin(now / 300.0) * 0.06, 0);
                Vec3 up = c.add(0, 0.25, 0), down = c.add(0, -0.25, 0);
                double spin = now / 600.0;
                for (int i = 0; i < 4; i++) {
                    Vec3 a = Fx.at(c, 0.17, spin + i * Math.PI / 2, 0);
                    Vec3 b = Fx.at(c, 0.17, spin + (i + 1) * Math.PI / 2, 0);
                    Fx.line(a, b, color, 3);
                    Fx.line(a, up, color, 3);
                    Fx.line(a, down, color, 3);
                }
            }
        }
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, float partial, int scale) {
        if (mc.player == null || mc.level == null) return;
        Vec3 self = mc.player.getPosition(partial);
        if (Module.WAYPOINTS.enabled) {
            for (Social.Mark m : Social.marks()) {
                Vec3 pos = new Vec3(m.x() + 0.5, m.y() + 1.2, m.z() + 0.5);
                float[] p = Fx.project(pos);
                if (p == null) continue;
                int x = Math.round(p[0] / scale), y = Math.round(p[1] / scale);
                Hud.round(g, x - 11, y - 11, 22, 22, 0xB0101015);
                g.fill(x - 6, y + 10, x + 6, y + 11, Config.accent(255));
                g.item(stack(m.item()), x - 8, y - 8);
                label(g, mc, m.name() + " · " + (int) self.distanceTo(pos) + "м", x, y + 14, 0xFFFFFFFF);
            }
        }
        if (Module.FRIEND_TAGS.enabled) {
            for (var other : mc.level.players()) {
                String nick = other.getGameProfile().name();
                if (!visibleFriend(mc, other)) continue;
                float[] p = Fx.project(other.getPosition(partial).add(0, other.getBbHeight() + 1.15, 0));
                if (p != null)
                    label(g, mc, "★ " + nick + " · " + (int) mc.player.distanceTo(other) + "м",
                        Math.round(p[0] / scale), Math.round(p[1] / scale) - 6, friendColor());
            }
        }
    }

    private static void label(GuiGraphicsExtractor g, Minecraft mc, String text, int x, int y, int color) {
        var label = Hud.t(text);
        int width = mc.font.width(label);
        Hud.round(g, x - width / 2 - 4, y - 2, width + 8, 12, 0x90101015);
        g.text(mc.font, label, x - width / 2, y, color, false);
    }
}
