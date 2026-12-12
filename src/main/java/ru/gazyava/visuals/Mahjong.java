package ru.gazyava.visuals;

import java.util.*;

/** Маджонг-пасьянс: убирай парами одинаковые свободные кости. Без классов игры. */
final class Mahjong {
    /** Координаты в половинках кости; z — этаж. */
    static final class Tile {
        int x, y, z;
        int face;
        boolean gone;

        Tile(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    final List<Tile> tiles = new ArrayList<>(); // снизу вверх — в этом порядке и рисуются

    Mahjong(Random random) {
        layer(0, 0, 10, 5, 0);
        layer(4, 2, 6, 3, 1);
        layer(6, 4, 4, 1, 2);
        // 18 разных костей, каждой по две пары
        List<Integer> kinds = new ArrayList<>();
        for (int i = 0; i < 34; i++) kinds.add(i);
        Collections.shuffle(kinds, random);
        List<Integer> pairs = new ArrayList<>();
        for (int i = 0; i < 18; i++) {
            pairs.add(kinds.get(i));
            pairs.add(kinds.get(i));
        }
        deal(random, tiles, pairs);
    }

    private void layer(int x, int y, int cols, int rows, int z) {
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++) tiles.add(new Tile(x + c * 2, y + r * 2, z));
    }

    boolean free(Tile t) {
        boolean left = false, right = false;
        for (Tile o : tiles) {
            if (o.gone || o == t || Math.abs(o.y - t.y) >= 2) continue;
            if (o.z > t.z && Math.abs(o.x - t.x) < 2) return false;
            if (o.z == t.z && o.x == t.x - 2) left = true;
            if (o.z == t.z && o.x == t.x + 2) right = true;
        }
        return !(left && right);
    }

    /** Раскладывает пары так, чтобы партию можно было пройти: «разбирает» поле свободными парами. */
    private boolean deal(Random random, List<Tile> places, List<Integer> pairs) {
        for (int attempt = 0; attempt < 300; attempt++) {
            Collections.shuffle(pairs, random);
            places.forEach(t -> t.gone = false);
            int used = 0;
            while (used < pairs.size()) {
                List<Tile> open = new ArrayList<>();
                for (Tile t : places) if (!t.gone && free(t)) open.add(t);
                if (open.size() < 2) break;
                Collections.shuffle(open, random);
                for (int k = 0; k < 2; k++) {
                    open.get(k).face = pairs.get(used);
                    open.get(k).gone = true;
                }
                used++;
            }
            if (used == pairs.size()) {
                places.forEach(t -> t.gone = false);
                return true;
            }
        }
        // такую форму пройти нельзя (например, кость на кости) — раздаём как есть
        places.forEach(t -> t.gone = false);
        for (int i = 0; i < places.size(); i++) places.get(i).face = pairs.get(i / 2);
        return false;
    }

    void shuffle(Random random) {
        List<Tile> left = new ArrayList<>();
        List<Integer> faces = new ArrayList<>();
        for (Tile t : tiles)
            if (!t.gone) {
                left.add(t);
                faces.add(t.face);
            }
        Collections.sort(faces);
        List<Integer> pairs = new ArrayList<>();
        for (int i = 0; i < faces.size(); i += 2) pairs.add(faces.get(i));
        if (deal(random, left, pairs)) return;
        // остались кости друг на друге — выкладываем их в ряд, чтобы партия не зависала
        for (int i = 0; i < left.size(); i++) {
            Tile t = left.get(i);
            t.x = i % 10 * 2;
            t.y = 2 + i / 10 * 2;
            t.z = 0;
        }
        deal(random, left, pairs);
    }

    boolean match(Tile a, Tile b) {
        if (a == b || a.gone || b.gone || a.face != b.face || !free(a) || !free(b)) return false;
        a.gone = b.gone = true;
        return true;
    }

    /** Две свободные одинаковые кости или null. */
    Tile[] hint() {
        Map<Integer, Tile> seen = new HashMap<>();
        for (Tile t : tiles) {
            if (t.gone || !free(t)) continue;
            Tile other = seen.put(t.face, t);
            if (other != null) return new Tile[] {other, t};
        }
        return null;
    }

    int left() {
        return (int) tiles.stream().filter(t -> !t.gone).count();
    }
}
