package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.Comparator;
import java.util.Random;

/** «Шахтный бег»: свайпы влево и вправо, вверх — прыжок, вниз — подкат. */
public class RunnerScreen extends GameScreen {
    private Runner game = new Runner(new Random());
    private boolean started, paused, swiping, saved;
    private double startX, startY, time;
    private long diedAt;

    public RunnerScreen(Screen parent) { super("Шахтный бег", parent); }

    // ---------- перспектива: z вперёд, lane вбок, высота вверх ----------
    private double s(double z) { return 8 / (z + 8); }
    private int horizon() { return (int) (height * 0.3); }
    private int base() { return (int) (height * 0.86); }
    private double laneW() { return Math.min(width * 0.2, height * 0.34); }
    private int px(double lane, double z) { return (int) Math.round(width / 2.0 + lane * laneW() * s(z)); }
    private int py(double up, double z) {
        return (int) Math.round(horizon() + (base() - horizon() - up * laneW() * 0.75) * s(z));
    }

    /** Прямоугольник, стоящий в мире на расстоянии z. */
    private void box(GuiGraphicsExtractor g, double l1, double l2, double low, double high, double z, int color) {
        int x1 = px(l1, z), x2 = px(l2, z), y1 = py(high, z), y2 = py(low, z);
        if (x2 > x1 && y2 > y1) g.fill(x1, y1, x2, y2, color);
    }

    private void world(GuiGraphicsExtractor g) {
        int hor = horizon();
        g.fillGradient(0, 0, width, hor, 0xFF07060C, 0xFF2A2140);
        // пол полосами: чем ближе, тем шире
        for (int y = hor + 2; y < height; y += 3) {
            double k = (y - hor) / (double) (base() - hor), z = 8 / k - 8;
            boolean tie = ((z + game.distance) % 3 + 3) % 3 < 1.4;
            float light = (float) Math.min(1, k * 1.6);
            g.fill(0, y, width, y + 3, Hud.mix(0xFF0E0C14, 0xFF241C1A, light));
            g.fill(px(-1.6, z), y, px(1.6, z), y + 3, Hud.mix(0xFF15121C, tie ? 0xFF5A4332 : 0xFF3A302C, light));
            for (int l = -1; l <= 1; l++)
                for (int side = -1; side <= 1; side += 2) {
                    int x = px(l + side * 0.3, z);
                    g.fill(x, y, x + Math.max(1, (int) (k * 3)), y + 3, Hud.mix(0xFF2A2830, 0xFFB8BCC8, light));
                }
        }
        // факелы по стенам
        for (int i = 6; i >= 0; i--) {
            double z = i * 9 - game.distance % 9;
            if (z < -2) continue;
            for (int side = -1; side <= 1; side += 2) {
                box(g, side * 2 - 0.06, side * 2 + 0.06, 0, 1.5, z, 0xFF4A3424);
                double flick = Math.sin(time * 14 + i + side) * 0.06;
                box(g, side * 2 - 0.22, side * 2 + 0.22, 1.35, 2 + flick, z, 0x40FF8A2A);
                box(g, side * 2 - 0.1, side * 2 + 0.1, 1.5, 1.82 + flick, z, 0xFFFFB13B);
            }
        }
    }

    private void item(GuiGraphicsExtractor g, Runner.Item it) {
        double l = it.lane, z = it.z;
        switch (it.type) {
            case Runner.GEM -> {
                double up = 0.45 + Math.sin(time * 5 + z) * 0.08, w = 0.14 * Math.abs(Math.cos(time * 3 + z * 0.3)) + 0.04;
                box(g, l - w / 2, l + w / 2, up + 0.14, up + 0.24, z, 0xFFB8FFF6);
                box(g, l - w, l + w, up, up + 0.14, z, 0xFF35D6D0);
                box(g, l - w / 2, l + w / 2, up - 0.12, up, z, 0xFF1E9C99);
            }
            case Runner.BARRIER -> {
                box(g, l - 0.38, l - 0.3, 0, 0.7, z, 0xFF8A8F9C);
                box(g, l + 0.3, l + 0.38, 0, 0.7, z, 0xFF8A8F9C);
                for (int i = 0; i < 6; i++)
                    box(g, l - 0.42 + i * 0.14, l - 0.28 + i * 0.14, 0.4, 0.75, z, i % 2 == 0 ? 0xFFE5484D : 0xFFF2F2F2);
            }
            case Runner.BEAM -> {
                box(g, l - 0.46, l - 0.4, 0, 1.9, z, 0xFF6B4A2E);
                box(g, l + 0.4, l + 0.46, 0, 1.9, z, 0xFF6B4A2E);
                box(g, l - 0.46, l + 0.46, 1, 1.75, z, 0xFF9A6B3F);
                box(g, l - 0.46, l + 0.46, 1.62, 1.75, z, 0xFFC08A52);
                box(g, l - 0.46, l + 0.46, 1, 1.1, z, 0xFFE8C23A);
            }
            default -> { // вагонетка с рудой
                box(g, l - 0.4, l + 0.4, 1.3, 1.5, z + 0.8, 0xFF3A3E4A);
                box(g, l - 0.42, l + 0.42, 0.18, 1.3, z, 0xFF636979);
                box(g, l - 0.46, l + 0.46, 1.2, 1.4, z, 0xFF9CA3B5);
                box(g, l - 0.34, l + 0.34, 0.35, 1.02, z, 0xFF4A4F5E);
                for (int i = 0; i < 4; i++) box(g, l - 0.3 + i * 0.16, l - 0.2 + i * 0.16, 1.4, 1.52 + i % 2 * 0.1, z, 0xFFD9A441);
                box(g, l - 0.34, l - 0.18, 0, 0.22, z, 0xFF17171C);
                box(g, l + 0.18, l + 0.34, 0, 0.22, z, 0xFF17171C);
            }
        }
    }

    private void miner(GuiGraphicsExtractor g) {
        double l = game.x, up = game.y;
        box(g, l - 0.26, l + 0.26, 0, 0.06, 0, 0x70000000);
        double swing = up > 0 ? 0.12 : Math.sin(time * game.speed * 0.9) * 0.12;
        boolean duck = game.slide > 0 && up <= 0;
        double legs = duck ? 0.08 : 0.34, body = duck ? 0.24 : 0.46;
        box(g, l - 0.16, l - 0.03, up + Math.max(0, swing), up + legs, 0, 0xFF2B3A67);
        box(g, l + 0.03, l + 0.16, up + Math.max(0, -swing), up + legs, 0, 0xFF2B3A67);
        box(g, l - 0.2, l + 0.2, up + legs, up + legs + body, 0, 0xFF3D8BFD);
        box(g, l - 0.14, l + 0.14, up + legs + 0.06, up + legs + body - 0.06, 0, 0xFF6B4A2E); // рюкзак
        box(g, l - 0.29, l - 0.21, up + legs + swing, up + legs + body - 0.04 + swing, 0, 0xFFE8B48A);
        box(g, l + 0.21, l + 0.29, up + legs - swing, up + legs + body - 0.04 - swing, 0, 0xFFE8B48A);
        double head = up + legs + body;
        box(g, l - 0.14, l + 0.14, head, head + 0.24, 0, 0xFFE8B48A);
        box(g, l - 0.18, l + 0.18, head + 0.17, head + 0.33, 0, 0xFFF2B93A);
        box(g, l - 0.05, l + 0.05, head + 0.21, head + 0.29, 0, 0xFFFFF6C8);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        if (started && !paused && !game.dead) {
            game.update(dt);
            time += dt;
            if (game.dead) die();
        }
        g.pose().pushMatrix();
        long since = System.currentTimeMillis() - diedAt;
        if (since < 350) g.pose().translate((float) Math.sin(since / 18.0) * (350 - since) / 60f, 0);
        world(g);
        game.items.stream().filter(i -> i.z < 70).sorted(Comparator.comparingDouble((Runner.Item i) -> i.z).reversed())
            .filter(i -> i.z >= 0).forEach(i -> item(g, i));
        miner(g);
        game.items.stream().filter(i -> i.z < 0 && i.z > -3).forEach(i -> item(g, i));
        g.pose().popMatrix();
        if (game.speed > 19 && !game.dead) // полосы скорости
            for (int i = 0; i < 8; i++) {
                int x = i % 2 == 0 ? 6 + i * 9 : width - 8 - i * 9;
                int y = (int) ((time * 500 + i * 71) % height);
                g.fill(x, y, x + 1, y + 18, 0x30FFFFFF);
            }
        g.nextStratum();
        text(g, "Счёт: " + game.score(), 8, 8, 0xFFFFFFFF);
        text(g, "♦ " + game.gems, 8, 20, 0xFF6FF0E8);
        text(g, "Рекорд: " + Math.max(Scores.get("runner"), game.score()), 8, 32, Hud.MUTED);
        button(g, "✕", width - 24, 6, 18, 16, mouseX, mouseY, false);
        button(g, paused ? "▶" : "❚❚", width - 46, 6, 18, 16, mouseX, mouseY, false);
        if (!started) {
            panel(g, "Свайп ← → ↑ ↓", "Тапни, чтобы побежать");
        } else if (game.dead && since > 350) {
            panel(g, "Врезался! Счёт: " + game.score(), "");
            button(g, "Ещё раз", width / 2 - 50, height / 2 + 2, 100, 20, mouseX, mouseY, true);
        } else if (paused) panel(g, "Пауза", "Тапни, чтобы продолжить");
    }

    private void panel(GuiGraphicsExtractor g, String title, String hint) {
        Hud.round(g, width / 2 - 90, height / 2 - 30, 180, 60, 0xE6101016);
        center(g, title, width / 2, height / 2 - 18, 0xFFFFFFFF);
        center(g, hint, width / 2, height / 2 + 6, Hud.MUTED);
    }

    private void die() {
        diedAt = System.currentTimeMillis();
        MainMenu.click(0.5f);
        if (!saved && game.score() > Scores.get("runner")) Scores.set("runner", game.score());
        saved = true;
    }

    private void restart() {
        game = new Runner(new Random());
        saved = paused = false;
        started = true;
        diedAt = 0;
    }

    private void move(int dx, int dy) {
        if (!started) started = true;
        if (paused || game.dead) return;
        if (dx < 0) game.left();
        else if (dx > 0) game.right();
        else if (dy < 0) game.jump();
        else game.slide();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (in(x, y, width - 24, 6, 18, 16)) { onClose(); return true; }
        if (in(x, y, width - 46, 6, 18, 16)) { paused = !paused; return true; }
        if (game.dead) {
            if (System.currentTimeMillis() - diedAt > 400 && in(x, y, width / 2 - 50, height / 2 + 2, 100, 20)) restart();
            return true;
        }
        if (paused) { paused = false; return true; }
        started = true;
        swiping = true;
        startX = x;
        startY = y;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!swiping) return true;
        double ox = event.x() - startX, oy = event.y() - startY;
        // срабатывает сразу, не дожидаясь отпускания пальца
        if (Math.max(Math.abs(ox), Math.abs(oy)) > 16) {
            if (Math.abs(ox) > Math.abs(oy)) move((int) Math.signum(ox), 0);
            else move(0, (int) Math.signum(oy));
            swiping = false;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        swiping = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_LEFT) move(-1, 0);
        else if (key == InputConstants.KEY_RIGHT) move(1, 0);
        else if (key == InputConstants.KEY_UP || key == InputConstants.KEY_SPACE) {
            if (game.dead) restart(); else move(0, -1);
        } else if (key == InputConstants.KEY_DOWN) move(0, 1);
        else return super.keyPressed(event);
        return true;
    }
}
