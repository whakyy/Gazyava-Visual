package ru.gazyava.casino;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Апгрейдер: ставка слева, колесо в центре, награда справа, снизу инвентарь и каталог. */
public class UpgradeScreen extends Screen {
    private static final int W = 316, H = 232, SPIN = 3500, COLS = 16, ROWS = 3;
    private static final int GREEN = 0xFF8DF0C0, GOLD = 0xFFFFD58A, GRAY = 0xFF8A9AB5;
    private static int slot = -1, count = 1, qty = 1, tab, page;
    private static ItemStack target = ItemStack.EMPTY;
    private static long spinStart;
    private static int roll = -1;
    private static double spinChance;
    private static boolean win, done;
    private static String note = "";
    private static ItemStack stakeShown = ItemStack.EMPTY;
    private EditBox search;
    private final List<int[]> zones = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int mx, my;

    public UpgradeScreen() { super(Component.literal("Апгрейдер")); }

    static void reset() {
        slot = -1; count = qty = 1; tab = page = 0; target = ItemStack.EMPTY; spinStart = 0; roll = -1; done = false; note = "";
    }

    static void result(boolean won, int r) {
        win = won; roll = r; done = false; note = ""; spinStart = System.currentTimeMillis();
    }

    static void error(String s) { note = s; }

    private static boolean spinning() { return spinStart != 0 && System.currentTimeMillis() - spinStart < SPIN; }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        search = new EditBox(font, (width - W) / 2 + 8, (height - H) / 2 + 146, W - 16, 13, Component.literal("Поиск"));
        search.setHint(Component.literal("Поиск по названию..."));
        search.setResponder(s -> page = 0);
        addRenderableWidget(search);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int h, int color, Runnable r) {
        PhoneScreen.round(g, x, y, w, h, color);
        if (mx >= x && mx < x + w && my >= y && my < y + h) PhoneScreen.round(g, x, y, w, h, 0x30FFFFFF);
        center(g, s, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        zones.add(new int[]{x, y, w, h});
        actions.add(r);
    }

    private void center(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, s, x - font.width(s) / 2, y, color, true);
    }

    private String fit(String s, int w) {
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - 6) + "..";
    }

    private static long value(ItemStack st, int n) { return st.isEmpty() ? 0 : (long) Casino.price(st) * n; }

    private void icon(GuiGraphicsExtractor g, ItemStack st, int cx, int cy, float scale) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx - 8 * scale, cy - 8 * scale);
        pose.scale(scale, scale);
        g.item(st, 0, 0);
        pose.popMatrix();
    }

    private void panel(GuiGraphicsExtractor g, int x, int y, String title, int color, ItemStack st, int n, boolean stake) {
        PhoneScreen.round(g, x, y, 100, 92, 0xFF22314D);
        center(g, title, x + 50, y + 4, color);
        if (st.isEmpty()) {
            center(g, "выбери ниже", x + 50, y + 34, GRAY);
            return;
        }
        icon(g, st, x + 50, y + 26, 1.5f);
        boolean chipStake = stake && slot == -2;
        center(g, chipStake ? "Фишки" : fit(st.getHoverName().getString(), 94), x + 50, y + 42, 0xFFFFFFFF);
        center(g, (chipStake ? n : value(st, n)) + " E", x + 50, y + 54, color);
        if (spinStart != 0) return;
        if (chipStake) {
            int all = Math.max(1, PhoneScreen.chips);
            button(g, "/2", x + 6, y + 70, 20, 16, 0xFF3A4A6A, () -> set(true, n / 2, all));
            button(g, "x2", x + 30, y + 70, 20, 16, 0xFF3A4A6A, () -> set(true, (int) Math.min(all, n * 2L), all));
            button(g, "Всё", x + 66, y + 70, 28, 16, 0xFF3A4A6A, () -> set(true, all, all));
            return;
        }
        int max = stake ? st.getCount() : st.getMaxStackSize();
        button(g, "-", x + 6, y + 70, 16, 16, 0xFF3A4A6A, () -> set(stake, n - 1, max));
        center(g, "" + n, x + 34, y + 74, 0xFFFFFFFF);
        button(g, "+", x + 46, y + 70, 16, 16, 0xFF3A4A6A, () -> set(stake, n + 1, max));
        button(g, stake ? "Всё" : "Макс", x + 66, y + 70, 28, 16, 0xFF3A4A6A, () -> set(stake, max, max));
    }

    private static void set(boolean stake, int n, int max) {
        n = Math.max(1, Math.min(max, n));
        if (stake) count = n; else qty = n;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        mx = mouseX; my = mouseY;
        zones.clear(); actions.clear();
        var inv = minecraft.player.getInventory();
        int x = (width - W) / 2, y = (height - H) / 2, cx = x + W / 2, wy = y + 62;
        g.fillGradient(x, y, x + W, y + H, 0xFF18233A, 0xFF0C111E);
        g.fill(x, y, x + W, y + 2, GREEN);
        g.text(font, "АПГРЕЙДЕР", x + 8, y + 6, 0xFFFFFFFF, true);
        button(g, "Назад", x + W - 46, y + 4, 40, 12, 0xFF3A4A6A, () -> minecraft.gui.setScreen(new PhoneScreen()));

        if (spinStart != 0 && !spinning() && !done) done = true;
        boolean byChips = slot == -2;
        ItemStack st = byChips ? new ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET) : slot < 0 ? ItemStack.EMPTY : inv.getItem(slot);
        if (st.getItem() == Casino.PHONE) st = ItemStack.EMPTY;
        if (spinStart != 0) st = stakeShown;
        else if (byChips) {
            count = Math.max(1, Math.min(count, PhoneScreen.chips));
            if (PhoneScreen.chips <= 0) { slot = -1; st = ItemStack.EMPTY; byChips = false; }
        } else if (st.isEmpty()) slot = -1;
        else count = Math.max(1, Math.min(count, st.getCount()));
        qty = target.isEmpty() ? 1 : Math.max(1, Math.min(qty, target.getMaxStackSize()));

        long stake = byChips ? count : value(st, count), reward = value(target, qty);
        boolean ready = stake > 0 && reward > stake;
        double chance = spinStart != 0 ? spinChance : ready ? Casino.chance(stake, reward) : 0;

        panel(g, x + 6, y + 20, "СТАВКА", GREEN, st, count, true);
        panel(g, x + W - 106, y + 20, "НАГРАДА", GOLD, target, qty, false);

        // кольцо: мятная дуга равна шансу, стрелка останавливается на выпавшем месте
        for (int i = 0; i < 300; i++) {
            double a = i / 300.0 * Math.PI * 2 - Math.PI / 2;
            int px = cx + (int) Math.round(Math.cos(a) * 38), py = wy + (int) Math.round(Math.sin(a) * 38);
            g.fill(px - 2, py - 2, px + 2, py + 2, i / 300.0 < chance ? GREEN : 0xFF34455F);
        }
        for (int i = 0; i < 24; i++) {
            double a = i / 24.0 * Math.PI * 2;
            int px = cx + (int) Math.round(Math.cos(a) * 30), py = wy + (int) Math.round(Math.sin(a) * 30);
            g.fill(px, py, px + 1, py + 1, 0xFF5A6A88);
        }
        double pos = 0;
        if (spinStart != 0) {
            double t = Math.min(1, (System.currentTimeMillis() - spinStart) / (double) SPIN);
            pos = (roll / 100000.0 + 6) * (1 - Math.pow(1 - t, 4));
        }
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, wy);
        pose.rotate((float) (pos * Math.PI * 2));
        for (int i = 0; i < 9; i++) g.fill(-5 + i / 2, -47 + i, 5 - i / 2, -46 + i, GOLD);
        pose.popMatrix();
        if (done && win) {
            icon(g, target, cx, wy - 4, 2f);
            center(g, "x " + qty, cx, wy + 14, GOLD);
        } else {
            center(g, String.format(Locale.ROOT, "%.1f%%", chance * 100), cx, wy - 8, 0xFFFFFFFF);
            center(g, "шанс", cx, wy + 3, GRAY);
        }

        if (done) {
            button(g, "ДАЛЬШЕ", cx - 50, y + 108, 100, 14, 0xFF2E9E6B, () -> {
                spinStart = 0; done = false; slot = -1; count = 1; note = "";
            });
        } else {
            ItemStack stakeNow = st;
            button(g, spinStart != 0 ? "Крутим..." : "АПГРЕЙД", cx - 50, y + 108, 100, 14,
                ready && spinStart == 0 ? 0xFF2E9E6B : 0xFF4A5268, () -> {
                    if (!ready || spinStart != 0) return;
                    stakeShown = stakeNow.copy();
                    spinChance = chance;
                    PhoneScreen.send("up " + slot + " " + count + " " + BuiltInRegistries.ITEM.getKey(target.getItem()) + " " + qty);
                });
        }

        if (done) {
            g.fill(x + 6, y + 124, x + W - 6, y + 128 + 8, win ? 0xFF1F4A3C : 0xFF4A1F2A);
            center(g, win ? "ПОБЕДА! Получено: " + fit(target.getHoverName().getString(), 130) + " x " + qty : "Ставка сгорела", cx, y + 126, win ? GREEN : 0xFFFF8090);
        } else {
            String hint = !note.isEmpty() ? note : spinStart != 0 ? "Удачи!" : stake > 0 && reward > 0 && !ready
                ? "Награда должна быть дороже ставки" : "Ставка x 0.85 / цена награды";
            center(g, hint, cx, y + 126, GRAY);
        }

        button(g, "МОЙ ИНВЕНТАРЬ", x + 6, y + 138 - 1, W / 2 - 8, 8 + 0, tab == 0 ? 0xFF5A6A88 : 0xFF22314D, () -> { tab = 0; page = 0; });
        button(g, "КАТАЛОГ НАГРАД", cx + 2, y + 137, W / 2 - 8, 8, tab == 1 ? 0xFF5A6A88 : 0xFF22314D, () -> { tab = 1; page = 0; });

        search.visible = tab == 1;
        int gx = x + 14, gy = y + (tab == 1 ? 162 : 150);
        if (tab == 0) {
            button(g, "ФИШКИ", x + 8, gy, 62, 18, byChips ? 0xFF4A8070 : 0xFF8A7414, () -> {
                if (spinStart == 0 && PhoneScreen.chips > 0) { slot = -2; count = Math.min(100, PhoneScreen.chips); note = ""; }
            });
            center(g, "" + PhoneScreen.chips, x + 39, gy + 22, GOLD);
            for (int i = 0; i < 36; i++) {
                int n = i;
                ItemStack it = inv.getItem(i);
                cell(g, it, x + 77 + i % 9 * 18, gy + i / 9 * 18, i == slot, () -> {
                    if (spinStart == 0 && !it.isEmpty() && it.getItem() != Casino.PHONE) { slot = n; count = it.getCount(); note = ""; }
                });
            }
        } else {
            String q = search.getValue().toLowerCase(Locale.ROOT);
            List<ItemStack> list = new ArrayList<>();
            for (var item : Casino.rewards()) {
                ItemStack it = new ItemStack(item);
                if (value(it, it.getMaxStackSize()) <= stake) continue;
                if (q.isEmpty() || it.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)
                    || BuiltInRegistries.ITEM.getKey(item).toString().contains(q)) list.add(it);
            }
            int pages = Math.max(1, (list.size() + COLS * ROWS - 1) / (COLS * ROWS));
            page = Math.floorMod(page, pages);
            for (int i = 0; i < COLS * ROWS && page * COLS * ROWS + i < list.size(); i++) {
                ItemStack it = list.get(page * COLS * ROWS + i);
                cell(g, it, gx + i % COLS * 18, gy + i / COLS * 18, it.getItem() == target.getItem(), () -> {
                    if (spinStart == 0) { target = it; qty = 1; note = ""; }
                });
            }
            button(g, "<", x + 6, y + H - 15, 24, 12, 0xFF3A4A6A, () -> page--);
            center(g, (page + 1) + " / " + pages, cx, y + H - 13, GRAY);
            button(g, ">", x + W - 30, y + H - 15, 24, 12, 0xFF3A4A6A, () -> page++);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void cell(GuiGraphicsExtractor g, ItemStack it, int x, int y, boolean on, Runnable r) {
        g.fill(x, y, x + 17, y + 17, on ? 0xFF4A8070 : 0xFF22314D);
        if (!it.isEmpty()) {
            g.item(it, x, y);
            g.itemDecorations(font, it, x, y);
        }
        zones.add(new int[]{x, y, 17, 17});
        actions.add(r);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = 0; i < zones.size(); i++) {
            int[] z = zones.get(i);
            if (event.x() >= z[0] && event.x() < z[0] + z[2] && event.y() >= z[1] && event.y() < z[1] + z[3]) {
                actions.get(i).run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
