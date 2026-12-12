package ru.gazyava.visuals;

import java.util.Arrays;
import java.util.Random;

/** Правила головоломки «Кубики»: поле 8×8, три фигуры, полные ряды исчезают. Без классов игры. */
final class Cubes {
    static final int N = 8;
    private static final String[] SHAPES = {
        "X", "XX", "X/X", "XXX", "X/X/X", "XXXX", "X/X/X/X", "XXXXX", "X/X/X/X/X",
        "XX/XX", "XXX/XXX/XXX", "XXX/XXX", "XX/XX/XX",
        "XX/X.", "XX/.X", "X./XX", ".X/XX", "XXX/X..", "X../XXX", "XXX/..X", "..X/XXX",
        "XXX/.X.", ".X./XXX", "X./XX/X.", ".X/XX/.X", "XX./.XX", ".XX/XX."};

    /** 0 — пусто, иначе номер цвета + 1. */
    final int[][] board = new int[N][N];
    final String[][] tray = new String[3][];
    final int[] colors = new int[3];
    int score, combo;
    /** Цвета клеток, убранных последним ходом, и клетки, куда он поставил фигуру. */
    final int[][] popped = new int[N][N];
    final boolean[][] placed = new boolean[N][N];
    private final Random random;

    Cubes(Random random) {
        this.random = random;
        deal();
    }

    private void deal() {
        for (int attempt = 0; attempt < 30; attempt++) {
            for (int i = 0; i < 3; i++) {
                tray[i] = SHAPES[random.nextInt(SHAPES.length)].split("/");
                colors[i] = 1 + random.nextInt(6);
            }
            if (!over()) return; // хоть одна фигура должна влезать, если это возможно
        }
    }

    boolean fits(int i, int row, int col) {
        String[] s = tray[i];
        if (s == null || row < 0 || col < 0 || row + s.length > N || col + s[0].length() > N) return false;
        for (int r = 0; r < s.length; r++)
            for (int c = 0; c < s[r].length(); c++)
                if (s[r].charAt(c) == 'X' && board[row + r][col + c] != 0) return false;
        return true;
    }

    /** Ставит фигуру; возвращает число убранных линий или -1, если не влезла. */
    int place(int i, int row, int col) {
        if (!fits(i, row, col)) return -1;
        String[] s = tray[i];
        for (int[] line : popped) Arrays.fill(line, 0);
        for (boolean[] line : placed) Arrays.fill(line, false);
        for (int r = 0; r < s.length; r++)
            for (int c = 0; c < s[r].length(); c++)
                if (s[r].charAt(c) == 'X') {
                    placed[row + r][col + c] = true;
                    board[row + r][col + c] = colors[i];
                    score++;
                }
        boolean[] rows = new boolean[N], cols = new boolean[N];
        Arrays.fill(rows, true);
        Arrays.fill(cols, true);
        for (int r = 0; r < N; r++)
            for (int c = 0; c < N; c++)
                if (board[r][c] == 0) rows[r] = cols[c] = false;
        int lines = 0;
        for (int k = 0; k < N; k++) lines += (rows[k] ? 1 : 0) + (cols[k] ? 1 : 0);
        for (int r = 0; r < N; r++)
            for (int c = 0; c < N; c++)
                if (rows[r] || cols[c]) {
                    popped[r][c] = board[r][c];
                    board[r][c] = 0;
                }
        combo = lines > 0 ? combo + 1 : 0;
        score += 10 * lines * lines * Math.max(1, combo);
        tray[i] = null;
        if (tray[0] == null && tray[1] == null && tray[2] == null) deal();
        return lines;
    }

    boolean over() {
        for (int i = 0; i < 3; i++)
            for (int r = 0; r < N; r++)
                for (int c = 0; c < N; c++)
                    if (fits(i, r, c)) return false;
        return true;
    }
}
