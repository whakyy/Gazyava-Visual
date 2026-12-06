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
        {"Продолжить", "Misery Client", "Настройки", "Ванильное меню", "Выйти из мира"};
    private static final int BW = 170, BH = 22, STEP = 26, PW = 194, PH = 190;
    private final float[] hover = new float[BUTTONS.length];
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;

    public PauseMenu() {
        super(Component.literal("Misery Client"));
    }

    private int by(int i) {
        return (height - PH) / 2 + 52 + i * STEP;
    }

    private boolean over(int i, double mx, double my) {
        int x = (width - BW) / 2;
        return mx >= x && mx < x + BW && my >= by(i) && my < by(i) + BH;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x90000000);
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
            int bx = (width - BW) / 2, top = by(i) + slide;
            Hud.round(g, bx, top, BW, BH, Hud.mix(0x20FFFFFF, i == 0 ? Config.accent(255) : 0xFFEDEDF0, hover[i]));
            Component label = Hud.t(BUTTONS[i]);
            g.text(font, label, (width - font.width(label)) / 2, top + 6,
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
                    case 2 -> Compat.setScreen(minecraft, Compat.options(this, minecraft, true));
                    case 3 -> {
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
