package ru.gazyava.visuals;

/**
 * Физика ткани (интегрирование Верле). Пространство модели в блоках: +y вниз, +z за спиной.
 * Верхний ряд закреплён, остальное двигают гравитация и поток воздуха.
 */
final class Cloth {
    private static final float STEP = 1f / 90f, GRAVITY = 9.8f;
    private final int rows, cols;
    private final float[][][] pos, old;
    private float length, topHalf, bottomHalf, ax, ay, az;
    private long last;
    private float pending;

    Cloth(int rows, int cols) {
        this.rows = rows;
        this.cols = cols;
        pos = new float[rows + 1][cols + 1][3];
        old = new float[rows + 1][cols + 1][3];
    }

    private float restX(int i) {
        return 2 * (topHalf + (bottomHalf - topHalf) * i / rows) / cols;
    }

    private void reset() {
        for (int i = 0; i <= rows; i++) {
            for (int j = 0; j <= cols; j++) {
                float half = topHalf + (bottomHalf - topHalf) * i / rows;
                pos[i][j][0] = ax - half + 2 * half * j / cols;
                pos[i][j][1] = ay + length * i / rows;
                pos[i][j][2] = az + 0.02f * i / rows;
                System.arraycopy(pos[i][j], 0, old[i][j], 0, 3);
            }
        }
    }

    /** air — скорость воздуха относительно игрока (блоки/с); wall — не даёт войти в спину. */
    void update(float anchorX, float anchorY, float anchorZ, float newLength, float top, float bottom,
                float[] air, float turbulence, float wall) {
        boolean changed = newLength != length || top != topHalf || anchorX != ax || anchorY != ay || anchorZ != az
            || bottom != bottomHalf;
        length = newLength;
        topHalf = top;
        bottomHalf = bottom;
        ax = anchorX;
        ay = anchorY;
        az = anchorZ;
        long now = System.nanoTime();
        float elapsed = (now - last) / 1e9f;
        last = now;
        if (changed || elapsed > 0.5f) {
            reset();
            elapsed = 0;
        }
        pending = Math.min(pending + elapsed, STEP * 8);
        while (pending >= STEP) {
            pending -= STEP;
            step(air, turbulence, wall, (now / 1_000_000L % 1_000_000L) / 1000.0 - pending);
        }
    }

    private void step(float[] air, float turbulence, float wall, double time) {
        for (int i = 1; i <= rows; i++) {
            for (int j = 0; j <= cols; j++) {
                float[] p = pos[i][j], q = old[i][j];
                float[] n = normal(i, j);
                float[] rel = new float[3];
                for (int k = 0; k < 3; k++) rel[k] = air[k] - (p[k] - q[k]) / STEP;
                // бегущие по ткани волны порывов
                rel[2] += (float) (Math.sin(time * 9 - i * 0.75 + j * 0.55) + 0.6 * Math.sin(time * 14.3 - i * 1.2 - j * 0.8))
                    * turbulence;
                rel[0] += (float) Math.sin(time * 5.1 - i * 0.5) * turbulence * 0.35f;
                float push = rel[0] * n[0] + rel[1] * n[1] + rel[2] * n[2];
                for (int k = 0; k < 3; k++) {
                    float force = n[k] * push * 4.2f + rel[k] * 0.55f + (k == 1 ? GRAVITY : 0);
                    float velocity = (p[k] - q[k]) * 0.992f;
                    q[k] = p[k];
                    p[k] += Math.max(-0.08f, Math.min(0.08f, velocity + force * STEP * STEP));
                }
            }
        }
        float down = length / rows;
        for (int pass = 0; pass < 14; pass++) {
            for (int i = 0; i <= rows; i++) {
                for (int j = 0; j <= cols; j++) {
                    if (j < cols) link(i, j, i, j + 1, restX(i), 1f);
                    if (i < rows) link(i, j, i + 1, j, down, 1f);
                    if (i < rows && j < cols) {
                        float diagonal = (float) Math.hypot(restX(i), down);
                        link(i, j, i + 1, j + 1, diagonal, 0.35f);
                        link(i, j + 1, i + 1, j, diagonal, 0.35f);
                    }
                    if (i < rows - 1) link(i, j, i + 2, j, down * 2, 0.12f); // жёсткость на изгиб
                }
            }
            for (int i = 1; i <= rows; i++)
                for (float[] p : pos[i])
                    if (p[2] < wall && p[1] < 1.6f && Math.abs(p[0]) < 0.5f) p[2] = wall;
        }
    }

    private void link(int i, int j, int k, int l, float rest, float stiffness) {
        float[] a = pos[i][j], b = pos[k][l];
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1e-6f) return;
        float wa = i == 0 ? 0 : 1, wb = k == 0 ? 0 : 1;
        if (wa + wb == 0) return;
        float c = (d - rest) / d * stiffness / (wa + wb);
        a[0] += dx * c * wa;
        a[1] += dy * c * wa;
        a[2] += dz * c * wa;
        b[0] -= dx * c * wb;
        b[1] -= dy * c * wb;
        b[2] -= dz * c * wb;
    }

    private float[] normal(int i, int j) {
        float[] l = pos[i][Math.max(0, j - 1)], r = pos[i][Math.min(cols, j + 1)];
        float[] t = pos[Math.max(0, i - 1)][j], b = pos[Math.min(rows, i + 1)][j];
        float ux = r[0] - l[0], uy = r[1] - l[1], uz = r[2] - l[2];
        float vx = b[0] - t[0], vy = b[1] - t[1], vz = b[2] - t[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        return len < 1e-8f ? new float[] {0, 0, 1} : new float[] {nx / len, ny / len, nz / len};
    }

    /** Копия сетки и нормалей: отрисовка может случиться позже физики. u развёрнут, чтобы лого не было зеркальным. */
    java.util.function.Consumer<Mesh> snapshot(int color) {
        float[][][] points = new float[rows + 1][cols + 1][], normals = new float[rows + 1][cols + 1][];
        for (int i = 0; i <= rows; i++) {
            for (int j = 0; j <= cols; j++) {
                points[i][j] = pos[i][j].clone();
                normals[i][j] = normal(i, j);
            }
        }
        return mesh -> {
            for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                    int[][] corner = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                    for (int[] c : corner) {
                        float[] n = normals[c[0]][c[1]];
                        mesh.vertex(points[c[0]][c[1]], 1f - (float) c[1] / cols, (float) c[0] / rows,
                            color, n[0], n[1], n[2]);
                    }
                }
            }
        };
    }
}
