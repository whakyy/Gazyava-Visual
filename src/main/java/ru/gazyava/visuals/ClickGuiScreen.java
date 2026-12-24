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
    /** Куда колонка едет: сама прокрутка догоняет плавно. */
    private final float[] scrollTo = new float[32];
    private final java.util.Map<Module, Float> expand = new java.util.HashMap<>();
    private final java.util.Map<Module, Float> glowing = new java.util.HashMap<>();
    /** Значки категорий 7x7, в том же порядке, что ORDER. */
    private static final String[][] ICONS = {
        {".....##", "....###", "...###.", "#.###..", ".###...", ".##....", "#..#..."},
        {"#..#...", "##.##..", ".##.##.", "..##.##", ".##.##.", "##.##..", "#..#..."},
        {".......", "..###..", ".#...#.", "#..#..#", ".#...#.", "..###..", "......."},
        {"#######", "#.....#", "#.....#", "#.....#", "#######", "...#...", ".#####."},
        {"###.###", "###.###", "###.###", ".......", "###.###", "###.###", "###.###"},
        {"...#...", "...#...", ".#####.", "#######", ".#####.", "...#...", "...#..."},
        {"....##.", "...##..", "..##...", ".#####.", "...##..", "..##...", ".##...."},
    };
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
            java.util.Arrays.fill(scrollTo, 0f);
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
            if (expand.getOrDefault(m, 0f) <= 0f || !expandable(m)) continue;
            if (m.modes.length > 0) out.add(new Line(m, MODE));
            for (int i = 0; i < m.flags.length; i++) out.add(new Line(m, i));
            if (m == Module.ATTACK_AURA) {
                out.add(new Line(m, SIZE));
                out.add(new Line(m, HEIGHT));
            }
            if (m.styled()) {
                out.add(new Line(m, COLOR));
                out.add(new Line(m, SIZE));
                out.add(new Line(m, HEIGHT));
            }
        }
        return out;
    }

    private int lineH(Line l) {
        return l.kind() == MAIN ? ROWH : Math.round(SUBH * smooth(expand.getOrDefault(l.m(), 0f)));
    }

    private static float smooth(float k) { return k * k * (3f - 2f * k); }

    private static float approach(float v, float to, float step) {
        return v < to ? Math.min(to, v + step) : Math.max(to, v - step);
    }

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
        panelH = Math.max(HEAD + ROWH + 8, Math.min(height - 46, HEAD + 8 + content));
        panelTop = Math.max(20, (height - panelH - 24) / 2);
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
        if (!Module.LITE_FX.enabled) web(g);
    }

    /** Живая паутина: плывущие точки, соседние соединены линиями. */
    private void web(GuiGraphicsExtractor g) {
        int n = 36, rgb = Config.accent(255) & 0xFFFFFF;
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        float fade = Math.min(1f, (System.currentTimeMillis() - openedAt) / 500f);
        float[] px = new float[n], py = new float[n];
        for (int i = 0; i < n; i++) {
            px[i] = wrap(i * 97.31f + t * (4 + i % 7) * (i % 2 == 0 ? 1 : -1), width);
            py[i] = wrap(i * 53.77f + t * (3 + i % 5) * (i % 3 == 0 ? -1 : 1), height);
        }
        float reach = 62f;
        for (int i = 0; i < n; i++) {
            Ui.glow(g, px[i], py[i], 4f, ((int) (0xB0 * fade) << 24) | rgb);
            for (int j = i + 1; j < n; j++) {
                float dx = px[i] - px[j], dy = py[i] - py[j], d = dx * dx + dy * dy;
                if (d >= reach * reach) continue;
                int a = (int) (0x50 * fade * (1f - Math.sqrt(d) / reach));
                if (a > 3) Fx.segment(g, px[i], py[i], px[j], py[j], (a << 24) | rgb, 0.7f);
            }
        }
    }

    private static float wrap(float v, float max) {
        float r = v % Math.max(1f, max);
        return r < 0 ? r + max : r;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        for (Module m : Module.values()) {
            float k = expand.getOrDefault(m, 0f);
            if (k > 0f || open.contains(m)) expand.put(m, approach(k, open.contains(m) ? 1f : 0f, dt * 6f));
        }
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
            scrollTo[ci] = Math.max(0, Math.min(maxScroll(cat), scrollTo[ci]));
            scroll[ci] += (scrollTo[ci] - scroll[ci]) * Math.min(1f, dt * 16f);
            int acc = Config.accent(255) & 0xFFFFFF;
            boolean over = inside(mouseX, mouseY, x, top, CW, panelH);
            Hud.round(g, x - 3, top - 1, CW + 6, panelH + 5, 0x40000000);
            Hud.round(g, x - 1, top - 1, CW + 2, panelH + 2, ((over ? 0x80 : 0x30) << 24) | acc);
            Hud.round(g, x, top, CW, panelH, 0xF2000000);
            g.fillGradient(x + 2, top + 2, x + CW - 2, top + HEAD - 2, (0x30 << 24) | acc, acc);
            g.fill(x + 8, top, x + CW - 8, top + 1, 0xE0000000 | acc);
            icon(g, cat, x + 9, top + 8, 0xFF000000 | acc);
            text(g, cat, x + 20, top + 8, Hud.TEXT);
            int on = 0;
            for (Module m : modules(cat)) if (m.enabled) on++;
            String count = String.valueOf(on);
            if (on > 0) {
                int cw = font.width(Hud.t(count));
                // у длинных названий места под счётчик нет
                if (20 + font.width(Hud.t(cat)) + cw + 14 <= CW) {
                    Hud.round(g, x + CW - 13 - cw, top + 6, cw + 7, 12, 0xFF000000 | acc);
                    text(g, count, x + CW - 9 - cw, top + 8, 0xFF000000);
                }
            }
            g.fill(x + 8, top + HEAD - 2, x + CW - 8, top + HEAD - 1, 0x26FFFFFF);
            g.enableScissor(x, top + HEAD, x + CW, top + panelH - 4);
            int ry = top + HEAD - Math.round(scroll[ci]);
            for (Line l : list) {
                int h = lineH(l);
                if (h >= 4 && ry + h >= top + HEAD && ry <= top + panelH - 4) {
                    boolean hover = inside(mouseX, mouseY, x + 3, ry, CW - 6, h - 1)
                        && mouseY >= top + HEAD && mouseY < top + panelH - 4;
                    if (hover) hovered = l.m();
                    if (l.kind() == MAIN || h >= SUBH - 2) drawLine(g, l, x, ry, hover, dt);
                }
                ry += h;
            }
            g.disableScissor();
            g.pose().popMatrix();
        }
        topPill(g, now);

        int sx = searchX(), sy = searchY();
        int acc = Config.accent(255) & 0xFFFFFF;
        Hud.round(g, sx - 4, sy - 3, SEARCH_W + BTN_W + 14, 22, ((search.isFocused() ? 0xA0 : 0x30) << 24) | acc);
        Hud.round(g, sx - 3, sy - 2, SEARCH_W + BTN_W + 12, 20, 0xF0000000);
        search.setX(sx);
        search.setY(sy);
        search.extractRenderState(g, mouseX, mouseY, delta);
        Ui.button(g, font, "Настройки", sx + SEARCH_W + 6, sy, BTN_W, 16, inside(mouseX, mouseY, sx + SEARCH_W + 6, sy, BTN_W, 16), false, false);
        if (themeDots()) {
            for (int i = 0; i < Config.THEMES.length; i++) {
                int dx = dotX(i);
                if (i == Config.theme) Hud.round(g, dx - 2, sy + 2, 12, 12, 0xFFFFFFFF);
                Hud.round(g, dx, sy + 4, 8, 8, 0xFF000000 | Config.rgb(i));
            }
        }
        Hud.toasts(g, minecraft);
    }

    /** Верхняя капсула: название с бегущим блеском, при наведении описание модуля. */
    private void topPill(GuiGraphicsExtractor g, long now) {
        int acc = Config.accent(255) & 0xFFFFFF;
        String s;
        if (hovered != null) {
            s = clean(hovered.description);
            if (hovered.modes.length > 0) s += "  •  " + hovered.modes[hovered.mode];
            s = Ui.fit(font, s, width - 24);
        } else {
            int on = 0;
            for (Module m : Module.values()) if (m.enabled) on++;
            s = "MISERY CLIENT  •  включено: " + on;
        }
        int w = font.width(Hud.t(s)), x = (width - w) / 2, y = Math.max(3, panelTop - 16);
        Hud.round(g, x - 9, y - 2, w + 18, 15, 0x70000000 | acc);
        Hud.round(g, x - 8, y - 1, w + 16, 13, 0xF2000000);
        if (hovered != null) {
            text(g, s, x, y + 2, 0xFFFFFFFF);
            return;
        }
        float wave = (now % 2600L) / 2600f * (s.length() + 14) - 7;
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            float k = Math.max(0f, 1f - Math.abs(i - wave) / 5f);
            text(g, ch, cx, y + 2, Hud.mix(0xFF000000 | Hud.mix(0xFF77777C, 0xFF000000 | acc, 0.5f), 0xFFFFFFFF, k));
            cx += font.width(Hud.t(ch));
        }
    }

    private void icon(GuiGraphicsExtractor g, String cat, int x, int y, int color) {
        int i = java.util.Arrays.asList(ORDER).indexOf(cat);
        if (i < 0 || i >= ICONS.length) return;
        for (int r = 0; r < 7; r++)
            for (int c = 0; c < 7; c++)
                if (ICONS[i][r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
    }

    private boolean themeDots() { return searchX() + SEARCH_W + BTN_W + 16 + Config.THEMES.length * 13 <= width; }

    private int dotX(int i) { return width - 6 - (Config.THEMES.length - i) * 13; }

    private static String sizeLabel(Module m) {
        return m == Module.TRAIL ? "Толщина" : m == Module.CAPE || m == Module.SCARF ? "Длина" : "Размер";
    }

    private void drawLine(GuiGraphicsExtractor g, Line l, int x, int ry, boolean hover, float dt) {
        Module m = l.m();
        int kind = l.kind();
        if (kind == MAIN) {
            Ui.spring(m, m.enabled ? 1f : 0f, dt);
            float k = Math.max(0f, Math.min(1f, m.spring));
            float hk = approach(glowing.getOrDefault(m, 0f), hover ? 1f : 0f, dt * 8f);
            glowing.put(m, hk);
            int acc = Config.accent(255) & 0xFFFFFF;
            if (hk > 0.02f) Hud.round(g, x + 3, ry, CW - 6, ROWH - 1, ((int) (0x1C * hk) << 24) | 0xFFFFFF);
            if (k > 0.02f) {
                g.fillGradient(x + 6, ry + 1, x + CW - 6, ry + ROWH - 2, ((int) (0x20 * k) << 24) | acc, ((int) (0x48 * k) << 24) | acc);
                int bar = Math.round((ROWH - 7) * k / 2f);
                g.fill(x + 3, ry + 8 - bar, x + 5, ry + 8 + bar, 0xFF000000 | acc);
            }
            text(g, Ui.fit(font, m.title, CW - 52), x + 9 + Math.round(2 * hk), ry + 4, Hud.mix(0xFF8E8E93, Hud.TEXT, Math.max(k, hk * 0.7f)));
            if (expandable(m) || m.modes.length > 0)
                text(g, "···", x + CW - 42, ry + 4, open.contains(m) ? 0xFFFFFFFF : hover ? Hud.TEXT : 0xFF636366);
            int tx = x + CW - 24, ty = ry + 4;
            if (k > 0.05f) Ui.glow(g, tx + 5 + 9 * k, ty + 4.5f, 11f, ((int) (0x90 * k) << 24) | acc);
            Hud.round(g, tx, ty, 18, 9, Hud.mix(0x48787880, 0xFF000000 | acc, k));
            Hud.round(g, tx + 1 + Math.round(9 * k), ty + 1, 7, 7, Hud.mix(0xFFFFFFFF, 0xFF000000, k));
            return;
        }
        if (hover) Hud.round(g, x + 8, ry, CW - 16, SUBH - 1, 0x12FFFFFF);
        int right = x + CW - 9;
        if (kind == MODE) {
            text(g, m == Module.ATTACK_AURA ? "Поворот" : "Вид", x + 16, ry + 3, 0xFF8E8E93);
            String v = Ui.fit(font, m.modes[m.mode], 60);
            text(g, v, right - font.width(Hud.t(v)), ry + 3, Hud.TEXT);
        } else if (kind == COLOR) {
            text(g, "Цвет", x + 16, ry + 3, 0xFF8E8E93);
            String v = m.color < 0 ? "Тема" : Config.THEMES[m.color];
            int w = font.width(Hud.t(v));
            text(g, v, right - w, ry + 3, Hud.TEXT);
            Hud.round(g, right - w - 10, ry + 4, 6, 6, 0xFF000000 | Config.rgb(m.color < 0 ? Config.theme : m.color));
        } else if (kind == SIZE || kind == HEIGHT) {
            String label = m != Module.ATTACK_AURA ? (kind == SIZE ? sizeLabel(m) : "Высота")
                : kind == SIZE ? String.format(java.util.Locale.ROOT, "%.1f бл", AttackAura.range(m)) : "Скор.";
            text(g, label, x + 16, ry + 3, 0xFF8E8E93);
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
        if (themeDots() && my >= sy && my < sy + 16) {
            for (int i = 0; i < Config.THEMES.length; i++) {
                if (mx < dotX(i) - 2 || mx >= dotX(i) + 11) continue;
                Config.theme = i;
                MainMenu.click(1.2f);
                Config.save();
                return true;
            }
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
            scroll[pressCat] = scrollTo[pressCat] = Math.max(0, Math.min(maxScroll(cats.get(pressCat)), pressScroll - (float) moveY));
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
            scrollTo[ci] = Math.max(0, Math.min(maxScroll(h.cat()), scrollTo[ci] - (float) vertical * ROWH * 2));
        } else {
            double d = horizontal != 0 ? horizontal : vertical;
            hscroll = Math.max(0, Math.min(maxH(visible().size()), hscroll - (float) d * 36));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
