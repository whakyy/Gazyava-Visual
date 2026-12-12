package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Погода в Воронеже: сейчас и на неделю. */
public class WeatherScreen extends Screen {
    private static final int W = 320, H = 160;
    private final Screen parent;

    public WeatherScreen(Screen parent) {
        super(Component.literal("Погода"));
        this.parent = parent;
    }

    @Override
    protected void init() { Weather.update(false); }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, minecraft.level != null);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int x = (width - W) / 2, y = (height - H) / 2;
        Hud.round(g, x, y, W, H, 0xF2101016);
        text(g, "Воронеж", x + 10, y + 8, Config.accent(255));
        text(g, "✕", x + W - 16, y + 8, Hud.MUTED);
        Weather.Data d = Weather.data;
        if (d == null) {
            text(g, Weather.failed ? "Не загрузилось. Жми «Обновить»" : "Загрузка…", x + 10, y + 40, Hud.TEXT);
        } else {
            g.pose().pushMatrix();
            g.pose().translate(x + 10, y + 26);
            g.pose().scale(3f, 3f);
            text(g, Weather.degrees(d.temp()), 0, 0, Hud.TEXT);
            g.pose().popMatrix();
            text(g, Weather.icon(d.code()) + " " + Ui.fit(font, Weather.text(d.code()), 108), x + 10, y + 60, Hud.TEXT);
            text(g, "Ощущается " + Weather.degrees(d.feels()), x + 10, y + 76, Hud.MUTED);
            text(g, "Ветер " + d.wind() + " м/с", x + 10, y + 88, Hud.MUTED);
            text(g, "Влажность " + d.humidity() + "%", x + 10, y + 100, Hud.MUTED);
            for (int i = 0; i < d.days().size() && i < 7; i++) {
                Weather.Day day = d.days().get(i);
                int ry = y + 24 + i * 19;
                Hud.round(g, x + 138, ry, W - 146, 17, i == 0 ? Config.accent(0x38) : 0x14FFFFFF);
                text(g, day.name(), x + 144, ry + 4, Hud.TEXT);
                text(g, Weather.icon(day.code()) + " " + day.rain() + "%", x + 202, ry + 4, Hud.MUTED);
                text(g, Weather.degrees(day.min()) + " … " + Weather.degrees(day.max()), x + 250, ry + 4, Hud.TEXT);
            }
        }
        Ui.button(g, font, "Обновить", x + 10, y + H - 28, 70, 18, in(mouseX, mouseY, x + 10, y + H - 28, 70, 18), true, false);
        text(g, "open-meteo.com", x + 10, y + H - 9, 0xFF5A5A66);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int x = (width - W) / 2, y = (height - H) / 2;
        if (in(event.x(), event.y(), x + W - 24, y, 24, 24)) { onClose(); return true; }
        if (in(event.x(), event.y(), x + 10, y + H - 28, 70, 18)) {
            MainMenu.click(1.1f);
            Weather.update(true);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
