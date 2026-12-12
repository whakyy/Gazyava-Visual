package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Своё главное меню вместо ванильного. */
public class MainMenu extends Screen {
    /** true, если игрок сам ушёл в ванильное меню. */
    static boolean vanilla;
    private static final String[] BUTTONS =
        {"Одиночная игра", "Сетевая игра", "Кубики", "Misery Client", "Моды и паки", "Настройки", "Ванильное меню", "Выйти"};
    private static final String[] ICONS = {"⚔", "☁", "▦", "✦", "▤", "⚙", "▣", "✕"};
    private static final String[] HINTS = {"Твои миры", "Серверы с друзьями", "Головоломка", "Моды клиента"};
    private static final int BW = 270, GAP = 5;
    private final float[] hover = new float[BUTTONS.length];
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;

    public MainMenu() {
        super(Component.literal("Misery Client"));
    }

    static void click(float pitch) {
        if (!Opt.SOUNDS.on()) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    // две большие карточки, под ними две средние и ряд из четырёх маленьких
    private int bw(int i) {
        return i < 4 ? (BW - GAP) / 2 : (BW - 3 * GAP) / 4;
    }

    private int bh(int i) {
        return i < 2 ? 40 : i < 4 ? 30 : 24;
    }

    private int bx(int i) {
        int left = (width - BW) / 2;
        return left + (i < 4 ? i % 2 : i - 4) * (bw(i) + GAP);
    }

    private int top() {
        return Math.max(52, height / 2 - 40);
    }

    private int by(int i) {
        return top() + (i < 2 ? 0 : i < 4 ? 40 + GAP : 70 + 2 * GAP);
    }

    private boolean over(int i, double mx, double my) {
        return mx >= bx(i) && mx < bx(i) + bw(i) && my >= by(i) && my < by(i) + bh(i);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;

        int space = top() - 34;
        if (space >= 40) Hud.logo(g, (width - 58) / 2, space - 32 + (int) Math.round(Math.sin(now / 1100.0) * 2), 58, 36);
        center(g, "M I S E R Y   C L I E N T", top() - 24, Hud.TEXT);
        int hour = LocalTime.now().getHour();
        String hello = hour < 5 ? "Доброй ночи" : hour < 12 ? "Доброе утро" : hour < 18 ? "Добрый день" : "Добрый вечер";
        center(g, hello + ", " + minecraft.getUser().getName(), top() - 12, Config.accent(255));

        for (int i = 0; i < BUTTONS.length; i++) {
            float p = Math.max(0f, Math.min(1f, (now - openedAt - i * 50L) / 350f));
            float ease = 1f - (1f - p) * (1f - p) * (1f - p);
            hover[i] += ((over(i, mouseX, mouseY) ? 1f : 0f) - hover[i]) * step;
            int x = bx(i), y = by(i) + Math.round((1f - ease) * 30) - Math.round(hover[i] * 2), w = bw(i), h = bh(i);
            int a = (int) (ease * 255);
            if (a < 8) continue;
            if (hover[i] > 0.05f) Hud.round(g, x - 2, y - 2, w + 4, h + 4, Config.accent((int) (70 * hover[i])));
            Hud.round(g, x, y, w, h, Hud.mix(Ui.alpha(0xD016161E, ease), Ui.alpha(0xF0262633, ease), hover[i]));
            g.fill(x + 6, y + h - 2, x + w - 6, y + h - 1, Config.accent((int) (a * (0.35f + 0.65f * hover[i]))));
            int color = a << 24 | 0xEDEDF0;
            if (i < 4) {
                Hud.round(g, x + 7, y + h / 2 - 10, 20, 20, Config.accent((int) (a * 0.28f)));
                Component icon = Hud.t(ICONS[i]);
                g.text(font, icon, x + 17 - font.width(icon) / 2, y + h / 2 - 4, Config.accent(a), false);
                g.text(font, Hud.t(Ui.fit(font, BUTTONS[i], w - 36)), x + 33, y + (i < 2 ? h / 2 - 10 : h / 2 - 9), color, false);
                g.text(font, Hud.t(Ui.fit(font, HINTS[i], w - 36)), x + 33, y + (i < 2 ? h / 2 + 2 : h / 2 + 1), a << 24 | 0x80808E, false);
            } else {
                Component icon = Hud.t(ICONS[i]);
                g.text(font, icon, x + (w - font.width(icon)) / 2, y + 3, Config.accent(a), false);
                Component label = Hud.t(Ui.fit(font, i == 6 ? "Ваниль" : BUTTONS[i], w - 4));
                g.text(font, label, x + (w - font.width(label)) / 2, y + 13, color, false);
            }
        }

        Component user = Hud.t(minecraft.getUser().getName());
        Hud.panel(g, 8, 8, font.width(user) + 28, 20);
        Hud.round(g, 16, 15, 6, 6, 0xFF8FD8B8);
        g.text(font, user, 28, 14, Hud.TEXT, false);
        Component time = Hud.t(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        g.text(font, time, width - font.width(time) - 12, 14, Hud.TEXT, false);
        Component weather = Hud.t(Weather.chip());
        g.text(font, weather, width - font.width(weather) - 12, 26, Hud.MUTED, false);
        g.text(font, Hud.t("Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name() + "  •  Fabric"), 8, height - 14, Hud.MUTED, false);
        String bgLabel = "Фон: " + Ui.BACKGROUNDS[Config.bg];
        int bgw = font.width(Hud.t(bgLabel)) + 16;
        Ui.button(g, font, bgLabel, width - bgw - 8, height - 26, bgw, 16, mouseX >= width - bgw - 8 && mouseX < width - 8 && mouseY >= height - 26 && mouseY < height - 10, false, false);
    }

    private void center(GuiGraphicsExtractor g, String text, int y, int color) {
        Component c = Hud.t(text);
        g.text(font, c, (width - font.width(c)) / 2, y, color, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int bgw = font.width(Hud.t("Фон: " + Ui.BACKGROUNDS[Config.bg])) + 16;
            if (event.x() >= width - bgw - 8 && event.x() < width - 8 && event.y() >= height - 26 && event.y() < height - 10) {
                Config.bg = (Config.bg + 1) % Ui.BACKGROUNDS.length;
                Config.save();
                click(1.1f);
                return true;
            }
            if (event.x() >= 8 && event.x() < 8 + font.width(Hud.t(minecraft.getUser().getName())) + 28 && event.y() >= 8 && event.y() < 28) {
                click(1f);
                Compat.setScreen(minecraft, new AccountScreen(this));
                return true;
            }
            if (event.x() >= width - font.width(Hud.t(Weather.chip())) - 16 && event.y() >= 8 && event.y() < 38) {
                click(1f);
                Compat.setScreen(minecraft, new WeatherScreen(this));
                return true;
            }
            for (int i = 0; i < BUTTONS.length; i++) {
                if (!over(i, event.x(), event.y())) continue;
                click(1f);
                switch (i) {
                    case 0 -> Compat.setScreen(minecraft, new WorldsScreen(this));
                    case 1 -> Compat.setScreen(minecraft, new ServersScreen(this));
                    case 2 -> Compat.setScreen(minecraft, new CubesScreen(this));
                    case 3 -> Compat.setScreen(minecraft, new MenuScreen(this));
                    case 4 -> Compat.setScreen(minecraft, new StoreScreen(this));
                    case 5 -> Compat.setScreen(minecraft, Compat.options(this, minecraft, false));
                    case 6 -> {
                        vanilla = true;
                        Compat.setScreen(minecraft, new TitleScreen());
                    }
                    default -> minecraft.stop();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }
}
