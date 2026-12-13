package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

/** Экран YouTube Music. */
public class MusicScreen extends GameScreen {
    private static final int ROW = 20;
    private static List<Music.Song> found = new ArrayList<>();
    private static String query = "", note = "Найди песню или вставь ссылку на плейлист";
    private static boolean favorites;
    private static int page, serial;
    private EditBox box;

    MusicScreen(Screen parent) { super("YouTube Music", parent); }

    private int w() { return Math.min(320, width - 16); }
    private int left() { return (width - w()) / 2; }
    private int rows() { return Math.max(3, (height - 100) / ROW); }
    private List<Music.Song> list() { return favorites ? Music.favorites : found; }

    @Override
    protected void init() {
        box = new EditBox(font, left(), 20, w() - 134, 16, Component.literal("Поиск"));
        box.setMaxLength(200);
        box.setHint(Component.literal("Песня, артист или ссылка"));
        box.setValue(query);
        box.setResponder(s -> query = s);
        addRenderableWidget(box);
    }

    private void search() {
        String q = query.trim();
        if (q.isEmpty()) return;
        favorites = false;
        page = 0;
        found = new ArrayList<>();
        note = "Ищу…";
        int mine = ++serial;
        Thread t = new Thread(() -> {
            List<Music.Song> result = new ArrayList<>();
            String text = "";
            try {
                result = Music.search(q);
                if (result.isEmpty()) text = "Ничего не нашлось";
            } catch (Exception e) {
                System.err.println("[MiseryClient] music search: " + e);
                text = "Нет связи с YouTube, попробуй ещё раз";
            }
            var songs = result;
            var message = text;
            minecraft.execute(() -> {
                if (mine != serial) return;
                found = songs;
                note = message;
            });
        }, "misery-music");
        t.setDaemon(true);
        t.start();
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int x = left(), w = w(), bottom = 40 + rows() * ROW;
        center(g, "YouTube Music", width / 2, 7, Config.accent(255));
        button(g, "Найти", x + w - 130, 19, 40, 18, mx, my, true);
        button(g, "Вставить", x + w - 88, 19, 46, 18, mx, my, false);
        button(g, "♪ Текст", x, 3, 56, 14, mx, my, Music.now() != null);
        button(g, "★", x + w - 40, 19, 18, 18, mx, my, favorites);
        button(g, "←", x + w - 20, 19, 20, 18, mx, my, false);
        List<Music.Song> list = list();
        page = Math.max(0, Math.min(page, (list.size() - 1) / rows()));
        Music.Song now = Music.now();
        for (int i = 0; i < rows() && page * rows() + i < list.size(); i++) {
            Music.Song s = list.get(page * rows() + i);
            int y = 40 + i * ROW;
            boolean playing = now != null && now.id().equals(s.id());
            Hud.round(g, x, y, w, ROW - 2, playing ? Ui.alpha(Config.accent(255), 0.3f) : in(mx, my, x, y, w, ROW - 2) ? 0xFF23232C : 0xFF191920);
            text(g, Ui.fit(font, s.title() + (s.artist().isEmpty() ? "" : " — " + s.artist()), w - 28), x + 5, y + 5, Hud.TEXT);
            text(g, Music.isFavorite(s) ? "★" : "☆", x + w - 14, y + 5, Config.accent(255));
        }
        if (list.isEmpty()) center(g, favorites ? "В избранном пусто: жми ☆ у песни" : note, width / 2, 60, Hud.MUTED);
        Video v = Video.current;
        String status = v == null || !v.music ? "" : !v.status.isEmpty() ? v.status
            : (now == null ? v.title : now.title()) + "  " + Music.time(v.clock) + " / " + Music.time(v.length);
        center(g, Ui.fit(font, status, w), width / 2, bottom + 2, Hud.TEXT);
        String[] keys = {"◀ стр", "⏮", v != null && v.paused ? "▶" : "⏸", "⏭", "-", "+", "✕", Music.shuffle ? "вперемешку" : "по порядку", "стр ▶"};
        int bw = w / keys.length;
        for (int i = 0; i < keys.length; i++) button(g, Ui.fit(font, keys[i], bw - 4), x + i * bw, bottom + 14, bw - 2, 18, mx, my, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int x = left(), w = w(), bottom = 40 + rows() * ROW;
        if (in(mx, my, x, 3, 56, 14)) {
            Compat.setScreen(minecraft, new LyricsScreen(this));
            return true;
        }
        if (in(mx, my, x + w - 130, 19, 40, 18)) { search(); return true; }
        if (in(mx, my, x + w - 88, 19, 46, 18)) {
            box.setValue(minecraft.keyboardHandler.getClipboard().trim());
            search();
            return true;
        }
        if (in(mx, my, x + w - 40, 19, 18, 18)) { favorites = !favorites; page = 0; return true; }
        if (in(mx, my, x + w - 20, 19, 20, 18)) { onClose(); return true; }
        List<Music.Song> list = list();
        for (int i = 0; i < rows() && page * rows() + i < list.size(); i++)
            if (in(mx, my, x, 40 + i * ROW, w, ROW - 2)) {
                if (mx > x + w - 24) Music.toggle(list.get(page * rows() + i));
                else Music.play(list, page * rows() + i);
                return true;
            }
        int bw = w / 9;
        for (int i = 0; i < 9; i++)
            if (in(mx, my, x + i * bw, bottom + 14, bw - 2, 18)) {
                if (i == 0) page--;
                else if (i == 8) page++;
                else if (i == 7) Music.shuffle = !Music.shuffle;
                else Music.control(i - 1);
                return true;
            }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (box.isFocused() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) {
            search();
            return true;
        }
        return super.keyPressed(event);
    }
}
