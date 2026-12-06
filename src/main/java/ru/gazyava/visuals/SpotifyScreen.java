package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Вкладка «Спотифай»: пульт для приложения на телефоне. */
public class SpotifyScreen extends Screen {
    private static final int W = 350, H = 230, ROW = 20;
    private final Screen parent;
    private EditBox idBox, pasteBox, search;
    private static volatile List<YandexMusic.Track> results = new ArrayList<>();
    private static volatile String info = "";
    private float scroll;
    private long lastPoll;

    public SpotifyScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        idBox = box(x + 14, y + 52, 240, 16, "Client ID приложения Spotify", 60);
        pasteBox = box(x + 14, y + 98, 240, 16, "Адрес страницы после входа (если сам не вошёл)", 600);
        search = box(x + 14, y + 52, 190, 16, "Трек или исполнитель", 80);
        updateVisible();
    }

    private void updateVisible() {
        boolean hasId = !SpotifyApi.clientId.isEmpty(), in = SpotifyApi.loggedIn();
        idBox.visible = !hasId;
        pasteBox.visible = hasId && !in;
        search.visible = in;
    }

    private EditBox box(int x, int y, int w, int h, String hint, int max) {
        EditBox b = new EditBox(font, x, y, w, h, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        addRenderableWidget(b);
        return b;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    private static boolean in(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private String fit(String s, int w) {
        if (font.width(Hud.t(s)) <= w) return s;
        while (s.length() > 1 && font.width(Hud.t(s + "…")) > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, String s) {
        button(g, s, x, y, w, mx, my);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int mx, int my) {
        boolean hover = in(mx, my, x, y, w, 16);
        Hud.round(g, x, y, w, 16, hover ? Config.accent(255) : Config.accent(150));
        text(g, s, x + (w - font.width(Hud.t(s))) / 2, y + 4, 0xFF111117);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF0B0B0E : 0x80000000);
        int x = (width - W) / 2, y = (height - H) / 2;
        Hud.round(g, x - 1, y - 1, W + 2, H + 2, 0x30FFFFFF);
        Hud.round(g, x, y, W, H, 0xF6101015);
        g.fill(x + 8, y + 24, x + W - 8, y + 25, 0x20FFFFFF);
        Hud.logo(g, x + 8, y + 3, 30, 18);
        text(g, "←", x + 46, y + 7, Hud.MUTED);
        text(g, "Спотифай", x + 66, y + 7, Hud.TEXT);
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);
        updateVisible();
        boolean hasId = !SpotifyApi.clientId.isEmpty(), logged = SpotifyApi.loggedIn();
        if (!hasId) {
            text(g, "На developer.spotify.com/dashboard создай приложение, Redirect URI:", x + 14, y + 30, Hud.MUTED);
            text(g, SpotifyApi.REDIRECT, x + 14, y + 40, Config.accent(255));
            button(g, x + 260, y + 52, 74, mouseX, mouseY, "Сохранить");
            text(g, "Потом вставь сюда его Client ID. Нужен Spotify Premium.", x + 14, y + 76, Hud.MUTED);
            return;
        }
        if (!logged) {
            text(g, "Нажми «Копир. ссылку», открой её в браузере и разреши доступ", x + 14, y + 32, Hud.MUTED);
            button(g, x + 14, y + 52, 100, mouseX, mouseY, "Копир. ссылку");
            button(g, x + 120, y + 52, 90, mouseX, mouseY, "Другой ID");
            button(g, x + 260, y + 98, 74, mouseX, mouseY, "Войти");
            text(g, SpotifyApi.message.isEmpty() ? info : SpotifyApi.message, x + 14, y + 122, Hud.MUTED);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastPoll > 3000) {
            lastPoll = now;
            Thread t = new Thread(SpotifyApi::refreshState, "gazyava-spotify-poll");
            t.setDaemon(true);
            t.start();
        }
        text(g, "Ищи трек, он заиграет в приложении Спотифай на телефоне", x + 14, y + 32, Hud.MUTED);
        button(g, x + 208, y + 52, 52, mouseX, mouseY, "Поиск");
        button(g, x + 264, y + 52, 72, mouseX, mouseY, "Мне нравится");
        Hud.round(g, x + 14, y + 74, W - 28, 24, 0xFF191920);
        String cur = SpotifyApi.nowTitle.isEmpty() ? "Ничего не играет" : SpotifyApi.nowArtist + " — " + SpotifyApi.nowTitle;
        text(g, fit(cur, 170), x + 20, y + 82, Hud.TEXT);
        button(g, x + 196, y + 78, 16, mouseX, mouseY, "◀");
        button(g, x + 214, y + 78, 16, mouseX, mouseY, SpotifyApi.playing ? "||" : "▶");
        button(g, x + 232, y + 78, 16, mouseX, mouseY, "▶|");
        text(g, "Громк.", x + 256, y + 82, Hud.MUTED);
        Hud.round(g, x + 290, y + 84, 40, 4, 0xFF33333D);
        Hud.round(g, x + 290, y + 84, Math.max(2, SpotifyApi.volume * 40 / 100), 4, Config.accent(255));
        g.enableScissor(x + 8, y + 102, x + W - 8, y + H - 8);
        List<YandexMusic.Track> list = results;
        for (int i = 0; i < list.size(); i++) {
            YandexMusic.Track t = list.get(i);
            int ry = y + 102 + i * ROW - Math.round(scroll);
            Hud.round(g, x + 14, ry, W - 28, ROW - 2, in(mouseX, mouseY, x + 14, ry, W - 28, ROW - 2) ? 0xFF23232C : 0xFF191920);
            text(g, fit(t.title(), 170), x + 20, ry + 5, Hud.TEXT);
            text(g, fit(t.artist(), 90), x + 196, ry + 5, Hud.MUTED);
            text(g, t.seconds() / 60 + ":" + String.format("%02d", t.seconds() % 60), x + W - 44, ry + 5, Hud.MUTED);
        }
        if (list.isEmpty()) text(g, !SpotifyApi.message.isEmpty() ? SpotifyApi.message : info.isEmpty() ? "Пока пусто" : info, x + 14, y + 110, Hud.MUTED);
        g.disableScissor();
    }

    private void async(String what, java.util.concurrent.Callable<List<YandexMusic.Track>> job) {
        info = what;
        SpotifyApi.message = "";
        Thread t = new Thread(() -> {
            try {
                List<YandexMusic.Track> r = job.call();
                results = r;
                info = r.isEmpty() ? "Ничего не найдено" : "";
            } catch (Throwable e) {
                info = "Ошибка. Попробуй войти заново";
                System.err.println("[GazyavaVisual] spotify: " + e);
            }
        }, "gazyava-spotify-api");
        t.setDaemon(true);
        t.start();
        scroll = 0;
    }

    private void doSearch() {
        String q = search.getValue().trim();
        if (!q.isEmpty()) async("Ищу…", () -> SpotifyApi.search(q));
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.key() == 257 && search.visible && search.isFocused()) { doSearch(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double px = event.x(), py = event.y();
        int x = (width - W) / 2, y = (height - H) / 2;
        if (in(px, py, x + W - 22, y + 3, 18, 18) || in(px, py, x + 42, y + 3, 18, 18)) { onClose(); return true; }
        if (SpotifyApi.clientId.isEmpty()) {
            if (in(px, py, x + 260, y + 52, 74, 16)) {
                SpotifyApi.setClient(idBox.getValue());
                MainMenu.click(1.2f);
                return true;
            }
            return false;
        }
        if (!SpotifyApi.loggedIn()) {
            if (in(px, py, x + 14, y + 52, 100, 16)) {
                try {
                    minecraft.keyboardHandler.setClipboard(SpotifyApi.loginUrl());
                    info = "Ссылка скопирована: открой её в браузере";
                } catch (Exception e) { info = "Ошибка: " + e.getMessage(); }
                SpotifyApi.message = "";
                MainMenu.click(1.2f);
                return true;
            }
            if (in(px, py, x + 120, y + 52, 90, 16)) { SpotifyApi.setClient(""); MainMenu.click(1.0f); return true; }
            if (in(px, py, x + 260, y + 98, 74, 16)) {
                SpotifyApi.finishLogin(pasteBox.getValue());
                MainMenu.click(1.2f);
                return true;
            }
            return false;
        }
        if (in(px, py, x + 208, y + 52, 52, 16)) { doSearch(); MainMenu.click(1.2f); return true; }
        if (in(px, py, x + 264, y + 52, 72, 16)) { async("Загружаю лайки…", SpotifyApi::liked); MainMenu.click(1.2f); return true; }
        if (in(px, py, x + 196, y + 78, 16, 16)) { SpotifyApi.prev(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 214, y + 78, 16, 16)) { SpotifyApi.toggle(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 232, y + 78, 16, 16)) { SpotifyApi.next(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 286, y + 80, 48, 12)) { SpotifyApi.setVolume(Math.round((float) (px - (x + 290)) / 40f * 100)); return true; }
        List<YandexMusic.Track> list = results;
        for (int i = 0; i < list.size(); i++)
            if (py >= y + 102 && in(px, py, x + 14, y + 102 + i * ROW - Math.round(scroll), W - 28, ROW - 2)) {
                SpotifyApi.message = "";
                SpotifyApi.play(list.get(i).id());
                MainMenu.click(1.3f);
                return true;
            }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float max = Math.max(0, results.size() * ROW - (H - 112));
        scroll = (float) Math.max(0, Math.min(max, scroll - scrollY * 18));
        return true;
    }
}
