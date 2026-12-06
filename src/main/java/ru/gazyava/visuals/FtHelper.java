package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Locale;

/** FT Helper: бинды предметов, таймеры кулдаунов, авто-тотем и свап элитры. Режим 0 — всё, 1 — без авто-тотема, 2 — только таймеры. */
public final class FtHelper {
    /** Название для списка и подстроки имени предмета (в нижнем регистре), как они зовутся на FunTime. */
    private record Item(String title, String[] words) {}

    private static final Item[] ITEMS = {
        new Item("Трапка", new String[]{"трап"}),
        new Item("Дезориентация", new String[]{"дезориент"}),
        new Item("Пласт", new String[]{"пласт"}),
        new Item("Божья аура", new String[]{"божья аура", "аура"}),
        new Item("Явная пыль", new String[]{"явная пыль", "пыль"}),
        new Item("Огненный смерч", new String[]{"смерч"}),
        new Item("Снежок", new String[]{"снежок", "заморозк"}),
    };

    private static final KeyMapping[] keys = new KeyMapping[ITEMS.length];
    private static KeyMapping elytraKey;
    private static int backSlot = -1;
    private static int totemWait;

    private FtHelper() {}

    public static void init(KeyMapping.Category category) {
        for (int i = 0; i < ITEMS.length; i++) {
            keys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.gazyavavisual.ft_" + i, InputConstants.UNKNOWN.getType(), InputConstants.UNKNOWN.getValue(), category));
        }
        elytraKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.ft_elytra", InputConstants.UNKNOWN.getType(), InputConstants.UNKNOWN.getValue(), category));
    }

    private static boolean matches(ItemStack stack, Item item) {
        if (stack.isEmpty()) return false;
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        for (String w : item.words()) if (name.contains(w)) return true;
        return false;
    }

    public static void tick(Minecraft mc) {
        if (!Module.FT_HELPER.enabled || mc.player == null || mc.gameMode == null) {
            backSlot = -1;
            return;
        }
        Player p = mc.player;
        if (backSlot >= 0) { // вернуть слот после применения предмета
            p.getInventory().setSelectedSlot(backSlot);
            backSlot = -1;
        }
        if (Compat.screen(mc) != null) return;
        if (Module.FT_HELPER.mode != 2) {
            for (int i = 0; i < ITEMS.length; i++) {
                while (keys[i].consumeClick()) useItem(mc, p, ITEMS[i]);
            }
            while (elytraKey.consumeClick()) swapElytra(mc, p);
        } else {
            for (KeyMapping k : keys) while (k.consumeClick()) { /* в режиме «только таймеры» бинды выключены */ }
            while (elytraKey.consumeClick()) { }
        }
        if (Module.FT_HELPER.mode == 0) autoTotem(mc, p);
    }

    private static void useItem(Minecraft mc, Player p, Item item) {
        int slot = -1;
        for (int i = 0; i < 9; i++) {
            if (matches(p.getInventory().getItem(i), item)) { slot = i; break; }
        }
        if (slot < 0) return;
        int prev = p.getInventory().getSelectedSlot();
        p.getInventory().setSelectedSlot(slot);
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        if (prev != slot) backSlot = prev;
    }

    private static void autoTotem(Minecraft mc, Player p) {
        if (totemWait > 0) { totemWait--; return; }
        if (p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
        var menu = p.inventoryMenu;
        for (int i = 9; i < 45; i++) {
            if (menu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
                mc.gameMode.handleContainerInput(menu.containerId, i, 40, ContainerInput.SWAP, p);
                totemWait = 6;
                return;
            }
        }
    }

    private static void swapElytra(Minecraft mc, Player p) {
        var menu = p.inventoryMenu;
        boolean wearingElytra = menu.getSlot(6).getItem().is(Items.ELYTRA);
        for (int i = 9; i < 45; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (wearingElytra ? s.is(ItemTags.CHEST_ARMOR) : s.is(Items.ELYTRA)) {
                mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, p);
                mc.gameMode.handleContainerInput(menu.containerId, 6, 0, ContainerInput.PICKUP, p);
                mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, p);
                return;
            }
        }
    }

    /** Таймеры кулдаунов предметов из списка (хотбар + левая рука). */
    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        if (!Module.FT_HELPER.enabled || mc.player == null) return;
        Player p = mc.player;
        int rows = 0;
        ItemStack[] shown = new ItemStack[ITEMS.length];
        float[] left = new float[ITEMS.length];
        for (int k = 0; k < ITEMS.length; k++) {
            for (int i = 0; i < 10; i++) {
                ItemStack s = i < 9 ? p.getInventory().getItem(i) : p.getOffhandItem();
                if (!matches(s, ITEMS[k])) continue;
                float c = p.getCooldowns().getCooldownPercent(s, 0f);
                if (c > 0f) { shown[k] = s; left[k] = c; rows++; }
                break;
            }
        }
        boolean edit = Layout.editing();
        if (rows == 0 && !edit) return;
        int h = Math.max(1, rows) * 20 + 4;
        int[] at = Layout.FTHELPER.place(g, 110, h);
        Hud.panel(g, at[0], at[1], 110, h);
        if (rows == 0) {
            g.text(mc.font, Hud.t("FT Helper"), at[0] + 8, at[1] + 8, Hud.MUTED, false);
            return;
        }
        int y = at[1] + 2;
        for (int k = 0; k < ITEMS.length; k++) {
            if (shown[k] == null) continue;
            g.item(shown[k], at[0] + 3, y + 1);
            g.text(mc.font, Hud.t(ITEMS[k].title()), at[0] + 24, y + 2, Hud.TEXT, false);
            g.fill(at[0] + 24, y + 13, at[0] + 104, y + 15, 0x30FFFFFF);
            g.fill(at[0] + 24, y + 13, at[0] + 24 + Math.round(80 * left[k]), y + 15, Config.accent(255));
            y += 20;
        }
    }
}
