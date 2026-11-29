package ru.gazyava.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Простые объёмные фигуры. Координаты модели: +y вниз, лицо смотрит в -z. */
final class Mesh {
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;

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

    /** Четырёхугольник; нормаль разворачивается наружу от точки inside. */
    void quad(float[] a, float[] b, float[] c, float[] d, int color, float[] inside) {
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-8f) return;
        float mx = (a[0] + b[0] + c[0] + d[0]) / 4 - inside[0];
        float my = (a[1] + b[1] + c[1] + d[1]) / 4 - inside[1];
        float mz = (a[2] + b[2] + c[2] + d[2]) / 4 - inside[2];
        if (nx * mx + ny * my + nz * mz < 0) len = -len;
        float[][] points = {a, b, c, d};
        for (float[] p : points) vertex(p, 0.5f, 0.5f, color, nx / len, ny / len, nz / len);
    }

    void vertex(float[] p, float u, float v, int color, float nx, float ny, float nz) {
        out.addVertex(pose, p[0], p[1], p[2]).setColor(color).setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static float[] v(double x, double y, double z) {
        return new float[] {(float) x, (float) y, (float) z};
    }

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        float[] in = v((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
        float[] a = v(x0, y0, z0), b = v(x1, y0, z0), c = v(x1, y1, z0), d = v(x0, y1, z0);
        float[] e = v(x0, y0, z1), f = v(x1, y0, z1), g = v(x1, y1, z1), h = v(x0, y1, z1);
        quad(a, b, c, d, color, in);
        quad(f, e, h, g, color, in);
        quad(e, a, d, h, color, in);
        quad(b, f, g, c, color, in);
        quad(e, f, b, a, color, in);
        quad(d, c, g, h, color, in);
    }

    /** Усечённый конус от высоты y0 (радиус r0) до y1 (радиус r1). */
    void frustum(float cx, float cz, float y0, float r0, float y1, float r1, int color) {
        int n = 32;
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
            float[] in = v(cx, (y0 + y1) / 2 + (Math.abs(y1 - y0) < 0.001 ? 0.01 : 0), cz);
            quad(v(cx + Math.cos(a) * r0, y0, cz + Math.sin(a) * r0), v(cx + Math.cos(b) * r0, y0, cz + Math.sin(b) * r0),
                v(cx + Math.cos(b) * r1, y1, cz + Math.sin(b) * r1), v(cx + Math.cos(a) * r1, y1, cz + Math.sin(a) * r1),
                color, in);
        }
    }

    void ball(float cx, float cy, float cz, float rx, float ry, float rz, int color) {
        int rows = 10, cols = 18;
        float[] in = v(cx, cy, cz);
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                float[][] q = new float[4][];
                int[][] corner = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int k = 0; k < 4; k++) {
                    double lat = -Math.PI / 2 + Math.PI * corner[k][0] / rows, lon = 2 * Math.PI * corner[k][1] / cols;
                    q[k] = v(cx + Math.cos(lat) * Math.cos(lon) * rx, cy + Math.sin(lat) * ry,
                        cz + Math.cos(lat) * Math.sin(lon) * rz);
                }
                quad(q[0], q[1], q[2], q[3], color, in);
            }
        }
    }

    /** Треугольный выступ: уши, рога, зубцы. */
    void spike(float x, float y, float z, float half, float tipX, float tipY, float tipZ, int color) {
        float[] tip = v(tipX, tipY, tipZ), in = v(x, (y + tipY) / 2, z);
        float[][] base = {v(x - half, y, z - half), v(x + half, y, z - half), v(x + half, y, z + half), v(x - half, y, z + half)};
        for (int i = 0; i < 4; i++) quad(base[i], base[(i + 1) % 4], tip, tip, color, in);
    }
}
