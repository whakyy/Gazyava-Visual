package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;

public class MenuScreen extends Screen {
    private static final int W = 380, H = 244, ROW = 30, LIST_H = 182, OPT = 16, CW = 135, CH = 40, STEP = 44;
    private static final String OPTIONS = "Опции", CONFIGS = "Конфиги", ACCOUNTS = "Аккаунты", FRIENDS = "Друзья", MARKS = "Метки", WEATHER = "Погода", GAME = "Игры", TUBE = "Ютуб", FAV = "Избранное";
    private static final List<String> CATEGORIES = java.util.stream.Stream.concat(
        java.util.stream.Stream.concat(java.util.stream.Stream.of(FAV), Arrays.stream(Module.values()).map(m -> m.category).distinct()), java.util.stream.Stream.of(OPTIONS)).toList();
    private static final List<String> DOCK = List.of(TUBE, WEATHER, GAME, FRIENDS, MARKS, ACCOUNTS, CONFIGS);
    private static final String[] ICONS = {"★", "▤", "✦", "♛", "⚔", "»", "☀", "⚡", "⚙"};
    private boolean pending, scrolling;
    private long switchedAt = System.currentTimeMillis();
    private float markY = -1;
    private double pressX, pressY;
    private float pressScroll;
    private static final String[] ACTIONS = {"Набор: Красота", "Набор: Бой", "Набор: Минимум", "Набор: FPS",
        "Выключить всё", "Сбросить позиции", "Клавиша меню"};
    private boolean binding;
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

    /** Уменьшает окно, если экран телефона меньше него. */
    private float fitK() { return Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / H)); }
    private double ux(double mx) { return width / 2.0 + (mx - width / 2.0) / fitK(); }
    private double uy(double my) { return height / 2.0 + (my - height / 2.0) / fitK(); }

    private static String clean(String description) {
        return description.replaceAll("\\.?\\s*ПКМ:.*$", "");
    }

    private int left() { return (width - W) / 2 + offsetX; }
    private int top() { return (height - H) / 2 + offsetY; }

    private net.minecraft.client.gui.components.EditBox search;

    @Override
    protected void init() {
        search = new net.minecraft.client.gui.components.EditBox(font, left() + 140, top() + 4, W - 214, 16, Component.literal("Поиск"));
        search.setMaxLength(24);
        search.setHint(Component.literal("Поиск модулей"));
        search.setResponder(s -> scroll = scrollTarget = 0);
        addWidget(search);
        offsetX = offsetY = 0;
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

    private float maxScroll() {
        boolean options = selected.equals(OPTIONS) && !searching();
        return Math.max(0, (options ? rowCount() * ROW : (rowCount() + 1) / 2 * STEP) - LIST_H);
    }

    private int cardX(int i) { return left() + 96 + i % 2 * (CW + 6); }
    private int cardY(int i) { return top() + 31 + i / 2 * STEP - Math.round(scroll); }
    private String modeLabel(Module m) { return m.modes.length > 0 ? Ui.fit(font, m.modes[m.mode], 70) + " ▾" : ""; }

    private void drawOptions(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        Opt[] opts = Opt.values();
        for (int i = 0; i < rowCount(); i++) {
            int rx = x + 96, ry = y + 30 + i * ROW - Math.round(scroll);
            boolean hover = inside(mouseX, mouseY, rx, ry, W - 104, ROW - 4)
                && inside(mouseX, mouseY, rx, y + 30, W - 104, LIST_H);
            Hud.round(g, rx, ry, W - 104, ROW - 4, hover ? 0xFF23232C : 0xFF191920);
            if (i >= opts.length) {
                String label = ACTIONS[i - opts.length];
                if (i == rowCount() - 1)
                    label = binding ? "Нажми новую клавишу (Esc — отмена)"
                        : label + ": " + GazyavaVisual.menuKey.getTranslatedKeyMessage().getString();
                text(g, label, rx + 9, ry + 6, binding && i == rowCount() - 1 ? Config.accent(255) : Hud.TEXT);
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

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (!binding) return super.keyPressed(event);
        binding = false;
        if (event.key() != InputConstants.KEY_ESCAPE && event.key() > 0) {
            GazyavaVisual.menuKey.setKey(InputConstants.getKey(event));
            net.minecraft.client.KeyMapping.resetMapping();
            minecraft.options.save();
        }
        return true;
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
                else if (action == presets + 1) for (Layout l : Layout.values()) l.reset();
                else binding = true;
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
        float k0 = fitK();
        mouseX = (int) ux(mouseX);
        mouseY = (int) uy(mouseY);
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, height / 2f);
        g.pose().scale(k0, k0);
        g.pose().translate(-width / 2f, -height / 2f);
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

        Hud.round(g, x + 6, y + 29, 80, H - 66, 0x10FFFFFF);
        float target = y + 31 + CATEGORIES.indexOf(selected) * 20;
        markY = markY < 0 || Math.abs(markY - target) > H ? target : markY + (target - markY) * step;
        Hud.round(g, x + 8, Math.round(markY), 76, 19, tint(0x48));
        g.fill(x + 8, Math.round(markY) + 5, x + 10, Math.round(markY) + 14, Config.accent(255));
        for (int i = 0; i < CATEGORIES.size(); i++) {
            String c = CATEGORIES.get(i);
            int cy = y + 31 + i * 20;
            boolean active = c.equals(selected);
            if (!active && inside(mouseX, mouseY, x + 8, cy, 76, 19)) Hud.round(g, x + 8, cy, 76, 19, 0x18FFFFFF);
            text(g, ICONS[i % ICONS.length], x + 13, cy + 5, active ? Config.accent(255) : Hud.MUTED);
            text(g, Ui.fit(font, c, 58), x + 25, cy + 5, active ? Hud.TEXT : Hud.MUTED);
        }
        long on = Arrays.stream(Module.values()).filter(m -> m.enabled).count();
        text(g, "Вкл: " + on, x + W - 66, y + 7, Config.accent(255));
        int dw = (W - 12 - (DOCK.size() - 1) * 4) / DOCK.size();
        for (int i = 0; i < DOCK.size(); i++) {
            int dx = x + 6 + i * (dw + 4), dy = y + H - 30;
            Ui.button(g, font, DOCK.get(i), dx, dy, dw, 24, inside(mouseX, mouseY, dx, dy, dw, 24), i < 2, false);
        }

        List<Module> list = shown();
        g.enableScissor(x + 90, y + 30, x + W - 6, y + 30 + LIST_H);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            m.anim += ((m.enabled ? 1f : 0f) - m.anim) * step;
            float in = Math.max(0f, Math.min(1f, (now - switchedAt - Math.min(i, 10) * 30L) / 220f));
            int cx = cardX(i), cy = cardY(i) + Math.round((1 - in) * (1 - in) * 30);
            if (cy > y + 30 + LIST_H || cy + CH < y + 30) continue; // за краем списка не рисуем
            boolean hover = popup == null && inside(mouseX, mouseY, cx, cy, CW, CH)
                && inside(mouseX, mouseY, cx, y + 30, CW, LIST_H);
            if (hover) cy--;
            if (m.anim > 0.02f) Hud.round(g, cx - 1, cy - 1, CW + 2, CH + 2, Config.accent(Math.round(170 * m.anim)));
            else if (hover) Hud.round(g, cx - 1, cy - 1, CW + 2, CH + 2, 0x40FFFFFF);
            Hud.round(g, cx, cy, CW, CH, Hud.mix(hover || popup == m ? 0xFF23232E : 0xFF17171F, Config.accent(255), m.anim * 0.14f));
            if (m.anim > 0.02f) g.fillGradient(cx + 4, cy + 1, cx + CW - 4, cy + 18, Config.accent(Math.round(60 * m.anim)), 0x00000000);
            boolean fav = Config.favorites.contains(m.name());
            text(g, fav ? "★" : "☆", cx + CW - 13, cy + 5, fav ? Config.accent(255) : 0xFF5C5C68);
            text(g, Ui.fit(font, m.title, CW - 26), cx + 8, cy + 5, Hud.mix(Hud.MUTED, Hud.TEXT, hover ? 1f : Math.max(0.75f, m.anim)));
            text(g, Ui.fit(font, clean(m.description), CW - 14), cx + 8, cy + 16, 0xFF74748A);
            String mode = modeLabel(m);
            if (!mode.isEmpty()) {
                Hud.round(g, cx + 6, cy + 26, font.width(Hud.t(mode)) + 10, 12, popup == m ? tint(0x70) : 0x1CFFFFFF);
                text(g, mode, cx + 11, cy + 28, Hud.TEXT);
            }
            int sx = cx + CW - 30, sy = cy + 27;
            if (m.anim > 0.02f) Hud.round(g, sx - 2, sy - 2, 28, 14, Config.accent(Math.round(60 * m.anim)));
            Hud.round(g, sx, sy, 24, 10, Hud.mix(0xFF3A3A44, Config.accent(255), m.anim));
            Hud.round(g, sx + 1 + Math.round(m.anim * 14), sy + 1, 8, 8, Hud.mix(0xFFEDEDF0, 0xFF111117, m.anim));
        }
        if (selected.equals(OPTIONS) && !searching()) drawOptions(g, x, y, mouseX, mouseY);
        if (list.isEmpty() && !selected.equals(OPTIONS)) text(g, selected.equals(FAV) && !searching() ? "Нажми ☆ у модуля, чтобы закрепить" : "Ничего не найдено", x + 104, y + 40, Hud.MUTED);
        g.disableScissor();
        if (maxScroll() > 0) {
            int bar = Math.max(20, (int) (LIST_H * LIST_H / (LIST_H + maxScroll())));
            g.fill(x + W - 5, y + 30 + (int) ((LIST_H - bar) * scroll / maxScroll()), x + W - 3,
                y + 30 + (int) ((LIST_H - bar) * scroll / maxScroll()) + bar, 0x60FFFFFF);
        }

        // кружок — быстрая смена цвета темы
        Hud.round(g, x + 120, y + 6, 12, 12, Config.accent(255));
        g.pose().popMatrix();
        search.setX(x + 140);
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
        }
        g.pose().popMatrix();
        Hud.toasts(g, minecraft);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = ux(event.x()), my = uy(event.y());
        MouseButtonEvent local = new MouseButtonEvent(mx, my, event.buttonInfo());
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
        if (!right && event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(local, doubleClick);

        if (inside(mx, my, x + 140, y + 4, W - 214, 16)) return super.mouseClicked(local, doubleClick);
        search.setFocused(false);
        if (inside(mx, my, x + 90, y + 30, W - 96, LIST_H)) {
            if (right) return tapList(mx, my, true);
            if (selected.equals(OPTIONS) && !searching()) {
                Opt[] opts = Opt.values();
                for (int o = 0; o < opts.length; o++) // ползунки тянутся сразу
                    if (opts[o].slider && inside(mx, my, x + W - 120, y + 30 + o * ROW - Math.round(scroll), 108, ROW - 4)) {
                        sliding = opts[o];
                        slide(mx);
                        return true;
                    }
            }
            pending = true;
            scrolling = false;
            pressX = mx;
            pressY = my;
            pressScroll = scrollTarget;
            return true;
        }
        if (right) return true;
        if (inside(mx, my, x + 116, y + 2, 20, 20)) {
            Config.theme = (Config.theme + 1) % Config.THEMES.length;
            MainMenu.click(1.1f);
            Config.save();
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
            if (inside(mx, my, x + 8, y + 31 + i * 20, 76, 19)) {
                selected = CATEGORIES.get(i);
                switchedAt = System.currentTimeMillis();
                scroll = scrollTarget = 0;
                MainMenu.click(1.1f);
                return true;
            }
        }
        int dw = (W - 12 - (DOCK.size() - 1) * 4) / DOCK.size();
        for (int i = 0; i < DOCK.size(); i++) {
            if (!inside(mx, my, x + 6 + i * (dw + 4), y + H - 30, dw, 24)) continue;
            MainMenu.click(1.1f);
            String d = DOCK.get(i);
            Compat.setScreen(minecraft, switch (d) {
                case TUBE -> new YouTubeScreen(this);
                case WEATHER -> new WeatherScreen(this);
                case GAME -> new GamesScreen(this);
                case ACCOUNTS -> new AccountScreen(this);
                case CONFIGS -> new ConfigScreen(this);
                default -> new SocialScreen(this, d.equals(MARKS));
            });
            return true;
        }
        return super.mouseClicked(local, doubleClick);
    }

    private boolean tapList(double mx, double my, boolean right) {
        int x = left(), y = top();
        if (selected.equals(OPTIONS) && !searching()) {
            if (!right) clickOptions(mx, my);
            return true;
        }
        List<Module> list = shown();
            for (int i = 0; i < list.size(); i++) {
                int cx = cardX(i), cy = cardY(i);
                if (!inside(mx, my, cx, cy, CW, CH)) continue;
                Module m = list.get(i);
                if (!right && inside(mx, my, cx + CW - 18, cy, 18, 16)) {
                    if (!Config.favorites.remove(m.name())) Config.favorites.add(m.name());
                    MainMenu.click(1.3f);
                    Config.save();
                    return true;
                }
                String mode = modeLabel(m);
                boolean chip = !mode.isEmpty() && inside(mx, my, cx + 6, cy + 24, font.width(Hud.t(mode)) + 10, 16);
                if (right || chip) {
                    if (m.modes.length == 0) return true;
                    popup = m;
                    popupAt = System.currentTimeMillis();
                    int full = popupHeight(m);
                    popupX = Math.min(cx, x + W - 136);
                    popupY = cy + CH + 2;
                    if (popupY + full > (int) uy(height) - 4) popupY = Math.max(4, cy - full - 2);
                    MainMenu.click(1.4f);
                } else {
                    m.enabled = !m.enabled;
                    MainMenu.click(m.enabled ? 1.25f : 0.9f);
                    Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
                    Config.save();
                }
                return true;
            }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (popup != null) Config.save();
        popup = null;
        knob = -1;
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * STEP));
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (knob >= 0 && popup != null) {
            slideStyle(ux(event.x()));
            return true;
        }
        if (sliding != null) {
            slide(ux(event.x()));
            return true;
        }
        if (pending) {
            double moved = uy(event.y()) - pressY;
            if (scrolling || Math.abs(moved) > 5 || Math.abs(ux(event.x()) - pressX) > 8) {
                scrolling = true;
                scrollTarget = scroll = Math.max(0, Math.min(maxScroll(), pressScroll - (float) moved));
            }
            return true;
        }
        if (!dragging) return super.mouseDragged(event, dx, dy);
        offsetX = (int) (ux(event.x()) - grabX);
        offsetY = (int) (uy(event.y()) - grabY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        if (pending) {
            pending = false;
            if (!scrolling) tapList(pressX, pressY, false);
        }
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
