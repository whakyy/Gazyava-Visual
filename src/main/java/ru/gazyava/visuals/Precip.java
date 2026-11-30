package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Random;

/** Свой дождь и снег: частицы живут в кубе вокруг камеры, под крышей и за стенами не видны. */
final class Precip {
    private static final int MAX = 450;
    private static final double HALF = 12, TALL = 16;
    private static final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    private static final float[] seed = new float[MAX];
    private static final boolean[] visible = new boolean[MAX];
    private static final long[] checkAt = new long[MAX];
    private static final Random random = new Random();
    private static long last;
    private static boolean filled;

    static void render(GuiGraphicsExtractor g, Minecraft mc, Vec3 cam, int scale) {
        Module m = Module.SKYFALL;
        long now = System.currentTimeMillis();
        double dt = mc.isPaused() ? 0 : Math.min(100, now - last) / 1000.0;
        last = now;
        if (!m.enabled) {
            filled = false;
            return;
        }
        if (!filled) {
            for (int i = 0; i < MAX; i++) {
                x[i] = cam.x + (random.nextDouble() * 2 - 1) * HALF;
                y[i] = cam.y + (random.nextDouble() - 0.4) * TALL;
                z[i] = cam.z + (random.nextDouble() * 2 - 1) * HALF;
                seed[i] = random.nextFloat();
                checkAt[i] = 0;
            }
            filled = true;
        }
        boolean snow = m.mode == 1, neon = m.mode == 2;
        int count = snow ? MAX : 350;
        int rgb = m.color >= 0 || neon ? Config.accent(0) & 0xFFFFFF : snow ? 0xFFFFFF : 0xA8CCFF;
        double t = now % 10_000_000L / 1000.0;
        for (int i = 0; i < count; i++) {
            double s = seed[i];
            double vx = snow ? Math.sin(t * 0.9 + s * 40) * 0.5 : Opt.WIND.range(0f, 3f);
            double vz = snow ? Math.cos(t * 0.7 + s * 23) * 0.5 : 0;
            double vy = snow ? -(1 + s * 0.9) : -(13 + s * 6);
            double step = dt * (0.5 + m.height); // ползунок «Скорость»
            x[i] += vx * step;
            y[i] += vy * step;
            z[i] += vz * step;
            // переносим вылетевшие частицы на другую сторону куба
            double nx = wrap(x[i], cam.x - HALF, HALF * 2), nz = wrap(z[i], cam.z - HALF, HALF * 2);
            double ny = wrap(y[i], cam.y - TALL * 0.4, TALL);
            if (nx != x[i] || ny != y[i] || nz != z[i]) checkAt[i] = 0;
            x[i] = nx;
            y[i] = ny;
            z[i] = nz;

            Vec3 pos = new Vec3(x[i], y[i], z[i]);
            float[] p = Fx.project(pos);
            if (p == null || p[0] < -40 || p[1] < -40 || p[0] > g.guiWidth() * scale + 40
                    || p[1] > g.guiHeight() * scale + 40) continue;
            if (now >= checkAt[i]) {
                // проверяем не каждый кадр, чтобы не терять FPS
                checkAt[i] = now + 150 + (long) (s * 100);
                visible[i] = y[i] >= mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                        (int) Math.floor(x[i]), (int) Math.floor(z[i]))
                    && mc.level.clip(new ClipContext(cam, pos, ClipContext.Block.VISUAL,
                        ClipContext.Fluid.ANY, mc.player)).getType() == HitResult.Type.MISS;
            }
            if (!visible[i]) continue;
            // чем дальше, тем меньше и бледнее; вплотную к камере тоже гасим
            float fade = (float) (Math.max(0, 1 - p[2] / 16.0) * Math.min(1, p[2] / 1.2));
            float size = (0.4f + m.size * 1.2f) * scale;
            float near = Math.min(2.5f, 5f / Math.max(1.5f, p[2]));
            if (snow) {
                float r = size * near * (0.7f + (float) s * 0.6f);
                int color = (int) (235 * fade) << 24 | rgb;
                Fx.segment(g, p[0] - r / 2, p[1], p[0] + r / 2, p[1], color, r);
                if (r > 2.5f * scale) {
                    // крупные снежинки рядом — с лучиками
                    Fx.segment(g, p[0] - r, p[1] - r, p[0] + r, p[1] + r, color, 1);
                    Fx.segment(g, p[0] - r, p[1] + r, p[0] + r, p[1] - r, color, 1);
                }
            } else {
                double len = neon ? 0.7 : 0.45;
                float[] q = Fx.project(pos.add(-vx / -vy * len, len, 0));
                if (q == null) continue;
                float width = size * near * 0.45f;
                if (neon) Fx.segment(g, p[0], p[1], q[0], q[1], (int) (70 * fade) << 24 | rgb, width * 4);
                Fx.segment(g, p[0], p[1], q[0], q[1], (int) ((neon ? 255 : 170) * fade) << 24 | rgb, width);
            }
        }
    }

    private static double wrap(double v, double min, double size) {
        if (v >= min && v < min + size) return v;
        return min + ((v - min) % size + size) % size;
    }
}
