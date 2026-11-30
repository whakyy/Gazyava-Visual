package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/** Панель справа от меню: друзья и метки. */
final class SidePanel {
    private static final String[] TABS = {"Друзья", "Метки"};
    private static final int ROW = 26, CELL = 20, COLS = 6;
    private static final ItemStack[] ICONS = java.util.stream.Stream.of(
        Items.COMPASS, Items.CRAFTING_TABLE, Items.CHEST, Items.DIAMOND, Items.EMERALD, Items.IRON_INGOT,
        Items.GOLD_INGOT, Items.NETHERITE_INGOT, Items.DIAMOND_SWORD, Items.IRON_PICKAXE, Items.ENDER_PEARL,
        Items.ENDER_EYE, Items.OBSIDIAN, Items.TNT, Items.APPLE, Items.OAK_SAPLING, Items.SKELETON_SKULL)
        .map(ItemStack::new).toArray(ItemStack[]::new);

    // состояние сохраняется, пока открыта игра
    private static int tab;
    private static boolean form;
    private static Social.Mark editing;
    private static String icon = "minecraft:compass";
    private static final String[] drafts = {"", "", "", "", ""}; // ник, название, X, Y, Z

    private record Row(String title, String sub, int color, String action, Social.Mark mark, boolean header) {}

    private final EditBox[] boxes = new EditBox[drafts.length];
    private float scroll, maxScroll;
    private boolean shown;
    private Font font;
    private int x, y, w, h;

    EditBox[] create(Font font) {
        this.font = font;
        for (int i = 0; i < boxes.length; i++) {
            int index = i;
            EditBox box = new EditBox(font, 0, 0, 50, 16, Component.literal("Поле " + i));
            box.setMaxLength(i == 0 ? 17 : i == 1 ? 24 : 9);
            box.setValue(drafts[i]);
            box.setResponder(value -> drafts[index] = value);
            boxes[i] = box;
        }
        return boxes;
    }

    void place(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        set(0, x + 6, y + h - 22, w - 30);
        set(1, x + 8, y + 44, w - 16);
        int third = (w - 24) / 3;
        for (int i = 0; i < 3; i++) set(2 + i, x + 8 + i * (third + 4), y + 76, third);
    }

    private void set(int i, int bx, int by, int width) {
        boxes[i].setX(bx);
        boxes[i].setY(by);
        boxes[i].setWidth(width);
    }

    void visible(boolean value) {
        shown = value;
        for (int i = 0; i < boxes.length; i++)
            boxes[i].visible = shown && (i == 0 ? tab == 0 : tab == 1 && form);
    }

    boolean owns(EditBox box) {
        for (EditBox b : boxes) if (b == box) return true;
        return false;
    }

    EditBox boxAt(double mx, double my) {
        for (EditBox b : boxes) if (b.visible && b.isMouseOver(mx, my)) return b;
        return null;
    }

    boolean contains(double mx, double my) { return inside(mx, my, x, y, w, h); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int tx, int ty, int color) {
        g.text(font, Hud.t(s), tx, ty, color, false);
    }

    private String fit(String s, int width) {
        if (font.width(Hud.t(s)) <= width) return s;
        while (!s.isEmpty() && font.width(Hud.t(s + "…")) > width) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void button(GuiGraphicsExtractor g, String label, int bx, int by, int bw, int mouseX, int mouseY, boolean main) {
        boolean hover = inside(mouseX, mouseY, bx, by, bw, 16);
        Hud.round(g, bx, by, bw, 16, main ? Config.accent(hover ? 150 : 90) : hover ? 0xFF353542 : 0xFF24242D);
        text(g, label, bx + (bw - font.width(Hud.t(label))) / 2, by + 3, Hud.TEXT);
    }

    private int listBottom() { return y + h - 28; }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        if (tab == 0) {
            List<String> sorted = new ArrayList<>(Social.friends);
            sorted.sort(java.util.Comparator.<String, Boolean>comparing(n -> !Social.online(n))
                .thenComparing(String.CASE_INSENSITIVE_ORDER));
            long online = sorted.stream().filter(Social::online).count();
            rows.add(new Row("В сети: " + online + " из " + sorted.size(), "", 0, "", null, true));
            for (String nick : sorted) {
                int ping = Social.ping(nick);
                rows.add(new Row(nick, ping >= 0 ? "● в сети · " + ping + " мс" : "○ нет на сервере",
                    ping >= 0 ? 0xFF6BE58A : Hud.MUTED, "✕", null, false));
            }
            List<String> others = Social.others();
            if (!others.isEmpty()) rows.add(new Row("Игроки на сервере", "", 0, "", null, true));
            for (String nick : others)
                rows.add(new Row(nick, "нажми +, чтобы добавить", Hud.MUTED, "+", null, false));
        } else {
            var player = Minecraft.getInstance().player;
            for (Social.Mark m : Social.marks()) {
                int dist = player == null ? 0 : (int) Math.sqrt(player.distanceToSqr(m.x() + 0.5, m.y(), m.z() + 0.5));
                rows.add(new Row(m.name(), m.x() + " " + m.y() + " " + m.z() + " · " + dist + "м",
                    Hud.MUTED, "✕", m, false));
            }
        }
        return rows;
    }

    void draw(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY, float delta) {
        Hud.round(g, x - 1, y - 1, w + 2, h + 2, 0x30FFFFFF);
        Hud.round(g, x, y, w, h, 0xF60D0D12);
        Backdrop.line(g, x + 8, y, w - 16);
        int tw = (w - 8) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 4 + i * tw;
            if (i == tab || inside(mouseX, mouseY, tx, y + 4, tw - 2, 17))
                Hud.round(g, tx, y + 4, tw - 2, 17, i == tab ? Config.accent(55) : 0x10FFFFFF);
            text(g, TABS[i], tx + (tw - 2 - font.width(Hud.t(TABS[i]))) / 2, y + 8, i == tab ? Hud.TEXT : Hud.MUTED);
        }
        if (tab == 1 && form) drawForm(g, mouseX, mouseY);
        else drawList(g, mouseX, mouseY);

        if (tab == 0) {
            int sx = x + w - 21, sy = y + h - 22;
            button(g, "+", sx, sy, 16, mouseX, mouseY, true);
        } else if (!form) button(g, "+ Новая метка", x + 6, y + h - 22, w - 12, mouseX, mouseY, true);
        for (EditBox box : boxes) if (box.visible) box.extractRenderState(g, mouseX, mouseY, delta);
        if (tab == 0 && drafts[0].isEmpty() && !boxes[0].isFocused())
            text(g, "Ник друга…", x + 10, y + h - 18, Hud.MUTED);
    }

    private void drawForm(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        text(g, editing == null ? "Новая метка" : "Изменить метку", x + 8, y + 28, Hud.TEXT);
        if (drafts[1].isEmpty() && !boxes[1].isFocused()) text(g, "название ↓", x + w - 62, y + 28, Hud.MUTED);
        int third = (w - 24) / 3;
        for (int i = 0; i < 3; i++) text(g, "XYZ".substring(i, i + 1), x + 8 + i * (third + 4), y + 64, Hud.MUTED);
        text(g, "Пусто = где стоишь", x + 8, y + 96, Hud.MUTED);
        int gx = x + (w - COLS * CELL) / 2, gy = y + 110;
        var player = Minecraft.getInstance().player;
        // первая ячейка — предмет из руки
        for (int i = 0; i <= ICONS.length; i++) {
            int cx = gx + i % COLS * CELL, cy = gy + i / COLS * CELL;
            ItemStack stack = i > 0 ? ICONS[i - 1] : player == null ? ItemStack.EMPTY : player.getMainHandItem();
            boolean chosen = !stack.isEmpty() && Waypoints.id(stack).equals(icon);
            Hud.round(g, cx + 1, cy + 1, CELL - 2, CELL - 2,
                chosen ? Config.accent(140) : inside(mouseX, mouseY, cx, cy, CELL, CELL) ? 0xFF30303B : 0xFF191920);
            if (!stack.isEmpty()) g.item(stack, cx + 2, cy + 2);
            if (i == 0) text(g, "✋", cx + 12, cy + 9, Hud.TEXT);
        }
        g.item(Waypoints.stack(icon), x + 8, y + 172);
        text(g, "Выбранный предмет", x + 28, y + 176, Hud.MUTED);
        int half = (w - 16) / 2;
        button(g, "Сохранить", x + 6, y + h - 22, half, mouseX, mouseY, true);
        button(g, "Отмена", x + 10 + half, y + h - 22, half, mouseX, mouseY, false);
    }

    private void drawList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<Row> rows = rows();
        int top = y + 26, bottom = listBottom();
        maxScroll = Math.max(0, rows.size() * ROW - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
        g.enableScissor(x + 3, top, x + w - 3, bottom);
        if (tab == 1 && rows.isEmpty()) {
            text(g, "Меток пока нет", x + 10, top + 6, Hud.MUTED);
            text(g, "Добавь по кнопке ниже", x + 10, top + 18, Hud.MUTED);
        }
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int ry = top + i * ROW - Math.round(scroll);
            if (ry + ROW < top || ry > bottom) continue;
            if (row.header) {
                text(g, fit(row.title, w - 16), x + 9, ry + 10, Config.accent(255));
                continue;
            }
            Hud.round(g, x + 5, ry, w - 10, ROW - 3,
                inside(mouseX, mouseY, x + 5, ry, w - 10, ROW - 3) ? 0xFF262630 : 0xFF17171E);
            int tx = x + 11;
            if (row.mark != null) {
                g.item(Waypoints.stack(row.mark.item()), x + 8, ry + 3);
                tx = x + 28;
            }
            text(g, fit(row.title, x + w - 22 - tx), tx, ry + 2, Hud.TEXT);
            text(g, fit(row.sub, x + w - 22 - tx), tx, ry + 12, row.color);
            text(g, row.action, x + w - 18, ry + 7, Hud.MUTED);
        }
        g.disableScissor();
    }

    void click(double mx, double my) {
        int tw = (w - 8) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            if (inside(mx, my, x + 4 + i * tw, y + 4, tw - 2, 17)) {
                tab = i;
                scroll = 0;
                MainMenu.click(1.1f);
                return;
            }
        }
        if (tab == 1 && form) {
            clickForm(mx, my);
            return;
        }
        if (tab == 0 && inside(mx, my, x + w - 21, y + h - 22, 16, 16)) {
            submit();
            return;
        }
        if (tab == 1 && inside(mx, my, x + 6, y + h - 22, w - 12, 16)) {
            openForm(null);
            return;
        }
        int top = y + 26;
        if (!inside(mx, my, x + 5, top, w - 10, listBottom() - top)) return;
        List<Row> rows = rows();
        int i = (int) ((my - top + Math.round(scroll)) / ROW);
        if (i < 0 || i >= rows.size() || rows.get(i).header) return;
        Row row = rows.get(i);
        boolean action = mx >= x + w - 26;
        if (row.mark != null) {
            if (action) Social.removeMark(row.mark);
            else openForm(row.mark);
        } else if (action) {
            if (row.action.equals("+")) Social.addFriend(row.title);
            else Social.removeFriend(row.title);
        } else if (row.action.equals("✕")) {
            Minecraft.getInstance().keyboardHandler.setClipboard("/msg " + row.title + " ");
            Hud.notify("Скопировано: /msg " + row.title);
        }
        MainMenu.click(1.2f);
    }

    private void openForm(Social.Mark mark) {
        if (Minecraft.getInstance().player == null) {
            Hud.notify("Сначала зайди в мир");
            return;
        }
        editing = mark;
        form = true;
        icon = mark == null ? "minecraft:compass" : mark.item();
        boxes[1].setValue(mark == null ? "" : mark.name());
        boxes[2].setValue(mark == null ? "" : String.valueOf(mark.x()));
        boxes[3].setValue(mark == null ? "" : String.valueOf(mark.y()));
        boxes[4].setValue(mark == null ? "" : String.valueOf(mark.z()));
        MainMenu.click(1.1f);
    }

    private void clickForm(double mx, double my) {
        int gx = x + (w - COLS * CELL) / 2, gy = y + 110;
        var player = Minecraft.getInstance().player;
        for (int i = 0; i <= ICONS.length; i++) {
            if (!inside(mx, my, gx + i % COLS * CELL, gy + i / COLS * CELL, CELL, CELL)) continue;
            ItemStack stack = i > 0 ? ICONS[i - 1] : player == null ? ItemStack.EMPTY : player.getMainHandItem();
            if (stack.isEmpty()) Hud.notify("В руке пусто");
            else icon = Waypoints.id(stack);
            MainMenu.click(1.2f);
            return;
        }
        int half = (w - 16) / 2;
        if (inside(mx, my, x + 6, y + h - 22, half, 16)) submit();
        else if (inside(mx, my, x + 10 + half, y + h - 22, half, 16)) {
            form = false;
            MainMenu.click(0.9f);
        }
    }

    void submit() {
        if (tab == 0) {
            if (drafts[0].isBlank()) return;
            Social.addFriend(drafts[0].trim());
            boxes[0].setValue("");
        } else {
            var player = Minecraft.getInstance().player;
            if (!form || player == null) return;
            int[] here = {player.getBlockX(), player.getBlockY(), player.getBlockZ()};
            int[] at = new int[3];
            try {
                for (int i = 0; i < 3; i++)
                    at[i] = drafts[2 + i].isBlank() ? here[i] : Integer.parseInt(drafts[2 + i].trim());
            } catch (NumberFormatException e) {
                Hud.notify("Координаты — целые числа");
                return;
            }
            String name = drafts[1].isBlank() ? "Метка" : drafts[1].trim();
            Social.saveMark(editing, name, at[0], at[1], at[2], icon);
            form = false;
        }
        MainMenu.click(1.2f);
    }

    void scroll(double amount) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (float) amount * ROW));
    }
}
