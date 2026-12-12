package ru.gazyava.visuals;

/** Модели шляп и питомцев. Начало координат шляпы — макушка, питомца — центр. */
final class Cosmetics {
    private static final int DARK = 0xFF1B1B22, BLACK = 0xFF101014, WHITE = 0xFFF6F6FA,
        PINK = 0xFFFF9DB0, GOLD = 0xFFF2C14E;

    private static float[] v(double x, double y, double z) {
        return new float[] {(float) x, (float) y, (float) z};
    }

    private static float[][] arc(int n, java.util.function.DoubleFunction<float[]> f) {
        float[][] path = new float[n + 1][];
        for (int i = 0; i <= n; i++) path[i] = f.apply((double) i / n);
        return path;
    }

    private static final String[] HAT_MATERIALS = {"felt", "felt", "leather", "straw", "metal", "leather", "fur"};
    private static final String[] PET_MATERIALS = {"fur", "scale", "felt", "fur", "metal", "fur", "fur"};

    static String hatMaterial(int mode) { return HAT_MATERIALS[mode]; }
    static String petMaterial(int mode) { return PET_MATERIALS[mode]; }
    static boolean fluffy(int mode) { return mode == 0 || mode == 5 || mode == 6; }

    static void hat(Mesh m, int mode, int color, double time) {
        int deep = Mesh.shade(color, 0.5f), lightColor = Mesh.shade(color, 1.3f);
        switch (mode) {
            case 0 -> { // колпак мага: волнистые поля, лента с пряжкой, звёзды
                m.lathe(0, 0, new float[][] {{0.55f, 0.03f}, {0.50f, 0.005f}, {0.40f, -0.01f}, {0.30f, -0.035f}},
                    deep, 1, 1, (a, i) -> i < 2 ? (float) Math.sin(a * 3) * 0.022f * (2 - i) : 0);
                m.hoop(0.03f, 0.548f, 0.548f, 0.008f, GOLD, false);
                m.lathe(new float[][] {{0.30f, -0.03f}, {0.265f, -0.14f}, {0.21f, -0.28f}, {0.17f, -0.38f}}, deep);
                float sway = (float) Math.sin(time * 2) * 0.015f;
                m.tube(new float[][] {v(0, -0.35, 0), v(0, -0.47, 0.01), v(0, -0.57, 0.05), v(0, -0.63, 0.13),
                    v(sway, -0.62, 0.22), v(sway * 2, -0.57, 0.27)}, 0.172f, 0.012f, deep, false);
                m.lathe(new float[][] {{0.307f, -0.035f}, {0.28f, -0.12f}}, DARK);
                m.hoop(-0.04f, 0.307f, 0.307f, 0.009f, GOLD, false);
                m.hoop(-0.118f, 0.282f, 0.282f, 0.009f, GOLD, false);
                m.star(0, -0.08f, -0.31f, 0.065f, 0xFFFFE27A);
                m.star(-0.11f, -0.22f, -0.245f, 0.032f, 0xFFFFF3B8);
                m.star(0.09f, -0.31f, -0.2f, 0.025f, 0xFFFFF3B8);
                m.glow(sway * 2, -0.555f, 0.285f, 0.035f, 0xFFFFE27A);
                for (int i = 0; i < 3; i++) {
                    double a = time * 1.3 + i * 2.1;
                    m.glow((float) Math.cos(a) * 0.4f, -0.3f - 0.1f * (float) Math.sin(time * 2 + i),
                        (float) Math.sin(a) * 0.4f, 0.014f, 0xFFFFF3B8);
                }
            }
            case 1 -> { // цилиндр с атласной лентой
                m.lathe(0, 0, new float[][] {{0.44f, -0.005f}, {0.43f, -0.02f}, {0.34f, -0.015f}, {0.25f, -0.02f}},
                    DARK, 1, 1, (a, i) -> i < 2 ? -(float) Math.pow(Math.cos(a), 4) * 0.04f : 0);
                m.lathe(new float[][] {{0.248f, -0.015f}, {0.238f, -0.12f}, {0.245f, -0.28f}, {0.27f, -0.40f},
                    {0.262f, -0.418f}, {0.22f, -0.422f}, {0.001f, -0.426f}}, DARK);
                m.lathe(new float[][] {{0.254f, -0.03f}, {0.245f, -0.12f}}, color);
                m.hoop(-0.03f, 0.255f, 0.255f, 0.007f, lightColor, false);
                m.hoop(-0.12f, 0.246f, 0.246f, 0.007f, lightColor, false);
                m.ball(0.1f, -0.075f, -0.232f, 0.045f, 0.045f, 0.02f, GOLD);
                m.glow(0.1f, -0.075f, -0.253f, 0.017f, lightColor);
            }
            case 2 -> { // ковбойская: загнутые бока, вмятина, ремешок со звездой
                int leather = 0xFF8B5A33, dim = 0xFF5E3A20;
                Mesh.Warp bend = (a, i) -> i < 3 ? -(float) Math.pow(Math.abs(Math.cos(a)), 3) * 0.13f * (3 - i) / 3f
                    + (float) Math.pow(Math.sin(a), 2) * 0.02f * (3 - i) / 3f : 0;
                m.lathe(0, 0, new float[][] {{0.54f, 0.005f}, {0.49f, 0f}, {0.38f, -0.005f}, {0.27f, -0.015f}},
                    leather, 1, 1.05f, bend);
                float[][] edge = arc(64, k -> v(Math.cos(k * Math.PI * 2) * 0.54,
                    0.005 + bend.dy(k * Math.PI * 2, 0), Math.sin(k * Math.PI * 2) * 0.567));
                m.tube(edge, 0.011f, 0.011f, dim, false);
                m.lathe(0, 0, new float[][] {{0.272f, -0.01f}, {0.255f, -0.14f}, {0.225f, -0.25f}, {0.17f, -0.29f},
                    {0.09f, -0.27f}, {0.001f, -0.255f}}, leather, 1, 1.05f,
                    (a, i) -> i >= 3 ? -(float) Math.pow(Math.cos(a), 2) * 0.02f : 0);
                m.lathe(0, 0, new float[][] {{0.278f, -0.025f}, {0.27f, -0.085f}}, color, 1, 1.05f, null);
                m.star(0, -0.065f, -0.298f, 0.052f, 0xFFFFD866);
            }
            case 3 -> { // коническая соломенная: рёбра и кисточка
                int straw = 0xFFD9B873;
                m.lathe(new float[][] {{0.64f, 0.08f}, {0.52f, 0.0f}, {0.36f, -0.09f}, {0.18f, -0.19f}, {0.001f, -0.27f}}, straw);
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    m.tube(arc(5, k -> {
                        double r = 0.642 * (1 - k);
                        double y = 0.075 - 0.35 * Math.pow(k, 0.9);
                        return v(Math.cos(a) * r, y, Math.sin(a) * r);
                    }), 0.006f, 0.003f, 0xFFB49352, false);
                }
                m.hoop(0.08f, 0.642f, 0.642f, 0.014f, color, false);
                m.hoop(-0.09f, 0.364f, 0.364f, 0.012f, color, false);
                m.ball(0, -0.28f, 0, 0.045f, 0.035f, 0.045f, color);
                float s = (float) Math.sin(time * 2.5) * 0.03f;
                m.tube(new float[][] {v(0.03, -0.27, 0), v(0.2, -0.18, 0), v(0.4, -0.02, s), v(0.5, 0.14, s * 2)},
                    0.008f, 0.008f, deep, false);
                m.horn(v(0.5, 0.13, s * 2), v(0.51, 0.27, s * 2.5), 0.035f, color);
            }
            case 4 -> { // корона: зубцы, камни, бархат
                m.lathe(new float[][] {{0.27f, 0.015f}, {0.285f, -0.09f}}, GOLD);
                m.hoop(0.015f, 0.272f, 0.272f, 0.018f, 0xFFFFD873, false);
                m.hoop(-0.09f, 0.286f, 0.286f, 0.012f, 0xFFFFD873, false);
                m.lathe(new float[][] {{0.255f, -0.07f}, {0.21f, -0.13f}, {0.11f, -0.17f}, {0.001f, -0.185f}}, deep);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 - Math.PI / 2;
                    float tall = i % 2 == 0 ? 0.28f : 0.21f;
                    float x = (float) Math.cos(a), z = (float) Math.sin(a);
                    m.horn(v(x * 0.282, -0.08, z * 0.282), v(x * 0.32, -tall, z * 0.32), 0.05f, GOLD);
                    m.ball(x * 0.32f, -tall - 0.01f, z * 0.32f, 0.024f, 0.024f, 0.024f, WHITE);
                    m.glow(x * 0.29f, -0.038f, z * 0.29f, i % 2 == 0 ? 0.034f : 0.022f,
                        i % 2 == 0 ? lightColor : 0xFFFFFFFF);
                }
                double spark = time * 1.7;
                m.star((float) Math.cos(spark) * 0.4f, -0.2f, (float) Math.sin(spark) * 0.4f, 0.025f, 0xFFFFF3B8);
            }
            case 5 -> { // наушники с пульсирующей подсветкой
                m.tube(arc(32, k -> v(Math.cos(Math.PI * k) * 0.315, 0.25 - Math.sin(Math.PI * k) * 0.30, 0)),
                    0.034f, 0.034f, DARK, false);
                m.tube(arc(16, k -> v(Math.cos(Math.PI * (0.22 + k * 0.56)) * 0.298,
                    0.25 - Math.sin(Math.PI * (0.22 + k * 0.56)) * 0.272, 0)), 0.028f, 0.028f, 0xFF33333D, false);
                float pulse = 1f + (float) Math.sin(time * 5) * 0.08f;
                for (int side = -1; side <= 1; side += 2) {
                    int s = side;
                    m.ball(s * 0.30f, 0.28f, 0, 0.05f, 0.13f, 0.12f, 0xFF33333D);
                    m.ball(s * 0.35f, 0.28f, 0, 0.065f, 0.15f, 0.135f, DARK);
                    m.tube(arc(32, k -> v(s * 0.405, 0.28 + Math.sin(k * Math.PI * 2) * 0.095 * pulse,
                        Math.cos(k * Math.PI * 2) * 0.085 * pulse)), 0.012f, 0.012f, color, true);
                    m.glow(s * 0.41f, 0.28f, 0, 0.025f, color);
                }
            }
            default -> { // квадратные ушки на квадратном ободке по форме головы
                int band = 0xFF17171D;
                m.box(-0.322f, -0.042f, -0.034f, 0.322f, 0.002f, 0.034f, band);
                for (int side = -1; side <= 1; side += 2) {
                    box(m, side, 0.286f, 0.002f, -0.034f, 0.322f, 0.27f, 0.034f, band);
                    float t = side > 0 && Math.sin(time * 0.9) > 0.96 ? (float) Math.sin(time * 40) * 0.012f : 0;
                    // три ступеньки: внешний край ровный, внутренний поднимается лесенкой
                    box(m, side, 0.09f + t, -0.105f, -0.045f, 0.30f + t, -0.04f, 0.045f, DARK);
                    box(m, side, 0.14f + t, -0.165f, -0.045f, 0.30f + t, -0.105f, 0.045f, DARK);
                    box(m, side, 0.205f + t, -0.225f, -0.045f, 0.30f + t, -0.165f, 0.045f, DARK);
                    // внутренняя часть уха чуть выступает вперёд
                    box(m, side, 0.135f + t, -0.105f, -0.056f, 0.265f + t, -0.052f, -0.045f, color);
                    box(m, side, 0.18f + t, -0.155f, -0.056f, 0.265f + t, -0.105f, -0.045f, color);
                    box(m, side, 0.232f + t, -0.19f, -0.056f, 0.265f + t, -0.155f, -0.045f, color);
                }
            }
        }
    }

    /** Брусок, отражённый на нужную сторону головы. */
    private static void box(Mesh m, int side, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        m.box(Math.min(side * x0, side * x1), y0, z0, Math.max(side * x0, side * x1), y1, z1, color);
    }

    private static void eye(Mesh m, float x, float y, float z, float r, int iris, float open) {
        m.ball(x, y, z, r, r * 1.2f * open, r * 0.55f, BLACK);
        if (open < 0.5f) return;
        m.glow(x, y + r * 0.35f, z - r * 0.35f, r * 0.45f, iris);
        m.ball(x, y + r * 0.1f, z - r * 0.55f, r * 0.45f, r * 0.55f, r * 0.2f, BLACK);
        m.glow(x - r * 0.3f, y - r * 0.45f, z - r * 0.65f, r * 0.27f, 0xFFFFFFFF);
    }

    private static void fox(Mesh m, double time, float open) {
        int orange = 0xFFE0722C, cream = 0xFFF7EBDD, dark = 0xFF3A2418;
        float breath = 1f + (float) Math.sin(time * 2.6) * 0.025f;
        m.fur(true);
        m.ball(0, 0.12f, 0.07f, 0.1f * breath, 0.095f * breath, 0.15f, (x, y, z) -> y > 0.35 ? cream : orange, false);
        m.ball(0, 0.13f, -0.03f, 0.075f, 0.08f, 0.07f, cream);
        m.ball(0, -0.025f, -0.08f, 0.125f, 0.11f, 0.105f,
            (x, y, z) -> y > 0.15 && z < 0 ? cream : orange, false);
        m.tube(new float[][] {v(0, 0.0, -0.15), v(0, 0.015, -0.2), v(0, 0.018, -0.245)}, 0.058f, 0.022f, orange, false);
        m.ball(0, 0.04f, -0.17f, 0.052f, 0.03f, 0.065f, cream);
        for (int side = -1; side <= 1; side += 2) {
            float twitch = side > 0 && Math.sin(time * 1.1) > 0.95 ? (float) Math.sin(time * 35) * 0.012f : 0;
            m.horn(v(side * 0.072, -0.09, -0.07), v(side * 0.14 + twitch, -0.25, -0.06), 0.057f, orange);
            m.horn(v(side * 0.112, -0.18, -0.066), v(side * 0.142 + twitch, -0.252, -0.06), 0.025f, dark);
            float step = (float) Math.sin(time * 2.4 + side) * 0.012f;
            m.tube(new float[][] {v(side * 0.06, 0.15, -0.015), v(side * 0.065, 0.235 + step, -0.035)}, 0.032f, 0.025f, dark, false);
            m.tube(new float[][] {v(side * 0.065, 0.15, 0.16), v(side * 0.07, 0.235 - step, 0.15)}, 0.036f, 0.026f, dark, false);
        }
        float[][] tail = arc(22, k -> v(Math.sin(time * 2.1 + k * 2.4) * 0.09 * k,
            0.11 - Math.sin(k * 2.6) * 0.13, 0.19 + k * 0.28));
        // пушистый хвост: толще в середине, белый кончик
        for (int i = 0; i < tail.length; i++) {
            float k = (float) i / (tail.length - 1);
            float r = 0.025f + (float) Math.sin(Math.min(1, k * 1.08) * Math.PI) * 0.058f;
            m.ball(tail[i][0], tail[i][1], tail[i][2], r, r, r, k > 0.78f ? cream : orange);
        }
        m.fur(false);
        m.ball(0, 0.012f, -0.25f, 0.022f, 0.018f, 0.018f, BLACK);
        for (int side = -1; side <= 1; side += 2) {
            eye(m, side * 0.052f, -0.04f, -0.172f, 0.024f, 0xFFFFB234, open);
            for (int w = -1; w <= 1; w++)
                m.tube(new float[][] {v(side * 0.03, 0.025 + w * 0.008, -0.225),
                    v(side * 0.15, 0.025 + w * 0.025, -0.2)}, 0.0022f, 0.0012f, dark, false);
        }
    }

    /** Верити: пушистый облачный зайчонок. Прыгает, шевелит ушами, моргает, вокруг искры. */
    private static void verity(Mesh m, int color, double time, float open) {
        int cream = 0xFFFDF3EA, lilac = 0xFFC9B4FF;
        float hop = -Math.abs((float) Math.sin(time * 2.3)) * 0.05f;
        float squash = 1f + (float) Math.sin(time * 4.6 + 1.2) * 0.04f;
        m.fur(true);
        m.ball(0, 0.12f + hop, 0.07f, 0.105f / squash, 0.1f * squash, 0.14f, cream);
        m.ball(0, 0.15f + hop, 0.02f, 0.07f, 0.065f, 0.09f, WHITE);
        m.ball(0, -0.02f + hop, -0.08f, 0.14f, 0.125f, 0.12f, cream);
        for (int side = -1; side <= 1; side += 2) {
            float wig = (float) Math.sin(time * 3.1 + side * 1.3) * 0.025f;
            float flop = Math.max(0f, (float) Math.sin(time * 0.9 + side)) * 0.07f;
            float[] base = v(side * 0.06, -0.1 + hop, -0.06);
            float[] tip = v(side * (0.1 + flop) + wig, -0.37 + hop + flop * 0.8, -0.04 - flop * 0.4);
            m.tube(new float[][] {base, v(side * 0.085 + wig * 0.5, -0.24 + hop, -0.055), tip}, 0.048f, 0.03f, cream, false);
            m.tube(new float[][] {v(side * 0.062, -0.13 + hop, -0.095), v(side * 0.085 + wig * 0.5, -0.24 + hop, -0.09),
                v(side * (0.1 + flop) + wig, -0.34 + hop + flop * 0.7, -0.075 - flop * 0.4)}, 0.026f, 0.015f, PINK, false);
            m.ball(side * 0.075f, 0.235f - hop * 0.5f, 0.02f, 0.034f, 0.04f, 0.05f, WHITE);
            m.ball(side * 0.075f, 0.235f + hop * 0.5f, 0.16f, 0.034f, 0.04f, 0.05f, WHITE);
        }
        m.fur(false);
        for (int side = -1; side <= 1; side += 2) {
            eye(m, side * 0.06f, -0.025f + hop, -0.188f, 0.036f, 0xFFB48CFF, open);
            m.ball(side * 0.1f, 0.03f + hop, -0.168f, 0.026f, 0.014f, 0.012f, PINK);
        }
        m.ball(0, 0.012f + hop, -0.205f, 0.017f, 0.013f, 0.012f, PINK);
        m.hoop(0.075f + hop, 0.085f, 0.085f, 0.013f, color, false);
        m.ball(0, 0.095f + hop, -0.09f, 0.022f, 0.022f, 0.022f, GOLD);
        m.fur(true);
        m.ball(0, 0.115f + hop, 0.235f, 0.055f, 0.055f, 0.055f, WHITE);
        m.fur(false);
        for (int i = 0; i < 4; i++) {
            double a = time * 1.7 + i * Math.PI / 2;
            float r = 0.2f + (float) Math.sin(time * 2 + i) * 0.02f;
            m.star((float) Math.cos(a) * r, -0.12f + (float) Math.sin(time * 2.4 + i * 1.7) * 0.07f + hop,
                (float) Math.sin(a) * r, 0.016f, i % 2 == 0 ? lilac : GOLD);
        }
    }

    static void pet(Mesh m, int mode, int color, double time) {
        float flap = (float) Math.sin(time * 9);
        float open = time % 3.7 < 0.13 ? 0.12f : 1f; // моргание
        int belly = Mesh.shade(color, 1.35f), deep = Mesh.shade(color, 0.6f);
        switch (mode) {
            case 5 -> fox(m, time, open);
            case 6 -> verity(m, color, time, open);
            case 0 -> { // котик
                float breath = 1f + (float) Math.sin(time * 2.8) * 0.025f;
                m.fur(true);
                m.ball(0, 0.13f, 0.07f, 0.105f * breath, 0.095f * breath, 0.145f,
                    (x, y, z) -> y < -0.1 && Math.sin(z * 13 + Math.abs(x) * 2) > 0.45 ? deep : color, false);
                m.ball(0, 0.16f, 0.03f, 0.075f, 0.07f, 0.1f, belly);
                m.ball(0, -0.02f, -0.07f, 0.145f, 0.12f, 0.12f,
                    (x, y, z) -> y < -0.45 && Math.abs(Math.sin(x * 11)) > 0.75 ? deep : color, false);
                for (int side = -1; side <= 1; side += 2) {
                    m.horn(v(side * 0.08, -0.095, -0.07), v(side * 0.128, -0.215, -0.065), 0.058f, color);
                    m.horn(v(side * 0.082, -0.11, -0.108), v(side * 0.118, -0.19, -0.095), 0.03f, PINK);
                    m.fur(false);
                    eye(m, side * 0.058f, -0.032f, -0.175f, 0.031f, 0xFF8CF08C, open);
                    m.ball(side * 0.095f, 0.025f, -0.157f, 0.024f, 0.013f, 0.012f, PINK);
                    m.ball(side * 0.022f, 0.028f, -0.184f, 0.03f, 0.022f, 0.018f, WHITE);
                    m.fur(false);
                    for (int w = -1; w <= 1; w++)
                        m.tube(new float[][] {v(side * 0.05, 0.025 + w * 0.01, -0.19),
                            v(side * 0.2, 0.02 + w * 0.032, -0.175)}, 0.0028f, 0.0018f, WHITE, false);
                    m.fur(true);
                    float step = (float) Math.sin(time * 2.4 + side) * 0.012f;
                    m.ball(side * 0.062f, 0.215f + step, -0.02f, 0.034f, 0.045f, 0.045f, WHITE);
                    m.ball(side * 0.065f, 0.215f - step, 0.16f, 0.036f, 0.045f, 0.048f, WHITE);
                }
                m.fur(false);
                m.ball(0, 0.008f, -0.198f, 0.017f, 0.012f, 0.012f, PINK);
                m.hoop(0.078f, 0.083f, 0.083f, 0.014f, 0xFFD83A4E, false);
                m.ball(0, 0.098f, -0.092f, 0.025f, 0.025f, 0.025f, GOLD);
                float s = (float) Math.sin(time * 2.6);
                float[][] tail = arc(18, k -> v(Math.sin(k * 2.6 + time * 2.6) * 0.05 * k,
                    0.12 - Math.sin(k * 2.2) * 0.19, 0.19 + Math.sin(k * 3.1) * 0.1 + s * 0.01 * k));
                m.fur(true);
                m.tube(tail, 0.032f, 0.024f, color, false);
                float[] end = tail[tail.length - 1];
                m.ball(end[0], end[1], end[2], 0.028f, 0.028f, 0.028f, WHITE);
            }
            case 1 -> { // дракончик
                m.ball(0, 0.1f, 0.04f, 0.1f, 0.105f, 0.14f, color);
                m.ball(0, 0.125f, -0.015f, 0.073f, 0.075f, 0.1f, belly);
                m.tube(new float[][] {v(0, 0.07, -0.03), v(0, 0.02, -0.08), v(0, -0.04, -0.1)}, 0.065f, 0.055f, color, false);
                m.ball(0, -0.055f, -0.11f, 0.1f, 0.085f, 0.095f, color);
                m.ball(0, -0.028f, -0.2f, 0.062f, 0.044f, 0.062f, color);
                m.ball(0, -0.008f, -0.2f, 0.052f, 0.028f, 0.052f, belly);
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.022f, -0.045f, -0.258f, 0.01f, 0.008f, 0.008f, BLACK);
                    eye(m, side * 0.056f, -0.085f, -0.188f, 0.027f, 0xFFFFD04A, open);
                    m.horn(v(side * 0.05, -0.12, -0.08), v(side * 0.1, -0.21, 0.02), 0.027f, 0xFFF1E3C0);
                    m.horn(v(side * 0.09, -0.06, -0.08), v(side * 0.18, -0.08, -0.03), 0.022f, deep);
                    m.ball(side * 0.07f, 0.19f, -0.03f, 0.032f, 0.04f, 0.036f, color);
                    m.ball(side * 0.075f, 0.185f, 0.12f, 0.042f, 0.045f, 0.05f, color);
                    // крыло: три «пальца» и перепонка между ними
                    float lift = flap * 0.11f;
                    float[] root = v(side * 0.075, 0.04, 0.04), elbow = v(side * 0.23, -0.09 + lift * 0.6, 0.05);
                    float[][] tips = {v(side * 0.43, -0.15 + lift * 1.7, 0.05), v(side * 0.39, 0.01 + lift * 1.35, 0.11),
                        v(side * 0.27, 0.09 + lift * 0.8, 0.13), v(side * 0.08, 0.12, 0.1)};
                    m.tube(new float[][] {root, elbow, tips[0]}, 0.02f, 0.006f, color, false);
                    for (int i = 1; i < 3; i++) m.tube(new float[][] {elbow, tips[i]}, 0.011f, 0.004f, color, false);
                    for (int i = 0; i < 3; i++) m.face(elbow, tips[i], tips[i + 1], i == 2 ? root : elbow, deep, false);
                }
                float[][] tail = arc(18, k -> v(Math.sin(k * 3 + time * 3) * 0.06 * k,
                    0.13 + Math.sin(k * 3.4) * 0.07, 0.15 + k * 0.32));
                m.tube(tail, 0.062f, 0.009f, color, false);
                float[] end = tail[tail.length - 1];
                m.horn(end, v(end[0], end[1] - 0.02, end[2] + 0.1), 0.04f, 0xFFF1E3C0);
                for (int i = 0; i < 4; i++)
                    m.horn(v(0, 0.01 + i * 0.012, 0.01 + i * 0.045), v(0, -0.06 + i * 0.02, 0.04 + i * 0.05), 0.02f, 0xFFF1E3C0);
            }
            case 2 -> { // призрак с волнистым краем и нимбом
                m.lathe(0, 0, new float[][] {{0.155f, 0.21f}, {0.143f, 0.11f}, {0.14f, 0.0f}, {0.125f, -0.075f},
                    {0.085f, -0.125f}, {0.001f, -0.145f}}, WHITE, 1, 1,
                    (a, i) -> i == 0 ? (float) Math.sin(a * 7 + time * 5) * 0.032f : 0);
                for (int side = -1; side <= 1; side += 2) {
                    eye(m, side * 0.05f, -0.02f, -0.132f, 0.03f, 0xFF7AD7FF, open);
                    m.ball(side * 0.09f, 0.035f, -0.108f, 0.024f, 0.013f, 0.012f, PINK);
                    m.tube(new float[][] {v(side * 0.12, 0.06, -0.01), v(side * 0.18, 0.075 + flap * 0.02, -0.03),
                        v(side * 0.215, 0.05 + flap * 0.035, -0.05)}, 0.038f, 0.022f, WHITE, false);
                    m.ball(side * 0.215f, 0.05f + flap * 0.035f, -0.05f, 0.023f, 0.023f, 0.023f, WHITE);
                }
                m.ball(0, 0.05f, -0.138f, 0.022f, 0.028f, 0.01f, BLACK);
                m.hoop(-0.21f + (float) Math.sin(time * 3) * 0.012f, 0.085f, 0.085f, 0.012f, color, true);
            }
            case 3 -> { // пчёлка
                int yellow = 0xFFFFCB33;
                m.ball(0, 0.04f, 0.09f, 0.108f, 0.102f, 0.135f,
                    (x, y, z) -> (z > -0.45 && z < -0.1) || (z > 0.25 && z < 0.6) ? BLACK : yellow, false);
                m.ball(0, 0.005f, -0.085f, 0.108f, 0.098f, 0.095f, yellow);
                m.horn(v(0, 0.05, 0.215), v(0, 0.065, 0.285), 0.022f, BLACK);
                for (int side = -1; side <= 1; side += 2) {
                    eye(m, side * 0.045f, -0.005f, -0.17f, 0.029f, 0xFFB98A3A, open);
                    m.ball(side * 0.08f, 0.035f, -0.145f, 0.02f, 0.012f, 0.01f, PINK);
                    m.tube(new float[][] {v(side * 0.035, -0.07, -0.12), v(side * 0.06, -0.14, -0.14),
                        v(side * 0.09, -0.165, -0.15)}, 0.008f, 0.006f, BLACK, false);
                    m.ball(side * 0.092f, -0.167f, -0.151f, 0.019f, 0.019f, 0.019f, BLACK);
                    float beat = (float) Math.sin(time * 28) * 0.055f;
                    m.ball(side * 0.135f, -0.085f + beat, 0.04f, 0.1f, 0.012f, 0.058f, 0xFFE6F4FF);
                    m.ball(side * 0.11f, -0.05f + beat * 0.6f, 0.115f, 0.07f, 0.01f, 0.042f, 0xFFD3EAFF);
                    for (int leg = 0; leg < 3; leg++)
                        m.tube(new float[][] {v(side * 0.06, 0.09, -0.04 + leg * 0.075),
                            v(side * 0.09, 0.165, -0.05 + leg * 0.085)}, 0.009f, 0.007f, BLACK, false);
                }
            }
            default -> { // дрон: корпус, экран с глазами, кольца и антенна
                int metal = 0xFFC9CCD8, joint = 0xFF3A3D48;
                m.ball(0, 0.02f, 0, 0.14f, 0.12f, 0.125f, metal);
                m.ball(0, 0.012f, -0.062f, 0.108f, 0.078f, 0.075f, BLACK);
                float look = (float) Math.sin(time * 0.8) * 0.018f;
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.042f + look, 0.005f, -0.138f, 0.02f, 0.03f * open, 0.008f, (x, y, z) -> color, true);
                    m.ball(side * 0.14f, 0.025f, 0, 0.03f, 0.045f, 0.045f, joint);
                    float hover = flap * 0.012f * side;
                    m.ball(side * 0.215f, 0.035f + hover, 0, 0.042f, 0.062f, 0.062f, metal);
                    m.glow(side * 0.258f, 0.035f + hover, 0, 0.022f, color);
                }
                m.hoop(0.155f, 0.075f, 0.075f, 0.014f, color, true);
                m.hoop(0.195f + flap * 0.008f, 0.045f, 0.045f, 0.009f, color, true);
                m.tube(new float[][] {v(0, -0.095, 0), v(0, -0.185, 0)}, 0.008f, 0.006f, joint, false);
                m.glow(0, -0.2f, 0, 0.024f + (float) Math.sin(time * 4) * 0.006f, color);
                double a = time * 3.2;
                m.glow((float) Math.cos(a) * 0.2f, -0.05f, (float) Math.sin(a) * 0.2f, 0.016f, color);
            }
        }
    }
}
