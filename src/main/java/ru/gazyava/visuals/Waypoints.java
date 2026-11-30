package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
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
                // невидимых и присевших не подсвечиваем
                if (other == mc.player || other.isInvisible() || other.isCrouching() || !Social.isFriend(nick)
                        || !mc.player.hasLineOfSight(other)) continue;
                float[] p = Fx.project(other.getPosition(partial).add(0, other.getBbHeight() + 0.8, 0));
                if (p != null)
                    label(g, mc, "★ " + nick + " · " + (int) mc.player.distanceTo(other) + "м",
                        Math.round(p[0] / scale), Math.round(p[1] / scale) - 6, 0xFF6BE58A);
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
