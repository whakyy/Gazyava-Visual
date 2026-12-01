package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;

public class MenuScreen extends Screen {
    private static final int W = 350, H = 230, ROW = 28, LIST_H = 170, OPT = 16;
    private static final String OPTIONS = "Опции", CONFIGS = "Конфиги";
    private static final List<String> CATEGORIES = java.util.stream.Stream.concat(
        Arrays.stream(Module.values()).map(m -> m.category).distinct(), java.util.stream.Stream.of(OPTIONS, CONFIGS)).toList();
    private static final String[] ACTIONS = {"Набор: Красота", "Набор: Бой", "Набор: Минимум",
        "Выключить всё", "Сбросить позиции"};
    private Opt sliding;
    private static String selected = CATEGORIES.get(0);
    private static int offsetX, offsetY;

    private final Screen parent;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt, popupAt;
    private boolean dragging;
    private long switchedAt;
    private double grabX, grabY;
    private float scroll, scrollTarget;
    private Module popup; // модуль с открытым списком видов
    private int popupX, popupY;
    private int knob = -1; // 0 — размер, 1 — высота

    private boolean binding;

    private int bindY() {
        return popupY + popupHeight(popup) - OPT - 4;
    }

    private int popupHeight(Module m) {
        return (m.modes.length + (m.styled() ? 3 : 0) + 1) * OPT + (m.styled() ? 12 : 8);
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
        super(Component.literal("Gazyava Visual"));
        this.parent = parent;
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    private final SidePanel side = new SidePanel();
    private boolean sideOpen; // на узком экране панель открывается кнопкой поверх меню

    private int sideWidth() { return Math.max(130, Math.min(170, width - W - 12)); }
    private boolean docked() { return width >= W + sideWidth() + 8; }
    private boolean sideShown() { return docked() || sideOpen; }

    private void placeSide() {
        side.place(docked() ? left() + W + 4 : Math.max(0, Math.min(width, left() + W) - sideWidth()),
            top(), sideWidth(), H);
        side.visible(sideShown());
    }

    @Override
    protected void init() {
        for (EditBox box : side.create(font)) addWidget(box);
        placeSide();
        search = new EditBox(font, 0, 0, 108, 12, Component.literal("Поиск"));
        search.setBordered(false);
        search.setMaxLength(30);
        search.setValue(query);
        search.setResponder(value -> {
            query = value.trim().toLowerCase(java.util.Locale.ROOT);
            scroll = scrollTarget = 0;
        });
        addWidget(search);
        placeSearch();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (binding && popup != null) {
            int key = event.key();
            popup.bind = key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_DELETE
                || key == InputConstants.KEY_BACKSPACE ? -1 : key;
            popup.held = true;
            binding = false;
            Config.save();
            return true;
        }
        if (getFocused() instanceof EditBox box && side.owns(box) && sideShown()
                && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            side.submit();
            return true;
        }
        return super.keyPressed(event);
    }

    private int left() { return (width - W - (docked() ? sideWidth() + 4 : 0)) / 2 + offsetX; }
    private int top() { return (height - H) / 2 + offsetY; }

    private EditBox search;
    private String query = "";
    private float tabY = -1; // плавная подсветка вкладки

    private List<Module> shown() {
        if (!query.isEmpty())
            return Arrays.stream(Module.values())
                .filter(m -> (m.title + " " + m.description).toLowerCase(java.util.Locale.ROOT).contains(query)).toList();
        return Arrays.stream(Module.values()).filter(m -> m.category.equals(selected)).toList();
    }

    private boolean options() { return query.isEmpty() && selected.equals(OPTIONS); }

    private void placeSearch() {
        search.setX(left() + 146);
        search.setY(top() + 8);
    }

    private int rowCount() {
        return options() ? Opt.values().length + ACTIONS.length : shown().size();
    }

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

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF0B0B0E : 0x90000000);
        g.fillGradient(0, height / 2, width, height, Config.accent(0), Config.accent(70));
        Backdrop.draw(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Hud.shaped = true;
        try {
            drawMenu(g, mouseX, mouseY, delta);
        } finally {
            Hud.shaped = false;
        }
    }

    private void drawMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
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

        for (int i = 6; i > 0; i--)
            Hud.round(g, x - i, y - i + 2, W + i * 2, H + i * 2, 0x14000000);
        Hud.round(g, x - 2, y - 2, W + 4, H + 4, Config.accent(45));
        Hud.round(g, x - 1, y - 1, W + 2, H + 2, 0x30FFFFFF);
        Hud.round(g, x, y, W, H, 0xF60D0D12);
        g.fillGradient(x + 3, y + 3, x + W - 3, y + 24, Config.accent(48), Config.accent(0));
        Backdrop.line(g, x + 8, y, W - 16);
        Hud.round(g, x + 140, y + 4, 122, 16, search.isFocused() ? 0xFF262630 : 0xFF191920);
        if (search.isFocused()) g.fill(x + 146, y + 19, x + 256, y + 20, Config.accent(255));
        g.fill(x + 8, y + 24, x + W - 8, y + 25, 0x20FFFFFF);
        Hud.logo(g, x + 8, y + 3, 30, 18);
        text(g, "Gazyava Visual", x + 43, y + 7, Hud.TEXT);
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);
        if (!docked()) text(g, "Друзья", x + W - 70, y + 7, Config.accent(255));

        float target = CATEGORIES.indexOf(selected) * 24;
        tabY = tabY < 0 ? target : tabY + (target - tabY) * step;
        int hy = y + 32 + Math.round(tabY);
        Hud.round(g, x + 6, hy, 78, 20, Config.accent(55));
        g.fill(x + 9, hy + 5, x + 11, hy + 15, Config.accent(255));
        for (int i = 0; i < CATEGORIES.size(); i++) {
            String c = CATEGORIES.get(i);
            int cy = y + 32 + i * 24;
            boolean active = c.equals(selected) && query.isEmpty();
            if (!active && inside(mouseX, mouseY, x + 6, cy, 78, 20))
                Hud.round(g, x + 6, cy, 78, 20, 0x10FFFFFF);
            text(g, c, x + 16, cy + 5, active ? Hud.TEXT : Hud.MUTED);
        }
        long on = Arrays.stream(Module.values()).filter(m -> m.enabled).count();
        text(g, "Активно: " + on, x + 12, y + H - 18, Hud.MUTED);

        String hint = null;
        List<Module> list = shown();
        g.enableScissor(x + 94, y + 30, x + W - 6, y + 30 + LIST_H);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float appear = Math.min(1f, Math.max(0f, (now - Math.max(openedAt, switchedAt) - i * 25) / 180f));
            int slide = Math.round((1 - appear) * (1 - appear) * 60);
            int rx = x + 96, ry = y + 30 + i * ROW - Math.round(scroll);
            boolean hover = popup == null && inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4)
                && inside(mouseX, mouseY, rx, y + 30, W - 104, LIST_H);
            m.anim += ((m.enabled ? 1f : 0f) - m.anim) * step;
            g.pose().pushMatrix();
            g.pose().translate(slide, 0);
            if (hover) Hud.round(g, rx - 1, ry - 1, W - 102, ROW - 2, Config.accent(90));
            Hud.round(g, rx, ry, W - 104, ROW - 4, hover || popup == m ? 0xFF23232C : 0xFF17171E);
            if (m.anim > 0.02f) {
                g.fillGradient(rx + 6, ry + 1, rx + W - 110, ry + ROW - 5, Config.accent((int) (34 * m.anim)), Config.accent(0));
                g.fill(rx + 2, ry + 5, rx + 4, ry + ROW - 9, Config.accent((int) (255 * m.anim)));
            }
            text(g, m.bind < 0 ? m.title : m.title + " [" + Extras.keyName(m.bind) + "]", rx + 9, ry + 6, Hud.mix(0xFFB4B4BE, 0xFFFFFFFF, m.anim));
            if (m.modes.length > 0) {
                String mode = m.modes[m.mode] + (popup == m ? "  ▴" : "  ▾");
                text(g, mode, x + W - 46 - font.width(Hud.t(mode)), ry + 6, Hud.MUTED);
            }
            int sx = x + W - 40, sy = ry + 6;
            Hud.round(g, sx, sy, 24, 12, Hud.mix(0xFF3A3A44, Config.accent(255), m.anim));
            Hud.round(g, sx + 2 + Math.round(m.anim * 12), sy + 2, 8, 8, Hud.mix(0xFFEDEDF0, 0xFF111117, m.anim));
            g.pose().popMatrix();
            if (hover) hint = m.description;
        }
        if (list.isEmpty() && !query.isEmpty()) text(g, "Ничего не нашлось", x + 104, y + 38, Hud.MUTED);
        if (options()) drawOptions(g, x, y, mouseX, mouseY);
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
        String shapeName = "Форма: " + Config.SHAPES[Config.shape];
        text(g, shapeName, x + W - 14 - font.width(Hud.t(shapeName)), by + 3, Hud.TEXT);
        g.pose().popMatrix();

        placeSearch();
        search.extractRenderState(g, mouseX, mouseY, delta);
        if (search.getValue().isEmpty() && !search.isFocused()) text(g, "Поиск…", x + 146, y + 8, Hud.MUTED);

        placeSide();
        if (sideShown()) {
            g.nextStratum();
            side.draw(g, font, mouseX, mouseY, delta);
        }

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
                miniSlider(g, popup == Module.SKYFALL ? "Скорость" : "Высота", styleY(1), popup.height);
                int cy = styleY(2);
                Hud.round(g, popupX + 9, cy + 5, 6, 6,
                    0xFF000000 | (popup == Module.SKYFALL && popup.color < 0 && popup.mode < 2
                        ? (popup.mode == 1 ? 0xFFFFFF : 0xA8CCFF) : popup == Module.FRIEND_TAGS && popup.color < 0 ? 0x6BE58A
                        : Config.rgb(popup.color < 0 ? Config.theme : popup.color)));
                text(g, popup.color < 0 ? (popup == Module.FRIEND_TAGS ? "Зелёный (обычный)" : popup == Module.SKYFALL && popup.mode < 2 ? "Обычный" : "Цвет темы") : Config.THEMES[popup.color], popupX + 21, cy + 3, Hud.TEXT);
            }
            text(g, binding ? "Жми клавишу (Esc — убрать)" : "Бинд: " + Extras.keyName(popup.bind),
                popupX + 9, bindY() + 3, binding ? Config.accent(255) : Hud.TEXT);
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
                binding = false;
                Config.save();
                return true;
            }
            if (inside(mx, my, popupX, bindY(), 130, OPT)) {
                binding = true;
                MainMenu.click(1.3f);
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
        if (!docked() && inside(mx, my, x + W - 74, y, 50, 23)) {
            sideOpen = !sideOpen;
            if (!sideOpen) setFocused(null);
            placeSide();
            MainMenu.click(1.1f);
            return true;
        }
        if (sideShown() && side.contains(mx, my)) {
            EditBox box = side.boxAt(mx, my);
            setFocused(box);
            if (box != null) box.mouseClicked(event, doubleClick);
            else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                side.click(mx, my);
                placeSide();
            }
            return true;
        }
        setFocused(null);
        if (popup == null && inside(mx, my, x + 140, y + 4, 122, 16)) {
            setFocused(search);
            return true;
        }
        boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!right && event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);

        List<Module> list = shown();
        if (inside(mx, my, x + 96, y + 30, W - 104, LIST_H)) {
            for (int i = 0; i < list.size(); i++) {
                int ry = y + 30 + i * ROW - Math.round(scroll);
                if (!inside(mx, my, x + 96, ry, W - 104, ROW - 4)) continue;
                Module m = list.get(i);
                if (right) {
                    binding = false;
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
        if (options() && inside(mx, my, x + 96, y + 30, W - 104, LIST_H)) {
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
            if (inside(mx, my, x + 6, y + 32 + i * 24, 78, 20)) {
                if (CATEGORIES.get(i).equals(CONFIGS)) {
                    MainMenu.click(1.1f);
                    minecraft.gui.setScreen(new ConfigScreen(this));
                    return true;
                }
                selected = CATEGORIES.get(i);
                search.setValue("");
                switchedAt = System.currentTimeMillis();
                scroll = scrollTarget = 0;
                MainMenu.click(1.1f);
                return true;
            }
        }
        if (inside(mx, my, x + 222, y + H - 22, W - 230, 16)) {
            Config.shape = (Config.shape + 1) % Config.SHAPES.length;
            MainMenu.click(1.3f);
            Config.save();
            return true;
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
        if (sideShown() && side.contains(mouseX, mouseY)) {
            side.scroll(vertical);
            return true;
        }
        if (popup != null) Config.save();
        popup = null;
        binding = false;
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
