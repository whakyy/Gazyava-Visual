package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;

public class MenuScreen extends Screen {
    private static final int W = 330, H = 226, ROW = 34;
    private static final List<String> CATEGORIES =
        Arrays.stream(Module.values()).map(m -> m.category).distinct().toList();
    private static String selected = CATEGORIES.get(0);
    private static int offsetX, offsetY;

    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;
    private boolean dragging;
    private double grabX, grabY;

    public MenuScreen() {
        super(Component.literal("Gazyava Visual"));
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
        g.fillGradient(0, 0, width, height, 0xA0050510, Config.color(0, 70));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;

        if (Module.MENU_SNOW.enabled) {
            for (int i = 0; i < 90; i++) {
                int x = Math.floorMod(i * 97 + (int) (now / (40 + i % 7 * 9)), Math.max(1, width));
                int y = Math.floorMod(i * 53 + (int) (now / (25 + i % 5 * 11)), Math.max(1, height));
                int size = 1 + i % 2;
                g.fill(x, y, x + size, y + size, Config.color(i * 4, 170));
            }
        }

        // плавное появление: масштаб из центра (клики считаются по конечным координатам)
        float p = Math.min(1f, (now - openedAt) / 250f);
        float scale = 0.85f + 0.15f * (1f - (1f - p) * (1f - p) * (1f - p));
        int x = left(), y = top();
        g.pose().pushMatrix();
        g.pose().translate(x + W / 2f, y + H / 2f);
        g.pose().scale(scale, scale);
        g.pose().translate(-(x + W / 2f), -(y + H / 2f));

        for (int i = 4; i > 0; i--) // свечение
            g.fill(x - i, y - i, x + W + i, y + H + i, Config.color(i * 20, 22));
        g.fill(x, y, x + W, y + H, 0xF00B0B14);
        g.fill(x, y + 24, x + 88, y + H, 0xFF11111D);
        for (int i = 0; i < W; i += 3)
            g.fill(x + i, y + 23, x + Math.min(i + 3, W), y + 25, Config.color(i, 255));
        Hud.wave(g, minecraft, "GAZYAVA VISUAL", x + 10, y + 8);
        g.text(font, "✕", x + W - 16, y + 8, 0xFFFF6677, true);

        for (int i = 0; i < CATEGORIES.size(); i++) {
            String c = CATEGORIES.get(i);
            int cy = y + 32 + i * 24;
            boolean active = c.equals(selected);
            if (active || inside(mouseX, mouseY, x + 5, cy, 78, 20))
                g.fill(x + 5, cy, x + 83, cy + 20, active ? Config.color(0, 90) : 0x30FFFFFF);
            if (active) g.fill(x + 5, cy, x + 7, cy + 20, Config.color(0, 255));
            g.text(font, c, x + 13, cy + 6, 0xFFFFFFFF, true);
        }

        String hint = null;
        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int rx = x + 96, ry = y + 31 + i * ROW;
            boolean hover = inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4);
            m.anim += ((m.enabled ? 1f : 0f) - m.anim) * step;
            g.fill(rx, ry, x + W - 8, ry + ROW - 4, hover ? 0xFF25253A : 0xFF181826);
            g.text(font, m.title, rx + 8, ry + 11, 0xFFFFFFFF, true);
            int sx = x + W - 46, sy = ry + 9;
            g.fill(sx, sy, sx + 28, sy + 12, m.enabled ? Config.color(i * 25, 255) : 0xFF44445A);
            int knob = sx + 2 + Math.round(m.anim * 16);
            g.fill(knob, sy + 2, knob + 8, sy + 10, 0xFFFFFFFF);
            if (hover) hint = m.description;
        }

        int by = y + H - 22;
        g.fill(x + 96, by, x + W - 8, by + 16, Config.color(0, 70));
        g.text(font, "Тема: " + Config.THEMES[Config.theme] + "  ▶", x + 104, by + 4, 0xFFFFFFFF, true);
        g.pose().popMatrix();

        if (hint != null) g.text(font, hint, (width - font.width(hint)) / 2, Math.min(height - 12, y + H + 10), 0xFFFFFFFF, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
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
            if (inside(mx, my, x + 5, y + 32 + i * 24, 78, 20)) { selected = CATEGORIES.get(i); return true; }
        }
        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            if (inside(mx, my, x + 96, y + 31 + i * ROW, W - 104, ROW - 4)) {
                list.get(i).enabled = !list.get(i).enabled;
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
