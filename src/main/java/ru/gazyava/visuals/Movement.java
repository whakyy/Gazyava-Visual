package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** Движение: автоспринт. */
public final class Movement {
    private Movement() {}

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || !Module.AUTO_SPRINT.enabled) return;
        if (mc.options.keyUp.isDown() && !p.isUsingItem() && !p.horizontalCollision && p.getFoodData().getFoodLevel() > 6)
            p.setSprinting(true);
    }
}
