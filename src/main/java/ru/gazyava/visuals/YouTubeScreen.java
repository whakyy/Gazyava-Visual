package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Вставить ссылку и открыть окошко с видео. */
public class YouTubeScreen extends GameScreen {
    private static String last = "";
    private EditBox link;
    private String error = "";
    private final java.util.List<String> report = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static boolean checking;

    YouTubeScreen(Screen parent) { super("YouTube", parent); }

    @Override
    protected void init() {
        link = new EditBox(font, width / 2 - 130, 28, 260, 16, Component.literal("Ссылка"));
        link.setMaxLength(200);
        link.setHint(Component.literal("Ссылка на видео"));
        link.setValue(last);
        link.setResponder(s -> last = s);
        addRenderableWidget(link);
    }

    /** Пробует каждый способ обхода и пишет, что прошло: по этому снимку видно, что блокирует провайдер. */
    private void check() {
        if (checking) return;
        checking = true;
        report.clear();
        Thread thread = new Thread(() -> {
            Bypass.forget();
            var errors = new java.util.concurrent.ConcurrentSkipListSet<String>();
            // контроль: если не открывается даже google.com, дело не в блокировке ютуба
            report.add("контроль google.com " + test("https://www.google.com/generate_204", Net.MODES.length - 1, errors));
            var pool = java.util.concurrent.Executors.newFixedThreadPool(Net.MODES.length);
            var rows = new java.util.ArrayList<java.util.concurrent.Future<String>>();
            for (int i = 0; i < Net.MODES.length; i++) {
                int n = i;
                rows.add(pool.submit(() -> Net.MODES[n].label()
                    + ":  сайт " + test("https://youtubei.googleapis.com/generate_204", n, errors)
                    + "   видео " + test("https://redirector.googlevideo.com/generate_204", n, errors)));
            }
            for (var row : rows)
                try {
                    report.add(row.get());
                } catch (Exception e) {
                    report.add("✘ " + e);
                }
            pool.shutdown();
            report.add("проверяю настоящий ролик…");
            int line = report.size() - 1;
            try {
                YouTube.open("jNQXAC9IVRw", false);
                report.set(line, "настоящий ролик ✔ — можно смотреть");
            } catch (Exception e) {
                report.set(line, "настоящий ролик ✘ " + e.getMessage() + " • " + Net.lastError);
            }
            report.add("сайт: " + Bypass.answers.getOrDefault("youtubei.googleapis.com", "—"));
            report.add("видео: " + Bypass.answers.getOrDefault("redirector.googlevideo.com", "—"));
            errors.stream().limit(3).forEach(report::add);
            checking = false;
        }, "misery-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static String test(String url, int mode, java.util.Set<String> errors) {
        try {
            Net.check(url, mode);
            return "✔";
        } catch (Exception e) {
            System.err.println("[MiseryClient] check " + mode + " " + url + ": " + e);
            errors.add((url.contains("video") ? "видео: " : "сайт: ") + e.getMessage());
            return "✘";
        }
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my, float dt) {
        center(g, "YouTube", width / 2, 12, Config.accent(255));
        String[] names = {"Вставить", "Смотреть", "Назад"};
        for (int i = 0; i < 3; i++) button(g, names[i], width / 2 - 130 + i * 88, 50, 84, 18, mx, my, i == 1);
        String[] sizes = {"Маленькое", "Среднее", "Большое"};
        for (int i = 0; i < 3; i++) button(g, sizes[i], width / 2 - 130 + i * 88, 72, 84, 18, mx, my, false);
        center(g, error.isEmpty() ? "Окно двигай за шапку, размер — за угол (здесь или в чате)" : error, width / 2, 94,
            error.isEmpty() ? Hud.MUTED : 0xFFFF7788);
        button(g, "♫ YouTube Music", width / 2 - 70, 110, 140, 20, mx, my, true);
        button(g, checking ? "Проверяю…" : "Проверка связи", width / 2 - 70, 134, 140, 18, mx, my, false);
        for (int i = 0; i < report.size(); i++)
            center(g, Ui.fit(font, report.get(i), width - 8), width / 2, 156 + i * 10, report.get(i).contains("✔") ? 0xFF77DD99 : 0xFFFF8899);
        VideoWindow.draw(g);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (VideoWindow.press(mx, my)) return true;
        if (in(mx, my, width / 2 - 70, 110, 140, 20)) {
            MainMenu.click(1.2f);
            Compat.setScreen(minecraft, new MusicScreen(this));
            return true;
        }
        for (int i = 0; i < 3; i++) {
            if (in(mx, my, width / 2 - 130 + i * 88, 50, 84, 18)) {
                if (i == 0) link.setValue(minecraft.keyboardHandler.getClipboard().trim());
                else if (i == 2) onClose();
                else {
                    String id = YouTube.id(link.getValue());
                    error = id == null ? "Это не ссылка на ролик" : "";
                    if (id != null) Video.play(id, 0);
                }
                return true;
            }
            if (in(mx, my, width / 2 - 130 + i * 88, 72, 84, 18)) {
                VideoWindow.size(VideoWindow.SIZES[i]);
                return true;
            }
        }
        if (in(mx, my, width / 2 - 70, 134, 140, 18)) {
            check();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        VideoWindow.release();
        return super.mouseReleased(event);
    }
}
