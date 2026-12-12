package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

/** Своё меню паузы. */
public class PauseMenu extends Screen {
    /** true, пока игрок сам открыл ванильную паузу. */
    static boolean vanilla;
    private static final String[] BUTTONS =
        {"▶ Продолжить", "✦ Misery Client", "♪ TikTok", "⚙ Настройки", "▣ Ванильное", "✕ Выйти из мира"};
    private static final int BW = 200, BH = 24, STEP = 28, PW = 216, PH = 170;
    private final float[] hover = new float[BUTTONS.length];
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;

    public PauseMenu() {
        super(Component.literal("Misery Client"));
    }

    // первая и последняя кнопки на всю ширину, остальные парами
    private int bw(int i) { return i == 0 || i == 5 ? BW : BW / 2 - 2; }
    private int bx(int i) { return (width - BW) / 2 + (i == 2 || i == 4 ? BW / 2 + 2 : 0); }
    private int by(int i) {
        return (height - PH) / 2 + 52 + (i == 0 ? 0 : i < 3 ? 1 : i < 5 ? 2 : 3) * STEP;
    }

    private boolean over(int i, double mx, double my) {
        return mx >= bx(i) && mx < bx(i) + bw(i) && my >= by(i) && my < by(i) + BH;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;
        float p = Math.min(1f, (now - openedAt) / 220f);
        int slide = Math.round((1f - p) * (1f - p) * 18);
        int x = (width - PW) / 2, y = (height - PH) / 2 + slide;
        Hud.round(g, x - 1, y - 1, PW + 2, PH + 2, 0x30FFFFFF);
        Hud.round(g, x, y, PW, PH, 0xF0101015);
        Hud.logo(g, (width - 36) / 2, y + 7, 36, 22);
        Component title = Hud.t("Пауза");
        g.text(font, title, (width - font.width(title)) / 2, y + 34, Hud.MUTED, false);
        for (int i = 0; i < BUTTONS.length; i++) {
            hover[i] += ((over(i, mouseX, mouseY) ? 1f : 0f) - hover[i]) * step;
            int x0 = bx(i), top = by(i) + slide, w = bw(i);
            Hud.round(g, x0, top, w, BH, Hud.mix(i == 0 ? Config.accent(0x60) : 0x20FFFFFF, i == 5 ? 0xFFE0566A : Config.accent(255), hover[i]));
            Component label = Hud.t(BUTTONS[i]);
            g.text(font, label, x0 + (w - font.width(label)) / 2, top + 8,
                Hud.mix(Hud.TEXT, 0xFF0B0B0E, hover[i]), false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (int i = 0; i < BUTTONS.length; i++) {
                if (!over(i, event.x(), event.y())) continue;
                MainMenu.click(1f);
                switch (i) {
                    case 0 -> onClose();
                    case 1 -> Compat.setScreen(minecraft, new MenuScreen(this));
                    case 2 -> Compat.setScreen(minecraft, new TikTokScreen(this));
                    case 3 -> Compat.setScreen(minecraft, Compat.options(this, minecraft, true));
                    case 4 -> {
                        vanilla = true;
                        Compat.setScreen(minecraft, new PauseScreen(true));
                    }
                    default -> minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        Compat.setScreen(minecraft, null);
    }
}
