package ru.gazyava.visuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Бег по трём путям шахты: вагонетки объезжать, барьеры перепрыгивать, под балками подкатываться. Без классов игры. */
final class Runner {
    static final int BARRIER = 0, BEAM = 1, CART = 2, GEM = 3;

    static final class Item {
        final int type, lane;
        double z;
        boolean taken;

        Item(int type, int lane, double z) {
            this.type = type;
            this.lane = lane;
            this.z = z;
        }
    }

    final List<Item> items = new ArrayList<>();
    int lane; // -1, 0, 1
    double x, y, vy, slide, distance, speed = 13;
    int gems;
    boolean dead;
    private double nextRow = 34;
    private final Random random;

    Runner(Random random) { this.random = random; }

    void left() { if (lane > -1) lane--; }
    void right() { if (lane < 1) lane++; }

    void jump() {
        if (y > 0) return;
        vy = 10;
        y = 0.001;
        slide = 0;
    }

    void slide() {
        slide = 0.7;
        if (y > 0) vy = -18;
    }

    int score() { return (int) distance + gems * 10; }

    void update(double dt) {
        for (double step; dt > 0 && !dead; dt -= step) {
            step = Math.min(dt, 1 / 90.0); // мелкими шагами, чтобы не проскочить сквозь препятствие
            step(step);
        }
    }

    private void step(double dt) {
        speed = Math.min(30, 13 + distance / 55);
        double move = speed * dt;
        distance += move;
        x += (lane - x) * Math.min(1, dt * 16);
        if (y > 0) {
            y = Math.max(0, y + vy * dt);
            vy -= 30 * dt;
        }
        slide = Math.max(0, slide - dt);
        while (nextRow - distance < 90) spawn(nextRow - distance);
        for (Item item : items) {
            item.z -= move;
            if (item.taken || Math.abs(item.z) > 0.6 || Math.abs(item.lane - x) > 0.55) continue;
            if (item.type == GEM) {
                if (y < 2) {
                    item.taken = true;
                    gems++;
                }
            } else if (item.type == CART || item.type == BARRIER && y < 0.7 || item.type == BEAM && slide <= 0) dead = true;
        }
        items.removeIf(i -> i.z < -5 || i.taken);
    }

    private void spawn(double z) {
        int free = random.nextInt(3) - 1; // на этом пути вагонетки не будет
        for (int l = -1; l <= 1; l++) {
            int roll = random.nextInt(10);
            if (l == free) {
                if (roll < 3) items.add(new Item(roll == 0 ? BEAM : BARRIER, l, z));
                else for (int i = 1; i <= 4; i++) items.add(new Item(GEM, l, z + i * 1.6));
            } else if (roll < 6) items.add(new Item(roll < 3 ? CART : roll < 5 ? BARRIER : BEAM, l, z));
        }
        nextRow += Math.max(12, speed * 0.8) + random.nextInt(6);
    }
}
