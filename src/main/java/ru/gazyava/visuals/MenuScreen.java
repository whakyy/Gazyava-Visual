package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;

public class MenuScreen extends Screen {
    private static final int W = 330, H = 226, ROW = 28;
    private static final List<String> CATEGORIES =
        Arrays.stream(Module.values()).map(m -> m.category).distinct().toList();
    private static String selected = CATEGORIES.get(0);
    private static int offsetX, offsetY;

    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;
    private boolean dragging;
    private double grabX, grabY;

    private final Screen parent;

    public MenuScreen() {
        this(null);
    }

    public MenuScreen(Screen parent) {
        super(Component.literal("Gazyava Visual"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private int left() { return (width - W) / 2 + offsetX; }
    private int top() { return (height - H) / 2 + offsetY; }

    private List<Module> shown() {
        return Arrays.stream(Module.values()).filter(m -> m.category.equals(selected)).toList();
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) g.fill(0, 0, width, height, 0xFF0B0B0E);
        else g.fill(0, 0, width, height, 0x80000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;

        // плавное появление: масштаб из центра (клики считаются по конечным координатам)
        float p = Math.min(1f, (now - openedAt) / 250f);
        float scale = 0.85f + 0.15f * (1f - (1f - p) * (1f - p) * (1f - p));
        int x = left(), y = top();
        g.pose().pushMatrix();
        g.pose().translate(x + W / 2f, y + H / 2f);
        g.pose().scale(scale, scale);
        g.pose().translate(-(x + W / 2f), -(y + H / 2f));

        Hud.round(g, x, y, W, H, 0xF4111117);
        g.fill(x + 8, y + 24, x + W - 8, y + 25, 0x20FFFFFF);
        Hud.logo(g, x + 8, y + 3, 30, 18);
        g.text(font, Hud.t("Gazyava Visual"), x + 43, y + 7, Hud.TEXT, false);
        g.text(font, Hud.t("✕"), x + W - 16, y + 9, Hud.MUTED, false);

        for (int i = 0; i < CATEGORIES.size(); i++) {
            String c = CATEGORIES.get(i);
            int cy = y + 32 + i * 24;
            boolean active = c.equals(selected);
            if (active || inside(mouseX, mouseY, x + 5, cy, 78, 20))
                Hud.round(g, x + 6, cy, 78, 20, active ? 0x22FFFFFF : 0x10FFFFFF);
            if (active) g.fill(x + 9, cy + 6, x + 11, cy + 14, Config.accent(255));
            g.text(font, Hud.t(c), x + 16, cy + 6, active ? Hud.TEXT : Hud.MUTED, false);
        }

        String hint = null;
        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int rx = x + 96, ry = y + 31 + i * ROW;
            boolean hover = inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4);
            m.anim += ((m.enabled ? 1f : 0f) - m.anim) * step;
            Hud.round(g, rx, ry, W - 104, ROW - 4, hover ? 0xFF22222A : 0xFF1A1A21);
            g.text(font, Hud.t(m.title), rx + 9, ry + 8, Hud.TEXT, false);
            if (m.modes.length > 0) {
                String mode = m.modes[m.mode];
                g.text(font, Hud.t(mode), x + W - 48 - font.width(Hud.t(mode)), ry + 8, Hud.MUTED, false);
            }
            int sx = x + W - 42, sy = ry + 6;
            Hud.round(g, sx, sy, 24, 12, Hud.mix(0xFF3A3A44, Config.accent(255), m.anim));
            int knob = sx + 2 + Math.round(m.anim * 12);
            Hud.round(g, knob, sy + 2, 8, 8, Hud.mix(0xFFEDEDF0, 0xFF111117, m.anim));
            if (hover) hint = m.description;
        }

        int by = y + H - 22;
        Hud.round(g, x + 96, by, W - 104, 16, 0xFF1A1A21);
        Hud.round(g, x + 103, by + 5, 6, 6, Config.accent(255));
        g.text(font, Hud.t("Цвет: " + Config.THEMES[Config.theme]), x + 115, by + 4, Hud.MUTED, false);
        g.pose().popMatrix();

        if (hint != null) g.text(font, Hud.t(hint), (width - font.width(Hud.t(hint))) / 2, Math.min(height - 12, y + H + 8), Hud.TEXT, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            List<Module> rows = shown();
            for (int i = 0; i < rows.size(); i++) {
                Module m = rows.get(i);
                if (m.modes.length > 0 && inside(event.x(), event.y(), left() + 96, top() + 31 + i * ROW, W - 104, ROW - 4)) {
                    m.mode = (m.mode + 1) % m.modes.length;
                    Config.save();
                    return true;
                }
            }
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int x = left(), y = top();
        if (inside(mx, my, x + W - 22, y, 22, 23)) { onClose(); return true; }
        if (inside(mx, my, x, y, W, 24)) {
            dragging = true;
            grabX = mx - offsetX;
            grabY = my - offsetY;
            return true;
        }
        for (int i = 0; i < CATEGORIES.size(); i++) {
            if (inside(mx, my, x + 5, y + 32 + i * 24, 78, 20)) { selected = CATEGORIES.get(i); MainMenu.click(1.1f); return true; }
        }
        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            if (inside(mx, my, x + 96, y + 31 + i * ROW, W - 104, ROW - 4)) {
                Module m = list.get(i);
                m.enabled = !m.enabled;
                MainMenu.click(m.enabled ? 1.25f : 0.9f);
                Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
                Config.save();
                return true;
            }
        }
        if (inside(mx, my, x + 96, y + H - 22, W - 104, 16)) {
            Config.theme = (Config.theme + 1) % Config.THEMES.length;
            Config.save();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        offsetX = (int) (event.x() - grabX);
        offsetY = (int) (event.y() - grabY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
