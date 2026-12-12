package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.List;

/** Вкладки «Друзья» и «Метки». */
public class SocialScreen extends Screen {
    private static final int W = 350, H = 230;
    private final Screen parent;
    private boolean marksTab;
    private EditBox nick, markName, mx, my, mz;
    private int item;
    private float scroll;
    private String open = "";
    private static final int ROW_H = 24, OPEN_H = 96;

    private int rowH(String n) { return n.equalsIgnoreCase(open) ? OPEN_H : ROW_H; }

    private int rowTop(List<String> l, int i) {
        int t = 0;
        for (int k = 0; k < i; k++) t += rowH(l.get(k));
        return t;
    }

    private static String where(Social.Seen s) {
        return (int) s.x() + " " + (int) s.y() + " " + (int) s.z() + "  " + Social.dimName(s.dim());
    }

    private void drawDetails(GuiGraphicsExtractor g, int x, int ry, int mouseX, int mouseY, String name) {
        Social.Seen s = Social.info(minecraft, name);
        int dx = x + 22, top = ry + 26;
        if (s == null) {
            text(g, "Данных пока нет: друг ещё не попадался рядом с тобой", dx, top + 4, Hud.MUTED);
            return;
        }
        String dim = minecraft.level == null ? "" : minecraft.level.dimension().toString();
        String dist = minecraft.player != null && s.dim().equals(dim)
            ? "  " + Math.round(minecraft.player.position().distanceTo(new net.minecraft.world.phys.Vec3(s.x(), s.y(), s.z()))) + " м от тебя" : "";
        String age = s.live() || System.currentTimeMillis() - s.time() < 2500 ? "сейчас"
            : (System.currentTimeMillis() - s.time()) / 1000 + " с назад";
        text(g, "Координаты: " + where(s) + dist, dx, top, Hud.TEXT);
        text(g, "Обновлено: " + age, dx + 190, top + 12, Hud.MUTED);
        float part = Math.max(0f, Math.min(1f, s.hp() / Math.max(1f, s.maxHp())));
        text(g, "HP " + Math.round(s.hp()) + " / " + Math.round(s.maxHp()), dx, top + 12, 0xFFFF7788);
        Hud.round(g, dx + 70, top + 15, 100, 4, 0xFF3A3A44);
        Hud.round(g, dx + 70, top + 15, Math.max(2, Math.round(100 * part)), 4, 0xFFFF5566);
        String[] labels = {"шлем", "нагрудник", "поножи", "ботинки", "рука", "левая"};
        for (int i = 0; i < s.items().size(); i++) {
            int ix = dx + i * 22, iy = top + 28;
            Hud.round(g, ix, iy, 20, 20, 0xFF23232C);
            var st = s.items().get(i);
            if (!st.isEmpty()) {
                g.item(st, ix + 2, iy + 2);
                if (st.isDamageableItem()) {
                    int left = st.getMaxDamage() - st.getDamageValue();
                    g.fill(ix + 2, iy + 18, ix + 2 + Math.round(16f * left / st.getMaxDamage()), iy + 19, Config.accent(255));
                }
            }
            if (in(mouseX, mouseY, ix, iy, 20, 20))
                text(g, labels[i] + (st.isEmpty() ? ": пусто" : ": " + st.getHoverName().getString()), dx + 140, top + 34, Hud.TEXT);
        }
        text(g, "Эффекты: " + (s.effects().isEmpty() ? "нет" : s.effects()), dx, top + 52, Hud.MUTED);
        button(g, "В метки", x + W - 110, top + 26, 70, mouseX, mouseY);
    }

    public SocialScreen(Screen parent, boolean marksTab) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
        this.marksTab = marksTab;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        nick = box(x + 14, y + 52, 160, 16, "Ник игрока", 16, false);
        markName = box(x + 14, y + 52, 92, 16, "Название", 16, false);
        mx = box(x + 110, y + 52, 52, 16, "X", 9, true);
        my = box(x + 166, y + 52, 40, 16, "Y", 7, true);
        mz = box(x + 210, y + 52, 52, 16, "Z", 9, true);
        updateTab();
    }

    private EditBox box(int x, int y, int w, int h, String hint, int max, boolean numeric) {
        EditBox b = new EditBox(font, x, y, w, h, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        addRenderableWidget(b);
        return b;
    }

    private void updateTab() {
        nick.visible = !marksTab;
        markName.visible = mx.visible = my.visible = mz.visible = marksTab;
        scroll = 0;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    private static boolean in(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int mouseX, int mouseY) {
        boolean hover = in(mouseX, mouseY, x, y, w, 16);
        Hud.round(g, x, y, w, 16, hover ? Config.accent(255) : Config.accent(150));
        text(g, s, x + (w - font.width(Hud.t(s))) / 2, y + 4, 0xFF111117);
    }

    private List<String> sortedFriends() {
        List<String> list = new ArrayList<>(Social.friends);
        list.sort((a, b) -> Boolean.compare(Social.isOnline(b), Social.isOnline(a)));
        return list;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF0B0B0E : 0x80000000);
        int x = (width - W) / 2, y = (height - H) / 2;
        Hud.round(g, x - 1, y - 1, W + 2, H + 2, 0x30FFFFFF);
        Hud.round(g, x, y, W, H, 0xF6101015);
        g.fill(x + 8, y + 24, x + W - 8, y + 25, 0x20FFFFFF);
        Hud.logo(g, x + 8, y + 3, 30, 18);
        text(g, "←", x + 46, y + 7, Hud.MUTED);
        text(g, "Друзья", x + 66, y + 7, marksTab ? Hud.MUTED : Hud.TEXT);
        text(g, "Метки", x + 118, y + 7, marksTab ? Hud.TEXT : Hud.MUTED);
        g.fill(marksTab ? x + 118 : x + 66, y + 20, marksTab ? x + 118 + font.width(Hud.t("Метки")) : x + 66 + font.width(Hud.t("Друзья")), y + 22, Config.accent(255));
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);
        if (marksTab) drawMarks(g, x, y, mouseX, mouseY);
        else drawFriends(g, x, y, mouseX, mouseY);
    }

    private void drawFriends(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        text(g, "Нажми на друга: координаты, HP, броня и предметы (то, что игра показывает рядом)", x + 14, y + 32, Hud.MUTED);
        button(g, x + 180, y + 52, 70, mouseX, mouseY, "Добавить");
        button(g, x + 254, y + 52, 82, mouseX, mouseY, "На кого смотрю");
        long on = Social.friends.stream().filter(Social::isOnline).count();
        text(g, "Друзей: " + Social.friends.size() + "   В сети: " + on, x + 14, y + 76, Hud.MUTED);
        List<String> list = sortedFriends();
        g.enableScissor(x + 8, y + 90, x + W - 8, y + H - 8);
        for (int i = 0; i < list.size(); i++) {
            int ry = y + 90 + rowTop(list, i) - Math.round(scroll);
            String name = list.get(i);
            boolean online = Social.isOnline(name);
            boolean opened = name.equalsIgnoreCase(open);
            Hud.round(g, x + 14, ry, W - 28, rowH(name) - 3, in(mouseX, mouseY, x + 14, ry, W - 28, 21) || opened ? 0xFF23232C : 0xFF191920);
            Hud.round(g, x + 22, ry + 7, 7, 7, online ? 0xFF55FF77 : 0xFF55555F);
            text(g, name, x + 36, ry + 6, Hud.TEXT);
            text(g, online ? "в сети" : "не в сети", x + 130, ry + 6, online ? 0xFF55FF77 : Hud.MUTED);
            text(g, "✕", x + W - 30, ry + 6, 0xFFFF7777);
            text(g, opened ? "▴" : "▾", x + W - 46, ry + 6, Hud.MUTED);
            if (opened) drawDetails(g, x, ry, mouseX, mouseY, name);
        }
        if (list.isEmpty()) text(g, "Пока никого. Впиши ник и нажми «Добавить»", x + 14, y + 100, Hud.MUTED);
        g.disableScissor();
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, String s) {
        button(g, s, x, y, w, mouseX, mouseY);
    }

    private void drawMarks(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        text(g, "Введи координаты, выбери предмет, и метка появится в мире с расстоянием", x + 14, y + 32, Hud.MUTED);
        button(g, x + 266, y + 52, 70, mouseX, mouseY, "Я здесь");
        for (int i = 0; i < Social.ITEMS.length; i++) {
            int ix = x + 14 + i * 19;
            Hud.round(g, ix, y + 74, 18, 18, i == item ? Config.accent(200) : in(mouseX, mouseY, ix, y + 74, 18, 18) ? 0xFF23232C : 0xFF191920);
            g.item(Social.stack(Social.ITEMS[i]), ix + 1, y + 75);
        }
        button(g, x + 14, y + 98, 120, mouseX, mouseY, "Добавить метку");
        text(g, "Меток: " + Social.marks.size(), x + 142, y + 102, Hud.MUTED);
        g.enableScissor(x + 8, y + 118, x + W - 8, y + H - 8);
        var mc = minecraft;
        String dim = mc.level == null ? "" : mc.level.dimension().toString();
        for (int i = 0; i < Social.marks.size(); i++) {
            Social.Mark m = Social.marks.get(i);
            int ry = y + 118 + i * 22 - Math.round(scroll);
            Hud.round(g, x + 14, ry, W - 28, 20, in(mouseX, mouseY, x + 14, ry, W - 28, 20) ? 0xFF23232C : 0xFF191920);
            g.item(Social.stack(m.item()), x + 17, ry + 2);
            text(g, m.name(), x + 38, ry + 6, Hud.TEXT);
            text(g, (int) m.x() + " " + (int) m.y() + " " + (int) m.z() + "  " + Social.dimName(m.dim()), x + 130, ry + 6, Hud.MUTED);
            if (mc.player != null && m.dim().equals(dim))
                text(g, Math.round(mc.player.position().distanceTo(new net.minecraft.world.phys.Vec3(m.x(), m.y(), m.z()))) + " м", x + 262, ry + 6, Config.accent(255));
            text(g, "✕", x + W - 30, ry + 6, 0xFFFF7777);
        }
        g.disableScissor();
    }

    private void addMark() {
        try {
            if (minecraft.level == null) return;
            double px = Double.parseDouble(mx.getValue()), py = Double.parseDouble(my.getValue()), pz = Double.parseDouble(mz.getValue());
            String name = Social.clean(markName.getValue());
            if (name.isEmpty()) name = "Метка " + (Social.marks.size() + 1);
            Social.addMark(new Social.Mark(name, px, py, pz, minecraft.level.dimension().toString(), Social.ITEMS[item]));
            markName.setValue("");
            Hud.notify("Метка «" + name + "» добавлена");
        } catch (NumberFormatException e) {
            Hud.notify("Впиши координаты X Y Z");
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double px = event.x(), py = event.y();
        int x = (width - W) / 2, y = (height - H) / 2;
        if (in(px, py, x + W - 22, y + 3, 18, 18)) { onClose(); return true; }
        if (in(px, py, x + 42, y + 3, 18, 18)) { onClose(); return true; }
        if (in(px, py, x + 66, y + 3, 44, 18) && marksTab) { marksTab = false; updateTab(); MainMenu.click(1.1f); return true; }
        if (in(px, py, x + 118, y + 3, 44, 18) && !marksTab) { marksTab = true; updateTab(); MainMenu.click(1.1f); return true; }
        if (!marksTab) {
            if (in(px, py, x + 180, y + 52, 70, 16)) {
                if (Social.addFriend(nick.getValue())) nick.setValue("");
                MainMenu.click(1.2f);
                return true;
            }
            if (in(px, py, x + 254, y + 52, 82, 16)) {
                if (minecraft.crosshairPickEntity instanceof Player pl && Social.addFriend(pl.getName().getString()))
                    Hud.notify(pl.getName().getString() + " теперь друг");
                else Hud.notify("Наведи прицел на игрока");
                return true;
            }
            List<String> list = sortedFriends();
            for (int i = 0; i < list.size(); i++) {
                int ry = y + 90 + rowTop(list, i) - Math.round(scroll);
                String name = list.get(i);
                if (py < y + 90) continue;
                if (in(px, py, x + W - 36, ry, 22, 21)) {
                    Social.removeFriend(name);
                    if (name.equalsIgnoreCase(open)) open = "";
                    MainMenu.click(0.9f);
                    return true;
                }
                if (name.equalsIgnoreCase(open) && in(px, py, x + W - 110, ry + 52, 70, 16)) {
                    Social.Seen s = Social.info(minecraft, name);
                    if (s != null) {
                        Social.addMark(new Social.Mark(name, s.x(), s.y(), s.z(), s.dim(), "sword"));
                        Hud.notify("Метка «" + name + "» добавлена");
                    }
                    MainMenu.click(1.2f);
                    return true;
                }
                if (in(px, py, x + 14, ry, W - 28, 21)) {
                    open = name.equalsIgnoreCase(open) ? "" : name;
                    MainMenu.click(1.1f);
                    return true;
                }
            }
        } else {
            if (in(px, py, x + 266, y + 52, 70, 16) && minecraft.player != null) {
                mx.setValue(String.valueOf((int) Math.floor(minecraft.player.getX())));
                my.setValue(String.valueOf((int) Math.floor(minecraft.player.getY())));
                mz.setValue(String.valueOf((int) Math.floor(minecraft.player.getZ())));
                MainMenu.click(1.2f);
                return true;
            }
            for (int i = 0; i < Social.ITEMS.length; i++)
                if (in(px, py, x + 14 + i * 19, y + 74, 18, 18)) { item = i; MainMenu.click(1.3f); return true; }
            if (in(px, py, x + 14, y + 98, 120, 16)) { addMark(); MainMenu.click(1.2f); return true; }
            for (int i = 0; i < Social.marks.size(); i++)
                if (in(px, py, x + W - 36, y + 118 + i * 22 - Math.round(scroll), 22, 20) && py >= y + 118) {
                    Social.removeMark(i);
                    MainMenu.click(0.9f);
                    return true;
                }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<String> fl = sortedFriends();
        int total = marksTab ? Social.marks.size() * 22 : rowTop(fl, fl.size());
        float max = Math.max(0, total - (marksTab ? 104 : 132));
        scroll = (float) Math.max(0, Math.min(max, scroll - scrollY * 18));
        return true;
    }
}
