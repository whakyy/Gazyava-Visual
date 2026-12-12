package ru.gazyava.visuals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Очко: 36 карт, В=2, Д=3, К=4, Т=11. Сначала добирает игрок 1, потом игрок 0. */
final class Score21 extends Duel.Game {
    private final List<Integer> deck = new ArrayList<>();
    final List<List<Integer>> hands = List.of(new ArrayList<>(), new ArrayList<>());
    private int turn = 1; // 2 — партия окончена

    Score21(long seed) {
        for (int i = 0; i < 36; i++) deck.add(i);
        Collections.shuffle(deck, new Random(seed));
        for (int i = 0; i < 4; i++) hands.get(i % 2).add(deck.remove(0));
        skip();
    }

    int points(int p) {
        int s = 0;
        for (int c : hands.get(p)) s += new int[] {6, 7, 8, 9, 10, 2, 3, 4, 11}[c % 9];
        if (hands.get(p).size() == 2 && s == 22) return 21; // два туза
        return s;
    }

    private void skip() {
        while (turn < 2 && points(turn) >= 21) turn = turn == 1 ? 0 : 2;
    }

    @Override
    int turn() { return turn; }

    @Override
    boolean move(int p, String m) {
        if (p != turn) return false;
        if (m.equals("h")) hands.get(p).add(deck.remove(0));
        else if (m.equals("s")) turn = turn == 1 ? 0 : 2;
        else return false;
        skip();
        return true;
    }

    @Override
    String result(int me) {
        if (turn < 2) return null;
        int a = points(me), b = points(1 - me), x = a > 21 ? 0 : a, y = b > 21 ? 0 : b;
        return (x == y ? "Ничья" : x > y ? "Победа!" : "Проигрыш") + " " + a + " : " + b;
    }

    @Override
    String bot() { return points(turn) < 16 ? "h" : "s"; }
}
