package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Своё меню серверов: карточки с пингом, онлайном, версией, избранное, поиск и прямое подключение. */
public class ServersScreen extends Screen {
    private static final int CH = 46, GAP = 6, TOP = 58;
    private static final String[] SORTS = {"Мой порядок", "По пингу", "По онлайну"};
    private static int sort;

    private static final class Entry {
        final ServerData data;
        Ping ping;
        float hover;
        Entry(ServerData d) { data = d; }
    }

    private final Screen parent;
    private ServerList store;
    private final List<Entry> entries = new ArrayList<>();
    private EditBox search, direct, nameBox, ipBox;
    private float scroll, scrollTarget;
    private Entry selected, editing;
    private boolean dialog, confirmDelete;
    private long confirmAt, lastClick;
    private Entry lastClicked;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;
    private String note = "";

    public ServersScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    private int cw() { return Math.min(width - 24, 440); }
    private int cx() { return (width - cw()) / 2; }

    @Override
    protected void init() {
        if (store == null) {
            store = new ServerList(minecraft);
            store.load();
            reload();
        }
        int x = cx(), w = cw();
        int searchW = Math.max(70, w - 226);
        search = box(x, 32, searchW, 18, "Поиск сервера", 40);
        direct = box(x + 76, height - 28, w - 76 - 92, 18, "Прямое подключение: адрес:порт", 60);
        int dx = (width - 280) / 2, dy = (height - 100) / 2;
        nameBox = box(dx + 14, dy + 30, 252, 16, "Название", 32);
        ipBox = box(dx + 14, dy + 52, 252, 16, "Адрес: play.example.com", 60);
        setDialog(dialog);
    }

    private EditBox box(int x, int y, int w, int h, String hint, int max) {
        EditBox b = new EditBox(font, x, y, w, h, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        addRenderableWidget(b);
        return b;
    }

    private void setDialog(boolean on) {
        dialog = on;
        nameBox.visible = ipBox.visible = on;
        search.visible = direct.visible = !on;
    }

    private void reload() {
        List<Entry> old = new ArrayList<>(entries);
        entries.clear();
        for (int i = 0; i < store.size(); i++) {
            ServerData d = store.get(i);
            Entry e = null;
            for (Entry o : old) if (o.data == d) e = o;
            if (e == null) {
                e = new Entry(d);
                e.ping = Ping.start(d.ip);
            }
            entries.add(e);
        }
    }

    private void refreshAll() {
        for (Entry e : entries) e.ping = Ping.start(e.data.ip);
        note = "Обновляю…";
    }

    private List<Entry> view() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        List<Entry> list = new ArrayList<>();
        for (Entry e : entries)
            if (q.isEmpty() || e.data.name.toLowerCase(Locale.ROOT).contains(q) || e.data.ip.toLowerCase(Locale.ROOT).contains(q)) list.add(e);
        Comparator<Entry> byFav = Comparator.comparing(e -> !Config.favServers.contains(e.data.ip));
        if (sort == 1)
            list.sort(byFav.thenComparingInt(e -> e.ping != null && e.ping.done && e.ping.ok ? e.ping.ms : 99999));
        else if (sort == 2)
            list.sort(byFav.thenComparingInt(e -> e.ping != null && e.ping.ok ? -e.ping.online : 1));
        else list.sort(byFav);
        return list;
    }

    private static int pingColor(Ping p) {
        if (p == null || !p.done) return 0xFF8A8A96;
        if (!p.ok) return 0xFFFF6B6B;
        return p.ms < 80 ? 0xFF7CE0A0 : p.ms < 180 ? 0xFFFFD060 : 0xFFFF9A5A;
    }

    private static boolean in(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private void textRight(GuiGraphicsExtractor g, String s, int right, int y, int color) {
        g.text(font, Hud.t(s), right - font.width(Hud.t(s)), y, color, false);
    }

    private float maxScroll(int n) { return Math.max(0, n * (CH + GAP) - (height - 36 - TOP)); }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, minecraft.level != null);
        long now = System.currentTimeMillis();
        float step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;
        scroll += (scrollTarget - scroll) * step;
        int x = cx(), w = cw();

        Hud.logo(g, x, 6, 30, 18);
        text(g, "Серверы", x + 38, 11, Hud.TEXT);
        List<Entry> list = view();
        long on = entries.stream().filter(e -> e.ping != null && e.ping.ok).count();
        textRight(g, note.isEmpty() ? "В сети: " + on + " из " + entries.size() : note, x + w, 11, Hud.MUTED);
        g.fill(x, 28, x + w, 29, 0x20FFFFFF);

        int searchW = Math.max(70, w - 226), bx = x + searchW + 4;
        Ui.button(g, font, SORTS[sort], bx, 32, 112, 18, in(mouseX, mouseY, bx, 32, 112, 18) && !dialog, false, false);
        Ui.button(g, font, "+ Добавить", bx + 116, 32, 74, 18, in(mouseX, mouseY, bx + 116, 32, 74, 18) && !dialog, true, false);
        Ui.button(g, font, "⟳", bx + 194, 32, 28, 18, in(mouseX, mouseY, bx + 194, 32, 28, 18) && !dialog, false, false);

        g.enableScissor(x - 4, TOP, x + w + 4, height - 36);
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            float p = Math.max(0f, Math.min(1f, (now - openedAt - i * 45L) / 300f));
            float ease = 1f - (1f - p) * (1f - p) * (1f - p);
            int cy = TOP + i * (CH + GAP) - Math.round(scroll), cxo = x + Math.round((1f - ease) * 26);
            if (cy + CH < TOP || cy > height - 36) continue;
            boolean hov = !dialog && in(mouseX, mouseY, x, cy, w, CH) && mouseY >= TOP && mouseY < height - 36;
            e.hover += ((hov ? 1f : 0f) - e.hover) * step;
            boolean sel = e == selected;
            if (sel) Hud.round(g, cxo - 1, cy - 1, w + 2, CH + 2, Ui.alpha(Config.accent(255), 0.7f * ease));
            Hud.round(g, cxo, cy, w, CH, Ui.alpha(Hud.mix(0xFF16161D, 0xFF24242F, e.hover), ease));
            Ping pg = e.ping;
            int pc = pingColor(pg);
            g.fill(cxo + 2, cy + 6, cxo + 4, cy + CH - 6, Ui.alpha(pc, ease));
            Ui.avatar(g, font, e.data.name, cxo + 9, cy + 6, 34);
            Hud.round(g, cxo + 36, cy + 33, 8, 8, 0xFF16161D);
            Hud.round(g, cxo + 37, cy + 34, 6, 6, pc);
            int right = cxo + w - 10, leftText = cxo + 52, avail = w - 52 - 118;
            boolean fav = Config.favServers.contains(e.data.ip);
            text(g, Ui.fit(font, e.data.name, avail - 14) + (fav ? "" : ""), leftText, cy + 7, Ui.alpha(Hud.TEXT, ease));
            if (fav) text(g, "★", leftText + font.width(Hud.t(Ui.fit(font, e.data.name, avail - 14))) + 4, cy + 7, Config.accent(255));
            String motd = pg == null || !pg.done ? "Проверяю" + ".".repeat(1 + (int) (now / 300 % 3))
                : pg.ok ? (pg.motd.isEmpty() ? "—" : pg.motd) : "Сервер не отвечает";
            text(g, Ui.fit(font, motd, avail), leftText, cy + 19, Ui.alpha(pg != null && pg.done && !pg.ok ? 0xFFFF8A8A : Hud.MUTED, ease));
            String sub = e.data.ip + (pg != null && pg.ok && !pg.version.isEmpty() ? "  •  " + pg.version : "");
            text(g, Ui.fit(font, sub, avail), leftText, cy + 31, Ui.alpha(0xFF6E6E7A, ease));
            if (pg != null && pg.ok) {
                textRight(g, pg.online + " / " + pg.max, right, cy + 7, Ui.alpha(Hud.TEXT, ease));
                Hud.round(g, right - 70, cy + 19, 70, 4, 0xFF2C2C38);
                float fill = pg.max <= 0 ? 0f : Math.min(1f, pg.online / (float) pg.max);
                Hud.round(g, right - 70, cy + 19, Math.max(3, Math.round(70 * fill)), 4, Config.accent(255));
                textRight(g, pg.ms + " мс", right - 22, cy + 29, Ui.alpha(pc, ease));
                int bars = pg.ms < 60 ? 4 : pg.ms < 120 ? 3 : pg.ms < 200 ? 2 : 1;
                for (int b = 0; b < 4; b++)
                    g.fill(right - 16 + b * 4, cy + 38 - (b + 1) * 2 - 2, right - 14 + b * 4, cy + 38, b < bars ? pc : 0xFF3A3A44);
            }
            if (e.hover > 0.3f || sel) {
                int ax = cxo + w - 92;
                text(g, fav ? "★" : "☆", ax, cy + 31, fav ? Config.accent(255) : Hud.MUTED);
                text(g, "✎", ax + 14, cy + 31, Hud.MUTED);
                text(g, "✕", ax + 28, cy + 31, 0xFFFF7777);
            }
        }
        if (list.isEmpty())
            text(g, entries.isEmpty() ? "Список пуст. Нажми «+ Добавить»" : "Ничего не найдено", x + 4, TOP + 6, Hud.MUTED);
        g.disableScissor();
        float ms = maxScroll(list.size());
        if (ms > 0) {
            int area = height - 36 - TOP, bar = Math.max(20, (int) (area * area / (area + ms)));
            int by = TOP + (int) ((area - bar) * scroll / ms);
            g.fill(x + w + 2, by, x + w + 4, by + bar, 0x60FFFFFF);
        }

        int by = height - 28;
        Ui.button(g, font, "← Назад", x, by, 70, 18, in(mouseX, mouseY, x, by, 70, 18) && !dialog, false, false);
        boolean direct1 = !direct.getValue().trim().isEmpty();
        boolean can = direct1 || selected != null;
        Ui.button(g, font, direct1 ? "Подключиться" : "Играть", x + w - 88, by, 88, 18,
            can && in(mouseX, mouseY, x + w - 88, by, 88, 18) && !dialog, can, false);
        if (confirmDelete && now - confirmAt > 3000) confirmDelete = false;

        if (dialog) {
            g.fill(0, 0, width, height, 0xB0000000);
            int dx = (width - 280) / 2, dy = (height - 100) / 2;
            Hud.round(g, dx - 1, dy - 1, 282, 102, Config.accent(110));
            Hud.round(g, dx, dy, 280, 100, 0xFF101015);
            text(g, editing == null ? "Новый сервер" : "Изменить сервер", dx + 14, dy + 10, Hud.TEXT);
            Ui.button(g, font, "Сохранить", dx + 14, dy + 76, 100, 18, in(mouseX, mouseY, dx + 14, dy + 76, 100, 18), true, false);
            Ui.button(g, font, "Отмена", dx + 120, dy + 76, 70, 18, in(mouseX, mouseY, dx + 120, dy + 76, 70, 18), false, false);
            if (editing != null)
                Ui.button(g, font, confirmDelete ? "Точно?" : "Удалить", dx + 196, dy + 76, 70, 18,
                    in(mouseX, mouseY, dx + 196, dy + 76, 70, 18), false, true);
        }
    }

    private void connect(ServerData d) {
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(this, minecraft,
            net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(d.ip), d, false, null);
    }

    private void save() {
        String ip = ipBox.getValue().trim(), name = nameBox.getValue().trim();
        if (ip.isEmpty()) return;
        if (name.isEmpty()) name = ip;
        if (editing == null) {
            store.add(new ServerData(name, ip, ServerData.Type.OTHER), false);
        } else {
            boolean fav = Config.favServers.remove(editing.data.ip);
            editing.data.name = name;
            editing.data.ip = ip;
            if (fav) Config.favServers.add(ip);
            editing.ping = Ping.start(ip);
        }
        store.save();
        Config.save();
        reload();
        setDialog(false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double px = event.x(), py = event.y();
        int x = cx(), w = cw();
        if (dialog) {
            int dx = (width - 280) / 2, dy = (height - 100) / 2;
            if (in(px, py, dx + 14, dy + 76, 100, 18)) { save(); MainMenu.click(1.2f); }
            else if (in(px, py, dx + 120, dy + 76, 70, 18)) { setDialog(false); confirmDelete = false; }
            else if (editing != null && in(px, py, dx + 196, dy + 76, 70, 18)) {
                if (!confirmDelete) { confirmDelete = true; confirmAt = System.currentTimeMillis(); }
                else {
                    store.remove(editing.data);
                    store.save();
                    Config.favServers.remove(editing.data.ip);
                    if (selected == editing) selected = null;
                    reload();
                    setDialog(false);
                    confirmDelete = false;
                }
            }
            return true;
        }
        int searchW = Math.max(70, w - 226), bx = x + searchW + 4;
        if (in(px, py, bx, 32, 112, 18)) { sort = (sort + 1) % SORTS.length; MainMenu.click(1.1f); return true; }
        if (in(px, py, bx + 116, 32, 74, 18)) {
            editing = null;
            nameBox.setValue("");
            ipBox.setValue("");
            setDialog(true);
            MainMenu.click(1.2f);
            return true;
        }
        if (in(px, py, bx + 194, 32, 28, 18)) { refreshAll(); MainMenu.click(1.2f); return true; }
        int by = height - 28;
        if (in(px, py, x, by, 70, 18)) { onClose(); return true; }
        if (in(px, py, x + w - 88, by, 88, 18)) {
            String d = direct.getValue().trim();
            if (!d.isEmpty()) connect(new ServerData(d, d, ServerData.Type.OTHER));
            else if (selected != null) connect(selected.data);
            MainMenu.click(1.2f);
            return true;
        }
        if (py < TOP || py > height - 36) return false;
        List<Entry> list = view();
        for (int i = 0; i < list.size(); i++) {
            int cy = TOP + i * (CH + GAP) - Math.round(scroll);
            if (!in(px, py, x, cy, w, CH)) continue;
            Entry e = list.get(i);
            int ax = x + w - 92;
            if (in(px, py, ax - 2, cy + 28, 14, 16)) {
                if (!Config.favServers.remove(e.data.ip)) Config.favServers.add(e.data.ip);
                Config.save();
                MainMenu.click(1.3f);
                return true;
            }
            if (in(px, py, ax + 12, cy + 28, 14, 16)) {
                editing = e;
                nameBox.setValue(e.data.name);
                ipBox.setValue(e.data.ip);
                setDialog(true);
                MainMenu.click(1.2f);
                return true;
            }
            if (in(px, py, ax + 26, cy + 28, 14, 16)) {
                editing = e;
                confirmDelete = false;
                nameBox.setValue(e.data.name);
                ipBox.setValue(e.data.ip);
                setDialog(true);
                return true;
            }
            long now = System.currentTimeMillis();
            if (e == lastClicked && now - lastClick < 400) { connect(e.data); return true; }
            lastClicked = e;
            lastClick = now;
            selected = e;
            MainMenu.click(1.1f);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget = Math.max(0, Math.min(maxScroll(view().size()), scrollTarget - (float) scrollY * (CH + GAP)));
        return true;
    }
}
