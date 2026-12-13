package ru.gazyava.visuals;

/**
 * Объёмные крылья за спиной, рога, хвост и нимб к ним. Координаты модели: +y вниз, +z — назад.
 * Всё рисуется без затенения (светится), объём задаётся самими цветами.
 */
final class Wings {
    private Wings() {}

    static final int ANGEL = 0, DEMON = 1, ENERGY = 2, STARS = 3, PHOENIX = 4;

    /** Взмах: чем дальше от корня, тем сильнее отстаёт. */
    private record Pose(int side, float angle, float wave) {
        float[] at(float x, float y, float depth) {
            float a = angle + wave * x * 0.6f;
            return new float[] {side * (0.06f + x * (float) Math.cos(a)), y, x * (float) Math.sin(a) + depth};
        }
    }

    static void draw(Mesh m, int mode, int color, double time, boolean air, boolean crouch) {
        double speed = air ? 8 : 1.9;
        float angle = (crouch ? 1.0f : 0.34f) + (float) Math.sin(time * speed) * (air ? 0.45f : 0.17f);
        float wave = (float) Math.sin(time * speed - 1.3) * 0.2f;
        for (int side = -1; side <= 1; side += 2) {
            Pose p = new Pose(side, angle, wave);
            if (mode == DEMON) {
                demon(m, p, color, time);
                embers(m, p, time, 0xFFFFB020, 0xFFD01008);
            } else {
                feathers(m, p, mode, color, time);
                if (mode == ANGEL) falling(m, p, time);
                if (mode == PHOENIX) embers(m, p, time, 0xFFFFF0A0, 0xFFFF4000);
                if (mode == STARS) embers(m, p, time, 0xFFFFFFFF, color);
            }
        }
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** Грань с двух сторон: крыло видно и спереди, и сзади. */
    private static void both(Mesh m, float[] a, float[] b, float[] c, float[] d, int color) {
        m.face(a, b, c, d, color, true);
        m.face(d, c, b, a, color, true);
    }

    /** Полоска от a к b в плоскости крыла с толщиной w0 → w1. */
    private static void strip(Mesh m, Pose p, float[] a, float[] b, float w0, float w1, float depth, int color) {
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.hypot(dx, dy);
        if (len < 1e-5f) return;
        float nx = -dy / len, ny = dx / len;
        both(m, p.at(a[0] + nx * w0, a[1] + ny * w0, depth), p.at(b[0] + nx * w1, b[1] + ny * w1, depth),
            p.at(b[0] - nx * w1, b[1] - ny * w1, depth), p.at(a[0] - nx * w0, a[1] - ny * w0, depth), color);
    }

    private static float[] along(float[][] bone, float t) {
        int i = Math.min(bone.length - 2, (int) t);
        float k = t - i;
        return new float[] {bone[i][0] + (bone[i + 1][0] - bone[i][0]) * k, bone[i][1] + (bone[i + 1][1] - bone[i][1]) * k};
    }

    // ---------- перьевые крылья ----------

    private static final float[][] BONE = {{0.04f, 0.02f}, {0.34f, -0.30f}, {0.70f, -0.50f}, {1.20f, -0.40f}};

    /**
     * Изогнутое перо с круглым концом. dir — угол от «вправо» (вниз — плюс), bend — насколько загибается к концу.
     * Одна половина чуть темнее другой, по стержню идёт выпуклость — от этого перья читаются по отдельности.
     */
    private static void feather(Mesh m, Pose p, float[] from, float dir, float bend, float length, float width,
                                float depth, int root, int tip, float light) {
        int parts = Module.LITE_FX.enabled ? 3 : 6;
        float x = from[0], y = from[1];
        float[] mid = p.at(x, y, depth), left = mid, right = mid;
        for (int i = 1; i <= parts; i++) {
            float s = (float) i / parts, a = dir + bend * s;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            x += cos * length / parts;
            y += sin * length / parts;
            float t = (s - 0.45f) / 0.55f;
            float w = width * (s < 0.45f ? 0.55f + s : i == parts ? 0.28f : (float) Math.sqrt(1 - t * t * 0.6f));
            float[] nextMid = p.at(x, y, depth + 0.016f);
            float[] nextLeft = p.at(x - sin * w, y + cos * w, depth), nextRight = p.at(x + sin * w, y - cos * w, depth);
            int c = Mesh.shade(mix(root, tip, s * s), light);
            both(m, mid, left, nextLeft, nextMid, c);
            both(m, mid, nextMid, nextRight, right, Mesh.shade(c, 0.91f));
            mid = nextMid;
            left = nextLeft;
            right = nextRight;
        }
    }

    private static void feathers(Mesh m, Pose p, int mode, int color, double time) {
        int root, tip, row;
        switch (mode) {
            case ANGEL -> {
                root = color;
                tip = mix(color, 0xFFA9C0F0, 0.45f);
                row = color;
            }
            case PHOENIX -> {
                root = 0xFFFF5A00;
                tip = 0xFFFFE85A;
                row = 0xFFD81E00;
            }
            default -> {
                root = color;
                tip = mix(color, 0xFFFFFFFF, mode == ENERGY ? 0.75f : 0.45f);
                row = Mesh.shade(color, 0.8f);
            }
        }
        float down = (float) (Math.PI / 2), thin = mode == ENERGY ? 0.5f : 1f;
        boolean fire = mode == PHOENIX;
        for (int i = 0; i < 12; i++) { // маховые на кисти
            float k = i / 11f;
            float flick = fire || mode == ENERGY ? (float) Math.sin(time * 7 - i * 0.8) * 0.05f : 0;
            feather(m, p, along(BONE, 1.85f + 1.15f * k), down - k * 1.12f, -0.42f * k, 0.86f + 0.42f * k + flick,
                0.082f * thin, 0.004f * i, fire ? mix(row, root, 0.5f) : root, tip, i % 2 == 0 ? 0.99f : 0.93f);
        }
        for (int i = 0; i < 12; i++) { // вторичные
            float k = i / 11f;
            feather(m, p, along(BONE, 0.2f + 1.7f * k), down + 0.34f - k * 0.34f, -0.14f, 0.68f + 0.3f * k, 0.085f * thin,
                0.045f + 0.003f * i, fire ? row : root, fire ? root : tip, i % 2 == 0 ? 1f : 0.95f);
        }
        float[] lengths = {0.48f, 0.32f, 0.19f}, widths = {0.074f, 0.064f, 0.054f};
        for (int r = 0; r < 3; r++) // три ряда кроющих
            for (int i = 0; i < 14; i++) {
                float k = i / 13f;
                float[] from = along(BONE, 2.95f * k);
                from[1] -= 0.012f + 0.014f * r; // кроющие накрывают «руку»
                feather(m, p, from, down + 0.2f - k * k * 1.2f, -0.15f, lengths[r] + 0.06f * k,
                    widths[r] * thin, 0.085f + r * 0.028f + 0.0012f * i, fire ? row : root,
                    fire ? tip : mix(root, tip, 0.6f), 0.96f + 0.02f * r);
            }
        for (int i = 0; i < 9; i++) // сама «рука»
            strip(m, p, along(BONE, i / 3f), along(BONE, (i + 1) / 3f), 0.042f * (1 - i * 0.085f),
                0.042f * (1 - (i + 1) * 0.085f), 0.08f, fire ? 0xFFFFC030 : root);
    }

    /** Белые пёрышки, которые осыпаются с ангельских крыльев. */
    private static void falling(Mesh m, Pose p, double time) {
        for (int i = 0; i < 6; i++) {
            float fall = (float) ((time * 0.22 + i * 0.173 + (p.side > 0 ? 0.08 : 0)) % 1.0);
            float x = 0.45f + 1.3f * (i * 0.618f % 1f) + (float) Math.sin(time * 1.7 + i) * 0.1f;
            feather(m, p, new float[] {x, 0.1f + fall * 1.25f}, (float) (Math.sin(time * 2.3 + i) * 0.9 + 1.2), 0.5f,
                0.13f * (1 - fall * 0.6f), 0.028f * (1 - fall * 0.5f), 0.2f, 0xFFFFFFFF, 0xFFD8E4FF, 1f);
        }
    }

    /** Искры, летящие вверх. */
    private static void embers(Mesh m, Pose p, double time, int hot, int cold) {
        int count = Module.LITE_FX.enabled ? 5 : 12;
        for (int i = 0; i < count; i++) {
            float rise = (float) ((time * (0.35 + 0.04 * (i % 4)) + i * 0.0831 + (p.side > 0 ? 0.4 : 0)) % 1.0);
            float x = 0.3f + 1.7f * (i * 0.618f % 1f) + (float) Math.sin(time * 3 + i * 2) * 0.06f;
            float y = 0.7f - rise * 1.6f, r = 0.028f * (1 - rise) + 0.005f;
            both(m, p.at(x, y - r * 2, 0.22f), p.at(x + r, y, 0.22f), p.at(x, y + r * 2, 0.22f), p.at(x - r, y, 0.22f),
                mix(hot, cold, rise));
        }
    }

    // ---------- крылья демона ----------

    private static final float[][] ARM = {{0.04f, 0.04f}, {0.46f, -0.42f}, {0.88f, -0.72f}};
    private static final float[][] TIPS = {{1.98f, -0.98f}, {2.06f, -0.06f}, {1.66f, 0.68f}, {1.02f, 0.96f}, {0.08f, 0.62f}};

    /** Край перепонки между пальцами: вогнутый и рваный. */
    private static float[] edge(float[] root, float[] a, float[] b, float u, int step) {
        float cx = (a[0] + b[0]) / 2 + (root[0] - (a[0] + b[0]) / 2) * 0.55f;
        float cy = (a[1] + b[1]) / 2 + (root[1] - (a[1] + b[1]) / 2) * 0.55f;
        float v = 1 - u;
        float x = v * v * a[0] + 2 * u * v * cx + u * u * b[0], y = v * v * a[1] + 2 * u * v * cy + u * u * b[1];
        float torn = step == 3 || step == 5 ? 0.09f : 0;
        return new float[] {x + (root[0] - x) * torn, y + (root[1] - y) * torn};
    }

    private static void demon(Mesh m, Pose p, int color, double time) {
        float[] wrist = ARM[2];
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 3);
        int dark = Mesh.shade(color, 0.18f), bone = 0xFF140204, vein = mix(Mesh.shade(color, 1.25f), 0xFFFF7020, pulse);
        int cols = Module.LITE_FX.enabled ? 4 : 8, rows = Module.LITE_FX.enabled ? 3 : 5;
        for (int i = 0; i + 1 < TIPS.length; i++) {
            float[] a = TIPS[i], b = TIPS[i + 1];
            float[][][] grid = new float[cols + 1][rows + 1][];
            for (int c = 0; c <= cols; c++) {
                float u = (float) c / cols;
                float[] e = edge(wrist, a, b, u, cols == 8 ? c : 0);
                for (int r = 0; r <= rows; r++) {
                    float v = (float) r / rows;
                    grid[c][r] = p.at(wrist[0] + (e[0] - wrist[0]) * v, wrist[1] + (e[1] - wrist[1]) * v,
                        0.02f + (float) Math.sin(Math.PI * u) * v * 0.09f); // перепонка надувается назад
                }
            }
            for (int c = 0; c < cols; c++)
                for (int r = 0; r < rows; r++) {
                    int skin = mix(dark, color, (r + 0.5f) / rows);
                    // складки вдоль пальцев темнее середины
                    skin = Mesh.shade(skin, 0.72f + 0.38f * (float) Math.sin(Math.PI * (c + 0.5f) / cols));
                    both(m, grid[c][r], grid[c][r + 1], grid[c + 1][r + 1], grid[c + 1][r], skin);
                }
            float[] e = edge(wrist, a, b, 0.5f, 0); // светящаяся жила с отростками
            float[] half = {wrist[0] + (e[0] - wrist[0]) * 0.55f, wrist[1] + (e[1] - wrist[1]) * 0.55f};
            strip(m, p, wrist, half, 0.014f, 0.008f, 0.13f, vein);
            strip(m, p, half, edge(wrist, a, b, 0.3f, 0), 0.008f, 0.001f, 0.13f, vein);
            strip(m, p, half, edge(wrist, a, b, 0.68f, 0), 0.008f, 0.001f, 0.13f, vein);
        }
        both(m, p.at(ARM[0][0], ARM[0][1], 0.018f), p.at(ARM[1][0], ARM[1][1], 0.018f), p.at(wrist[0], wrist[1], 0.018f),
            p.at(TIPS[4][0], TIPS[4][1], 0.018f), Mesh.shade(color, 0.34f));
        for (int i = 0; i < 4; i++) { // пальцы и когти
            float[] tip = TIPS[i];
            strip(m, p, wrist, tip, 0.042f, 0.012f, 0.14f, bone);
            strip(m, p, wrist, tip, 0.008f, 0.002f, 0.145f, Mesh.shade(color, 0.8f));
            float dx = tip[0] - wrist[0], dy = tip[1] - wrist[1], len = (float) Math.hypot(dx, dy);
            float[] knee = {tip[0] + dx / len * 0.09f, tip[1] + dy / len * 0.09f};
            strip(m, p, tip, knee, 0.026f, 0.015f, 0.15f, 0xFFE9DCC4);
            strip(m, p, knee, new float[] {knee[0] + dx / len * 0.02f, knee[1] + 0.11f}, 0.015f, 0.001f, 0.15f, 0xFFE9DCC4);
        }
        strip(m, p, ARM[0], ARM[1], 0.085f, 0.06f, 0.155f, bone);
        strip(m, p, ARM[1], wrist, 0.06f, 0.045f, 0.155f, bone);
        strip(m, p, ARM[0], ARM[1], 0.018f, 0.014f, 0.16f, color);
        strip(m, p, ARM[1], wrist, 0.014f, 0.01f, 0.16f, color);
        float[] claw = {wrist[0] + 0.02f, wrist[1] - 0.26f}; // большой коготь и шипы на руке
        strip(m, p, wrist, claw, 0.05f, 0.028f, 0.165f, bone);
        strip(m, p, claw, new float[] {claw[0] + 0.17f, claw[1] - 0.08f}, 0.028f, 0.001f, 0.165f, 0xFFE9DCC4);
        for (int i = 1; i <= 4; i++) {
            float[] at = along(ARM, i * 0.42f);
            strip(m, p, at, new float[] {at[0] - 0.09f, at[1] - 0.16f}, 0.034f, 0.001f, 0.15f, bone);
        }
    }

    // ---------- рога, хвост, нимб ----------

    /** В координатах головы. */
    static void horns(Mesh m, int color) {
        for (int s = -1; s <= 1; s += 2) {
            m.tube(new float[][] {{s * 0.15f, -0.46f, -0.08f}, {s * 0.26f, -0.55f, -0.1f}, {s * 0.33f, -0.67f, -0.09f}},
                0.06f, 0.036f, Mesh.shade(color, 0.3f), false);
            m.tube(new float[][] {{s * 0.33f, -0.67f, -0.09f}, {s * 0.345f, -0.79f, -0.13f}, {s * 0.31f, -0.89f, -0.21f},
                {s * 0.25f, -0.94f, -0.28f}}, 0.036f, 0.003f, color, true);
        }
    }

    /** В координатах тела. */
    static void tail(Mesh m, int color, double time) {
        float[][] path = new float[13][];
        for (int i = 0; i < path.length; i++) {
            float t = i / 12f;
            path[i] = new float[] {(float) Math.sin(time * 2 - t * 3) * 0.22f * t, 0.66f + 1.6f * t - 1.5f * t * t, 0.13f + 0.8f * t};
        }
        m.tube(path, 0.048f, 0.016f, Mesh.shade(color, 0.45f), false);
        float[] end = path[12], left = {end[0] - 0.09f, end[1], end[2] + 0.02f}, right = {end[0] + 0.09f, end[1], end[2] + 0.02f};
        float[] point = {end[0], end[1] - 0.14f, end[2] + 0.12f};
        both(m, end, left, point, right, color);
    }

    /** В координатах головы. */
    static void halo(Mesh m, double time) {
        float y = -0.72f + (float) Math.sin(time * 2) * 0.02f;
        m.hoop(y, 0.22f, 0.22f, 0.022f, 0xFFFFD24A, true);
        m.hoop(y, 0.18f, 0.18f, 0.008f, 0xFFFFF3B0, true);
    }
}
