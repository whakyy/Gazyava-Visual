package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Общая основа игр: плавное появление, время кадра, текст и кнопки. */
abstract class GameScreen extends Screen {
    protected final Screen parent;
    protected final long openedAt = System.currentTimeMillis();
    private long last = System.nanoTime();

    GameScreen(String title, Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt);

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fillGradient(0, 0, width, height, 0xFF0C0B12, 0xFF17132A);
        g.fillGradient(0, 0, width, height / 2, Config.accent(0x22), 0x00000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        float k = ease((System.currentTimeMillis() - openedAt) / 260f);
        g.pose().pushMatrix();
        g.pose().translate(0, (1 - k) * 16);
        draw(g, mouseX, mouseY, dt);
        g.pose().popMatrix();
    }

    static float ease(float p) {
        p = Math.max(0, Math.min(1, p));
        return 1 - (1 - p) * (1 - p) * (1 - p);
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, true);
    }

    void center(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        text(g, s, x - font.width(Hud.t(s)) / 2, y, color);
    }

    void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, int mouseX, int mouseY, boolean primary) {
        Ui.button(g, font, label, x, y, w, h, in(mouseX, mouseY, x, y, w, h), primary, false);
    }
}
