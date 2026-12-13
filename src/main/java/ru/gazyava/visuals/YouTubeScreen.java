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
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        VideoWindow.release();
        return super.mouseReleased(event);
    }
}
