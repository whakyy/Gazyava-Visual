package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/** Движение: автоспринт, автоеда и автоинвиз. */
public final class Movement {
    private Movement() {}

    /** Слот, из которого сейчас пьём или едим (-1 — нет), прежний слот, тики и пауза. */
    private static int useSlot = -1, prevSlot, useTicks, usePause;
    /** Что используем: false еду, true зелье невидимости. */
    private static boolean potion;
    private static boolean hadInvis, pendingInvis;

    /** Идёт автоеда или автоинвиз: остальные автоматы на это время стоят. */
    public static boolean eating() {
        return useSlot >= 0 || Repair.busy();
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null) return;
        if (!Repair.busy()) use(mc, p);
        if (!Module.AUTO_SPRINT.enabled) return;
        if (mc.options.keyUp.isDown() && !p.isUsingItem() && !p.horizontalCollision && p.getFoodData().getFoodLevel() > 6)
            p.setSprinting(true);
    }

    private static void use(Minecraft mc, Player p) {
        boolean ready = mc.level != null && Compat.screen(mc) == null && !p.isSpectator();
        if (useSlot >= 0) {
            useTicks++;
            boolean allowed = ready && (potion ? Module.AUTO_USE.on(1) : Module.AUTO_USE.on(0) && !p.isCreative());
            boolean done = !allowed || (useTicks > 6 && !p.isUsingItem()) || useTicks > 90;
            if (done) {
                mc.options.keyUse.setDown(false);
                p.getInventory().setSelectedSlot(prevSlot);
                useSlot = -1;
                usePause = potion ? 80 : 12;
            } else {
                p.getInventory().setSelectedSlot(useSlot);
                mc.options.keyUse.setDown(true);
            }
            return;
        }
        if (!Module.AUTO_USE.on(1)) {
            hadInvis = false;
            pendingInvis = false;
        } else {
            MobEffectInstance invis = p.getEffect(MobEffects.INVISIBILITY);
            if (invis == null && hadInvis) pendingInvis = true; // кончилась сама
            if (invis != null) pendingInvis = false;
            hadInvis = invis != null;
            if (usePause == 0 && ready && !p.isUsingItem()
                && (pendingInvis || (invis != null && !invis.isInfiniteDuration() && invis.getDuration() <= 600))) {
                int slot = invisSlot(p);
                if (slot >= 0) {
                    start(p, slot, true);
                    return;
                }
            }
        }
        if (usePause > 0) usePause--;
        if (!Module.AUTO_USE.on(0) || !ready || p.isCreative() || usePause > 0 || p.isUsingItem()
            || p.getFoodData().getFoodLevel() > 12) return;
        int slot = foodSlot(p);
        if (slot >= 0) start(p, slot, false);
    }

    private static void start(Player p, int slot, boolean drinkPotion) {
        prevSlot = p.getInventory().getSelectedSlot();
        useSlot = slot;
        useTicks = 0;
        potion = drinkPotion;
        if (drinkPotion) pendingInvis = false;
    }

    /** Питьевое зелье с невидимостью на панели быстрого доступа. */
    private static int invisSlot(Player p) {
        for (int i = 0; i < 9; i++) {
            var s = p.getInventory().getItem(i);
            if (!s.is(Items.POTION)) continue;
            var contents = s.get(DataComponents.POTION_CONTENTS);
            if (contents == null) continue;
            for (MobEffectInstance e : contents.getAllEffects())
                if (e.getEffect().equals(MobEffects.INVISIBILITY)) return i;
        }
        return -1;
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
