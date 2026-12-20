package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Меню колонками: колонка на категорию, в ней строки модулей с переключателем справа.
 * Точки слева от переключателя (или ПКМ) меняют вид модуля. Сверху описание модуля под пальцем, снизу поиск.
 * Колонки не влезают: тяни вбок. Список в колонке тянется вверх и вниз.
 */
public class ClickGuiScreen extends Screen {
    private static final int CW = 108, GAP = 6, HEAD = 24, ROWH = 17, SEARCH_W = 130, BTN_W = 66;
    private static final String[] ORDER = {"Бой", "Движение", "Визуалы", "Экран", "HUD", "Косметика", "Оптимизация"};

    private final Screen parent;
    private final List<String> cats = new ArrayList<>();
    private final float[] scroll = new float[32];
    private float hscroll;
    private EditBox search;
    private long lastFrame = System.currentTimeMillis();
    private int panelH, panelTop;
    private Module hovered;

    private boolean pressing;
    private int pressCat = -1, dragAxis;
    private double pressX, pressY;
    private float pressScroll, pressH;

    public ClickGuiScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
        for (String c : ORDER) if (hasCategory(c)) cats.add(c);
        for (Module m : Module.values()) if (!cats.contains(m.category)) cats.add(m.category);
    }

    /** Меню по умолчанию колонками; в опциях можно вернуть старое. */
    static Screen create(Screen parent) {
        return Opt.COLUMN_MENU.on() ? new ClickGuiScreen(parent) : new MenuScreen(parent);
    }

    private static boolean hasCategory(String c) {
        for (Module m : Module.values()) if (m.category.equals(c)) return true;
        return false;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    protected void init() {
        search = new EditBox(font, 0, 0, SEARCH_W, 16, Component.literal("Поиск"));
        search.setMaxLength(24);
        search.setHint(Component.literal("Поиск по модулям"));
        search.setResponder(s -> {
            java.util.Arrays.fill(scroll, 0f);
            hscroll = 0;
        });
        addWidget(search);
    }

    // ---------- раскладка ----------

    private String query() {
        return search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
    }

    private List<Module> modules(String cat) {
        String q = query();
        List<Module> out = new ArrayList<>();
        for (Module m : Module.values()) {
            if (!m.category.equals(cat)) continue;
            if (!q.isEmpty() && !m.title.toLowerCase(Locale.ROOT).contains(q)
                && !m.description.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    private List<String> visible() {
        List<String> out = new ArrayList<>();
        for (String c : cats) if (!modules(c).isEmpty()) out.add(c);
        return out;
    }

    private void layout(List<String> vis) {
        int rows = 1;
        for (String c : vis) rows = Math.max(rows, modules(c).size());
        panelH = Math.max(HEAD + ROWH + 8, Math.min(height - 66, HEAD + 8 + rows * ROWH));
        panelTop = Math.max(16, (height - panelH - 24) / 2);
        hscroll = Math.max(0, Math.min(maxH(vis.size()), hscroll));
    }

    private int totalW(int n) { return n * CW + Math.max(0, n - 1) * GAP; }

    private float maxH(int n) { return Math.max(0, totalW(n) - (width - 8)); }

    private int colX(int i, int n) {
        int total = totalW(n);
        return total <= width - 8 ? (width - total) / 2 + i * (CW + GAP) : 4 + i * (CW + GAP) - Math.round(hscroll);
    }

    private float maxScroll(String cat) {
        return Math.max(0, modules(cat).size() * ROWH - (panelH - HEAD - 4));
    }

    private int searchX() { return (width - (SEARCH_W + 6 + BTN_W)) / 2; }
    private int searchY() { return Math.min(height - 20, panelTop + panelH + 8); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private static String clean(String description) {
        return description.replaceAll("\\.?\\s*ПКМ:.*$", "");
    }

    // ---------- отрисовка ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) {
            Ui.bg(g, width, height, false);
        } else {
            if (Opt.BLUR.on()) super.extractBackground(g, mouseX, mouseY, delta);
            g.fillGradient(0, 0, width, height, 0x38000000, 0x78000000);
            Ui.orbs(g, width, height, 0.4f);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        List<String> vis = visible();
        int n = vis.size();
        layout(vis);
        hovered = null;
        for (int i = 0; i < n; i++) {
            String cat = vis.get(i);
            List<Module> list = modules(cat);
            int x = colX(i, n), top = panelTop;
            if (x + CW < 0 || x > width) continue;
            int ci = cats.indexOf(cat);
            scroll[ci] = Math.max(0, Math.min(maxScroll(cat), scroll[ci]));
            Hud.round(g, x - 1, top - 1, CW + 2, panelH + 2, 0x1CFFFFFF);
            Hud.round(g, x, top, CW, panelH, 0xE6100F16);
            text(g, cat, x + 9, top + 8, Hud.TEXT);
            int on = 0;
            for (Module m : list) if (m.enabled) on++;
            String count = String.valueOf(on);
            text(g, count, x + CW - 9 - font.width(Hud.t(count)), top + 8, Config.accent(255));
            g.fill(x + 8, top + HEAD - 2, x + CW - 8, top + HEAD - 1, 0x14FFFFFF);
            g.enableScissor(x, top + HEAD, x + CW, top + panelH - 4);
            for (int j = 0; j < list.size(); j++) {
                Module m = list.get(j);
                int ry = top + HEAD + j * ROWH - Math.round(scroll[ci]);
                if (ry + ROWH < top + HEAD || ry > top + panelH - 4) continue;
                boolean hover = inside(mouseX, mouseY, x + 3, ry, CW - 6, ROWH - 1)
                    && mouseY >= top + HEAD && mouseY < top + panelH - 4;
                if (hover) hovered = m;
                Ui.spring(m, m.enabled ? 1f : 0f, dt);
                float k = Math.max(0f, Math.min(1f, m.spring));
                if (hover) Hud.round(g, x + 3, ry, CW - 6, ROWH - 1, 0x16FFFFFF);
                if (k > 0.02f) Hud.round(g, x + 3, ry, CW - 6, ROWH - 1, ((int) (0x26 * k) << 24) | 0xFFFFFF);
                text(g, Ui.fit(font, m.title, CW - 52), x + 9, ry + 4, Hud.mix(0xFF9A9AA6, Hud.TEXT, k));
                if (m.modes.length > 0) text(g, "···", x + CW - 42, ry + 4, hover ? Hud.TEXT : 0xFF6A6A78);
                int tx = x + CW - 24, ty = ry + 4;
                Hud.round(g, tx, ty, 18, 9, Hud.mix(0x40FFFFFF, Config.accent(255), k));
                Hud.round(g, tx + 1 + Math.round(9 * k), ty + 1, 7, 7, 0xFFF4F5FF);
            }
            g.disableScissor();
        }
        String desc = "Misery Client";
        if (hovered != null) {
            desc = clean(hovered.description);
            if (hovered.modes.length > 0) desc += "  •  " + hovered.modes[hovered.mode];
        }
        desc = Ui.fit(font, desc, width - 12);
        Component dc = Hud.t(desc);
        g.text(font, dc, (width - font.width(dc)) / 2, Math.max(2, panelTop - 12), 0xFFFFFFFF, true);

        int sx = searchX(), sy = searchY();
        search.setX(sx);
        search.setY(sy);
        search.extractRenderState(g, mouseX, mouseY, delta);
        Ui.button(g, font, "Настройки", sx + SEARCH_W + 6, sy, BTN_W, 16, inside(mouseX, mouseY, sx + SEARCH_W + 6, sy, BTN_W, 16), false, false);
        Hud.toasts(g, minecraft);
    }

    // ---------- ввод ----------

    /** Колонка под курсором: индекс в видимых и модуль (может быть null на шапке). */
    private record Hit(int col, String cat, Module module, int x) {}

    private Hit hit(double mx, double my) {
        List<String> vis = visible();
        int n = vis.size();
        layout(vis);
        for (int i = 0; i < n; i++) {
            int x = colX(i, n);
            if (!inside(mx, my, x, panelTop, CW, panelH)) continue;
            String cat = vis.get(i);
            Module found = null;
            if (my >= panelTop + HEAD && my < panelTop + panelH - 4) {
                List<Module> list = modules(cat);
                int j = (int) Math.floor((my - panelTop - HEAD + Math.round(scroll[cats.indexOf(cat)])) / ROWH);
                if (j >= 0 && j < list.size()) found = list.get(j);
            }
            return new Hit(i, cat, found, x);
        }
        return null;
    }

    private void cycle(Module m) {
        if (m.modes.length == 0) return;
        m.mode = (m.mode + 1) % m.modes.length;
        MainMenu.click(1.4f);
        Hud.notify(m.title + ": " + m.modes[m.mode]);
        Config.save();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int sx = searchX(), sy = searchY();
        if (inside(mx, my, sx, sy, SEARCH_W, 16)) return super.mouseClicked(event, doubleClick);
        search.setFocused(false);
        if (inside(mx, my, sx + SEARCH_W + 6, sy, BTN_W, 16)) {
            MainMenu.click(1.1f);
            Compat.setScreen(minecraft, new MenuScreen(this));
            return true;
        }
        boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!right && event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        Hit h = hit(mx, my);
        if (right) {
            if (h != null && h.module() != null) cycle(h.module());
            return true;
        }
        pressing = true;
        dragAxis = 0;
        pressX = mx;
        pressY = my;
        pressH = hscroll;
        pressCat = h == null ? -1 : cats.indexOf(h.cat());
        pressScroll = pressCat < 0 ? 0 : scroll[pressCat];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!pressing) return super.mouseDragged(event, dx, dy);
        double moveX = event.x() - pressX, moveY = event.y() - pressY;
        if (dragAxis == 0) {
            if (Math.abs(moveY) > 5 && Math.abs(moveY) >= Math.abs(moveX) && pressCat >= 0) dragAxis = 1;
            else if (Math.abs(moveX) > 6) dragAxis = 2;
        }
        if (dragAxis == 1) {
            scroll[pressCat] = Math.max(0, Math.min(maxScroll(cats.get(pressCat)), pressScroll - (float) moveY));
        } else if (dragAxis == 2) {
            hscroll = Math.max(0, Math.min(maxH(visible().size()), pressH - (float) moveX));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pressing) {
            pressing = false;
            if (dragAxis == 0) tap(pressX, pressY);
        }
        return super.mouseReleased(event);
    }

    private void tap(double mx, double my) {
        Hit h = hit(mx, my);
        if (h == null || h.module() == null) return;
        Module m = h.module();
        if (m.modes.length > 0 && inside(mx, my, h.x() + CW - 46, panelTop, 22, height)) {
            cycle(m);
            return;
        }
        m.enabled = !m.enabled;
        MainMenu.click(m.enabled ? 1.25f : 0.9f);
        Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
        Config.save();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        Hit h = hit(mouseX, mouseY);
        if (h != null && vertical != 0) {
            int ci = cats.indexOf(h.cat());
            scroll[ci] = Math.max(0, Math.min(maxScroll(h.cat()), scroll[ci] - (float) vertical * ROWH * 2));
        } else {
            double d = horizontal != 0 ? horizontal : vertical;
            hscroll = Math.max(0, Math.min(maxH(visible().size()), hscroll - (float) d * 36));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
