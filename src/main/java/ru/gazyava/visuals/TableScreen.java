package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

/** Стол для партии: шахматы, дурак, 21. */
public class TableScreen extends GameScreen {
    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final String kind;
    private final List<Hit> hits = new ArrayList<>();
    private EditBox nick;
    private int picked = -1;
    private long botAt;

    TableScreen(String kind, Screen parent) {
        super(Duel.title(kind), parent);
        this.kind = kind;
    }

    @Override
    protected void init() {
        nick = new EditBox(font, width / 2 - 80, 46, 160, 16, Component.literal("Ник"));
        nick.setMaxLength(16);
        nick.setHint(Component.literal("Ник друга с модом"));
        addRenderableWidget(nick);
    }

    private void btn(GuiGraphicsExtractor g, String label, int x, int y, int w, int mx, int my, Runnable run) {
        button(g, label, x, y, w, 18, mx, my, false);
        hits.add(new Hit(x, y, w, 18, run));
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my, float dt) {
        hits.clear();
        center(g, Duel.title(kind), width / 2, 6, Config.accent(255));
        btn(g, "Назад", 6, 4, 50, mx, my, this::onClose);
        Duel.Session s = Duel.sessions.get(kind);
        nick.visible = s == null;
        if (s == null) lobby(g, mx, my);
        else if (!s.accepted) {
            if (s.closed) center(g, s.foe + " отказался", width / 2, 60, Hud.TEXT);
            else if (s.me == 1) {
                center(g, s.foe + " зовёт на партию", width / 2, 60, Hud.TEXT);
                btn(g, "Принять", width / 2 - 82, 80, 78, mx, my, () -> Duel.answer(s, true));
                btn(g, "Отказаться", width / 2 + 4, 80, 78, mx, my, () -> Duel.answer(s, false));
            } else center(g, "Ждём ответа от " + s.foe + "…", width / 2, 60, Hud.TEXT);
            if (s.me == 0 || s.closed) btn(g, "Отмена", width / 2 - 39, 110, 78, mx, my, () -> Duel.leave(s));
        } else {
            btn(g, "Выйти", width - 56, 4, 50, mx, my, () -> Duel.leave(s));
            String result = s.game.result(s.me);
            if (s.foe == null && result == null && s.game.turn() != s.me) {
                long now = System.currentTimeMillis();
                if (botAt == 0) botAt = now + 600;
                else if (now >= botAt) {
                    botAt = 0;
                    s.game.move(1, s.game.bot());
                }
            }
            String state = s.closed ? "Соперник вышел" : result != null ? result : s.game.turn() == s.me ? "Твой ход" : "Ходит соперник";
            center(g, (s.foe == null ? "Бот" : s.foe) + "  •  " + state, width / 2, 18, Hud.TEXT);
            if (s.game instanceof Chess c) chess(g, s, c);
            else if (s.game instanceof Durak d) durak(g, s, d, mx, my);
            else score(g, s, (Score21) s.game, mx, my);
            if (result != null) btn(g, "Ещё раз", width - 66, 26, 60, mx, my, () -> {
                if (s.foe == null) Duel.bot(kind);
                else Duel.invite(kind, s.foe);
                picked = -1;
            });
        }
    }

    private void lobby(GuiGraphicsExtractor g, int mx, int my) {
        btn(g, "Позвать друга", width / 2 - 80, 66, 78, mx, my, () -> {
            String n = nick.getValue().trim();
            if (n.matches("[A-Za-z0-9_]{1,16}")) Duel.invite(kind, n);
        });
        btn(g, "С ботом", width / 2 + 2, 66, 78, mx, my, () -> Duel.bot(kind));
        center(g, "Кто в сети (нажми на ник):", width / 2, 92, Hud.MUTED);
        if (minecraft.getConnection() == null) return;
        int i = 0;
        var names = minecraft.getConnection().getOnlinePlayers().stream().map(p -> p.getProfile().name())
            .filter(n -> !n.equals(minecraft.getUser().getName()))
            .sorted((a, b) -> Boolean.compare(Social.isFriend(b), Social.isFriend(a))).limit(12).toList();
        for (String n : names) {
            btn(g, Ui.fit(font, n, 80), width / 2 - 130 + i % 3 * 88, 104 + i / 3 * 22, 84, mx, my, () -> nick.setValue(n));
            i++;
        }
    }

    private void chess(GuiGraphicsExtractor g, Duel.Session s, Chess c) {
        int sq = Math.max(12, Math.min(28, (height - 34) / 8)), ox = width / 2 - sq * 4, oy = 30;
        List<int[]> moves = picked >= 0 && c.turn() == s.me ? c.legal() : List.of();
        for (int i = 0; i < 64; i++) {
            int v = s.me == 0 ? i : 63 - i, x = ox + i % 8 * sq, y = oy + i / 8 * sq;
            g.fill(x, y, x + sq, y + sq, (v / 8 + v % 8) % 2 == 0 ? 0xFFDDD3BD : 0xFF8A6D55);
            if (v == c.lastFrom || v == c.lastTo) g.fill(x, y, x + sq, y + sq, 0x60FFE040);
            if (v == picked) g.fill(x, y, x + sq, y + sq, 0x9040C0FF);
            for (int[] m : moves)
                if (m[0] == picked && m[1] == v) g.fill(x + sq / 2 - 3, y + sq / 2 - 3, x + sq / 2 + 3, y + sq / 2 + 3, 0xC020A050);
            char p = c.b[v];
            if (p != '.') {
                String glyph = String.valueOf("♚♛♜♝♞♟".charAt("kqrbnp".indexOf(Character.toLowerCase(p))));
                float k = sq / 11f;
                g.pose().pushMatrix();
                g.pose().translate(x + (sq - font.width(glyph) * k) / 2, y + (sq - 8 * k) / 2);
                g.pose().scale(k, k);
                g.text(font, glyph, 0, 0, Character.isUpperCase(p) ? 0xFFFFFFFF : 0xFF14141A, Character.isUpperCase(p));
                g.pose().popMatrix();
            }
            hits.add(new Hit(x, y, sq, sq, () -> {
                if (Chess.own(c.b[v], s.me)) picked = v;
                else if (picked >= 0) {
                    Duel.play(s, picked + "," + v);
                    picked = -1;
                }
            }));
        }
    }

    private void card(GuiGraphicsExtractor g, int c, int x, int y, boolean lit) {
        Hud.round(g, x, y, 24, 34, lit ? 0xFFFFFFFF : 0xFFC9C6BC);
        if (c < 0) {
            Hud.round(g, x + 2, y + 2, 20, 30, Config.accent(255));
            return;
        }
        int color = c / 9 == 1 || c / 9 == 2 ? 0xFFD0303C : 0xFF17171C;
        g.text(font, new String[] {"6", "7", "8", "9", "10", "В", "Д", "К", "Т"}[c % 9], x + 3, y + 3, color, false);
        g.text(font, String.valueOf("♠♥♦♣".charAt(c / 9)), x + 9, y + 20, color, false);
    }

    /** Ряд карт по центру; при нехватке места карты находят друг на друга. */
    private void row(GuiGraphicsExtractor g, List<Integer> cards, int y, boolean hidden, java.util.function.IntConsumer tap,
                     java.util.function.IntPredicate lit) {
        int step = cards.size() < 2 ? 28 : Math.min(28, (width - 40) / (cards.size() - 1));
        int x = width / 2 - (step * (cards.size() - 1) + 24) / 2;
        for (int c : cards) {
            card(g, hidden ? -1 : c, x, y, lit.test(c));
            if (tap != null) hits.add(new Hit(x, y, Math.min(24, step), 34, () -> tap.accept(c)));
            x += step;
        }
    }

    private void durak(GuiGraphicsExtractor g, Duel.Session s, Durak d, int mx, int my) {
        boolean mine = d.turn() == s.me && d.result(s.me) == null;
        row(g, d.hands.get(1 - s.me), 32, true, null, c -> true);
        text(g, "Козырь " + "♠♥♦♣".charAt(d.trump) + "  колода " + d.deck.size(), 8, height / 2 - 40, Hud.MUTED);
        for (int i = 0; i < d.table.size(); i++)
            card(g, d.table.get(i), width / 2 - 90 + i / 2 * 30 + i % 2 * 5, height / 2 - 24 + i % 2 * 12, true);
        row(g, d.hands.get(s.me), height - 40, false, c -> Duel.play(s, "c" + c), c -> !mine || d.canPlay(c));
        if (mine && !d.table.isEmpty()) {
            boolean def = d.table.size() % 2 == 1;
            btn(g, def ? "Беру" : "Бито", width / 2 - 35, height - 62, 70, mx, my, () -> Duel.play(s, def ? "t" : "b"));
        }
    }

    private void score(GuiGraphicsExtractor g, Duel.Session s, Score21 t, int mx, int my) {
        boolean over = t.turn() == 2;
        row(g, t.hands.get(1 - s.me), 40, !over, null, c -> true);
        row(g, t.hands.get(s.me), height / 2, false, null, c -> true);
        center(g, "Очки: " + t.points(s.me), width / 2, height / 2 + 40, Hud.TEXT);
        if (t.turn() == s.me) {
            btn(g, "Ещё", width / 2 - 74, height / 2 + 56, 70, mx, my, () -> Duel.play(s, "h"));
            btn(g, "Хватит", width / 2 + 4, height / 2 + 56, 70, mx, my, () -> Duel.play(s, "s"));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = hits.size() - 1; i >= 0; i--) { // верхние карты нарисованы позже
            Hit h = hits.get(i);
            if (in(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
                h.run.run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
