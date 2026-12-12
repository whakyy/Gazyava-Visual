package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;

public class MenuScreen extends Screen {
    private static final int W = 350, H = 230, ROW = 28, LIST_H = 170, OPT = 16;
    private static final String OPTIONS = "Опции", CONFIGS = "Конфиги", ACCOUNTS = "Аккаунты", FRIENDS = "Друзья", MARKS = "Метки", FAV = "Избранное";
    private static final List<String> CATEGORIES = java.util.stream.Stream.concat(
        java.util.stream.Stream.concat(java.util.stream.Stream.of(FAV), Arrays.stream(Module.values()).map(m -> m.category).distinct()), java.util.stream.Stream.of(OPTIONS, FRIENDS, MARKS, ACCOUNTS, CONFIGS)).toList();
    private static final String[] ACTIONS = {"Набор: Красота", "Набор: Бой", "Набор: Минимум", "Набор: FPS",
        "Выключить всё", "Сбросить позиции"};
    private Opt sliding;
    private static String selected = CATEGORIES.get(0);
    private static int offsetX, offsetY;

    private final Screen parent;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt, popupAt;
    private boolean dragging;
    private double grabX, grabY;
    private float scroll, scrollTarget;
    private Module popup; // модуль с открытым списком видов
    private int popupX, popupY;
    private int knob = -1; // 0 — размер, 1 — высота

    private int popupHeight(Module m) {
        return (m.modes.length + (m.styled() ? 3 : 0)) * OPT + (m.styled() ? 12 : 8);
    }

    private int styleY(int row) {
        return popupY + 8 + (popup.modes.length + row) * OPT;
    }

    private void slideStyle(double mx) {
        float v = (float) Math.max(0, Math.min(1, (mx - (popupX + 62)) / 58.0));
        if (knob == 0) popup.size = v;
        else popup.height = v;
    }

    private void miniSlider(GuiGraphicsExtractor g, String label, int y, float v) {
        text(g, label, popupX + 9, y + 3, Hud.MUTED);
        Hud.round(g, popupX + 62, y + 6, 58, 4, 0xFF3A3A44);
        Hud.round(g, popupX + 62 + Math.round(52 * v), y + 4, 8, 8, Config.accent(255));
    }

    public MenuScreen() { this(null); }

    public MenuScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    private int left() { return (width - W) / 2 + offsetX; }
    private int top() { return (height - H) / 2 + offsetY; }

    private net.minecraft.client.gui.components.EditBox search;

    @Override
    protected void init() {
        search = new net.minecraft.client.gui.components.EditBox(font, left() + 150, top() + 4, W - 190, 16, Component.literal("Поиск"));
        search.setMaxLength(24);
        search.setHint(Component.literal("Поиск модулей"));
        search.setResponder(s -> scroll = scrollTarget = 0);
        addWidget(search);
    }

    private List<Module> shown() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(java.util.Locale.ROOT);
        if (!q.isEmpty())
            return Arrays.stream(Module.values()).filter(m -> m.title.toLowerCase(java.util.Locale.ROOT).contains(q)
                || m.description.toLowerCase(java.util.Locale.ROOT).contains(q)).toList();
        if (selected.equals(FAV)) return Arrays.stream(Module.values()).filter(m -> Config.favorites.contains(m.name())).toList();
        return Arrays.stream(Module.values()).filter(m -> m.category.equals(selected)).toList();
    }

    private int rowCount() {
        return selected.equals(OPTIONS) && !searching() ? Opt.values().length + ACTIONS.length : shown().size();
    }

    private boolean searching() { return search != null && !search.getValue().trim().isEmpty(); }

    private float maxScroll() { return Math.max(0, rowCount() * ROW - LIST_H); }

    private void drawOptions(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        Opt[] opts = Opt.values();
        for (int i = 0; i < rowCount(); i++) {
            int rx = x + 96, ry = y + 30 + i * ROW - Math.round(scroll);
            boolean hover = inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4)
                && inside(mouseX, mouseY, rx, y + 30, W - 104, LIST_H);
            Hud.round(g, rx, ry, W - 104, ROW - 4, hover ? 0xFF23232C : 0xFF191920);
            if (i >= opts.length) {
                text(g, ACTIONS[i - opts.length], rx + 9, ry + 6, Hud.TEXT);
                continue;
            }
            Opt o = opts[i];
            text(g, o.title, rx + 9, ry + 6, Hud.TEXT);
            if (o.slider) {
                int sx = x + W - 116;
                Hud.round(g, sx, ry + 10, 100, 4, 0xFF3A3A44);
                if (o == Opt.HUE || o == Opt.HUE2) {
                    for (int px = 0; px < 100; px += 2)
                        g.fill(sx + px, ry + 10, sx + px + 2, ry + 14, 0xFF000000 | Config.hsb(px / 100f));
                } else Hud.round(g, sx, ry + 10, Math.max(4, Math.round(100 * o.value)), 4, Config.accent(255));
                Hud.round(g, sx + Math.round(92 * o.value), ry + 8, 8, 8, 0xFFEDEDF0);
            } else {
                int sx = x + W - 40;
                Hud.round(g, sx, ry + 6, 24, 12, o.on() ? Config.accent(255) : 0xFF3A3A44);
                Hud.round(g, sx + (o.on() ? 14 : 2), ry + 8, 8, 8, o.on() ? 0xFF111117 : 0xFFEDEDF0);
            }
        }
    }

    private void slide(double mx) {
        sliding.value = (float) Math.max(0, Math.min(1, (mx - (left() + W - 116 + 4)) / 92.0));
        if (sliding == Opt.HUE || sliding == Opt.SAT) Config.theme = Config.THEMES.length - 1;
    }

    private void clickOptions(double mx, double my) {
        Opt[] opts = Opt.values();
        for (int i = 0; i < rowCount(); i++) {
            int ry = top() + 30 + i * ROW - Math.round(scroll);
            if (!inside(mx, my, left() + 96, ry, W - 104, ROW - 4)) continue;
            if (i >= opts.length) {
                int action = i - opts.length, presets = Preset.values().length;
                if (action < presets) Preset.values()[action].apply();
                else if (action == presets) for (Module m : Module.values()) m.enabled = false;
                else for (Layout l : Layout.values()) l.reset();
            } else if (opts[i].slider) {
                sliding = opts[i];
                slide(mx);
            } else {
                opts[i].value = opts[i].on() ? 0f : 1f;
            }
            MainMenu.click(1.1f);
            Config.save();
        }
    }

    private static int tint(int alpha) { return (alpha << 24) | (Config.accent(255) & 0xFFFFFF); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) {
            g.fillGradient(0, 0, width, height, 0xFF0B0B0F, 0xFF120F1A);
            g.fillGradient(0, 0, width, height / 2, tint(0x26), 0x00000000);
        } else {
            g.fillGradient(0, 0, width, height, 0x90000000, 0xC8000000);
            g.fillGradient(0, height / 2, width, height, 0x00000000, tint(0x28));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;
        scroll += (scrollTarget - scroll) * step;

        float p = Math.min(1f, (now - openedAt) / 250f);
        float zoom = 0.9f + 0.1f * (1f - (1f - p) * (1f - p) * (1f - p));
        int x = left(), y = top();
        g.pose().pushMatrix();
        g.pose().translate(x + W / 2f, y + H / 2f);
        g.pose().scale(zoom, zoom);
        g.pose().translate(-(x + W / 2f), -(y + H / 2f));

        for (int i = 6; i >= 2; i--) Hud.round(g, x - i, y - i, W + 2 * i, H + 2 * i, tint(0x0A));
        Hud.round(g, x - 1, y - 1, W + 2, H + 2, tint(0x50));
        Hud.round(g, x, y, W, H, 0xF70F0F14);
        g.fillGradient(x + 4, y + 1, x + W - 4, y + 36, tint(0x22), 0x00000000);
        g.fill(x + 8, y + 24, x + W - 8, y + 25, tint(0x60));
        Hud.logo(g, x + 8, y + 3, 30, 18);
        text(g, "Misery Client", x + 43, y + 7, Hud.TEXT);
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);

        for (int i = 0; i < CATEGORIES.size(); i++) {
            String c = CATEGORIES.get(i);
            int cy = y + 30 + i * 17;
            boolean active = c.equals(selected);
            if (active || inside(mouseX, mouseY, x + 6, cy, 78, 16))
                Hud.round(g, x + 6, cy, 78, 16, active ? tint(0x34) : 0x14FFFFFF);
            if (active) g.fill(x + 9, cy + 4, x + 11, cy + 12, Config.accent(255));
            text(g, c, x + 16, cy + 4, active ? Hud.TEXT : Hud.MUTED);
        }
        long on = Arrays.stream(Module.values()).filter(m -> m.enabled).count();
        text(g, "Активно: " + on, x + 12, y + H - 18, Hud.MUTED);

        String hint = null;
        List<Module> list = shown();
        g.enableScissor(x + 94, y + 30, x + W - 6, y + 30 + LIST_H);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int rx = x + 96, ry = y + 30 + i * ROW - Math.round(scroll);
            boolean hover = popup == null && inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4)
                && inside(mouseX, mouseY, rx, y + 30, W - 104, LIST_H);
            m.anim += ((m.enabled ? 1f : 0f) - m.anim) * step;
            Hud.round(g, rx, ry, W - 104, ROW - 4,
                Hud.mix(hover || popup == m ? 0xFF23232C : 0xFF191920, Config.accent(255), m.anim * 0.12f));
            if (m.anim > 0.02f) g.fill(rx + 1, ry + 5, rx + 3, ry + ROW - 9, Config.accent(Math.round(255 * m.anim)));
            boolean fav = Config.favorites.contains(m.name());
            text(g, fav ? "★" : "☆", rx + 7, ry + 6, fav ? Config.accent(255) : Hud.MUTED);
            text(g, m.title, rx + 20, ry + 6, Hud.mix(Hud.MUTED, Hud.TEXT, hover ? 1f : Math.max(0.55f, m.anim)));
            if (m.modes.length > 0) {
                String mode = m.modes[m.mode] + (popup == m ? "  ▴" : "  ▾");
                text(g, mode, x + W - 46 - font.width(Hud.t(mode)), ry + 6, Hud.MUTED);
            }
            int sx = x + W - 40, sy = ry + 6;
            if (m.anim > 0.02f) Hud.round(g, sx - 2, sy - 2, 28, 16, Config.accent(Math.round(60 * m.anim)));
            Hud.round(g, sx, sy, 24, 12, Hud.mix(0xFF3A3A44, Config.accent(255), m.anim));
            Hud.round(g, sx + 2 + Math.round(m.anim * 12), sy + 2, 8, 8, Hud.mix(0xFFEDEDF0, 0xFF111117, m.anim));
            if (hover) hint = m.description;
        }
        if (selected.equals(OPTIONS) && !searching()) drawOptions(g, x, y, mouseX, mouseY);
        if (list.isEmpty() && !selected.equals(OPTIONS)) text(g, selected.equals(FAV) && !searching() ? "Нажми ☆ у модуля, чтобы закрепить" : "Ничего не найдено", x + 104, y + 40, Hud.MUTED);
        g.disableScissor();
        if (maxScroll() > 0) {
            int bar = Math.max(20, (int) (LIST_H * LIST_H / (LIST_H + maxScroll())));
            g.fill(x + W - 5, y + 30 + (int) ((LIST_H - bar) * scroll / maxScroll()), x + W - 3,
                y + 30 + (int) ((LIST_H - bar) * scroll / maxScroll()) + bar, 0x60FFFFFF);
        }

        int by = y + H - 22;
        Hud.round(g, x + 96, by, W - 104, 16, 0xFF191920);
        Hud.round(g, x + 103, by + 5, 6, 6, Config.accent(255));
        text(g, "Цвет: " + Config.THEMES[Config.theme], x + 115, by + 3, Hud.MUTED);
        g.pose().popMatrix();
        search.setX(x + 150);
        search.setY(y + 4);
        search.extractRenderState(g, mouseX, mouseY, delta);

        if (popup != null) {
            g.nextStratum();
            float k = Math.min(1f, (now - popupAt) / 160f);
            int full = popupHeight(popup);
            int ph = Math.max(12, Math.round(full * (1f - (1f - k) * (1f - k))));
            Hud.round(g, popupX - 1, popupY - 1, 132, ph + 2, 0x50FFFFFF);
            Hud.round(g, popupX, popupY, 130, ph, 0xFF15151B);
            g.enableScissor(popupX, popupY, popupX + 130, popupY + ph);
            for (int i = 0; i < popup.modes.length; i++) {
                int oy = popupY + 4 + i * OPT;
                if (inside(mouseX, mouseY, popupX + 3, oy, 124, OPT))
                    Hud.round(g, popupX + 3, oy, 124, OPT, 0x20FFFFFF);
                if (popup.mode == i) Hud.round(g, popupX + 9, oy + 5, 6, 6, Config.accent(255));
                text(g, popup.modes[i], popupX + 21, oy + 3, popup.mode == i ? Hud.TEXT : Hud.MUTED);
            }
            if (popup.styled()) {
                g.fill(popupX + 8, styleY(0) - 3, popupX + 122, styleY(0) - 2, 0x30FFFFFF);
                miniSlider(g, popup == Module.TRAIL ? "Толщина" : popup == Module.CAPE || popup == Module.SCARF ? "Длина" : "Размер", styleY(0), popup.size);
                miniSlider(g, "Высота", styleY(1), popup.height);
                int cy = styleY(2);
                Hud.round(g, popupX + 9, cy + 5, 6, 6,
                    0xFF000000 | Config.rgb(popup.color < 0 ? Config.theme : popup.color));
                text(g, popup.color < 0 ? "Цвет темы" : Config.THEMES[popup.color], popupX + 21, cy + 3, Hud.TEXT);
            }
            g.disableScissor();
        } else if (hint != null) {
            Component c = Hud.t(hint);
            g.text(font, c, (width - font.width(c)) / 2, Math.min(height - 12, y + H + 6), Hud.TEXT, true);
        }
        Hud.toasts(g, minecraft);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int x = left(), y = top();
        if (popup != null) {
            if (!inside(mx, my, popupX, popupY, 130, popupHeight(popup))) {
                popup = null; // клик мимо закрывает список
                Config.save();
                return true;
            }
            for (int i = 0; i < popup.modes.length; i++) {
                if (inside(mx, my, popupX + 3, popupY + 4 + i * OPT, 124, OPT)) {
                    popup.mode = i;
                    popup.enabled = true;
                    MainMenu.click(1.2f);
                }
            }
            if (popup.styled()) {
                for (int row = 0; row < 2; row++) {
                    if (inside(mx, my, popupX, styleY(row), 130, OPT)) {
                        knob = row;
                        slideStyle(mx);
                    }
                }
                if (inside(mx, my, popupX, styleY(2), 130, OPT)) {
                    popup.color = popup.color + 1 >= Config.THEMES.length ? -1 : popup.color + 1;
                    MainMenu.click(1.1f);
                }
            }
            Config.save();
            return true;
        }
        boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!right && event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);

        if (inside(mx, my, x + 150, y + 4, W - 190, 16)) return super.mouseClicked(event, doubleClick);
        search.setFocused(false);
        List<Module> list = shown();
        if (inside(mx, my, x + 96, y + 30, W - 104, LIST_H)) {
            for (int i = 0; i < list.size(); i++) {
                int ry = y + 30 + i * ROW - Math.round(scroll);
                if (!inside(mx, my, x + 96, ry, W - 104, ROW - 4)) continue;
                Module m = list.get(i);
                if (!right && inside(mx, my, x + 96, ry, 18, ROW - 4)) {
                    if (!Config.favorites.remove(m.name())) Config.favorites.add(m.name());
                    MainMenu.click(1.3f);
                    Config.save();
                    return true;
                }
                if (right) {
                    if (m.modes.length == 0) return true;
                    popup = m;
                    popupAt = System.currentTimeMillis();
                    int full = popupHeight(m);
                    popupX = x + W - 140;
                    popupY = ry + ROW - 2;
                    if (popupY + full > height - 4) popupY = Math.max(4, ry - full - 2);
                    MainMenu.click(1.4f);
                } else {
                    m.enabled = !m.enabled;
                    MainMenu.click(m.enabled ? 1.25f : 0.9f);
                    Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
                    Config.save();
                }
                return true;
            }
        }
        if (right) return true;
        if (selected.equals(OPTIONS) && !searching() && inside(mx, my, x + 96, y + 30, W - 104, LIST_H)) {
            clickOptions(mx, my);
            return true;
        }
        if (inside(mx, my, x + W - 22, y, 22, 23)) { onClose(); return true; }
        if (inside(mx, my, x, y, W, 24)) {
            dragging = true;
            grabX = mx - offsetX;
            grabY = my - offsetY;
            return true;
        }
        for (int i = 0; i < CATEGORIES.size(); i++) {
            if (inside(mx, my, x + 6, y + 30 + i * 17, 78, 16)) {
                if (CATEGORIES.get(i).equals(FRIENDS) || CATEGORIES.get(i).equals(MARKS)) {
                    MainMenu.click(1.1f);
                    Compat.setScreen(minecraft, new SocialScreen(this, CATEGORIES.get(i).equals(MARKS)));
                    return true;
                }
                if (CATEGORIES.get(i).equals(ACCOUNTS)) {
                    MainMenu.click(1.1f);
                    Compat.setScreen(minecraft, new AccountScreen(this));
                    return true;
                }
                if (CATEGORIES.get(i).equals(CONFIGS)) {
                    MainMenu.click(1.1f);
                    Compat.setScreen(minecraft, new ConfigScreen(this));
                    return true;
                }
                selected = CATEGORIES.get(i);
                scroll = scrollTarget = 0;
                MainMenu.click(1.1f);
                return true;
            }
        }
        if (inside(mx, my, x + 96, y + H - 22, W - 104, 16)) {
            Config.theme = (Config.theme + 1) % Config.THEMES.length;
            MainMenu.click(1.1f);
            Config.save();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (popup != null) Config.save();
        popup = null;
        knob = -1;
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * ROW));
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (knob >= 0 && popup != null) {
            slideStyle(event.x());
            return true;
        }
        if (sliding != null) {
            slide(event.x());
            return true;
        }
        if (!dragging) return super.mouseDragged(event, dx, dy);
        offsetX = (int) (event.x() - grabX);
        offsetY = (int) (event.y() - grabY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        if (knob >= 0) {
            knob = -1;
            Config.save();
        }
        if (sliding != null) {
            sliding = null;
            Config.save();
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
