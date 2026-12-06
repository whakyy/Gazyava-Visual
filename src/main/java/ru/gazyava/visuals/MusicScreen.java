package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Вкладка «Музыка»: Яндекс Музыка (поиск, «Мне нравится», плеер). */
public class MusicScreen extends Screen {
    private static final int W = 350, H = 230, ROW = 20;
    private final Screen parent;
    private EditBox search, tokenBox;
    private static volatile List<YandexMusic.Track> results = new ArrayList<>();
    private static volatile String info = "";
    private float scroll;

    public MusicScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        search = box(x + 14, y + 52, 190, 16, "Трек или исполнитель", 80);
        tokenBox = box(x + 14, y + 52, 240, 16, "Вставь токен или ссылку после входа", 400);
        search.visible = !YandexMusic.token.isEmpty();
        tokenBox.visible = YandexMusic.token.isEmpty();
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
        text(g, "Яндекс Музыка", x + 66, y + 7, Hud.TEXT);
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);

        boolean logged = !YandexMusic.token.isEmpty();
        if (!logged) {
            text(g, "1) «Копир. ссылку» и открой её в браузере, войди в Яндекс. 2) Скопируй адрес страницы после входа и вставь сюда", x + 14, y + 32, Hud.MUTED);
            button(g, x + 260, y + 52, 74, mouseX, mouseY, "Сохранить");
            button(g, x + 14, y + 76, 90, mouseX, mouseY, "Копир. ссылку");
            text(g, info, x + 112, y + 80, Hud.MUTED);
            return;
        }
        text(g, "Найди трек или открой свои лайки", x + 14, y + 32, Hud.MUTED);
        button(g, x + 208, y + 52, 52, mouseX, mouseY, "Поиск");
        button(g, x + 264, y + 52, 72, mouseX, mouseY, "Мне нравится");
        // плеер
        YandexMusic.Track cur = MusicPlayer.current();
        Hud.round(g, x + 14, y + 74, W - 28, 24, 0xFF191920);
        String now = !MusicPlayer.status.isEmpty() ? MusicPlayer.status : cur == null ? "Ничего не играет" : cur.artist() + " — " + cur.title();
        text(g, fit(now, 170), x + 20, y + 82, Hud.TEXT);
        button(g, x + 196, y + 78, 16, mouseX, mouseY, "◀");
        button(g, x + 214, y + 78, 16, mouseX, mouseY, MusicPlayer.paused ? "▶" : "||");
        button(g, x + 232, y + 78, 16, mouseX, mouseY, "▶|");
        text(g, "Громк.", x + 256, y + 82, Hud.MUTED);
        int vx = x + 290, vw = 40;
        Hud.round(g, vx, y + 84, vw, 4, 0xFF33333D);
        Hud.round(g, vx, y + 84, Math.max(2, Math.round(vw * MusicPlayer.volume)), 4, Config.accent(255));
        // список
        g.enableScissor(x + 8, y + 102, x + W - 8, y + H - 8);
        List<YandexMusic.Track> list = results;
        for (int i = 0; i < list.size(); i++) {
            YandexMusic.Track t = list.get(i);
            int ry = y + 102 + i * ROW - Math.round(scroll);
            boolean playing = cur != null && cur.id().equals(t.id());
            Hud.round(g, x + 14, ry, W - 28, ROW - 2, in(mouseX, mouseY, x + 14, ry, W - 28, ROW - 2) ? 0xFF23232C : 0xFF191920);
            text(g, fit(t.title(), 170), x + 20, ry + 5, playing ? Config.accent(255) : Hud.TEXT);
            text(g, fit(t.artist(), 90), x + 196, ry + 5, Hud.MUTED);
            text(g, t.seconds() / 60 + ":" + String.format("%02d", t.seconds() % 60), x + W - 44, ry + 5, Hud.MUTED);
        }
        if (list.isEmpty()) text(g, info.isEmpty() ? "Пока пусто" : info, x + 14, y + 110, Hud.MUTED);
        g.disableScissor();
    }

    private void async(String what, java.util.concurrent.Callable<List<YandexMusic.Track>> job) {
        info = what;
        Thread t = new Thread(() -> {
            try {
                List<YandexMusic.Track> r = job.call();
                results = r;
                info = r.isEmpty() ? "Ничего не найдено" : "";
            } catch (Throwable e) {
                info = "Ошибка: проверь токен и интернет";
                System.err.println("[GazyavaVisual] music: " + e);
            }
        }, "gazyava-music-api");
        t.setDaemon(true);
        t.start();
        scroll = 0;
    }

    private void doSearch() {
        String q = search.getValue().trim();
        if (!q.isEmpty()) async("Ищу…", () -> YandexMusic.search(q));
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
        if (YandexMusic.token.isEmpty()) {
            if (in(px, py, x + 260, y + 52, 74, 16)) {
                YandexMusic.saveToken(tokenBox.getValue());
                if (!YandexMusic.token.isEmpty()) { search.visible = true; tokenBox.visible = false; info = ""; }
                MainMenu.click(1.2f);
                return true;
            }
            if (in(px, py, x + 14, y + 76, 90, 16)) {
                minecraft.keyboardHandler.setClipboard(YandexMusic.LOGIN_URL);
                info = "Ссылка скопирована: открой её в браузере";
                MainMenu.click(1.2f);
                return true;
            }
            return false;
        }
        if (in(px, py, x + 208, y + 52, 52, 16)) { doSearch(); MainMenu.click(1.2f); return true; }
        if (in(px, py, x + 264, y + 52, 72, 16)) { async("Загружаю лайки…", YandexMusic::likes); MainMenu.click(1.2f); return true; }
        if (in(px, py, x + 196, y + 78, 16, 16)) { MusicPlayer.prev(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 214, y + 78, 16, 16)) { MusicPlayer.togglePause(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 232, y + 78, 16, 16)) { MusicPlayer.next(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 286, y + 80, 48, 12)) {
            MusicPlayer.setVolume((float) (px - (x + 290)) / 40f);
            return true;
        }
        List<YandexMusic.Track> list = results;
        for (int i = 0; i < list.size(); i++)
            if (py >= y + 102 && in(px, py, x + 14, y + 102 + i * ROW - Math.round(scroll), W - 28, ROW - 2)) {
                MusicPlayer.play(new ArrayList<>(list), i);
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
