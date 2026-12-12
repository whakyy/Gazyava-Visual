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
        {"Одиночная игра", "Сетевая игра", "Моды, паки, шейдеры", "Misery Client", "Настройки", "Ванильное меню", "Выйти"};
    private static final int BW = 190, BH = 22, GAP = 4;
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

    // кнопки в две колонки, чтобы помещалось при любом масштабе
    private int bx(int i) {
        if (i < 3) return (width - BW) / 2;
        return width / 2 + (i % 2 == 1 ? -BW / 2 : 2);
    }

    private int by(int i) {
        int top = Math.max(94, height / 2 - 30);
        int row = i < 3 ? i : 3 + (i - 3) / 2;
        return top + row * (BH + GAP);
    }

    private int bw(int i) {
        return i < 3 ? BW : BW / 2 - 2;
    }

    private boolean over(int i, double mx, double my) {
        return mx >= bx(i) && mx < bx(i) + bw(i) && my >= by(i) && my < by(i) + BH;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fillGradient(0, 0, width, height, 0xFF17171C, 0xFF050506);
        long t = System.currentTimeMillis();
        int a1 = 0x30 + (int) (0x20 * Math.sin(t / 2300.0)), a2 = 0x30 + (int) (0x20 * Math.cos(t / 3100.0));
        int sweep = (int) ((t / 14) % (width + 200)) - 100;
        g.fillGradient(0, 0, width, height / 2, (a1 << 24) | (Config.accent(255) & 0xFFFFFF), 0x00000000);
        g.fillGradient(0, height / 2, width, height, 0x00000000, (a2 << 24) | (Config.accent(255) & 0xFFFFFF));
        g.fillGradient(sweep, 0, sweep + 60, height, 0x00FFFFFF, 0x0CFFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;

        // мягкие медленные огоньки
        for (int i = 0; i < 26; i++) {
            int size = 2 + i % 3;
            int x = Math.floorMod(i * 131 + (int) (now / (90 + i % 5 * 25)), width + 20) - 10;
            int y = height - Math.floorMod(i * 79 + (int) (now / (60 + i % 7 * 15)), height + 20) + 10;
            int alpha = 20 + (int) (30 * (1 + Math.sin(now / 900.0 + i)));
            Hud.round(g, x, y, size, size, alpha << 24 | 0xFFFFFF);
        }

        int logoY = Math.max(4, by(0) - 88 + (int) Math.round(Math.sin(now / 1100.0) * 2));
        Hud.logo(g, (width - 110) / 2, logoY, 110, 68);
        center(g, "M I S E R Y   C L I E N T", Math.max(78, by(0) - 14), Hud.TEXT);

        for (int i = 0; i < BUTTONS.length; i++) {
            float p = Math.max(0f, Math.min(1f, (now - openedAt - i * 60L) / 350f));
            float ease = 1f - (1f - p) * (1f - p) * (1f - p);
            hover[i] += ((over(i, mouseX, mouseY) ? 1f : 0f) - hover[i]) * step;
            int x = bx(i), y = by(i) + Math.round((1f - ease) * 40) - Math.round(hover[i]);
            int a = (int) (ease * 255);
            if (a < 8) continue;
            Hud.round(g, x, y, bw(i), BH, Hud.mix((a * 38 / 255) << 24 | 0xFFFFFF, a << 24 | 0xEDEDF0, hover[i]));
            int color = Hud.mix(a << 24 | 0xEDEDF0, a << 24 | 0x0B0B0E, hover[i]);
            Component label = Hud.t(BUTTONS[i]);
            g.text(font, label, x + (bw(i) - font.width(label)) / 2, y + 6, color, false);
        }

        Component user = Hud.t(minecraft.getUser().getName());
        Hud.panel(g, 8, 8, font.width(user) + 28, 20);
        Hud.round(g, 16, 15, 6, 6, 0xFF8FD8B8);
        g.text(font, user, 28, 14, Hud.TEXT, false);
        Component time = Hud.t(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        g.text(font, time, width - font.width(time) - 12, 14, Hud.TEXT, false);
        g.text(font, Hud.t("Minecraft 26.3  •  Fabric"), 8, height - 14, Hud.MUTED, false);
    }

    private void center(GuiGraphicsExtractor g, String text, int y, int color) {
        Component c = Hud.t(text);
        g.text(font, c, (width - font.width(c)) / 2, y, color, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (event.x() >= 8 && event.x() < 8 + font.width(Hud.t(minecraft.getUser().getName())) + 28 && event.y() >= 8 && event.y() < 28) {
                click(1f);
                Compat.setScreen(minecraft, new AccountScreen(this));
                return true;
            }
            for (int i = 0; i < BUTTONS.length; i++) {
                if (!over(i, event.x(), event.y())) continue;
                click(1f);
                switch (i) {
                    case 0 -> Compat.setScreen(minecraft, new SelectWorldScreen(this));
                    case 1 -> Compat.setScreen(minecraft, new JoinMultiplayerScreen(this));
                    case 2 -> Compat.setScreen(minecraft, new StoreScreen(this));
                    case 3 -> Compat.setScreen(minecraft, new MenuScreen(this));
                    case 4 -> Compat.setScreen(minecraft, Compat.options(this, minecraft, false));
                    case 5 -> {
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
