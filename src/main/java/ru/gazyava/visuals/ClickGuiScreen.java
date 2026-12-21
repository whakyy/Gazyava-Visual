package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Меню колонками: колонка на категорию, в ней строки модулей с переключателем справа.
 * Точки слева от переключателя (или ПКМ) меняют вид модуля. Сверху описание модуля под пальцем, снизу поиск.
 * Колонки не влезают: тяни вбок. Список в колонке тянется вверх и вниз.
 */
public class ClickGuiScreen extends Screen {
    private static final int CW = 108, GAP = 6, HEAD = 24, ROWH = 17, SUBH = 15, SEARCH_W = 130, BTN_W = 66, SW = 40;
    /** Виды строк: основная, вид, цвет, размер, высота; 0 и больше: номер галочки. */
    private static final int MAIN = -1, MODE = -2, COLOR = -3, SIZE = -4, HEIGHT = -5;
    private static final String[] ORDER = {"Бой", "Движение", "Визуалы", "Экран", "HUD", "Косметика", "Оптимизация"};

    private final Screen parent;
    private final List<String> cats = new ArrayList<>();
    private final float[] scroll = new float[32];
    private float hscroll;
    private EditBox search;
    private long lastFrame = System.currentTimeMillis();
    private final long openedAt = System.currentTimeMillis();
    private int panelH, panelTop;
    private Module hovered;
    private final Set<Module> open = new HashSet<>();
    private Line sliding;
    private int slideX;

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

    private record Line(Module m, int kind) {}

    private boolean expandable(Module m) { return m.flags.length > 0 || m.styled(); }

    /** Строки колонки: модуль, а у раскрытого ещё его настройки. */
    private List<Line> lines(String cat) {
        List<Line> out = new ArrayList<>();
        for (Module m : modules(cat)) {
            out.add(new Line(m, MAIN));
            if (!open.contains(m) || !expandable(m)) continue;
            if (m.modes.length > 0) out.add(new Line(m, MODE));
            for (int i = 0; i < m.flags.length; i++) out.add(new Line(m, i));
            if (m.styled()) {
                out.add(new Line(m, COLOR));
                out.add(new Line(m, SIZE));
                out.add(new Line(m, HEIGHT));
            }
        }
        return out;
    }

    private static int lineH(Line l) { return l.kind() == MAIN ? ROWH : SUBH; }

    private int contentH(String cat) {
        int h = 0;
        for (Line l : lines(cat)) h += lineH(l);
        return h;
    }

    private List<String> visible() {
        List<String> out = new ArrayList<>();
        for (String c : cats) if (!modules(c).isEmpty()) out.add(c);
        return out;
    }

    private void layout(List<String> vis) {
        int content = ROWH;
        for (String c : vis) content = Math.max(content, contentH(c));
        panelH = Math.max(HEAD + ROWH + 8, Math.min(height - 66, HEAD + 8 + content));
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
        return Math.max(0, contentH(cat) - (panelH - HEAD - 4));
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
            float bp = Math.min(1f, (System.currentTimeMillis() - openedAt) / 260f);
            g.fillGradient(0, 0, width, height, Ui.alpha(0x38000000, bp), Ui.alpha(0x78000000, bp));
            Ui.orbs(g, width, height, 0.4f * bp);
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
            List<Line> list = lines(cat);
            int x = colX(i, n), top = panelTop;
            if (x + CW < 0 || x > width) continue;
            // колонки выезжают сверху по очереди с лёгким отскоком
            float t0 = Math.max(0f, Math.min(1f, (now - openedAt - i * 45L) / 360f));
            float e = Ui.easeBack(t0), c = 1f - (1f - t0) * (1f - t0) * (1f - t0);
            float pcx = x + CW / 2f, pcy = top + panelH / 2f;
            float mx = 0f, my = 0f, sx = 1f, sy = 1f;
            switch (Module.MENU_ANIM.enabled ? Module.MENU_ANIM.mode : 6) {
                case 0 -> { my = -(1f - e) * 30f; sx = sy = 0.86f + 0.14f * e; }
                case 1 -> sx = sy = 0.5f + 0.5f * e;
                case 2 -> mx = -(1f - c) * 140f;
                case 3 -> my = (1f - c) * 120f;
                case 4 -> sy = 0.05f + 0.95f * c;
                case 5 -> my = (float) (Math.sin(t0 * 9.0) * (1f - t0) * 14.0) - (1f - c) * 40f;
                default -> { }
            }
            g.pose().pushMatrix();
            g.pose().translate(pcx + mx, pcy + my);
            g.pose().scale(sx, sy);
            g.pose().translate(-pcx, -pcy);
            int ci = cats.indexOf(cat);
            scroll[ci] = Math.max(0, Math.min(maxScroll(cat), scroll[ci]));
            Hud.round(g, x - 1, top - 1, CW + 2, panelH + 2, 0x30FFFFFF);
            Hud.round(g, x, top, CW, panelH, 0xF2000000);
            text(g, cat, x + 9, top + 8, Hud.TEXT);
            int on = 0;
            for (Module m : modules(cat)) if (m.enabled) on++;
            String count = String.valueOf(on);
            text(g, count, x + CW - 9 - font.width(Hud.t(count)), top + 8, 0xFFFFFFFF);
            g.fill(x + 8, top + HEAD - 2, x + CW - 8, top + HEAD - 1, 0x26FFFFFF);
            g.enableScissor(x, top + HEAD, x + CW, top + panelH - 4);
            int ry = top + HEAD - Math.round(scroll[ci]);
            for (Line l : list) {
                int h = lineH(l);
                if (ry + h >= top + HEAD && ry <= top + panelH - 4) {
                    boolean hover = inside(mouseX, mouseY, x + 3, ry, CW - 6, h - 1)
                        && mouseY >= top + HEAD && mouseY < top + panelH - 4;
                    if (hover) hovered = l.m();
                    drawLine(g, l, x, ry, hover, dt);
                }
                ry += h;
            }
            g.disableScissor();
            g.pose().popMatrix();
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

    private static String sizeLabel(Module m) {
        return m == Module.TRAIL ? "Толщина" : m == Module.CAPE || m == Module.SCARF ? "Длина" : "Размер";
    }

    private void drawLine(GuiGraphicsExtractor g, Line l, int x, int ry, boolean hover, float dt) {
        Module m = l.m();
        int kind = l.kind();
        if (kind == MAIN) {
            Ui.spring(m, m.enabled ? 1f : 0f, dt);
            float k = Math.max(0f, Math.min(1f, m.spring));
            if (hover) Hud.round(g, x + 3, ry, CW - 6, ROWH - 1, 0x16FFFFFF);
            if (k > 0.02f) Hud.round(g, x + 3, ry, CW - 6, ROWH - 1, ((int) (0x26 * k) << 24) | 0xFFFFFF);
            text(g, Ui.fit(font, m.title, CW - 52), x + 9, ry + 4, Hud.mix(0xFF8E8E93, Hud.TEXT, k));
            if (expandable(m) || m.modes.length > 0)
                text(g, "···", x + CW - 42, ry + 4, open.contains(m) ? 0xFFFFFFFF : hover ? Hud.TEXT : 0xFF636366);
            int tx = x + CW - 24, ty = ry + 4;
            Hud.round(g, tx, ty, 18, 9, Hud.mix(0x48787880, 0xFFFFFFFF, k));
            Hud.round(g, tx + 1 + Math.round(9 * k), ty + 1, 7, 7, Hud.mix(0xFFFFFFFF, 0xFF000000, k));
            return;
        }
        if (hover) Hud.round(g, x + 8, ry, CW - 16, SUBH - 1, 0x12FFFFFF);
        int right = x + CW - 9;
        if (kind == MODE) {
            text(g, "Вид", x + 16, ry + 3, 0xFF8E8E93);
            String v = Ui.fit(font, m.modes[m.mode], 60);
            text(g, v, right - font.width(Hud.t(v)), ry + 3, Hud.TEXT);
        } else if (kind == COLOR) {
            text(g, "Цвет", x + 16, ry + 3, 0xFF8E8E93);
            String v = m.color < 0 ? "Тема" : Config.THEMES[m.color];
            int w = font.width(Hud.t(v));
            text(g, v, right - w, ry + 3, Hud.TEXT);
            Hud.round(g, right - w - 10, ry + 4, 6, 6, 0xFF000000 | Config.rgb(m.color < 0 ? Config.theme : m.color));
        } else if (kind == SIZE || kind == HEIGHT) {
            text(g, kind == SIZE ? sizeLabel(m) : "Высота", x + 16, ry + 3, 0xFF8E8E93);
            float v = kind == SIZE ? m.size : m.height;
            Hud.round(g, x + 58, ry + 6, SW, 3, 0x50FFFFFF);
            Hud.round(g, x + 58 + Math.round((SW - 6) * v), ry + 4, 6, 7, 0xFFFFFFFF);
        } else {
            boolean flag = m.flagOn[kind];
            text(g, Ui.fit(font, m.flags[kind], CW - 44), x + 16, ry + 3, flag ? Hud.TEXT : 0xFF8E8E93);
            Hud.round(g, right - 9, ry + 2, 9, 9, flag ? 0xFFFFFFFF : 0x30FFFFFF);
            if (flag) Hud.round(g, right - 7, ry + 4, 5, 5, 0xFF000000);
        }
    }

    // ---------- ввод ----------

    /** Колонка и строка под курсором (строка может быть null на шапке). */
    private record Hit(int col, String cat, Line line, int x) {}

    private Hit hit(double mx, double my) {
        List<String> vis = visible();
        int n = vis.size();
        layout(vis);
        for (int i = 0; i < n; i++) {
            int x = colX(i, n);
            if (!inside(mx, my, x, panelTop, CW, panelH)) continue;
            String cat = vis.get(i);
            Line found = null;
            if (my >= panelTop + HEAD && my < panelTop + panelH - 4) {
                int ry = panelTop + HEAD - Math.round(scroll[cats.indexOf(cat)]);
                for (Line l : lines(cat)) {
                    int h = lineH(l);
                    if (my >= ry && my < ry + h) {
                        found = l;
                        break;
                    }
                    ry += h;
                }
            }
            return new Hit(i, cat, found, x);
        }
        return null;
    }

    private void applySlide(double mx) {
        float v = (float) Math.max(0, Math.min(1, (mx - (slideX + 58) - 3) / (SW - 6)));
        if (sliding.kind() == SIZE) sliding.m().size = v;
        else sliding.m().height = v;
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
            if (h != null && h.line() != null) cycle(h.line().m());
            return true;
        }
        if (h != null && h.line() != null && (h.line().kind() == SIZE || h.line().kind() == HEIGHT)
            && mx >= h.x() + 50 && mx < h.x() + CW - 4) {
            sliding = h.line();
            slideX = h.x();
            applySlide(mx);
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
        if (sliding != null) {
            applySlide(event.x());
            return true;
        }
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
        if (sliding != null) {
            sliding = null;
            Config.save();
        }
        if (pressing) {
            pressing = false;
            if (dragAxis == 0) tap(pressX, pressY);
        }
        return super.mouseReleased(event);
    }

    private void tap(double mx, double my) {
        Hit h = hit(mx, my);
        if (h == null || h.line() == null) return;
        Line l = h.line();
        Module m = l.m();
        switch (l.kind()) {
            case MAIN -> {
                boolean dots = inside(mx, my, h.x() + CW - 46, panelTop, 22, height);
                if (dots && expandable(m)) {
                    if (!open.remove(m)) open.add(m);
                    MainMenu.click(1.2f);
                } else if (dots && m.modes.length > 0) {
                    cycle(m);
                } else {
                    m.enabled = !m.enabled;
                    MainMenu.click(m.enabled ? 1.25f : 0.9f);
                    Hud.notify(m.title + (m.enabled ? " — включено" : " — выключено"));
                    Config.save();
                }
            }
            case MODE -> cycle(m);
            case COLOR -> {
                m.color = m.color + 1 >= Config.THEMES.length ? -1 : m.color + 1;
                MainMenu.click(1.1f);
                Config.save();
            }
            case SIZE, HEIGHT -> { }
            default -> {
                m.flagOn[l.kind()] = !m.flagOn[l.kind()];
                MainMenu.click(m.flagOn[l.kind()] ? 1.25f : 0.9f);
                Config.save();
            }
        }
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
