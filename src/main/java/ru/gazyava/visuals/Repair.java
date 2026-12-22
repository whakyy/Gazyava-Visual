package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import java.util.Locale;

/**
 * Авторемонт топора: когда прочность мала (или сработал «Пингер»), топор уходит в левую руку,
 * в правую берутся пузырьки опыта (панель, потом весь инвентарь), и они кидаются под ноги,
 * пока «Починка» не вернёт полную прочность. Потом всё возвращается на места.
 */
public final class Repair {
    private Repair() {}

    private static final int OFFHAND = 40;
    private static final int[] PERCENT = {20, 10, 35, 50};

    private static boolean busy, finishing;
    private static int axeSlot, bottleSlot, prevSlot, wait, stall, lastDamage, cooldown, tries;
    /** Откуда из инвентаря взяты пузырьки (слот меню), -1 — они уже были на панели. */
    private static int borrowed = -1;
    private static float prevPitch;
    private static long pingUntil;

    static boolean busy() {
        return busy;
    }

    /** Системное сообщение сервера (в том числе над хотбаром) от зачарования «Пингер» о малой прочности. */
    static void message(String text) {
        if (!Module.REPAIR.on(0)) return;
        String s = text.toLowerCase(Locale.ROOT);
        if (s.contains("прочност") || s.contains("пингер")) pingUntil = System.currentTimeMillis() + 5000;
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !p.isAlive()) {
            busy = false;
            borrowed = -1;
            return;
        }
        if (cooldown > 0) cooldown--;
        if (Compat.screen(mc) != null) return; // при открытом экране ждём, в инвентарь не лезем
        if (!busy) {
            if (Module.REPAIR.enabled && cooldown == 0 && !Movement.eating() && !p.isSpectator() && !p.isCreative()) start(mc, p);
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (finishing) {
            finish(mc, p);
            return;
        }
        ItemStack axe = p.getOffhandItem();
        if (!Module.REPAIR.enabled || !axe.is(ItemTags.AXES)) {
            finishing = true;
            return;
        }
        int damage = axe.getDamageValue();
        if (damage == 0) {
            Hud.notify("Топор починен");
            pingUntil = 0;
            finishing = true;
            wait = 10; // дать серверу обновить слоты
            return;
        }
        if (damage < lastDamage) stall = 0;
        lastDamage = damage;
        if (++stall > 100) {
            stop("Топор не чинится, останавливаюсь");
            return;
        }
        p.getInventory().setSelectedSlot(bottleSlot);
        if (!p.getMainHandItem().is(Items.EXPERIENCE_BOTTLE)) {
            if (borrowed >= 0) unload(mc, p); // пачка кончилась: вернуть вещь на место и взять новую
            else if (!load(mc, p)) stop("Кончились пузырьки опыта");
            wait = 2;
            return;
        }
        p.setXRot(90); // под ноги, чтобы весь опыт достался тебе
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
    }

    private static void start(Minecraft mc, Player p) {
        boolean ping = System.currentTimeMillis() < pingUntil;
        int slot = -1;
        for (int i : new int[] {p.getInventory().getSelectedSlot(), 0, 1, 2, 3, 4, 5, 6, 7, 8, OFFHAND}) {
            ItemStack s = i == OFFHAND ? p.getOffhandItem() : p.getInventory().getItem(i);
            if (low(s, ping)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return;
        axeSlot = slot;
        prevSlot = p.getInventory().getSelectedSlot();
        prevPitch = p.getXRot();
        borrowed = -1;
        if (!load(mc, p)) {
            Hud.notify("Нет пузырьков опыта для ремонта");
            cooldown = 600;
            return;
        }
        if (axeSlot != OFFHAND) Compat.click(mc, p, 36 + axeSlot, OFFHAND, true);
        busy = true;
        finishing = false;
        stall = 0;
        tries = 0;
        lastDamage = Integer.MAX_VALUE;
        wait = 2;
    }

    private static boolean low(ItemStack s, boolean ping) {
        if (!s.is(ItemTags.AXES) || !s.isDamageableItem() || s.getDamageValue() == 0) return false;
        if (s.getEnchantments().keySet().stream().noneMatch(e -> e.is(Enchantments.MENDING))) return false;
        int left = s.getMaxDamage() - s.getDamageValue();
        if (left * 100 <= s.getMaxDamage() * PERCENT[Math.floorMod(Module.REPAIR.mode, PERCENT.length)]) return true;
        return ping && left * 10 < s.getMaxDamage() * 9; // «Пингер»: почти целый топор не трогаем
    }

    /** Пузырьки в правую руку: сначала панель быстрого доступа, потом весь инвентарь. */
    private static boolean load(Minecraft mc, Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (i != axeSlot && inv.getItem(i).is(Items.EXPERIENCE_BOTTLE)) {
                bottleSlot = i;
                inv.setSelectedSlot(i);
                return true;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (!inv.getItem(i).is(Items.EXPERIENCE_BOTTLE)) continue;
            int target = -1;
            for (int h = 0; h < 9; h++) {
                if (h == axeSlot) continue;
                if (inv.getItem(h).isEmpty()) {
                    target = h;
                    break;
                }
                if (target < 0) target = h;
            }
            Compat.click(mc, p, i, target, true);
            borrowed = i;
            bottleSlot = target;
            inv.setSelectedSlot(target);
            return true;
        }
        return false;
    }

    private static void unload(Minecraft mc, Player p) {
        Compat.click(mc, p, borrowed, bottleSlot, true);
        borrowed = -1;
    }

    private static void stop(String why) {
        Hud.notify(why);
        cooldown = 600;
        pingUntil = 0;
        finishing = true;
    }

    /**
     * Вернуть пузырьки, топор, выбранный слот и взгляд. Пока топор в левой руке, ремонт не считается
     * законченным (автосбор стоит): сервер мог не принять клик, поэтому проверяем и повторяем.
     */
    private static void finish(Minecraft mc, Player p) {
        if (borrowed >= 0) {
            unload(mc, p);
            wait = 5;
            return;
        }
        if (!p.getOffhandItem().is(ItemTags.AXES) || (!Module.REPAIR.enabled && tries >= 4)) {
            p.getInventory().setSelectedSlot(prevSlot);
            p.setXRot(prevPitch);
            busy = false;
            finishing = false;
            return;
        }
        int home = axeSlot;
        if (home == OFFHAND) { // топор и был в левой: переносим на панель, чтобы было чем ломать
            home = prevSlot;
            for (int i = 0; i < 9; i++) {
                if (p.getInventory().getItem(i).isEmpty()) {
                    home = i;
                    break;
                }
            }
            axeSlot = home;
            prevSlot = home;
        }
        if (tries % 2 == 0) {
            Compat.click(mc, p, 36 + home, OFFHAND, true);
        } else { // запасной способ: как мышкой
            Compat.click(mc, p, 45, 0, false);
            Compat.click(mc, p, 36 + home, 0, false);
            Compat.click(mc, p, 45, 0, false);
        }
        if (++tries == 4) Hud.notify("Топор не перекладывается, переложи сам");
        wait = tries < 4 ? 10 : 60;
    }
}
