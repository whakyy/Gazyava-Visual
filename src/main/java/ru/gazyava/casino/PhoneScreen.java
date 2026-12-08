package ru.gazyava.casino;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Экран телефона: меню, мины, рулетка, ракета. */
public class PhoneScreen extends Screen {
    private static final int W = 160, H = 230;
    private static final int[] BETS = {10, 100, 1000, 10000};
    private static int page, chips, bet = 10, mines = 3;
    private static String msg = " ";
    private static boolean playing;
    private static int opened, board, mineMult = 100;
    private static int number = -1, nextChips;
    private static String nextMsg;
    private static long spinStart;
    private static int rocket, rocketMult = 100;
    private static long rocketStart;
    private long lastPoll, lastInfo;
    private static long zeusStart;
    private static int zeusStrikes;
    private static int debt, secs, limit = 500, level = 1;
    private static boolean jailed;
    private static int target = 20, roll = -1, selected = -1;
    private static long guessStart, wStart;
    private static int wIndex = -1;
    private static int upSlot = -1, upIndex, upRoll = -1;
    private static long upStart, upStakeValue;
    private static ItemStack upTarget = ItemStack.EMPTY;
    private static String upMsg = " ";
    private final List<int[]> zones = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int mx, my;

    public PhoneScreen() {
        super(Component.literal("Телефон"));
        send("sync");
    }

    static void reset() {
        page = 0; jailed = false; debt = 0; msg = " "; playing = false; opened = board = 0; number = -1; spinStart = 0; rocket = 0; roll = -1; guessStart = 0; selected = -1; upSlot = -1; upRoll = -1; upStart = 0; wIndex = -1; wStart = 0; zeusStart = 0;
    }

    private static void send(String s) { ClientPlayNetworking.send(new Net.Req(s)); }

    static void receive(String s) {
        String[] a = s.split(";");
        int c = Integer.parseInt(a[1]);
        switch (a[0]) {
            case "s" -> { chips = c; msg = a[2]; }
            case "k" -> {
                if (spinStart == 0 && guessStart == 0 && wStart == 0) chips = c; if (!a[2].equals("-")) msg = a[2];
                debt = Integer.parseInt(a[3]); secs = Integer.parseInt(a[4]); limit = Integer.parseInt(a[5]); level = Integer.parseInt(a[6]);
                boolean now = a[7].equals("1");
                if (now) { page = 4; playing = false; rocket = 0; spinStart = 0; guessStart = 0; upStart = 0; upRoll = -1; wStart = 0; }
                jailed = now;
            }
            case "x" -> {
                nextChips = c; nextMsg = a[2]; roll = Integer.parseInt(a[3]);
                chips -= bet; msg = "Крутим..."; guessStart = System.currentTimeMillis();
            }
            case "u" -> {
                upMsg = a[2]; upRoll = Integer.parseInt(a[3]);
                msg = "Крутим..."; upStart = System.currentTimeMillis();
            }
            case "w" -> {
                nextChips = c; nextMsg = a[2]; wIndex = Integer.parseInt(a[3]);
                chips -= bet; msg = "Крутим..."; wStart = System.currentTimeMillis();
            }
            case "m" -> {
                chips = c; msg = a[2]; playing = a[3].equals("1");
                opened = Integer.parseInt(a[4]); board = Integer.parseInt(a[5]); mineMult = Integer.parseInt(a[6]);
            }
            case "r" -> {
                nextChips = c; nextMsg = a[2]; number = Integer.parseInt(a[3]);
                chips -= bet; msg = "Крутим..."; spinStart = System.currentTimeMillis();
            }
            case "c" -> {
                chips = c; msg = a[2]; rocket = Integer.parseInt(a[3]); rocketMult = Integer.parseInt(a[4]);
                if (rocket == 1) rocketStart = System.nanoTime();
            }
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    private void center(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, s, x - font.width(s) / 2, y, color, true);
    }

    private static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + h, color);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, color);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
        g.fill(x, y + 2, x + 1, y + h - 2, color);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int h, int color, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        round(g, x, y, w, h, color);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x38FFFFFF);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h, 0x50000000);
        if (hover) round(g, x, y, w, h, 0x30FFFFFF);
        center(g, s, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        zones.add(new int[]{x, y, w, h});
        actions.add(r);
    }

    private void betRow(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < BETS.length; i++) {
            int b = BETS[i];
            button(g, "" + b, x + 8 + i * 37, y, 33, 14, b == bet ? 0xFF2E9E6B : 0xFF2A2A36, () -> bet = b);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        mx = mouseX; my = mouseY;
        zones.clear(); actions.clear();
        int x = left(), y = top(), cx = x + W / 2;
        round(g, x - 7, y - 7, W + 14, H + 14, 0xFF8A6A2A);
        round(g, x - 5, y - 5, W + 10, H + 10, 0xFF050507);
        g.fillGradient(x, y, x + W, y + H, 0xFF241A3C, 0xFF0C0C14);
        g.fill(cx - 20, y - 4, cx + 20, y - 1, 0xFF33333D);
        if (guessStart != 0 && System.currentTimeMillis() - guessStart > 1500) {
            guessStart = 0; chips = nextChips; msg = nextMsg;
        }
        if (upStart != 0 && System.currentTimeMillis() - upStart > 3500) {
            upStart = 0; msg = upMsg;
        }
        if (wStart != 0 && System.currentTimeMillis() - wStart > 3000) {
            wStart = 0; chips = nextChips; msg = nextMsg;
            if (wIndex == Casino.WHEEL.length - 1) zeus();
        }
        if (spinStart != 0 && System.currentTimeMillis() - spinStart > 3000) {
            spinStart = 0; chips = nextChips; msg = nextMsg;
            if (number == 15) zeus();
        }
        if (System.currentTimeMillis() - lastInfo > 1000) { lastInfo = System.currentTimeMillis(); send("info"); }
        round(g, x + 4, y + 4, W - 30, 16, 0x80000000);
        g.fill(x + 9, y + 9, x + 15, y + 15, 0xFFFFD24A);
        g.fill(x + 11, y + 11, x + 13, y + 13, 0xFFB07A10);
        g.text(font, "" + chips, x + 20, y + 8, 0xFFFFD24A, true);
        if (page != 0 && !jailed) button(g, "<", x + W - 22, y + 4, 18, 14, 0xFF2A2A36, () -> { page = 0; msg = " "; });
        center(g, msg, cx, y + H - 14, 0xFFFFFFFF);
        if (page == 0) menu(g, x, y);
        else if (page == 1) minesPage(g, x, y);
        else if (page == 2) roulette(g, x, y, cx);
        else if (page == 3) rocketPage(g, x, y, cx);
        else if (page == 4) creditPage(g, x, y, cx);
        else if (page == 5) guessPage(g, x, y, cx);
        else if (page == 6) sellPage(g, x, y, cx);
        else if (page == 7) upgradePage(g, x, y, cx);
        else wheelPage(g, x, y, cx);
        if (zeusStart != 0) zeusShow(g);
    }

    private void menu(GuiGraphicsExtractor g, int x, int y) {
        String[] names = {"МИНЫ", "", "РАКЕТА", "КРЕДИТ", "УГАДАЙ X", "СКУПКА", "АПГРЕЙД", "ИКС-РУЛЕТКА"};
        int[] colors = {0xFFB03A48, 0xFF2E5D45, 0xFF3A5BB0, 0xFFB07A20, 0xFF7B3FB0, 0xFF2A7F8F, 0xFFB0447F, 0xFF8A7414};
        int[] pages = {1, 2, 3, 4, 5, 6, 7, 8};
        ItemStack[] icons = {new ItemStack(Items.TNT), ItemStack.EMPTY, new ItemStack(Items.FIREWORK_ROCKET),
            new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.ENDER_EYE), new ItemStack(Items.CHEST),
            new ItemStack(Items.NETHER_STAR), new ItemStack(Items.CLOCK)};
        for (int i = 0; i < 8; i++) {
            int p = pages[i], bx = x + 8 + i % 2 * 74, by = y + 23 + i / 2 * 38;
            button(g, "", bx, by, 70, 36, colors[i], () -> { page = p; msg = " "; selected = -1; });
            if (i == 1) {
                center(g, "КРАСНОЕ", bx + 35, by + 4, 0xFFFF6070);
                center(g, "ЧЁРНОЕ", bx + 35, by + 14, 0xFF101014);
                center(g, "ЗЕРО", bx + 35, by + 24, 0xFF7CFFB0);
            } else {
                g.item(icons[i], bx + 27, by + 4);
                center(g, names[i], bx + 35, by + 24, 0xFFFFFFFF);
            }
        }
        button(g, "Вывести: 2000 = алмаз", x + 8, y + 177, W - 16, 22, 0xFF33333F, () -> send("wd"));
    }

    private static int wheelColor(int i) {
        return i < 1 ? 0xFF4A4A58 : i < 4 ? 0xFF2E7D55 : i < 6 ? 0xFF3A5BB0 : i < 8 ? 0xFF7B3FB0 : 0xFFD4A017;
    }

    private static String wheelName(int i) {
        int v = Casino.WHEEL[i];
        return v % 10 == 0 ? "x" + v / 10 : "x" + v / 10.0;
    }

    private void wheelPage(GuiGraphicsExtractor g, int x, int y, int cx) {
        int n = Casino.WHEEL.length;
        double pos = wIndex < 0 ? 0 : wIndex;
        if (wStart != 0) {
            double t = Math.min(1, (System.currentTimeMillis() - wStart) / 3000.0);
            pos = wIndex - 55 * Math.pow(1 - t, 3);
        }
        g.enableScissor(x + 4, y + 34, x + W - 4, y + 72);
        int base = (int) Math.floor(pos);
        for (int i = base - 4; i <= base + 4; i++) {
            int k = Math.floorMod(i, n), px = cx + (int) Math.round((i - pos) * 34) - 16;
            round(g, px, y + 38, 32, 30, wheelColor(k));
            center(g, wheelName(k), px + 16, y + 49, 0xFFFFFFFF);
        }
        g.disableScissor();
        g.fill(cx - 1, y + 28, cx + 1, y + 40, 0xFFFFD24A);
        for (int i = 0; i < n; i++) {
            int px = x + 10 + i % 2 * 76, py = y + 80 + i / 2 * 12;
            g.fill(px, py + 1, px + 5, py + 6, wheelColor(i));
            double pct = Casino.WEIGHTS[i] / 100.0;
            g.text(font, wheelName(i) + " - " + (pct >= 1 ? "" + Math.round(pct) : "" + pct) + "%", px + 8, py, 0xFFFFFFFF, false);
        }
        betRow(g, x, y + 158);
        button(g, "КРУТИТЬ", x + 8, y + 180, W - 16, 24, 0xFF2E9E6B,
            () -> { if (wStart == 0) send("w " + bet); });
    }

    private void upgradePage(GuiGraphicsExtractor g, int x, int y, int cx) {
        var inv = minecraft.player.getInventory();
        boolean showing = upRoll >= 0;
        if (!showing) {
            ItemStack st = upSlot < 0 ? ItemStack.EMPTY : inv.getItem(upSlot);
            if (st.isEmpty() || st.getItem() == Casino.PHONE) {
                upSlot = -1;
                center(g, "Что ставишь?", cx, y + 28, 0xFFB0B0C0);
                for (int i = 0; i < 36; i++) {
                    int n = i, sx = x + 8 + i % 6 * 24, sy = y + 40 + i / 6 * 22;
                    ItemStack it = inv.getItem(i);
                    button(g, "", sx, sy, 22, 20, 0xFF20202C, () -> { upSlot = n; upIndex = 0; msg = " "; });
                    if (!it.isEmpty()) {
                        g.item(it, sx + 3, sy + 2);
                        g.itemDecorations(font, it, sx + 3, sy + 2);
                    }
                }
                return;
            }
            upStakeValue = (long) Casino.price(st) * st.getCount();
        }
        List<ItemStack> list = new ArrayList<>();
        if (!showing) {
            for (var item : Casino.rewards()) {
                ItemStack it = new ItemStack(item);
                if (Casino.price(it) > upStakeValue) list.add(it);
            }
            if (list.isEmpty()) {
                center(g, "Дороже ничего нет", cx, y + 80, 0xFFFF8080);
                button(g, "ДРУГОЙ ПРЕДМЕТ", x + 8, y + 184, W - 16, 22, 0xFF2A2A36, () -> upSlot = -1);
                return;
            }
            upIndex = Math.floorMod(upIndex, list.size());
            upTarget = list.get(upIndex);
        }
        double chance = Casino.chance(upStakeValue, Casino.price(upTarget));

        // колесо: зелёная дуга равна шансу, стрелка встаёт на выпавшее место
        int wy = y + 78;
        for (int i = 0; i < 120; i++) {
            double ang = i / 120.0 * Math.PI * 2 - Math.PI / 2;
            int px = cx + (int) Math.round(Math.cos(ang) * 44), py = wy + (int) Math.round(Math.sin(ang) * 44);
            g.fill(px - 3, py - 3, px + 3, py + 3, i / 120.0 < chance ? 0xFF3FDF8A : 0xFF4A2A3A);
        }
        double pos = 0;
        if (showing) {
            double t = upStart == 0 ? 1 : Math.min(1, (System.currentTimeMillis() - upStart) / 3500.0);
            pos = (upRoll / 100000.0 + 5) * (1 - Math.pow(1 - t, 3));
        }
        double ang = pos * Math.PI * 2 - Math.PI / 2;
        for (int r = 28; r <= 50; r += 3) {
            int px = cx + (int) Math.round(Math.cos(ang) * r), py = wy + (int) Math.round(Math.sin(ang) * r);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFD24A);
        }
        g.item(upTarget, cx - 8, wy - 15);
        center(g, String.format(Locale.ROOT, "%.2f%%", chance * 100), cx, wy + 6, 0xFFFFFFFF);

        String name = upTarget.getHoverName().getString();
        if (font.width(name) > W - 12) name = font.plainSubstrByWidth(name, W - 20) + "..";
        center(g, name, cx, y + 130, 0xFFFFFFFF);
        center(g, upStakeValue + " > " + Casino.price(upTarget), cx, y + 142, 0xFFFFD24A);
        if (showing) {
            if (upStart == 0) button(g, "ДАЛЬШЕ", x + 8, y + 184, W - 16, 22, 0xFF2E9E6B,
                () -> { upRoll = -1; upSlot = -1; msg = " "; });
            return;
        }
        int[] steps = {-10, -1, 1, 10};
        String[] labels = {"<<", "<", ">", ">>"};
        for (int i = 0; i < 4; i++) {
            int d = steps[i];
            button(g, labels[i], x + 8 + i * 37, y + 154, 33, 13, 0xFF2A2A36, () -> upIndex += d);
        }
        int[] mults = {2, 5, 10};
        for (int i = 0; i < 3; i++) {
            int m = mults[i];
            button(g, "x" + m, x + 8 + i * 37, y + 169, 33, 13, 0xFF7B3FB0, () -> {
                int k = 0;
                while (k < list.size() - 1 && Casino.price(list.get(k)) < upStakeValue * m) k++;
                upIndex = k;
            });
        }
        button(g, "X", x + 119, y + 169, 33, 13, 0xFF6A2A30, () -> upSlot = -1);
        ItemStack target = upTarget;
        button(g, "КРУТИТЬ", x + 8, y + 186, W - 16, 22, 0xFF2E9E6B, () -> {
            send("up " + upSlot + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target.getItem()));
        });
    }

    private void guessPage(GuiGraphicsExtractor g, int x, int y, int cx) {
        round(g, x + 8, y + 26, W - 16, 48, 0xFF08080F);
        String shown = "x?";
        int color = 0xFFFFFFFF;
        if (guessStart != 0) {
            double t = Math.min(1, (System.currentTimeMillis() - guessStart) / 1500.0);
            shown = "x" + fmt(roll / 100.0 * t * t);
        } else if (roll >= 0) {
            shown = "x" + fmt(roll / 100.0);
            color = roll > target * 10 || roll >= 10000 ? 0xFF7CFFB0 : 0xFFFF5060;
        }
        center(g, "Выпало", cx, y + 34, 0xFF9090A8);
        center(g, shown, cx, y + 52, color);
        center(g, "Твой икс: x" + fmt(target / 10.0), cx, y + 84, 0xFFFFD24A);
        int[] steps = {-100, -10, -1, 1, 10, 100};
        String[] labels = {"-10", "-1", "-.1", "+.1", "+1", "+10"};
        for (int i = 0; i < 6; i++) {
            int d = steps[i];
            button(g, labels[i], x + 5 + i * 25, y + 98, 24, 15, 0xFF2A2A36, () -> target = Math.max(1, Math.min(1000, target + d)));
        }
        int[] presets = {20, 50, 100, 1000};
        for (int i = 0; i < 4; i++) {
            int v = presets[i];
            button(g, "x" + v / 10, x + 8 + i * 37, y + 118, 33, 15, v == target ? 0xFF7B3FB0 : 0xFF2A2A36, () -> target = v);
        }
        center(g, "Получишь: " + Math.round(bet * target / 10.0), cx, y + 142, 0xFFB0B0C0);
        betRow(g, x, y + 158);
        button(g, "СТАВИТЬ", x + 8, y + 180, W - 16, 24, 0xFF2E9E6B,
            () -> { if (guessStart == 0) send("x " + bet + " " + target); });
    }

    private void sellPage(GuiGraphicsExtractor g, int x, int y, int cx) {
        center(g, "Нажми на предмет", cx, y + 28, 0xFFB0B0C0);
        for (int i = 0; i < 36; i++) {
            int n = i, sx = x + 8 + i % 6 * 24, sy = y + 40 + i / 6 * 22;
            ItemStack st = minecraft.player.getInventory().getItem(i);
            button(g, "", sx, sy, 22, 20, i == selected ? 0xFF2A7F8F : 0xFF20202C, () -> selected = n);
            if (!st.isEmpty()) {
                g.item(st, sx + 3, sy + 2);
                g.itemDecorations(font, st, sx + 3, sy + 2);
            }
        }
        if (selected < 0) return;
        ItemStack st = minecraft.player.getInventory().getItem(selected);
        if (st.isEmpty() || st.getItem() == Casino.PHONE) return;
        long sum = (long) Casino.price(st) * st.getCount();
        button(g, "СДАТЬ ЗА " + sum, x + 8, y + 178, W - 16, 24, 0xFF2E9E6B, () -> { send("sell " + selected); selected = -1; });
    }

    private void creditPage(GuiGraphicsExtractor g, int x, int y, int cx) {
        if (jailed) {
            center(g, "ДОЛГОВОЙ ПОДВАЛ", cx, y + 40, 0xFFFF5060);
            center(g, "Долг: " + debt, cx, y + 60, 0xFFFFFFFF);
            button(g, "РАБОТАТЬ (+25)", x + 14, y + 90, W - 28, 60, 0xFF7A4A20, () -> send("work"));
            return;
        }
        center(g, "Кредитный уровень " + level, cx, y + 34, 0xFFFFD24A);
        center(g, "Лимит: " + limit, cx, y + 50, 0xFFFFFFFF);
        if (debt > 0) {
            center(g, "Вернуть: " + debt, cx, y + 80, 0xFFFF8080);
            center(g, String.format(Locale.ROOT, "Осталось %d:%02d", secs / 60, secs % 60), cx, y + 96, 0xFFFFFFFF);
            button(g, "ВЕРНУТЬ", x + 14, y + 120, W - 28, 32, 0xFF2E9E6B, () -> send("repay"));
        } else {
            center(g, "Отдать " + limit * 6 / 5 + " за 10 минут", cx, y + 80, 0xFFB0B0C0);
            center(g, "Иначе придут коллекторы", cx, y + 96, 0xFFFF8080);
            button(g, "ВЗЯТЬ " + limit, x + 14, y + 120, W - 28, 32, 0xFFC08A20, () -> send("take"));
        }
    }

    private void minesPage(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < 25; i++) {
            int n = i;
            boolean open = (opened & 1 << i) != 0, mine = (board & 1 << i) != 0;
            button(g, mine ? "*" : open ? "+" : "", x + 12 + i % 5 * 28, y + 24 + i / 5 * 24, 25, 22,
                mine ? 0xFFB03A48 : open ? 0xFF2E9E6B : 0xFF2A2A36,
                () -> { if (playing) send("mopen " + n); });
        }
        if (playing) {
            button(g, "Забрать x" + fmt(mineMult / 100.0), x + 8, y + 184, W - 16, 18, 0xFFC08A20, () -> send("mcash"));
        } else {
            int[] counts = {1, 3, 5, 10};
            for (int i = 0; i < 4; i++) {
                int m = counts[i];
                button(g, m + " мин", x + 8 + i * 37, y + 148, 33, 14, m == mines ? 0xFFB03A48 : 0xFF2A2A36, () -> mines = m);
            }
            betRow(g, x, y + 166);
            button(g, "ИГРАТЬ", x + 8, y + 184, W - 16, 18, 0xFF2E9E6B, () -> send("mstart " + bet + " " + mines));
        }
    }

    private static int color(int n) { return n == 15 ? 0xFFD4A017 : n == 0 ? 0xFF2E9E6B : n % 2 == 1 ? 0xFFB03A48 : 0xFF22222A; }

    private void roulette(GuiGraphicsExtractor g, int x, int y, int cx) {
        double pos = number < 0 ? 0 : number;
        if (spinStart != 0) {
            double t = Math.min(1, (System.currentTimeMillis() - spinStart) / 3000.0);
            pos = number - 60 * Math.pow(1 - t, 3); // лента из 15 ячеек, останавливается на выпавшем числе
        }
        g.enableScissor(x + 4, y + 50, x + W - 4, y + 84);
        int base = (int) Math.floor(pos);
        for (int i = base - 4; i <= base + 4; i++) {
            int n = Math.floorMod(i, 16), px = cx + (int) Math.round((i - pos) * 30) - 14;
            g.fill(px, y + 52, px + 28, y + 82, color(n));
            center(g, n == 15 ? "x100" : "" + n, px + 14, y + 63, 0xFFFFFFFF);
        }
        g.disableScissor();
        g.fill(cx - 1, y + 44, cx + 1, y + 54, 0xFFFFD24A);
        betRow(g, x, y + 110);
        String[] names = {"Кр x2", "Чр x2", "0 x14", "x100"};
        int[] colors = {0xFFB03A48, 0xFF33333F, 0xFF2E9E6B, 0xFFD4A017};
        for (int i = 0; i < 4; i++) {
            int c = i;
            button(g, names[i], x + 6 + i * 37, y + 134, 36, 26, colors[i],
                () -> { if (spinStart == 0) send("r " + bet + " " + c); });
        }
    }

    private void rocketPage(GuiGraphicsExtractor g, int x, int y, int cx) {
        double mult = rocketMult / 100.0;
        if (rocket == 1) {
            mult = Casino.rocketAt((System.nanoTime() - rocketStart) / 1e9);
            if (System.currentTimeMillis() - lastPoll > 100) { lastPoll = System.currentTimeMillis(); send("cpoll"); }
        }
        g.fill(x + 8, y + 24, x + W - 8, y + 148, 0xFF0A0D1E);
        for (int i = 0; i < 24; i++) {
            int sx = x + 10 + (i * 53) % (W - 22);
            int sy = y + 26 + (int) ((i * 37 + (rocket == 1 ? System.currentTimeMillis() / 12 : 0)) % 118);
            g.fill(sx, sy, sx + 1, sy + 2, 0xFF8890B0);
        }
        int ry = y + 112 - (int) Math.min(60, (mult - 1) * 30);
        if (rocket == 2) {
            g.fill(cx - 12, ry - 4, cx + 12, ry + 12, 0xFFE0602A);
            g.fill(cx - 6, ry, cx + 6, ry + 8, 0xFFFFD24A);
        } else {
            g.fill(cx - 2, ry - 8, cx + 2, ry - 4, 0xFFB03A48);
            g.fill(cx - 5, ry - 4, cx + 5, ry + 14, 0xFFE8E8F0);
            g.fill(cx - 2, ry, cx + 2, ry + 4, 0xFF3A5BB0);
            g.fill(cx - 9, ry + 8, cx - 5, ry + 18, 0xFFB03A48);
            g.fill(cx + 5, ry + 8, cx + 9, ry + 18, 0xFFB03A48);
            if (rocket == 1) g.fill(cx - 3, ry + 14, cx + 3, ry + 20 + (int) (System.currentTimeMillis() / 60 % 5), 0xFFFFA030);
        }
        center(g, "x" + fmt(mult), cx, y + 32, rocket == 2 ? 0xFFFF5060 : 0xFF7CFFB0);
        if (rocket == 1) {
            button(g, "ЗАБРАТЬ", x + 8, y + 176, W - 16, 24, 0xFFC08A20, () -> send("ccash"));
        } else {
            betRow(g, x, y + 156);
            button(g, "СТАРТ", x + 8, y + 176, W - 16, 24, 0xFF2E9E6B, () -> send("cstart " + bet));
        }
    }

    private static String fmt(double d) { return String.format(Locale.ROOT, "%.2f", d); }

    private static void zeus() { zeusStart = System.currentTimeMillis(); zeusStrikes = 0; }

    private static final String[] ZEUS = {
        ".........Y..Y..Y..Y.........",
        ".........YY.YY.YY.Y.........",
        ".........YYYYYYYYYY.........",
        "........WWWWWWWWWWWW.....LL.",
        ".......WWWWWWWWWWWWWW...LL..",
        ".......WWSSSSSSSSSSWW..LL...",
        ".......WSWWSSSSSWWSSW.LL....",
        ".......WSSCCSSSSCCSSWLLLLLL.",
        ".......WSSSSSSSSSSSSW...LL..",
        ".......WWSSSSDDSSSSWW..LL...",
        ".......WWWWWWWWWWWWWW.LL....",
        "......WWWWWDDDDDDWWWWWL.....",
        "...SSSWWWWWWWWWWWWWWSSS.....",
        "..SSSSSWWWWWWWWWWWWSSSSS....",
        ".SSSSSSSWWWWWWWWWWSSSSSS....",
        ".SSS.SSSSWWWWWWWWSSSS.......",
        ".SSS.SSSSSWWWWWWSSSSS.......",
        ".YYY..TTSSSWWWWSSSTT........",
        ".SSS..TTTSSSWWSSSTTT........",
        "......TTTTSSSSSSTTTT........",
        "......YYYYYYYYYYYYYY........",
        ".....TTTTTTTTTTTTTTTT.......",
        ".....TTTGTTTTTTTTGTTT.......",
        "....TTTTGTTTTTTTTGTTTT......",
    };

    /** Молния ломаной линией от верха экрана. */
    private static void bolt(GuiGraphicsExtractor g, int bx, int toY, long seed) {
        java.util.Random r = new java.util.Random(seed);
        for (int by = 0; by < toY; by += 6) {
            int nx = bx + r.nextInt(17) - 8;
            int a = Math.min(bx, nx), b = Math.max(bx, nx);
            g.fill(a - 1, by, b + 3, by + 7, 0x6060A0FF);
            g.fill(a, by + 2, b + 2, by + 4, 0xFFFFFFFF);
            g.fill(nx, by, nx + 2, by + 7, 0xFFFFF6A0);
            bx = nx;
        }
    }

    private void zeusShow(GuiGraphicsExtractor g) {
        long ms = System.currentTimeMillis() - zeusStart;
        if (ms > 7000) { zeusStart = 0; return; }
        zones.clear(); actions.clear();
        g.nextStratum();
        int cx = width / 2, cy = height / 2;
        g.fillGradient(0, 0, width, height, 0xF0050518, 0xF02A1050);

        // удары грома: в начале, при падении x100, при падении Зевса и дважды после
        long[] strikes = {0, 900, 2200, 3200, 4200};
        if (zeusStrikes < strikes.length && ms >= strikes[zeusStrikes]) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER, 1f));
            if (zeusStrikes == 2) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
            zeusStrikes++;
        }
        long since = zeusStrikes > 0 ? ms - strikes[zeusStrikes - 1] : 0;

        var pose = g.pose();
        pose.pushMatrix();
        if (since < 350) pose.translate((float) (Math.sin(ms * 0.9) * 5), (float) (Math.cos(ms * 1.3) * 5));

        // лучи вокруг центра
        if (ms > 2200) {
            for (int i = 0; i < 16; i++) {
                double ang = i * Math.PI / 8 + ms / 900.0;
                for (int r = 30; r < Math.max(width, height) / 2 + 40; r += 7) {
                    int px = cx + (int) (Math.cos(ang) * r), py = cy + (int) (Math.sin(ang) * r);
                    g.fill(px, py, px + 4, py + 4, 0x50FFD24A);
                }
            }
        }
        if (since < 300) {
            for (int i = 0; i < 4; i++) bolt(g, (int) ((i + 0.5) * width / 4), height, zeusStrikes * 31L + i + ms / 70);
        }

        // искры-монеты
        for (int i = 0; i < 60 && ms > 2200; i++) {
            int px = (i * 73) % Math.max(1, width), py = (int) ((i * 41 + (ms - 2200) / (3 + i % 4)) % Math.max(1, height));
            g.fill(px, py, px + 3, py + 4, i % 3 == 0 ? 0xFFFFFFFF : 0xFFFFC830);
        }

        // Зевс падает следом и зависает сверху
        if (ms > 1500) {
            double t = Math.min(1, (ms - 1500) / 700.0);
            float scale = Math.max(1, Math.min(width / 40f, height * 0.62f / ZEUS.length));
            float h = ZEUS.length * scale;
            float zy = (float) (-h + (h + height * 0.03f) * t * t) + (t >= 1 ? (float) Math.sin(ms / 250.0) * 3 : 0);
            pose.pushMatrix();
            pose.translate(cx - 13.5f * scale, zy);
            pose.scale(scale, scale);
            for (int row = 0; row < ZEUS.length; row++) {
                for (int col = 0; col < ZEUS[row].length(); col++) {
                    int color = switch (ZEUS[row].charAt(col)) {
                        case 'Y' -> 0xFFFFC830;
                        case 'W' -> 0xFFF4F4FF;
                        case 'S' -> 0xFFE8B088;
                        case 'D' -> 0xFF8A5A50;
                        case 'C' -> since < 500 ? 0xFFFFFFFF : 0xFF40D8FF;
                        case 'T' -> 0xFFD8D8F0;
                        case 'G' -> 0xFFB89030;
                        case 'L' -> (ms / 90) % 2 == 0 ? 0xFFFFFF80 : 0xFFFFFFFF;
                        default -> 0;
                    };
                    if (color != 0) g.fill(col, row, col + 1, row + 1, color);
                }
            }
            pose.popMatrix();
        }

        // огромный x100 с неба с отскоком
        double t = Math.min(1, ms / 900.0);
        double bounce = ms > 900 && ms < 1500 ? -Math.sin((ms - 900) / 600.0 * Math.PI) * height * 0.08 : 0;
        float ty = (float) (-60 + (height * 0.78 + 60) * t * t + bounce);
        for (int i = 1; i <= 6 && t < 1; i++) g.fill(cx - 40 + i * 12, (int) ty - 60 - i * 7, cx - 36 + i * 12, (int) ty - 20, 0x80FFD24A);
        float size = Math.min(width / 40f, 7f) + (ms > 2200 ? (float) Math.sin(ms / 120.0) * 0.4f : 0);
        pose.pushMatrix();
        pose.translate(cx, ty);
        pose.scale(size, size);
        center(g, "x100", 1, -3, 0xFF7A2000);
        center(g, "x100", 0, -4, (ms / 150) % 2 == 0 ? 0xFFFFE860 : 0xFFFFA020);
        pose.popMatrix();
        pose.popMatrix();

        if (since < 120) g.fill(0, 0, width, height, 0xB0FFFFFF);
        if (ms > 2500) center(g, "ЗЕВС БЛАГОСЛОВИЛ ТЕБЯ!", cx, height - 14, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (zeusStart != 0) {
            if (System.currentTimeMillis() - zeusStart > 2500) zeusStart = 0;
            return true;
        }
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
