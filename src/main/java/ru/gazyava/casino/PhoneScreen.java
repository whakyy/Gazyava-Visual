package ru.gazyava.casino;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Экран телефона: меню, мины, рулетка, ракета. */
public class PhoneScreen extends Screen {
    private static final int W = 160, H = 230;
    private static final int[] BETS = {10, 50, 100, 500};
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
    private static int debt, secs, limit = 500, level = 1;
    private static boolean jailed;
    private final List<int[]> zones = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int mx, my;

    public PhoneScreen() {
        super(Component.literal("Телефон"));
        send("sync");
    }

    static void reset() {
        page = 0; jailed = false; debt = 0; msg = " "; playing = false; opened = board = 0; number = -1; spinStart = 0; rocket = 0;
    }

    private static void send(String s) { ClientPlayNetworking.send(new Net.Req(s)); }

    static void receive(String s) {
        String[] a = s.split(";");
        int c = Integer.parseInt(a[1]);
        switch (a[0]) {
            case "s" -> { chips = c; msg = a[2]; }
            case "k" -> {
                chips = c; if (!a[2].equals("-")) msg = a[2];
                debt = Integer.parseInt(a[3]); secs = Integer.parseInt(a[4]); limit = Integer.parseInt(a[5]); level = Integer.parseInt(a[6]);
                boolean now = a[7].equals("1");
                if (now) { page = 4; playing = false; rocket = 0; spinStart = 0; }
                jailed = now;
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

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int h, int color, Runnable r) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, color);
        if (hover) g.fill(x, y, x + w, y + h, 0x40FFFFFF);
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
        g.fill(x - 5, y - 5, x + W + 5, y + H + 5, 0xFF050507);
        g.fill(x, y, x + W, y + H, 0xFF14141C);
        g.fill(cx - 20, y - 4, cx + 20, y - 1, 0xFF33333D);
        if (spinStart != 0 && System.currentTimeMillis() - spinStart > 3000) {
            spinStart = 0; chips = nextChips; msg = nextMsg;
        }
        if (System.currentTimeMillis() - lastInfo > 1000) { lastInfo = System.currentTimeMillis(); send("info"); }
        g.text(font, "Фишки: " + chips, x + 8, y + 8, 0xFFFFD24A, true);
        if (page != 0 && !jailed) button(g, "<", x + W - 22, y + 4, 18, 14, 0xFF2A2A36, () -> { page = 0; msg = " "; });
        center(g, msg, cx, y + H - 14, 0xFFFFFFFF);
        if (page == 0) menu(g, x, y);
        else if (page == 1) minesPage(g, x, y);
        else if (page == 2) roulette(g, x, y, cx);
        else if (page == 3) rocketPage(g, x, y, cx);
        else creditPage(g, x, y, cx);
    }

    private void menu(GuiGraphicsExtractor g, int x, int y) {
        String[] names = {"МИНЫ", "РУЛЕТКА", "РАКЕТА"};
        int[] colors = {0xFFB03A48, 0xFF2E7D55, 0xFF3A5BB0};
        for (int i = 0; i < 3; i++) {
            int p = i + 1;
            button(g, names[i], x + 14, y + 30 + i * 32, W - 28, 28, colors[i], () -> { page = p; msg = " "; });
        }
        button(g, "КРЕДИТ", x + 14, y + 126, W - 28, 28, 0xFFC08A20, () -> { page = 4; msg = " "; });
        button(g, "1 алмаз > 100", x + 14, y + 162, W - 28, 16, 0xFF2A2A36, () -> send("dep"));
        button(g, "100 > 1 алмаз", x + 14, y + 182, W - 28, 16, 0xFF2A2A36, () -> send("wd"));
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

    private static int color(int n) { return n == 0 ? 0xFF2E9E6B : n % 2 == 1 ? 0xFFB03A48 : 0xFF22222A; }

    private void roulette(GuiGraphicsExtractor g, int x, int y, int cx) {
        double pos = number < 0 ? 0 : number;
        if (spinStart != 0) {
            double t = Math.min(1, (System.currentTimeMillis() - spinStart) / 3000.0);
            pos = number - 60 * Math.pow(1 - t, 3); // лента из 15 ячеек, останавливается на выпавшем числе
        }
        g.enableScissor(x + 4, y + 50, x + W - 4, y + 84);
        int base = (int) Math.floor(pos);
        for (int i = base - 4; i <= base + 4; i++) {
            int n = Math.floorMod(i, 15), px = cx + (int) Math.round((i - pos) * 30) - 14;
            g.fill(px, y + 52, px + 28, y + 82, color(n));
            center(g, "" + n, px + 14, y + 63, 0xFFFFFFFF);
        }
        g.disableScissor();
        g.fill(cx - 1, y + 44, cx + 1, y + 54, 0xFFFFD24A);
        betRow(g, x, y + 110);
        String[] names = {"Красн x2", "Чёрн x2", "0 x14"};
        int[] colors = {0xFFB03A48, 0xFF33333F, 0xFF2E9E6B};
        for (int i = 0; i < 3; i++) {
            int c = i;
            button(g, names[i], x + 6 + i * 50, y + 134, 48, 26, colors[i],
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
