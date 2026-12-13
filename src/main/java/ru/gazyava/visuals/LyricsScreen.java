package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.ArrayList;
import java.util.List;

/** Караоке на весь экран: крупная строка с заливкой, плавная прокрутка, свечение и эквалайзер. */
public class LyricsScreen extends GameScreen {
    private float scroll;

    LyricsScreen(Screen parent) { super("Текст песни", parent); }

    /** Плавно переливается от цвета темы к розовому и обратно. */
    private static int shimmer(double phase) {
        int a = Config.accent(255), b = 0xFF6FB5;
        float k = (float) (0.5 + 0.5 * Math.sin(phase));
        int r = (int) ((a >> 16 & 255) * (1 - k) + (b >> 16 & 255) * k);
        int g = (int) ((a >> 8 & 255) * (1 - k) + (b >> 8 & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my, float dt) {
        long now = System.currentTimeMillis();
        Video v = Video.current;
        Music.Song song = Music.now();
        background(g, v, now);
        button(g, "← Назад", 6, 6, 52, 16, mx, my, false);
        if (song == null || v == null) {
            center(g, "Сначала включи песню", width / 2, height / 2, Hud.MUTED);
            return;
        }
        String title = song.title().startsWith("Трек по") ? v.title : song.title();
        String artist = Lyrics.artist(song.artist());
        if (v.length > 0) Lyrics.want(song.id(), title, artist, v.length);
        center(g, Ui.fit(font, title, width - 130), width / 2, 8, Hud.TEXT);
        center(g, Ui.fit(font, artist, width - 130), width / 2, 19, Hud.MUTED);

        var lines = Lyrics.lines;
        int current = -1;
        while (current + 1 < lines.size() && lines.get(current + 1).time() <= v.clock + 0.15) current++;
        if (!v.status.isEmpty()) big(g, v.status, height / 2f, 1.4f, 0xFFFFFFFF, 0);
        else if (lines.isEmpty())
            big(g, Lyrics.loading ? "Ищу текст" + ".".repeat((int) (now / 350 % 4)) : "♪ Для этой песни текста нигде нет ♪",
                height / 2f, 1.4f, 0xFFFFFFFF, 0);
        else {
            // прокрутка догоняет текущую строку
            float target = Math.max(0, current);
            if (Math.abs(target - scroll) > 6) scroll = target;
            scroll += (target - scroll) * Math.min(1f, dt * 7);
            float middle = height / 2f - 6;
            g.enableScissor(0, 32, width, height - 46);
            for (int i = Math.max(0, (int) scroll - 3); i < Math.min(lines.size(), (int) scroll + 5); i++) {
                float away = i - scroll, near = Math.max(0, 1 - Math.abs(away));
                float y = middle + away * 30 + Math.signum(away) * Math.min(1, Math.abs(away)) * 12;
                String text = lines.get(i).text().isEmpty() ? "♪ ♪ ♪" : lines.get(i).text();
                float progress = 0;
                if (i == current) {
                    double start = lines.get(i).time();
                    double end = i + 1 < lines.size() ? lines.get(i + 1).time() : start + 4;
                    progress = (float) Math.max(0, Math.min(1, (v.clock - start) / Math.max(0.5, (end - start) * 0.85)));
                }
                float alpha = Math.max(0.12f, 0.6f - Math.abs(away) * 0.15f) + near * 0.4f;
                big(g, text, y, 1f + 0.9f * near, Ui.alpha(0xFFFFFFFF, Math.min(1, alpha)), progress);
            }
            g.disableScissor();
        }
        if (!Lyrics.source.isEmpty()) text(g, Lyrics.source, 6, height - 12, 0x70FFFFFF);
        // полоса песни и управление
        int bar = Math.min(300, width - 40), left = (width - bar) / 2, fill = v.length > 0 ? (int) (bar * Math.min(1, v.clock / v.length)) : 0;
        Hud.round(g, left, height - 40, bar, 4, 0x40FFFFFF);
        Hud.round(g, left, height - 40, fill, 4, shimmer(now / 900.0));
        Hud.round(g, left + fill - 4, height - 42, 8, 8, 0xFFFFFFFF);
        text(g, Music.time(v.clock), left, height - 33, Hud.MUTED);
        text(g, Music.time(v.length), left + bar - font.width(Hud.t(Music.time(v.length))), height - 33, Hud.MUTED);
        String[] keys = {"⏮", v.paused ? "▶" : "⏸", "⏭"};
        for (int i = 0; i < 3; i++) button(g, keys[i], width / 2 - 47 + i * 32, height - 26, 30, 18, mx, my, i == 1);
    }

    private void background(GuiGraphicsExtractor g, Video v, long now) {
        g.fillGradient(0, 0, width, height, 0xFF120A24, 0xFF05040A);
        for (int i = 0; i < 4; i++) { // цветные пятна плывут по кругу
            int cx = (int) (width * (0.5 + 0.42 * Math.sin(now / (4300.0 + i * 1500) + i * 1.7)));
            int cy = (int) (height * (0.5 + 0.38 * Math.cos(now / (5100.0 + i * 1100) + i * 2.3)));
            int color = shimmer(now / 1700.0 + i * 1.6) & 0xFFFFFF;
            for (int r = 7; r >= 1; r--) Hud.round(g, cx - r * 15, cy - r * 11, r * 30, r * 22, 0x07000000 | color);
        }
        boolean playing = v != null && !v.paused && v.status.isEmpty();
        for (int i = 0; i * 7 < width; i++) { // эквалайзер у нижнего края
            int h = playing ? (int) (4 + 22 * Math.abs(Math.sin(now / (190.0 + i % 7 * 31) + i * 0.7) * Math.sin(now / 610.0 + i * 0.23))) : 3;
            g.fillGradient(i * 7, height - h, i * 7 + 5, height, Ui.alpha(shimmer(now / 1200.0 + i * 0.12), 0.45f), 0x00000000);
        }
        for (int i = 0; i < 26; i++) { // искры поднимаются вверх
            int x = Math.floorMod(i * 137 + (int) (Math.sin(now / 900.0 + i) * 9), Math.max(1, width));
            int y = height - Math.floorMod(i * 83 + (int) (now / (38 + i % 5 * 11)), height + 10);
            int a = 40 + (int) (60 * (1 + Math.sin(now / 500.0 + i)));
            g.fill(x, y, x + 1 + i % 2, y + 1 + i % 2, a << 24 | 0xFFFFFF);
        }
    }

    /** Строка крупно по центру с переносом; пропетая часть переливается цветом. */
    private void big(GuiGraphicsExtractor g, String s, float y, float scale, int color, float progress) {
        List<String> rows = new ArrayList<>();
        String row = "";
        for (String word : s.split(" ")) {
            String next = row.isEmpty() ? word : row + " " + word;
            if (!row.isEmpty() && font.width(Hud.t(next)) * scale > width - 24) {
                rows.add(row);
                row = word;
            } else row = next;
        }
        rows.add(row);
        int total = 0;
        for (String r : rows) total += font.width(Hud.t(r));
        float sung = total * progress;
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, y - (rows.size() - 1) * 5 * scale);
        g.pose().scale(scale, scale);
        for (int i = 0; i < rows.size(); i++) {
            var c = Hud.t(rows.get(i));
            int w = font.width(c), x = -w / 2, ry = i * 11 - 4;
            g.text(font, c, x, ry, color, true);
            int done = (int) Math.max(0, Math.min(w, sung));
            sung -= w;
            if (done <= 0) continue;
            int glow = shimmer(System.currentTimeMillis() / 600.0 + i);
            g.enableScissor(x - 1, ry - 2, x + done, ry + 11);
            g.text(font, c, x - 1, ry, Ui.alpha(glow, 0.3f), false); // мягкий ореол
            g.text(font, c, x + 1, ry, Ui.alpha(glow, 0.3f), false);
            g.text(font, c, x, ry, glow, true);
            g.disableScissor();
        }
        g.pose().popMatrix();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (in(mx, my, 6, 6, 52, 16)) { onClose(); return true; }
        for (int i = 0; i < 3; i++)
            if (in(mx, my, width / 2 - 47 + i * 32, height - 26, 30, 18)) {
                Music.control(i);
                return true;
            }
        return super.mouseClicked(event, doubleClick);
    }
}
