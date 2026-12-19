package ru.gazyava.visuals;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Locale;

/** Свап по клавише: тотем ↔ сфера в левой руке и элитры ↔ нагрудник. Клавиши меняются в Управлении. */
public final class Swap {
    private Swap() {}

    static KeyMapping totemKey, elytraKey;
    private static int wait;

    private static boolean isTotem(ItemStack s) { return s.is(Items.TOTEM_OF_UNDYING); }

    /** Сфера — любой предмет с «сфер» или «sphere» в названии (на серверах это кастомный предмет). */
    private static boolean isSphere(ItemStack s) {
        if (s.isEmpty() || isTotem(s)) return false;
        String n = s.getHoverName().getString().toLowerCase(Locale.ROOT);
        return n.contains("сфер") || n.contains("sphere");
    }

    static void tick(Minecraft mc) {
        if (wait > 0) wait--;
        Player p = mc.player;
        if (p == null || mc.gameMode == null || Compat.screen(mc) != null) {
            if (totemKey != null) while (totemKey.consumeClick()) { /* не в игре */ }
            if (elytraKey != null) while (elytraKey.consumeClick()) { /* не в игре */ }
            return;
        }
        boolean totem = false, elytra = false;
        while (totemKey.consumeClick()) totem = true;
        while (elytraKey.consumeClick()) elytra = true;
        if (wait > 0) return;
        if (totem && Module.SWAP_TOTEM.enabled) swapOffhand(mc, p);
        else if (elytra && Module.SWAP_ELYTRA.enabled) swapElytra(mc, p);
    }

    /** В левой руке тотем — кладём сферу, сфера или пусто — кладём тотем. */
    private static void swapOffhand(Minecraft mc, Player p) {
        InventoryMenu menu = p.inventoryMenu;
        ItemStack off = menu.getSlot(45).getItem();
        boolean wantSphere = isTotem(off);
        int slot = find(menu, wantSphere);
        if (slot < 0) slot = find(menu, !wantSphere && !isSphere(off));
        if (slot < 0) return;
        Compat.click(mc, p, slot, 40, true);
        wait = 4;
    }

    private static int find(InventoryMenu menu, boolean sphere) {
        for (int i = 9; i < 45; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (sphere ? isSphere(s) : isTotem(s)) return i;
        }
        return -1;
    }

    /** На груди элитры — надеваем лучший нагрудник из инвентаря, иначе надеваем элитры. */
    private static void swapElytra(Minecraft mc, Player p) {
        InventoryMenu menu = p.inventoryMenu;
        boolean wearingElytra = menu.getSlot(6).getItem().is(Items.ELYTRA);
        int best = -1, bestScore = -1;
        for (int i = 9; i < 45; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (wearingElytra) {
                if (!s.is(ItemTags.CHEST_ARMOR)) continue;
                int score = s.is(Items.NETHERITE_CHESTPLATE) ? 5 : s.is(Items.DIAMOND_CHESTPLATE) ? 4
                    : s.is(Items.IRON_CHESTPLATE) ? 3 : s.is(Items.CHAINMAIL_CHESTPLATE) ? 2 : 1;
                if (score > bestScore) { best = i; bestScore = score; }
            } else if (s.is(Items.ELYTRA)) {
                best = i;
                break;
            }
        }
        if (best < 0) return;
        // как руками: взять предмет, положить в слот груди, вернуть старый на место
        Compat.click(mc, p, best, 0, false);
        Compat.click(mc, p, 6, 0, false);
        Compat.click(mc, p, best, 0, false);
        wait = 4;
    }
}
