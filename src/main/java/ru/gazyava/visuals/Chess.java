package ru.gazyava.visuals;

import java.util.ArrayList;
import java.util.List;

/** Шахматы: все правила, превращение всегда в ферзя. Белые (заглавные) — игрок 0. */
final class Chess extends Duel.Game {
    char[] b = ("rnbqkbnr" + "pppppppp" + ".".repeat(32) + "PPPPPPPP" + "RNBQKBNR").toCharArray();
    private int turn, ep = -1, quiet;
    private int castle = 15; // 1,2 — белые; 4,8 — чёрные
    int lastFrom = -1, lastTo = -1;

    @Override
    int turn() { return turn; }

    static boolean own(char c, int p) { return c != '.' && Character.isUpperCase(c) == (p == 0); }

    private boolean attacked(int sq, int by) {
        int r = sq / 8, f = sq % 8, dir = by == 0 ? 1 : -1;
        for (int df : new int[] {-1, 1}) if (is(r + dir, f + df, by, 'p')) return true;
        for (int[] d : new int[][] {{1, 2}, {2, 1}, {-1, 2}, {-2, 1}, {1, -2}, {2, -1}, {-1, -2}, {-2, -1}})
            if (is(r + d[0], f + d[1], by, 'n')) return true;
        for (int dr = -1; dr <= 1; dr++)
            for (int df = -1; df <= 1; df++) {
                if (dr == 0 && df == 0) continue;
                if (is(r + dr, f + df, by, 'k')) return true;
                for (int y = r + dr, x = f + df; y >= 0 && y < 8 && x >= 0 && x < 8; y += dr, x += df) {
                    char c = b[y * 8 + x];
                    if (c == '.') continue;
                    char t = Character.toLowerCase(c);
                    if (own(c, by) && (t == 'q' || t == (dr != 0 && df != 0 ? 'b' : 'r'))) return true;
                    break;
                }
            }
        return false;
    }

    private boolean is(int r, int f, int p, char t) {
        return r >= 0 && r < 8 && f >= 0 && f < 8 && own(b[r * 8 + f], p) && Character.toLowerCase(b[r * 8 + f]) == t;
    }

    private void pseudo(int from, List<int[]> out) {
        char t = Character.toLowerCase(b[from]);
        int r = from / 8, f = from % 8;
        if (t == 'p') {
            int d = turn == 0 ? -1 : 1, one = from + 8 * d;
            if (b[one] == '.') {
                out.add(new int[] {from, one});
                if (r == (turn == 0 ? 6 : 1) && b[one + 8 * d] == '.') out.add(new int[] {from, one + 8 * d});
            }
            for (int df : new int[] {-1, 1})
                if (f + df >= 0 && f + df < 8 && (own(b[one + df], 1 - turn) || one + df == ep)) out.add(new int[] {from, one + df});
            return;
        }
        int[][] dirs = t == 'n' ? new int[][] {{1, 2}, {2, 1}, {-1, 2}, {-2, 1}, {1, -2}, {2, -1}, {-1, -2}, {-2, -1}}
            : t == 'b' ? new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}
            : t == 'r' ? new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}
            : new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        boolean slide = t == 'b' || t == 'r' || t == 'q';
        for (int[] d : dirs)
            for (int y = r + d[0], x = f + d[1]; y >= 0 && y < 8 && x >= 0 && x < 8; y += d[0], x += d[1]) {
                if (own(b[y * 8 + x], turn)) break;
                out.add(new int[] {from, y * 8 + x});
                if (!slide || b[y * 8 + x] != '.') break;
            }
        int home = turn == 0 ? 60 : 4, bit = turn == 0 ? 1 : 4, foe = 1 - turn;
        if (t == 'k' && from == home && !attacked(home, foe)) {
            if ((castle & bit) != 0 && b[home + 1] == '.' && b[home + 2] == '.' && is(r, 7, turn, 'r') && !attacked(home + 1, foe))
                out.add(new int[] {from, home + 2});
            if ((castle & bit * 2) != 0 && b[home - 1] == '.' && b[home - 2] == '.' && b[home - 3] == '.' && is(r, 0, turn, 'r')
                    && !attacked(home - 1, foe))
                out.add(new int[] {from, home - 2});
        }
    }

    private void apply(int from, int to) {
        char c = b[from], t = Character.toLowerCase(c);
        quiet = t == 'p' || b[to] != '.' ? 0 : quiet + 1;
        if (t == 'p' && to == ep) b[to + (turn == 0 ? 8 : -8)] = '.';
        if (t == 'k' && Math.abs(to - from) == 2) {
            int rook = to > from ? from + 3 : from - 4;
            b[(from + to) / 2] = b[rook];
            b[rook] = '.';
        }
        ep = t == 'p' && Math.abs(to - from) == 16 ? (from + to) / 2 : -1;
        b[to] = t == 'p' && (to < 8 || to > 55) ? (turn == 0 ? 'Q' : 'q') : c;
        b[from] = '.';
        for (int s : new int[] {from, to})
            castle &= ~(s == 60 ? 3 : s == 63 ? 1 : s == 56 ? 2 : s == 4 ? 12 : s == 7 ? 4 : s == 0 ? 8 : 0);
        turn = 1 - turn;
    }

    private Chess copy() {
        Chess c = new Chess();
        c.b = b.clone();
        c.turn = turn;
        c.ep = ep;
        c.castle = castle;
        c.quiet = quiet;
        return c;
    }

    private boolean inCheck(int p) {
        for (int i = 0; i < 64; i++) if (b[i] == (p == 0 ? 'K' : 'k')) return attacked(i, 1 - p);
        return true;
    }

    List<int[]> legal() {
        List<int[]> all = new ArrayList<>(), out = new ArrayList<>();
        for (int i = 0; i < 64; i++) if (own(b[i], turn)) pseudo(i, all);
        for (int[] m : all) {
            Chess c = copy();
            c.apply(m[0], m[1]);
            if (!c.inCheck(turn)) out.add(m);
        }
        return out;
    }

    @Override
    boolean move(int player, String move) {
        String[] p = move.split(",");
        int from = Integer.parseInt(p[0]), to = Integer.parseInt(p[1]);
        if (player != turn || quiet >= 100) return false;
        for (int[] m : legal())
            if (m[0] == from && m[1] == to) {
                apply(from, to);
                lastFrom = from;
                lastTo = to;
                cached = null;
                return true;
            }
        return false;
    }

    private String[] cached;

    @Override
    String result(int me) {
        if (cached == null) {
            cached = new String[2];
            if (legal().isEmpty()) {
                if (inCheck(turn)) for (int p = 0; p < 2; p++) cached[p] = p == turn ? "Мат. Ты проиграл" : "Мат! Победа";
                else cached[0] = cached[1] = "Пат — ничья";
            } else if (quiet >= 100) cached[0] = cached[1] = "Ничья по 50 ходам";
        }
        return cached[me];
    }

    private int score() {
        int s = 0;
        for (char c : b) {
            if (c == '.') continue;
            int v = switch (Character.toLowerCase(c)) { case 'p' -> 100; case 'n', 'b' -> 310; case 'r' -> 500; case 'q' -> 900; default -> 0; };
            s += own(c, turn) ? v : -v;
        }
        return s;
    }

    private int search(int depth, int alpha, int beta) {
        if (depth == 0) return score();
        List<int[]> moves = legal();
        if (moves.isEmpty()) return inCheck(turn) ? -100000 - depth : 0;
        moves.sort((x, y) -> Boolean.compare(b[x[1]] == '.', b[y[1]] == '.'));
        for (int[] m : moves) {
            Chess c = copy();
            c.apply(m[0], m[1]);
            alpha = Math.max(alpha, -c.search(depth - 1, -beta, -alpha));
            if (alpha >= beta) break;
        }
        return alpha;
    }

    @Override
    String bot() {
        List<int[]> moves = legal();
        java.util.Collections.shuffle(moves);
        int best = Integer.MIN_VALUE;
        String pick = "0,0";
        for (int[] m : moves) {
            Chess c = copy();
            c.apply(m[0], m[1]);
            int v = -c.search(2, -1000000, -best == Integer.MIN_VALUE ? 1000000 : -best);
            if (v > best) {
                best = v;
                pick = m[0] + "," + m[1];
            }
        }
        return pick;
    }
}
