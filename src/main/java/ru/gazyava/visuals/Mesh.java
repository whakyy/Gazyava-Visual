package ru.gazyava.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Гладкие объёмные фигуры. Координаты модели: +y вниз, лицо смотрит в -z. */
final class Mesh {
    /** Изгиб поверхности вращения: добавка к y по углу и номеру точки профиля. */
    interface Warp { float dy(double angle, int index); }
    interface Paint { int color(double x, double y, double z); }

    private static final int FULL_BRIGHT = 0xF000F0;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private float inflate; // > 0 — это слой меха
    private boolean furry;

    Mesh shell(float distance) {
        inflate = distance;
        return this;
    }

    /** Следующие фигуры покрыты (или нет) мехом. */
    void fur(boolean on) {
        furry = on;
    }

    Mesh(PoseStack.Pose pose, VertexConsumer out, int light) {
        this.pose = pose;
        this.out = out;
        this.light = light;
    }

    static int shade(int rgb, float k) {
        int r = Math.min(255, (int) ((rgb >> 16 & 255) * k));
        int g = Math.min(255, (int) ((rgb >> 8 & 255) * k));
        int b = Math.min(255, (int) ((rgb & 255) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    void vertex(float[] p, float u, float v, int color, float nx, float ny, float nz) {
        emit(p, u, v, color, nx, ny, nz, light);
    }

    private void emit(float[] p, float u, float v, int color, float nx, float ny, float nz, int lit) {
        out.addVertex(pose, p[0], p[1], p[2]).setColor(color).setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(lit).setNormal(pose, nx, ny, nz);
    }

    private static float[] v(double x, double y, double z) {
        return new float[] {(float) x, (float) y, (float) z};
    }

    private static float[] unit(double x, double y, double z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        return len < 1e-9 ? v(0, -1, 0) : v(x / len, y / len, z / len);
    }

    /** Четыре вершины со своими нормалями — даёт плавное освещение. */
    private void patch(float[][] p, float[][] n, int[] c, boolean glow) {
        if (inflate > 0 && (!furry || glow)) return;
        float ax = 0, ay = 0, az = 0;
        for (float[] normal : n) {
            ax += Math.abs(normal[0]);
            ay += Math.abs(normal[1]);
            az += Math.abs(normal[2]);
        }
        int u = ax > ay && ax > az ? 2 : 0, w = ay >= ax && ay >= az ? 2 : 1;
        for (int i = 0; i < 4; i++) {
            // грани, смотрящие вниз (+y), чуть темнее — даёт ощущение объёма
            int color = glow ? c[i] : shade(c[i], 1f - 0.24f * Math.max(0f, n[i][1]));
            float[] point = inflate == 0 ? p[i] : new float[] {p[i][0] + n[i][0] * inflate,
                p[i][1] + n[i][1] * inflate + inflate * 0.35f, p[i][2] + n[i][2] * inflate};
            emit(point, uv(p[i][u]), uv(p[i][w]), color, n[i][0], n[i][1], n[i][2], glow ? FULL_BRIGHT : light);
        }
    }

    private static float uv(float coordinate) {
        return Math.max(0f, Math.min(1f, coordinate * 0.5f + 0.5f));
    }

    /** Брусок с чёткими гранями. */
    void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        float[] a = v(x0, y0, z0), b = v(x1, y0, z0), c = v(x1, y1, z0), d = v(x0, y1, z0);
        float[] e = v(x0, y0, z1), f = v(x1, y0, z1), g = v(x1, y1, z1), h = v(x0, y1, z1);
        side(a, b, c, d, v(0, 0, -1), color);
        side(f, e, h, g, v(0, 0, 1), color);
        side(e, a, d, h, v(-1, 0, 0), color);
        side(b, f, g, c, v(1, 0, 0), color);
        side(e, f, b, a, v(0, -1, 0), color);
        side(d, c, g, h, v(0, 1, 0), color);
    }

    private void side(float[] a, float[] b, float[] c, float[] d, float[] n, int color) {
        patch(new float[][] {a, b, c, d}, new float[][] {n, n, n, n}, new int[] {color, color, color, color}, false);
    }

    /** Плоская грань. */
    void face(float[] a, float[] b, float[] c, float[] d, int color, boolean glow) {
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float[] n = unit(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx);
        patch(new float[][] {a, b, c, d}, new float[][] {n, n, n, n}, new int[] {color, color, color, color}, glow);
    }

    /**
     * Гладкая поверхность вращения. profile — точки {радиус, y} от внешнего края к вершине.
     */
    void lathe(float cx, float cz, float[][] profile, int color, float sx, float sz, Warp warp) {
        int n = Module.LITE_FX.enabled ? 24 : 48, m = profile.length;
        float[][] normals = new float[m][];
        for (int i = 0; i < m; i++) {
            float[] a = profile[Math.max(0, i - 1)], b = profile[Math.min(m - 1, i + 1)];
            normals[i] = unit(a[1] - b[1], b[0] - a[0], 0);
        }
        for (int i = 0; i < m - 1; i++) {
            for (int j = 0; j < n; j++) {
                float[][] p = new float[4][], nn = new float[4][];
                int[][] corner = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int k = 0; k < 4; k++) {
                    int row = corner[k][0];
                    double a = Math.PI * 2 * corner[k][1] / n;
                    float dy = warp == null ? 0 : warp.dy(a, row);
                    p[k] = v(cx + Math.cos(a) * profile[row][0] * sx, profile[row][1] + dy,
                        cz + Math.sin(a) * profile[row][0] * sz);
                    nn[k] = v(Math.cos(a) * normals[row][0], normals[row][1], Math.sin(a) * normals[row][0]);
                }
                patch(p, nn, new int[] {color, color, color, color}, false);
            }
        }
    }

    void lathe(float[][] profile, int color) {
        lathe(0, 0, profile, color, 1, 1, null);
    }

    void ball(float cx, float cy, float cz, float rx, float ry, float rz, Paint paint, boolean glow) {
        boolean tiny = Math.max(rx, Math.max(ry, rz)) < 0.04f;
        boolean lite = Module.LITE_FX.enabled;
        int rows = tiny || lite ? 8 : 16, cols = tiny || lite ? 12 : 28;
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                float[][] p = new float[4][], n = new float[4][];
                int[] c = new int[4];
                int[][] corner = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int k = 0; k < 4; k++) {
                    double lat = -Math.PI / 2 + Math.PI * corner[k][0] / rows, lon = 2 * Math.PI * corner[k][1] / cols;
                    double x = Math.cos(lat) * Math.cos(lon), y = Math.sin(lat), z = Math.cos(lat) * Math.sin(lon);
                    p[k] = v(cx + x * rx, cy + y * ry, cz + z * rz);
                    n[k] = unit(x / rx, y / ry, z / rz);
                    c[k] = paint.color(x, y, z);
                }
                patch(p, n, c, glow);
            }
        }
    }

    void ball(float cx, float cy, float cz, float rx, float ry, float rz, int color) {
        ball(cx, cy, cz, rx, ry, rz, (x, y, z) -> color, false);
    }

    void glow(float cx, float cy, float cz, float r, int color) {
        ball(cx, cy, cz, r, r, r, (x, y, z) -> color, true);
    }

    /** Труба вдоль точек с переменной толщиной: хвосты, дуги, канты. */
    void tube(float[][] path, float r0, float r1, int color, boolean glow) {
        int sides = Module.LITE_FX.enabled ? 6 : 12, m = path.length;
        float[][][] rings = new float[m][sides][], normals = new float[m][sides][];
        for (int i = 0; i < m; i++) {
            float[] a = path[Math.max(0, i - 1)], b = path[Math.min(m - 1, i + 1)];
            float[] t = unit(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
            float[] ref = Math.abs(t[1]) < 0.9f ? v(0, 1, 0) : v(1, 0, 0);
            float[] s = unit(t[1] * ref[2] - t[2] * ref[1], t[2] * ref[0] - t[0] * ref[2], t[0] * ref[1] - t[1] * ref[0]);
            float[] u = v(t[1] * s[2] - t[2] * s[1], t[2] * s[0] - t[0] * s[2], t[0] * s[1] - t[1] * s[0]);
            float r = r0 + (r1 - r0) * i / Math.max(1, m - 1);
            for (int j = 0; j < sides; j++) {
                double ang = Math.PI * 2 * j / sides;
                float c = (float) Math.cos(ang), d = (float) Math.sin(ang);
                normals[i][j] = v(s[0] * c + u[0] * d, s[1] * c + u[1] * d, s[2] * c + u[2] * d);
                rings[i][j] = v(path[i][0] + normals[i][j][0] * r, path[i][1] + normals[i][j][1] * r,
                    path[i][2] + normals[i][j][2] * r);
            }
        }
        int[] c = {color, color, color, color};
        for (int i = 0; i < m - 1; i++) {
            for (int j = 0; j < sides; j++) {
                int k = (j + 1) % sides;
                patch(new float[][] {rings[i][j], rings[i][k], rings[i + 1][k], rings[i + 1][j]},
                    new float[][] {normals[i][j], normals[i][k], normals[i + 1][k], normals[i + 1][j]}, c, glow);
            }
        }
    }

    /** Горизонтальный обруч. */
    void hoop(float y, float rx, float rz, float thickness, int color, boolean glow) {
        float[][] path = new float[50][];
        for (int i = 0; i < path.length; i++) {
            double a = Math.PI * 2 * i / 48;
            path[i] = v(Math.cos(a) * rx, y, Math.sin(a) * rz);
        }
        tube(path, thickness, thickness, color, glow);
    }

    /** Пятиконечная звёздочка в плоскости xy. */
    void star(float cx, float cy, float cz, float r, int color) {
        float[] center = v(cx, cy, cz);
        float[][] p = new float[10][];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            double rr = i % 2 == 0 ? r : r * 0.45;
            p[i] = v(cx + Math.cos(a) * rr, cy + Math.sin(a) * rr, cz);
        }
        for (int i = 0; i < 10; i++) face(center, p[i], p[(i + 1) % 10], center, color, true);
    }

    /** Гладкий конический выступ с круглым сечением: уши, рога, зубцы. */
    void horn(float[] base, float[] tip, float radius, int color) {
        float[][] path = new float[6][];
        for (int i = 0; i < 6; i++) {
            float k = i / 5f;
            path[i] = v(base[0] + (tip[0] - base[0]) * k, base[1] + (tip[1] - base[1]) * k,
                base[2] + (tip[2] - base[2]) * k);
        }
        tube(path, radius, 0.003f, color, false);
    }
}
