package ru.gazyava.visuals;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Музыкальная часть ватермарки: что играет, эквалайзер и строка песни с караоке-заливкой. */
final class MusicBar {
    static final int HEIGHT = 56, MIN_WIDTH = 260;
    /** 0..1 — насколько раскрыта. */
    static float grow;
    private static long last, changedAt;
    private static int index = -1;
    private static String line = "", previous = "";

    static int height() {
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - last) / 250f);
        last = now;
        grow = Math.max(0, Math.min(1, grow + (Music.now() != null ? step : -step)));
        return Math.round(HEIGHT * GameScreen.ease(grow));
    }

    static void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
        Music.Song song = Music.now();
        Video v = Video.current;
        if (song == null || v == null || h <= 0) return;
        String title = song.title().startsWith("Трек по") ? v.title : song.title();
        String artist = Lyrics.artist(song.artist());
        if (v.length > 0) Lyrics.want(song.id(), title, artist, v.length);
        long now = System.currentTimeMillis();
        int accent = Config.accent(255);

        g.enableScissor(x, y, x + w, y + h);
        g.fill(x + 6, y, x + w - 6, y + 1, 0x30FFFFFF);
        // эквалайзер замирает на паузе
        for (int i = 0; i < 4; i++) {
            int bar = v.paused || !v.status.isEmpty() ? 2 : 3 + (int) (7 * Math.abs(Math.sin(now / (140.0 + i * 37) + i * 1.9)));
            g.fill(x + 8 + i * 4, y + 14 - bar, x + 11 + i * 4, y + 14, accent);
        }
        String time = Music.time(v.clock) + " / " + Music.time(v.length);
        int timeW = font.width(Hud.t(time));
        g.text(font, Hud.t(time), x + w - 8 - timeW, y + 6, Hud.fadeC(Hud.MUTED), true);
        // длинное название едет бегущей строкой
        String name = artist.isEmpty() ? title : title + " — " + artist;
        int left = x + 28, room = w - 42 - timeW, nameW = font.width(Hud.t(name));
        g.enableScissor(left, y, left + room, y + 16);
        if (nameW <= room) g.text(font, Hud.t(name), left, y + 6, Hud.fadeC(Hud.TEXT), true);
        else {
            int shift = (int) (now / 35 % (nameW + 30));
            g.text(font, Hud.t(name), left - shift, y + 6, Hud.fadeC(Hud.TEXT), true);
            g.text(font, Hud.t(name), left - shift + nameW + 30, y + 6, Hud.fadeC(Hud.TEXT), true);
        }
        g.disableScissor();

        var lines = Lyrics.lines;
        int current = -1;
        while (current + 1 < lines.size() && lines.get(current + 1).time() <= v.clock + 0.15) current++;
        String text;
        float progress = 0;
        if (!v.status.isEmpty()) text = v.status;
        else if (lines.isEmpty()) text = Lyrics.loading ? "Ищу текст…" : "Текста для этой песни нет";
        else if (current < 0) text = "♪ ♪ ♪";
        else {
            text = lines.get(current).text().isEmpty() ? "♪ ♪ ♪" : lines.get(current).text();
            double start = lines.get(current).time();
            double end = current + 1 < lines.size() ? lines.get(current + 1).time() : start + 4;
            // последнюю часть паузы строка уже целиком закрашена
            progress = (float) Math.max(0, Math.min(1, (v.clock - start) / Math.max(0.5, (end - start) * 0.85)));
        }
        if (current != index || !text.equals(line)) {
            previous = line;
            line = text;
            index = current;
            changedAt = now;
        }
        float k = GameScreen.ease((now - changedAt) / 300f);
        g.enableScissor(x + 6, y + 17, x + w - 6, y + 37);
        if (k < 1 && !previous.isEmpty()) lyric(g, font, previous, x, y + 21 - Math.round(16 * k), w, 1, Ui.alpha(accent, 1 - k));
        lyric(g, font, line, x, y + 21 + Math.round(16 * (1 - k)), w, progress, Ui.alpha(accent, Math.max(0.1f, k)));
        g.disableScissor();
        if (current >= 0 && current + 1 < lines.size()) {
            String next = Ui.fit(font, lines.get(current + 1).text(), w - 16);
            g.text(font, Hud.t(next), x + (w - font.width(Hud.t(next))) / 2, y + 40, Hud.fadeC(0x80FFFFFF), true);
        }
        g.fill(x + 8, y + h - 3, x + w - 8, y + h - 2, 0x30FFFFFF);
        if (v.length > 0) g.fill(x + 8, y + h - 3, x + 8 + (int) ((w - 16) * Math.min(1, v.clock / v.length)), y + h - 2, accent);
        g.disableScissor();
    }

    /** Строка по центру; пропетая часть цветом темы. Не влезает — прокручивается вслед за песней. */
    private static void lyric(GuiGraphicsExtractor g, Font font, String s, int x, int y, int w, float progress, int color) {
        var c = Hud.t(s);
        int width = font.width(c);
        // текущая строка крупная; длинную чуть уменьшаем, а совсем длинная прокручивается
        float scale = Math.max(1.05f, Math.min(1.45f, (w - 16f) / Math.max(1, width)));
        int room = (int) ((w - 16) / scale);
        int left = width <= room ? -width / 2 : -room / 2 - Math.round((width - room) * progress);
        int alpha = color >>> 24;
        g.pose().pushMatrix();
        g.pose().translate(x + w / 2f, y);
        g.pose().scale(scale, scale);
        g.text(font, c, left, 0, Hud.fadeC(alpha << 24 | 0xEDEDF0), true);
        if (progress > 0) {
            g.enableScissor(left, -2, left + Math.round(width * progress), 11);
            g.text(font, c, left, 0, Hud.fadeC(color), true);
            g.disableScissor();
        }
        g.pose().popMatrix();
    }
}
