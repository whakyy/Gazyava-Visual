package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/** Движение: автоспринт и автоеда. */
public final class Movement {
    private Movement() {}

    /** Слот, в котором сейчас едим (-1 — не едим), прежний слот и сколько тиков едим. */
    private static int eatSlot = -1, prevSlot, eatTicks, eatPause;

    /** Идёт автоеда: остальные автоматы на это время стоят. */
    public static boolean eating() {
        return eatSlot >= 0;
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null) return;
        eat(mc, p);
        if (!Module.AUTO_SPRINT.enabled) return;
        if (mc.options.keyUp.isDown() && !p.isUsingItem() && !p.horizontalCollision && p.getFoodData().getFoodLevel() > 6)
            p.setSprinting(true);
    }

    private static void eat(Minecraft mc, Player p) {
        boolean on = Module.AUTO_EAT.enabled && mc.level != null && Compat.screen(mc) == null && !p.isCreative() && !p.isSpectator();
        if (eatSlot >= 0) {
            eatTicks++;
            boolean done = !on || (eatTicks > 6 && !p.isUsingItem()) || eatTicks > 90;
            if (done) {
                mc.options.keyUse.setDown(false);
                p.getInventory().setSelectedSlot(prevSlot);
                eatSlot = -1;
                eatPause = 12;
            } else {
                p.getInventory().setSelectedSlot(eatSlot);
                mc.options.keyUse.setDown(true);
            }
            return;
        }
        if (eatPause > 0) eatPause--;
        if (!on || eatPause > 0 || p.getFoodData().getFoodLevel() > 12) return;
        int slot = foodSlot(p);
        if (slot < 0) return;
        prevSlot = p.getInventory().getSelectedSlot();
        eatSlot = slot;
        eatTicks = 0;
    }

    private static int foodSlot(Player p) {
        for (int i = 0; i < 9; i++) {
            var s = p.getInventory().getItem(i);
            if (s.isEmpty() || !s.has(DataComponents.FOOD)) continue;
            if (s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO) || s.is(Items.PUFFERFISH)
                || s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE) || s.is(Items.CHORUS_FRUIT)
                || s.is(Items.SUSPICIOUS_STEW)) continue;
            return i;
        }
        return -1;
    }
}
