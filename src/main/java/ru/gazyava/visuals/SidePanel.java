package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

/** Панель справа от меню: Вась AI, друзья и метки. */
final class SidePanel {
    private static final String[] TABS = {"Вась AI", "Друзья", "Метки"};
    private static final int ROW = 26, LINE = 10;
    private static int tab;
    private static final String[] drafts = {"", "", ""};

    private float scroll; // в чате — отступ от низа, в списках — от верха
    private float maxScroll;
    private int x, y, w, h;
    EditBox input;

    EditBox create(Font font) {
        input = new EditBox(font, 0, 0, 100, 16, Component.literal("Вась AI"));
        input.setMaxLength(300);
        input.setValue(drafts[tab]);
        input.setResponder(value -> drafts[tab] = value);
        return input;
    }

    void place(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        input.setX(x + 6);
        input.setY(y + h - 22);
        input.setWidth(w - 30);
    }

    boolean contains(double mx, double my) { return inside(mx, my, x, y, w, h); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private static String fit(Font font, String s, int width) {
        if (font.width(Hud.t(s)) <= width) return s;
        while (!s.isEmpty() && font.width(Hud.t(s + "…")) > width) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static List<String> wrap(Font font, String s, int width) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : s.split("\n")) {
            String line = "";
            for (String word : paragraph.split(" ")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (font.width(Hud.t(next)) <= width) {
                    line = next;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line);
                line = word;
                // слишком длинное слово режем по буквам
                while (line.length() > 1 && font.width(Hud.t(line)) > width) {
                    int cut = line.length() - 1;
                    while (cut > 1 && font.width(Hud.t(line.substring(0, cut))) > width) cut--;
                    lines.add(line.substring(0, cut));
                    line = line.substring(cut);
                }
            }
            if (!line.isEmpty()) lines.add(line);
        }
        return lines;
    }

    void draw(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY, float delta) {
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, 0x30FFFFFF);
        Hud.round(g, x, y, w, h, 0xF6101015);
        int tw = (w - 8) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 4 + i * tw;
            if (i == tab || inside(mouseX, mouseY, tx, y + 4, tw - 2, 17))
                Hud.round(g, tx, y + 4, tw - 2, 17, i == tab ? 0x22FFFFFF : 0x10FFFFFF);
            if (i == tab) g.fill(tx + 8, y + 22, tx + tw - 10, y + 23, Config.accent(255));
            int width = font.width(Hud.t(TABS[i]));
            text(g, font, TABS[i], tx + (tw - 2 - width) / 2, y + 8, i == tab ? Hud.TEXT : Hud.MUTED);
        }
        int top = y + 28, bottom = y + h - 28;
        g.enableScissor(x + 3, top, x + w - 3, bottom);
        if (tab == 0) drawChat(g, font, top, bottom);
        else drawList(g, font, top, bottom, mouseX, mouseY);
        g.disableScissor();

        int sx = x + w - 21, sy = y + h - 22;
        Hud.round(g, sx, sy, 16, 16, inside(mouseX, mouseY, sx, sy, 16, 16) ? Config.accent(255) : 0xFF2A2A34);
        text(g, font, tab == 0 ? "➤" : "+", sx + 5, sy + 3, Hud.TEXT);
        input.extractRenderState(g, mouseX, mouseY, delta);
        if (input.getValue().isEmpty() && !input.isFocused())
            text(g, font, tab == 0 ? "Спроси Вася…" : tab == 1 ? "Ник друга…" : "Название метки…",
                x + 10, y + h - 18, Hud.MUTED);
    }

    private void drawChat(GuiGraphicsExtractor g, Font font, int top, int bottom) {
        record Line(String text, String role, boolean last) {}
        List<Line> lines = new ArrayList<>();
        for (Assistant.Msg m : Assistant.messages) {
            List<String> parts = wrap(font, m.text(), w - 22);
            for (int i = 0; i < parts.size(); i++) lines.add(new Line(parts.get(i), m.role(), i == parts.size() - 1));
        }
        if (Assistant.waiting) lines.add(new Line("Вась думает" + ".".repeat((int) (System.currentTimeMillis() / 400 % 4)), "info", true));
        int total = 0;
        for (Line l : lines) total += LINE + (l.last ? 4 : 0);
        maxScroll = Math.max(0, total - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
        int ly = (total < bottom - top ? top + total : bottom + Math.round(scroll));
        for (int i = lines.size() - 1; i >= 0; i--) {
            Line l = lines.get(i);
            ly -= LINE + (l.last ? 4 : 0);
            if (ly + LINE < top || ly > bottom) continue;
            boolean mine = l.role.equals("user");
            int width = font.width(Hud.t(l.text));
            int lx = mine ? x + w - 10 - width : x + 10;
            if (!l.role.equals("info")) g.fill(lx - 3, ly - 1, lx + width + 3, ly + LINE - 1, mine ? Config.accent(55) : 0xFF1E1E27);
            text(g, font, l.text, lx, ly, l.role.equals("info") ? Hud.MUTED : Hud.TEXT);
        }
    }

    private void drawList(GuiGraphicsExtractor g, Font font, int top, int bottom, int mouseX, int mouseY) {
        List<Social.Mark> marks = tab == 2 ? Social.marks() : List.of();
        int count = tab == 1 ? Social.friends.size() : marks.size();
        maxScroll = Math.max(0, count * ROW - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
        if (count == 0) {
            String hint = tab == 1 ? "Пока пусто. Впиши ник друга внизу."
                : "Впиши название внизу, и я запомню, где ты стоишь.";
            int ly = top + 6;
            for (String line : wrap(font, hint, w - 20)) {
                text(g, font, line, x + 10, ly, Hud.MUTED);
                ly += LINE;
            }
        }
        var player = Minecraft.getInstance().player;
        for (int i = 0; i < count; i++) {
            int ry = top + i * ROW - Math.round(scroll);
            Hud.round(g, x + 5, ry, w - 10, ROW - 3,
                inside(mouseX, mouseY, x + 5, ry, w - 10, ROW - 3) ? 0xFF23232C : 0xFF191920);
            String title, sub;
            int color = Hud.MUTED;
            if (tab == 1) {
                title = Social.friends.get(i);
                boolean online = Social.online(title);
                sub = online ? "на этом сервере" : "нет на сервере";
                if (online) color = 0xFF6BE58A;
            } else {
                Social.Mark m = marks.get(i);
                title = m.name();
                int dist = player == null ? 0 : (int) Math.sqrt(player.distanceToSqr(m.x() + 0.5, m.y(), m.z() + 0.5));
                sub = m.x() + " " + m.y() + " " + m.z() + " · " + dist + "м";
            }
            text(g, font, fit(font, title, w - 38), x + 11, ry + 2, Hud.TEXT);
            text(g, font, fit(font, sub, w - 38), x + 11, ry + 12, color);
            text(g, font, "✕", x + w - 19, ry + 7, Hud.MUTED);
        }
    }

    void click(double mx, double my) {
        int tw = (w - 8) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            if (inside(mx, my, x + 4 + i * tw, y + 4, tw - 2, 17)) {
                tab = i;
                scroll = 0;
                input.setValue(drafts[tab]);
                MainMenu.click(1.1f);
                return;
            }
        }
        if (inside(mx, my, x + w - 21, y + h - 22, 16, 16)) {
            submit();
            return;
        }
        int top = y + 28;
        if (tab == 0 || !inside(mx, my, x + 5, top, w - 10, h - 56)) return;
        int i = (int) ((my - top + Math.round(scroll)) / ROW);
        List<Social.Mark> marks = tab == 2 ? Social.marks() : List.of();
        if (i < 0 || i >= (tab == 1 ? Social.friends.size() : marks.size())) return;
        if (mx >= x + w - 26) {
            if (tab == 1) Social.removeFriend(Social.friends.get(i));
            else Social.removeMark(marks.get(i));
        } else {
            // клик по строке копирует ник или координаты
            String copy = tab == 1 ? Social.friends.get(i)
                : marks.get(i).x() + " " + marks.get(i).y() + " " + marks.get(i).z();
            Minecraft.getInstance().keyboardHandler.setClipboard(copy);
            Hud.notify("Скопировано: " + copy);
        }
        MainMenu.click(1.2f);
    }

    void submit() {
        String value = input.getValue().trim();
        if (value.isEmpty() || tab == 0 && Assistant.waiting && !value.startsWith("/")) return;
        if (tab == 0) Assistant.send(value);
        else if (tab == 1) Social.addFriend(value);
        else Social.addMark(value);
        input.setValue("");
        if (tab == 0) scroll = 0;
        MainMenu.click(1.2f);
    }

    void scroll(double amount) {
        float step = (float) amount * (tab == 0 ? LINE * 2 : ROW);
        scroll = Math.max(0, Math.min(maxScroll, scroll + (tab == 0 ? step : -step)));
    }
}
