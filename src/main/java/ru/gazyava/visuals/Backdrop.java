package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Украшения меню: созвездие на фоне и переливающаяся полоса. */
final class Backdrop {
    private static final int N = 48;

    static void draw(GuiGraphicsExtractor g, int width, int height) {
        double t = System.currentTimeMillis() % 100_000_000L / 1000.0;
        float[] x = new float[N], y = new float[N];
        for (int i = 0; i < N; i++) {
            x[i] = (float) mod(i * 97.31 + t * (4 + i % 5) * (i % 2 == 0 ? 1 : -1), width);
            y[i] = (float) mod(i * 53.77 + t * (2 + i % 7), height);
        }
        for (int i = 0; i < N; i++) {
            for (int j = i + 1; j < N; j++) {
                float d = (float) Math.hypot(x[i] - x[j], y[i] - y[j]);
                if (d < 70) Fx.segment(g, x[i], y[i], x[j], y[j], Config.accent((int) (55 * (1 - d / 70))), 1);
            }
            g.fill((int) x[i], (int) y[i], (int) x[i] + 2, (int) y[i] + 2, Config.accent(150));
        }
    }

    static void line(GuiGraphicsExtractor g, int x, int y, int width) {
        double t = System.currentTimeMillis() % 100_000_000L / 600.0;
        int second = 0xFF000000 | Config.hsb(Opt.HUE2.value);
        for (int i = 0; i < width; i += 2) {
            float k = (float) (Math.sin(i * 0.03 - t) + 1) / 2;
            g.fill(x + i, y, x + Math.min(width, i + 2), y + 2, Hud.mix(Config.accent(255), second, k));
        }
    }

    private static double mod(double v, double m) { return (v % m + m) % m; }
}
