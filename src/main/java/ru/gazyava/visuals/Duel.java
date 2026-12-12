package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Партии с другом по личным сообщениям сервера (/msg) или с ботом. */
final class Duel {
    /** Игрок 0 — кто звал, игрок 1 — кого звали (или бот). */
    abstract static class Game {
        abstract int turn();
        abstract boolean move(int player, String move);
        /** null, пока партия идёт. */
        abstract String result(int me);
        abstract String bot();
    }

    static final class Session {
        final String kind, foe; // foe == null — бот
        final int me;
        final long seed;
        final Game game;
        int n;
        boolean accepted, closed;

        Session(String kind, String foe, int me, long seed) {
            this.kind = kind;
            this.foe = foe;
            this.me = me;
            this.seed = seed;
            game = kind.equals("chess") ? new Chess() : kind.equals("durak") ? new Durak(seed) : new Score21(seed);
        }
    }

    static final Map<String, Session> sessions = new HashMap<>();
    private static final Pattern MSG = Pattern.compile("mcg!([A-Za-z0-9_]{1,16})!(chess|durak|21)!([a-z0-9,.]+)");

    static String title(String kind) { return kind.equals("chess") ? "Шахматы" : kind.equals("durak") ? "Дурак" : "21"; }

    private static void send(String foe, String kind, String data) {
        var mc = Minecraft.getInstance();
        if (mc.getConnection() != null)
            mc.getConnection().sendCommand("msg " + foe + " mcg!" + mc.getUser().getName() + "!" + kind + "!" + data);
    }

    static void bot(String kind) {
        sessions.put(kind, new Session(kind, null, 0, System.nanoTime()));
        sessions.get(kind).accepted = true;
    }

    static void invite(String kind, String foe) {
        long seed = System.nanoTime() & Long.MAX_VALUE;
        sessions.put(kind, new Session(kind, foe, 0, seed));
        send(foe, kind, "inv." + seed);
    }

    static void answer(Session s, boolean yes) {
        s.accepted = yes;
        if (!yes) sessions.remove(s.kind);
        send(s.foe, s.kind, yes ? "ok" : "no");
    }

    static void leave(Session s) {
        sessions.remove(s.kind);
        if (s.foe != null && !s.closed) send(s.foe, s.kind, "bye");
    }

    static void play(Session s, String move) {
        if (!s.accepted || s.closed || s.game.turn() != s.me || !s.game.move(s.me, move)) return;
        if (s.foe != null) send(s.foe, s.kind, "m." + s.n + "." + move);
        s.n++;
    }

    /** true — это служебное сообщение игры, в чате его не показываем. */
    static boolean handle(String text) {
        Matcher m = MSG.matcher(text);
        if (!m.find()) return false;
        String from = m.group(1), kind = m.group(2), data = m.group(3);
        var mc = Minecraft.getInstance();
        if (from.equalsIgnoreCase(mc.getUser().getName())) return true; // эхо своего сообщения
        Session s = sessions.get(kind);
        boolean ours = s != null && s.foe != null && s.foe.equalsIgnoreCase(from);
        try {
            if (data.startsWith("inv.")) {
                // идущую партию с другим игроком приглашение не перебивает
                if (s == null || s.foe == null || ours || s.closed || s.game.result(s.me) != null) {
                    sessions.put(kind, new Session(kind, from, 1, Long.parseLong(data.substring(4))));
                    Hud.notify(from + " зовёт на партию: " + title(kind) + " (меню → Игры)");
                } else send(from, kind, "no");
            } else if (ours && data.equals("ok") && s.me == 0) {
                s.accepted = true;
                Hud.notify(from + " принял: " + title(kind));
            } else if (ours && (data.equals("no") || data.equals("bye"))) {
                s.closed = true;
                Hud.notify(from + (data.equals("no") ? " отказался" : " вышел из партии"));
            } else if (ours && data.startsWith("m.")) {
                String[] p = data.split("\\.");
                if (s.accepted && Integer.parseInt(p[1]) == s.n && s.game.turn() != s.me && s.game.move(1 - s.me, p[2])) {
                    s.n++;
                    if (s.game.turn() == s.me) Hud.notify(title(kind) + ": твой ход");
                }
            }
        } catch (RuntimeException ignored) {
            // кривое сообщение
        }
        return true;
    }
}
