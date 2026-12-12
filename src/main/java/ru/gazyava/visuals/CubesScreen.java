package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** «Кубики»: перетащи фигуру на поле (или тапни фигуру, потом клетку). */
public class CubesScreen extends Screen {
    private static final int[] COLORS = {0xFFE5566D, 0xFFF2A13A, 0xFFE8D44D, 0xFF5BC86B, 0xFF4AA8E8, 0xFF9B6BE8};
    private static Cubes game; // партия не теряется при выходе
    private static int best = -1;

    private final Screen parent;
    private int picked = -1;
    private boolean dragging, moved;
    private double mx, my, startX, startY;
    private long clearedAt;
    private String cheer = "";

    public CubesScreen(Screen parent) {
        super(Component.literal("Кубики"));
        this.parent = parent;
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("misery-cubes.txt"); }

    @Override
    protected void init() {
        if (game == null) game = new Cubes(new Random());
        if (best < 0) {
            try {
                best = Integer.parseInt(Files.readString(file()).trim());
            } catch (Exception e) {
                best = 0;
            }
        }
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, minecraft.level != null);
    }

    private int cell() { return Math.max(10, Math.min(24, Math.min((height - 12) / Cubes.N, (width - 180) / Cubes.N))); }
    private int bx() { return (width - cell() * Cubes.N) / 2; }
    private int by() { return (height - cell() * Cubes.N) / 2; }
    private int trayX() { return bx() + cell() * Cubes.N + 10; }
    private int trayY(int i) { return height / 2 - 87 + i * 59; }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void cube(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        Hud.round(g, x, y, size - 1, size - 1, color);
        g.fill(x + 2, y + 1, x + size - 3, y + 3, 0x50FFFFFF);
        g.fill(x + 2, y + size - 4, x + size - 3, y + size - 2, 0x40000000);
    }

    private void shape(GuiGraphicsExtractor g, String[] s, int x, int y, int size, int color) {
        for (int r = 0; r < s.length; r++)
            for (int c = 0; c < s[r].length(); c++)
                if (s[r].charAt(c) == 'X') cube(g, x + c * size, y + r * size, size, color);
    }

    /** Клетка под фигурой: при перетаскивании она висит над пальцем. */
    private int[] target(double x, double y) {
        String[] s = game.tray[picked];
        int cell = cell();
        double left = x - s[0].length() * cell / 2.0;
        double top = dragging && moved ? y - s.length * cell - cell / 2.0 : y - s.length * cell / 2.0;
        return new int[] {(int) Math.round((top - by()) / cell), (int) Math.round((left - bx()) / cell)};
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (!dragging) { mx = mouseX; my = mouseY; }
        int cell = cell(), x = bx(), y = by(), side = cell * Cubes.N;
        Hud.round(g, x - 4, y - 4, side + 7, side + 7, 0xF0101016);
        for (int r = 0; r < Cubes.N; r++)
            for (int c = 0; c < Cubes.N; c++) {
                int v = game.board[r][c];
                if (v == 0) Hud.round(g, x + c * cell, y + r * cell, cell - 1, cell - 1, 0x16FFFFFF);
                else cube(g, x + c * cell, y + r * cell, cell, COLORS[v - 1]);
            }
        for (int i = 0; i < 3; i++) {
            Hud.round(g, trayX(), trayY(i), 58, 56, picked == i ? Config.accent(0x50) : 0x70000000);
            String[] s = game.tray[i];
            if (s != null && !(dragging && moved && picked == i))
                shape(g, s, trayX() + 29 - s[0].length() * 5, trayY(i) + 28 - s.length * 5, 10, COLORS[game.colors[i] - 1]);
        }
        if (picked >= 0 && game.tray[picked] != null) {
            String[] s = game.tray[picked];
            int[] t = target(mx, my);
            int color = COLORS[game.colors[picked] - 1];
            if (game.fits(picked, t[0], t[1])) shape(g, s, x + t[1] * cell, y + t[0] * cell, cell, Ui.alpha(color, 0.45f));
            if (dragging && moved)
                shape(g, s, (int) mx - s[0].length() * cell / 2, (int) my - s.length * cell - cell / 2, cell, color);
        }
        int lx = Math.max(6, x - 80);
        text(g, "Кубики", lx, y, Config.accent(255));
        text(g, "Счёт: " + game.score, lx, y + 18, Hud.TEXT);
        text(g, "Рекорд: " + best, lx, y + 30, Hud.MUTED);
        if (System.currentTimeMillis() - clearedAt < 900) text(g, cheer, lx, y + 46, 0xFFFFD75E);
        Ui.button(g, font, "Заново", lx, height - 48, 62, 18, in(mouseX, mouseY, lx, height - 48, 62, 18), false, false);
        Ui.button(g, font, "Выход", lx, height - 26, 62, 18, in(mouseX, mouseY, lx, height - 26, 62, 18), false, false);
        if (game.over()) {
            g.nextStratum();
            g.fill(x - 4, y + side / 2 - 22, x + side + 3, y + side / 2 + 22, 0xE0000000);
            Component a = Hud.t("Ходов больше нет: " + game.score), b = Hud.t("Жми «Заново»");
            g.text(font, a, width / 2 - font.width(a) / 2, height / 2 - 12, 0xFFFFFFFF, false);
            g.text(font, b, width / 2 - font.width(b) / 2, height / 2 + 4, Hud.MUTED, false);
        }
    }

    private void drop(double x, double y) {
        int[] t = target(x, y);
        int lines = game.place(picked, t[0], t[1]);
        if (lines < 0) return;
        picked = -1;
        MainMenu.click(lines > 0 ? 1.7f : 1.0f);
        if (lines > 0) {
            clearedAt = System.currentTimeMillis();
            cheer = "Линии: " + lines + (game.combo > 1 ? "  комбо ×" + game.combo : "");
        }
        if (game.score > best) {
            best = game.score;
            try {
                Files.writeString(file(), Integer.toString(best));
            } catch (Exception ignored) {}
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int lx = Math.max(6, bx() - 80);
        if (in(x, y, lx, height - 48, 62, 18)) {
            game = new Cubes(new Random());
            picked = -1;
            return true;
        }
        if (in(x, y, lx, height - 26, 62, 18)) { onClose(); return true; }
        for (int i = 0; i < 3; i++)
            if (game.tray[i] != null && in(x, y, trayX(), trayY(i), 58, 56)) {
                picked = i;
                dragging = true;
                moved = false;
                mx = startX = x;
                my = startY = y;
                return true;
            }
        if (picked >= 0 && in(x, y, bx(), by(), cell() * Cubes.N, cell() * Cubes.N)) {
            drop(x, y);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        mx = event.x();
        my = event.y();
        if (Math.hypot(mx - startX, my - startY) > 6) moved = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!dragging) return super.mouseReleased(event);
        if (moved) {
            drop(event.x(), event.y());
            picked = -1;
        }
        dragging = false;
        return true;
    }
}
