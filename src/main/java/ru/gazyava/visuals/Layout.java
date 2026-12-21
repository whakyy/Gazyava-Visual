package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/** Позиции элементов HUD (доли свободного места) и перетаскивание в чате. */
public enum Layout {
    WATERMARK(0.5f, 0.01f), TARGET(0.68f, 0.62f), ARMOR(0.99f, 0.97f), POTIONS(0.99f, 0.4f),
    COMPASS(0.5f, 0.14f), TOTEMS(0.01f, 0.6f), COMBO(0.5f, 0.72f), FEED(0.01f, 0.25f),
    SESSION(0.01f, 0.5f), SERVER(0.99f, 0.3f), LASTHIT(0.5f, 0.8f),
    ISLAND(0.5f, 0.07f), FTHELPER(0.01f, 0.4f), INFO(0.5f, 0.2f), SPAWNERS(0.99f, 0.55f), RADAR(0.01f, 0.72f);

    public float fx, fy;
    private final float defX, defY;
    private int x, y, w, h;
    private boolean visible;
    private static Layout dragged;
    private static double grabX, grabY;

    Layout(float fx, float fy) {
        this.fx = this.defX = fx;
        this.fy = this.defY = fy;
    }

    void reset() {
        fx = defX;
        fy = defY;
    }

    static void newFrame() {
        for (Layout l : values()) l.visible = false;
    }

    static boolean editing() {
        return Compat.screen(Minecraft.getInstance()) instanceof ChatScreen;
    }

    /** Возвращает левый верхний угол элемента размером ew x eh. */
    int[] place(GuiGraphicsExtractor g, int ew, int eh) {
        Minecraft mc = Minecraft.getInstance();
        int freeW = Math.max(1, Hud.vw(g) - ew), freeH = Math.max(1, Hud.vh(g) - eh);
        if (dragged == this) {
            if (editing()) {
                fx = clamp((float) ((mc.mouseHandler.getScaledXPos(mc.getWindow()) / Hud.hudKInput - grabX) / freeW));
                fy = clamp((float) ((mc.mouseHandler.getScaledYPos(mc.getWindow()) / Hud.hudKInput - grabY) / freeH));
            } else release();
        }
        x = Math.round(fx * freeW);
        y = Math.round(fy * freeH);
        w = ew;
        h = eh;
        visible = true;
        if (editing()) {
            int c = Config.accent(170);
            g.fill(x - 1, y - 2, x + w + 1, y - 1, c);
            g.fill(x - 1, y + h + 1, x + w + 1, y + h + 2, c);
            g.fill(x - 2, y - 1, x - 1, y + h + 1, c);
            g.fill(x + w + 1, y - 1, x + w + 2, y + h + 1, c);
        }
        float e = Hud.intro(fy * 160f + fx * 60f);
        Hud.fade = 0.25f + 0.75f * e;
        if (e >= 1f) return new int[] {x, y};
        // выезжает от края: верхние сверху, нижние снизу, боковые сбоку
        int style = Module.HUD_ANIM.enabled ? Module.HUD_ANIM.mode : 0;
        int dx = Math.round((fx < 0.3f ? -1 : fx > 0.7f ? 1 : 0) * (1f - e) * 36f);
        int dy = Math.round((fy < 0.5f ? -1 : 1) * (1f - e) * 22f);
        if (style == 1) { dx = 0; dy = -Math.round((1f - e) * 44f); }
        else if (style == 2) { dx = 0; dy = Math.round((1f - e) * 44f); }
        else if (style == 3) { dx = -Math.round((1f - e) * 70f); dy = 0; }
        return new int[] {x + dx, y + dy};
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    static boolean press(double mx, double my) {
        mx /= Hud.hudKInput;
        my /= Hud.hudKInput;
        for (Layout l : values()) {
            if (l.visible && mx >= l.x && mx < l.x + l.w && my >= l.y && my < l.y + l.h) {
                dragged = l;
                grabX = mx - l.x;
                grabY = my - l.y;
                return true;
            }
        }
        return false;
    }

    static void release() {
        if (dragged == null) return;
        dragged = null;
        Config.save();
    }
}
