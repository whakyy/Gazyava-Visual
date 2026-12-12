package ru.gazyava.visuals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Подкидной дурак на двоих. Карта: масть*9 + достоинство (0 — шестёрка). */
final class Durak extends Duel.Game {
    final List<Integer> deck = new ArrayList<>(), table = new ArrayList<>(); // чётные — атака, нечётные — защита
    final List<List<Integer>> hands = List.of(new ArrayList<>(), new ArrayList<>());
    final int trump;
    int attacker;

    Durak(long seed) {
        for (int i = 0; i < 36; i++) deck.add(i);
        Collections.shuffle(deck, new Random(seed));
        trump = deck.get(35) / 9;
        deal(0);
    }

    private void deal(int first) {
        for (int p : new int[] {first, 1 - first})
            while (hands.get(p).size() < 6 && !deck.isEmpty()) hands.get(p).add(deck.remove(0));
    }

    private boolean defending() { return table.size() % 2 == 1; }

    @Override
    int turn() { return defending() ? 1 - attacker : attacker; }

    private boolean beats(int d, int a) { return d / 9 == a / 9 ? d > a : d / 9 == trump; }

    boolean canPlay(int c) {
        if (defending()) return beats(c, table.get(table.size() - 1));
        if (table.isEmpty()) return true;
        if (table.size() >= 12 || hands.get(1 - attacker).isEmpty()) return false;
        for (int t : table) if (t % 9 == c % 9) return true;
        return false;
    }

    @Override
    boolean move(int p, String m) {
        if (p != turn() || result(p) != null) return false;
        if (m.equals("t") && defending()) { // забрал: ходит тот же
            hands.get(p).addAll(table);
            table.clear();
            deal(attacker);
        } else if (m.equals("b") && !defending() && !table.isEmpty()) {
            table.clear();
            deal(attacker);
            attacker = 1 - attacker;
        } else if (m.startsWith("c")) {
            int c = Integer.parseInt(m.substring(1));
            if (!hands.get(p).contains(c) || !canPlay(c)) return false;
            hands.get(p).remove(Integer.valueOf(c));
            table.add(c);
        } else return false;
        return true;
    }

    @Override
    String result(int me) {
        if (!deck.isEmpty() || defending()) return null;
        boolean mine = hands.get(me).isEmpty(), foe = hands.get(1 - me).isEmpty();
        return mine && foe ? "Ничья" : mine ? "Победа! Соперник дурак" : foe ? "Ты дурак :)" : null;
    }

    @Override
    String bot() {
        int best = -1;
        for (int c : hands.get(turn()))
            if (canPlay(c) && (best < 0 || value(c) < value(best))) best = c;
        if (defending()) return best < 0 ? "t" : "c" + best;
        if (table.isEmpty()) return "c" + best;
        return best < 0 || value(best) > 6 ? "b" : "c" + best;
    }

    private int value(int c) { return c % 9 + (c / 9 == trump ? 9 : 0); }
}
