package ru.gazyava.visuals;

/** Объёмные крылья за спиной. Координаты модели: +y вниз, +z — назад. */
final class Wings {
    private Wings() {}

    /** Кость крыла: плечо → локоть → кисть → кончик {в сторону, вниз}. */
    private static final float[][] BONE = {{0.05f, 0f}, {0.36f, -0.26f}, {0.72f, -0.38f}, {1.12f, -0.18f}};

    private record Pose(int side, float angle, float wave) {
        /** Точка крыла после взмаха: чем дальше от корня, тем сильнее отстаёт. */
        float[] at(float x, float y, float depth) {
            float a = angle + wave * x;
            return new float[] {side * (0.06f + x * (float) Math.cos(a)), y, x * (float) Math.sin(a) + depth};
        }
    }

    static void draw(Mesh m, int mode, int color, double time, boolean air) {
        double speed = air ? 9 : 2.4;
        float angle = 0.38f + (float) Math.sin(time * speed) * (air ? 0.45f : 0.2f);
        float wave = (float) Math.sin(time * speed - 1.3) * 0.18f;
        for (int side = -1; side <= 1; side += 2) {
            Pose p = new Pose(side, angle, wave);
            if (mode == 1) demon(m, p, color);
            else feathers(m, p, mode, color, time);
        }
    }

    private static float[] bone(float t) {
        int i = Math.min(2, (int) t);
        float k = t - i;
        return new float[] {BONE[i][0] + (BONE[i + 1][0] - BONE[i][0]) * k, BONE[i][1] + (BONE[i + 1][1] - BONE[i][1]) * k};
    }

    /** Грань с двух сторон: крыло видно и спереди, и сзади. */
    private static void both(Mesh m, float[] a, float[] b, float[] c, float[] d, int color, boolean glow) {
        m.face(a, b, c, d, color, glow);
        m.face(d, c, b, a, color, glow);
    }

    /** Перо: узкое у корня, широкое в середине, острое на конце. dir — угол от «вправо», вниз — плюс. */
    private static void feather(Mesh m, Pose p, float[] from, float dir, float length, float width, float depth, int color, boolean glow) {
        float dx = (float) Math.cos(dir), dy = (float) Math.sin(dir), nx = -dy * width, ny = dx * width;
        float bx = from[0], by = from[1], mx = bx + dx * length * 0.62f, my = by + dy * length * 0.62f;
        float ex = bx + dx * length, ey = by + dy * length;
        float[] base = p.at(bx, by, depth), tip = p.at(ex, ey, depth + 0.02f);
        float[] left = p.at(mx + nx, my + ny, depth + 0.008f), right = p.at(mx - nx, my - ny, depth + 0.008f);
        float[] mid = p.at(mx, my, depth + 0.018f); // стержень чуть выступает и светлее
        int dark = glow ? color : Mesh.shade(color, 0.86f);
        both(m, base, left, tip, mid, color, glow);
        both(m, base, mid, tip, right, dark, glow);
    }

    private static void feathers(Mesh m, Pose p, int mode, int color, double time) {
        boolean energy = mode == 2, glow = energy;
        float down = (float) (Math.PI / 2);
        // маховые на кисти, потом вторичные, потом два ряда кроющих
        for (int i = 0; i < 10; i++) {
            float k = i / 9f;
            float pulse = energy ? (float) Math.sin(time * 5 - i * 0.6) * 0.06f : 0;
            feather(m, p, bone(1.9f + 1.1f * k), down - k * 1.28f, 0.62f + 0.2f * k + pulse, energy ? 0.04f : 0.075f,
                0.004f * i, energy ? color : Mesh.shade(color, 0.9f + 0.02f * (i % 2)), glow);
        }
        for (int i = 0; i < 10; i++) {
            float k = i / 9f;
            feather(m, p, bone(0.15f + 1.75f * k), down + 0.22f - k * 0.22f, 0.45f + 0.18f * k, energy ? 0.035f : 0.075f,
                0.04f + 0.003f * i, Mesh.shade(color, 0.96f + 0.04f * (i % 2)), glow);
        }
        for (int row = 0; row < 2; row++)
            for (int i = 0; i < 13; i++) {
                float k = i / 12f;
                feather(m, p, bone(2.95f * k), down - k * k * 0.9f, (row == 0 ? 0.3f : 0.17f) + 0.05f * k, 0.06f,
                    0.075f + row * 0.03f + 0.001f * i, Mesh.shade(color, row == 0 ? 1.04f : 1.12f), glow);
            }
        arm(m, p, Mesh.shade(color, energy ? 1.3f : 1.1f), 0.05f, 0.13f, glow);
        if (mode == 3) // звёздные: мерцающие искры на концах
            for (int i = 0; i < 8; i++) {
                double fall = (time * 0.6 + i * 0.37) % 1.0;
                float[] a = bone(1.9f + i * 0.155f);
                float[] s = p.at(a[0] + 0.1f * (i % 3), a[1] + 0.45f + (float) fall * 0.5f, 0.1f);
                float r = 0.03f * (float) (1 - fall) + 0.008f;
                both(m, new float[] {s[0], s[1] - r * 2, s[2]}, new float[] {s[0] + r, s[1], s[2]},
                    new float[] {s[0], s[1] + r * 2, s[2]}, new float[] {s[0] - r, s[1], s[2]}, 0xFFFFFFFF, true);
            }
    }

    private static void arm(Mesh m, Pose p, int color, float thick, float depth, boolean glow) {
        for (int i = 0; i < 9; i++) {
            float[] a = bone(i / 3f), b = bone((i + 1) / 3f);
            float w = thick * (1 - i * 0.08f), w2 = thick * (1 - (i + 1) * 0.08f);
            both(m, p.at(a[0], a[1] - w, depth), p.at(b[0], b[1] - w2, depth),
                p.at(b[0], b[1] + w2, depth), p.at(a[0], a[1] + w, depth), color, glow);
        }
    }

    private static void demon(Mesh m, Pose p, int color) {
        int skin = Mesh.shade(color, 0.55f), bones = Mesh.shade(color, 0.3f);
        float[] wrist = BONE[2];
        float[][] tips = {{1.28f, -0.2f}, {1.14f, 0.34f}, {0.8f, 0.62f}, {0.42f, 0.66f}, {0.06f, 0.42f}};
        for (int i = 0; i + 1 < tips.length; i++) {
            float[] a = tips[i], b = tips[i + 1];
            float[] root = i < 2 ? wrist : BONE[1];
            // край перепонки подтянут внутрь — получаются «фестоны»
            float mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2;
            float[] in = {mx + (root[0] - mx) * 0.22f, my + (root[1] - my) * 0.22f};
            both(m, p.at(root[0], root[1], 0.02f), p.at(a[0], a[1], 0.03f), p.at(in[0], in[1], 0.04f), p.at(b[0], b[1], 0.03f),
                i % 2 == 0 ? skin : Mesh.shade(skin, 0.88f), false);
        }
        both(m, p.at(0.05f, 0f, 0.02f), p.at(wrist[0], wrist[1], 0.02f), p.at(BONE[1][0], BONE[1][1], 0.02f),
            p.at(0.06f, 0.42f, 0.02f), skin, false);
        for (int i = 0; i < 4; i++) { // пальцы
            float[] from = i < 2 ? wrist : BONE[1], to = tips[i];
            both(m, p.at(from[0], from[1] - 0.022f, 0.05f), p.at(to[0], to[1], 0.05f), p.at(to[0], to[1] + 0.008f, 0.05f),
                p.at(from[0], from[1] + 0.022f, 0.05f), bones, false);
        }
        arm(m, p, bones, 0.055f, 0.055f, false);
        both(m, p.at(wrist[0] - 0.03f, wrist[1], 0.07f), p.at(wrist[0] + 0.04f, wrist[1] - 0.2f, 0.07f),
            p.at(wrist[0] + 0.04f, wrist[1] - 0.02f, 0.07f), p.at(wrist[0], wrist[1] + 0.03f, 0.07f), 0xFFEDE6D6, false);
    }
}
