package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.*;

public class MahjongScreen extends GameScreen {
    private static final String[] NUMBERS = {"一", "二", "三", "四", "五", "六", "七", "八", "九"};
    private static final String[] HONORS = {"東", "南", "西", "北", "中", "發", "白"};
    private static final int RED = 0xFFC92F3B, GREEN = 0xFF1C8448, BLUE = 0xFF2456A6, DARK = 0xFF22304A;
    // какие клетки 3×3 занимают значки для чисел 1..9
    private static final String[] PIPS = {"4", "17", "048", "0268", "02468", "023568", "0234568", "01235678", "012345678"};

    private static Mahjong game;
    private static float seconds;
    private static int shuffles;

    private Mahjong.Tile picked;
    private Mahjong.Tile[] hinted, flying;
    private Mahjong.Tile shaking;
    private long hintAt, flyAt, shakeAt, dealAt = System.currentTimeMillis();

    public MahjongScreen(Screen parent) { super("Маджонг", parent); }

    @Override
    protected void init() {
        if (game == null) restart();
    }

    private void restart() {
        game = new Mahjong(new Random());
        seconds = 0;
        shuffles = 0;
        picked = null;
        hinted = flying = null;
        dealAt = System.currentTimeMillis();
    }

    // поле 10×5 костей, слева кнопки
    private int tw() { return Math.max(12, Math.min(28, Math.min((width - 96) / 10, (height - 22) * 3 / 4 / 5))); }
    private int th() { return tw() * 4 / 3; }
    private int bx() { return 80 + (width - 84 - tw() * 10) / 2; }
    private int by() { return (height - th() * 5) / 2 + 3; }
    private int sx(Mahjong.Tile t) { return bx() + t.x * tw() / 2 - t.z * 3; }
    private int sy(Mahjong.Tile t) { return by() + t.y * th() / 2 - t.z * 3; }

    private void face(GuiGraphicsExtractor g, int f, int x, int y, int w, int h) {
        if (f < 9) pips(g, f, x, y, w, h, false); // круги
        else if (f < 18) pips(g, f - 9, x, y, w, h, true); // бамбук
        else if (f < 27) { // символы
            center(g, NUMBERS[f - 18], x + w / 2, y + h / 2 - 10, DARK);
            center(g, "万", x + w / 2, y + h / 2 + 1, RED);
        } else {
            int h7 = f - 27;
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + h / 2f);
            float k = Math.max(1f, w / 16f);
            g.pose().scale(k, k);
            var c = Hud.t(HONORS[h7]);
            g.text(font, c, -font.width(c) / 2, -4, h7 == 4 ? RED : h7 == 5 ? GREEN : h7 == 6 ? BLUE : DARK, false);
            g.pose().popMatrix();
        }
    }

    private void pips(GuiGraphicsExtractor g, int n, int x, int y, int w, int h, boolean bamboo) {
        int cw = (w - 4) / 3, ch = (h - 4) / 3, size = Math.max(2, Math.min(cw, ch) - 1);
        for (int i = 0; i < PIPS[n].length(); i++) {
            int cell = PIPS[n].charAt(i) - '0';
            int px = x + 2 + cell % 3 * cw + (w - 4 - 3 * cw) / 2, py = y + 2 + cell / 3 * ch + (h - 4 - 3 * ch) / 2;
            if (bamboo) {
                int bw = Math.max(2, size / 2);
                int color = n == 0 || i % 3 != 1 ? GREEN : RED;
                g.fill(px + (cw - bw) / 2, py + 1, px + (cw + bw) / 2, py + ch - 1, color);
                g.fill(px + (cw - bw) / 2 - 1, py + ch / 2, px + (cw + bw) / 2 + 1, py + ch / 2 + 1, color);
            } else {
                int color = i % 3 == 0 ? BLUE : i % 3 == 1 ? RED : GREEN;
                int ox = px + (cw - size) / 2, oy = py + (ch - size) / 2;
                g.fill(ox + 1, oy, ox + size - 1, oy + size, color);
                g.fill(ox, oy + 1, ox + size, oy + size - 1, color);
                if (size > 4) g.fill(ox + size / 2 - 1, oy + size / 2 - 1, ox + size / 2 + 1, oy + size / 2 + 1, 0xFFF3EEDC);
            }
        }
    }

    // только простые заливки: 72 кости не должны тормозить
    private void tile(GuiGraphicsExtractor g, Mahjong.Tile t, int x, int y, int color, int border) {
        int w = tw() - 1, h = th() - 1;
        g.fill(x + 4, y + 4, x + w + 3, y + h + 3, 0x50000000);
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0xFF2F7A57);
        if (border != 0) g.fill(x - 1, y - 1, x + w + 1, y + h + 1, border);
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        face(g, t.face, x, y, w, h);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        long now = System.currentTimeMillis();
        if (game.left() > 0) seconds += dt;
        boolean blink = hinted != null && now - hintAt < 1800 && (now / 200) % 2 == 0;
        int layer = 0;
        for (Mahjong.Tile t : game.tiles) {
            if (t.gone) continue;
            if (t.z != layer) {
                layer = t.z;
                g.nextStratum();
            }
            float in = ease((now - dealAt - (t.x + t.y) * 14L - t.z * 180L) / 300f);
            if (in <= 0) continue;
            int x = sx(t), y = sy(t) - Math.round((1 - in) * 40);
            if (t == shaking && now - shakeAt < 250) x += (int) Math.round(Math.sin((now - shakeAt) / 20.0) * 3);
            boolean sel = t == picked, hint = blink && (t == hinted[0] || t == hinted[1]);
            int color = sel ? 0xFFFFF2B8 : hint ? 0xFFBFF0FF : game.free(t) ? 0xFFF3EEDC : 0xFFC4C0B2;
            tile(g, t, x, sel ? y - 2 : y, color, sel ? Config.accent(255) : 0);
        }
        if (flying != null) { // пара слетается в центр и исчезает
            float k = ease((now - flyAt) / 380f);
            if (k >= 1) flying = null;
            else {
                g.nextStratum();
                int mx = (sx(flying[0]) + sx(flying[1])) / 2, my = (sy(flying[0]) + sy(flying[1])) / 2 - 16;
                for (int i = 0; i < 2; i++) {
                    int x = Math.round(sx(flying[i]) + (mx + (i == 0 ? -1 : 1) * tw() * (1 - k) / 2 - sx(flying[i])) * k);
                    int y = Math.round(sy(flying[i]) + (my - sy(flying[i])) * k);
                    if (k < 0.75f) tile(g, flying[i], x, y, 0xFFFFF2B8, 0);
                }
                if (k > 0.6f)
                    for (int i = 0; i < 10; i++) {
                        double a = i * Math.PI / 5;
                        int r = Math.round((k - 0.6f) * 70);
                        int x = mx + tw() / 2 + (int) (Math.cos(a) * r), y = my + th() / 2 + (int) (Math.sin(a) * r);
                        g.fill(x - 1, y - 1, x + 2, y + 2, Ui.alpha(0xFFFFD75E, (1 - k) * 2.5f));
                    }
            }
        }
        g.nextStratum();
        text(g, "Маджонг", 8, 8, Config.accent(255));
        text(g, "Костей: " + game.left(), 8, 22, Hud.TEXT);
        text(g, String.format(Locale.ROOT, "Время %d:%02d", (int) seconds / 60, (int) seconds % 60), 8, 34, Hud.TEXT);
        text(g, "Победы: " + Scores.get("mahjong"), 8, 46, Hud.MUTED);
        String[] labels = {"Подсказка", "Перемешать", "Заново", "Выход"};
        for (int i = 0; i < 4; i++) button(g, labels[i], 6, height - 96 + i * 23, 68, 19, mouseX, mouseY, false);
        String message = game.left() == 0 ? "Победа! Всё поле разобрано" : game.hint() == null && flying == null ? "Нет ходов — жми «Перемешать»" : null;
        if (message != null) {
            Hud.round(g, width / 2 - 100, height / 2 - 14, 200, 28, 0xF0101016);
            center(g, message, width / 2, height / 2 - 4, 0xFFFFD75E);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int i = 0; i < 4; i++)
            if (in(mx, my, 6, height - 96 + i * 23, 68, 19)) {
                MainMenu.click(1.1f);
                picked = null;
                if (i == 0) {
                    hinted = game.hint();
                    hintAt = System.currentTimeMillis();
                } else if (i == 1) {
                    game.shuffle(new Random());
                    shuffles++;
                    hinted = null;
                    dealAt = System.currentTimeMillis();
                } else if (i == 2) restart();
                else onClose();
                return true;
            }
        for (int i = game.tiles.size() - 1; i >= 0; i--) { // верхние первыми
            Mahjong.Tile t = game.tiles.get(i);
            if (t.gone || !in(mx, my, sx(t), sy(t), tw(), th())) continue;
            tap(t);
            return true;
        }
        picked = null;
        return super.mouseClicked(event, doubleClick);
    }

    private void tap(Mahjong.Tile t) {
        if (!game.free(t)) {
            shaking = t;
            shakeAt = System.currentTimeMillis();
            MainMenu.click(0.6f);
        } else if (picked != null && game.match(picked, t)) {
            flying = new Mahjong.Tile[] {picked, t};
            flyAt = System.currentTimeMillis();
            picked = null;
            hinted = null;
            MainMenu.click(1.7f);
            if (game.left() == 0) Scores.set("mahjong", Scores.get("mahjong") + 1);
        } else {
            picked = picked == t ? null : t;
            MainMenu.click(1.2f);
        }
    }
}
