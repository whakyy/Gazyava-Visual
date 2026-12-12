package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Выбор игры. */
public class GamesScreen extends GameScreen {
    private static final String[] NAMES = {"Шахтный бег", "Маджонг", "Кубики"};
    private static final String[] KEYS = {"runner", "mahjong", "cubes"};
    private static final int[] COLORS = {0xFFF2A13A, 0xFF4FC28A, 0xFF7C8CFF};
    private static final String[][] DUELS = {{"chess", "Шахматы"}, {"durak", "Дурак"}, {"21", "21"}};
    private final float[] hover = new float[3];

    public GamesScreen(Screen parent) { super("Игры", parent); }

    private int cw() { return Math.min(110, (width - 40) / 3); }
    private int cardX(int i) { return (width - 3 * cw() - 16) / 2 + i * (cw() + 8); }
    private int cardY() { return height / 2 - 60; }

    @Override
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        center(g, "Игры", width / 2, cardY() - 22, Config.accent(255));
        long now = System.currentTimeMillis();
        for (int i = 0; i < 3; i++) {
            hover[i] += ((in(mouseX, mouseY, cardX(i), cardY(), cw(), 120) ? 1 : 0) - hover[i]) * Math.min(1, dt * 12);
            float k = ease((now - openedAt - i * 80L) / 350f);
            int x = cardX(i), y = cardY() + Math.round((1 - k) * 50 - hover[i] * 4), w = cw(), mid = x + w / 2;
            Hud.round(g, x - 2, y - 2, w + 4, 124, Ui.alpha(COLORS[i], 0.15f + 0.45f * hover[i]));
            Hud.round(g, x, y, w, 120, 0xF2171722);
            int bob = (int) Math.round(Math.sin(now / 300.0 + i) * 3);
            if (i == 0) { // бегущие рельсы и камень
                for (int r = 0; r < 8; r++) {
                    int ry = y + 18 + (int) ((r * 8 + now / 30) % 64), half = 8 + (ry - y - 18) / 3;
                    g.fill(mid - half, ry, mid + half, ry + 2, 0x60FFFFFF);
                }
                Hud.round(g, mid - 8, y + 44 + bob, 16, 18, COLORS[i]);
                g.fill(mid - 5, y + 48 + bob, mid + 5, y + 51 + bob, 0xFF222222);
            } else if (i == 1) {
                for (int t = 0; t < 3; t++) {
                    int tx = mid - 33 + t * 23, ty = y + 30 + (t == 1 ? -bob : bob);
                    Hud.round(g, tx + 2, ty + 3, 20, 28, 0xFF2F7A57);
                    Hud.round(g, tx, ty, 20, 28, 0xFFF3EEDC);
                    center(g, new String[] {"中", "發", "東"}[t], tx + 10, ty + 10, new int[] {0xFFD0343C, 0xFF1E8C4A, 0xFF23324A}[t]);
                }
            } else {
                int[][] cubes = {{0, 1}, {1, 1}, {2, 1}, {1, 0}, {0, 2}, {2, 2}};
                for (int[] c : cubes) Hud.round(g, mid - 21 + c[0] * 14, y + 22 + c[1] * 14 + (c[1] == 0 ? bob : 0), 13, 13, COLORS[i]);
            }
            center(g, Ui.fit(font, NAMES[i], w - 6), mid, y + 82, 0xFFFFFFFF);
            center(g, "Рекорд: " + Scores.get(KEYS[i]), mid, y + 94, Hud.MUTED);
            center(g, "▶ Играть", mid, y + 107, COLORS[i]);
        }
        for (int i = 0; i < 3; i++)
            button(g, DUELS[i][1], cardX(i), cardY() + 128, cw(), 20, mouseX, mouseY, true);
        button(g, "Назад", width / 2 - 35, cardY() + 154, 70, 18, mouseX, mouseY, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = 0; i < 3; i++)
            if (in(event.x(), event.y(), cardX(i), cardY(), cw(), 120)) {
                MainMenu.click(1.2f);
                Compat.setScreen(minecraft, i == 0 ? new RunnerScreen(this) : i == 1 ? new MahjongScreen(this) : new CubesScreen(this));
                return true;
            }
        for (int i = 0; i < 3; i++)
            if (in(event.x(), event.y(), cardX(i), cardY() + 128, cw(), 20)) {
                MainMenu.click(1.2f);
                Compat.setScreen(minecraft, new TableScreen(DUELS[i][0], this));
                return true;
            }
        if (in(event.x(), event.y(), width / 2 - 35, cardY() + 154, 70, 18)) { onClose(); return true; }
        return super.mouseClicked(event, doubleClick);
    }
}
