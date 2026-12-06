package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.List;

/** Меню конфигов: новый, загрузить, перезаписать, переименовать, удалить, обмен кодом. */
public class ConfigScreen extends Screen {
    private static final int W = 350, H = 230, ROW = 24, ROWS = 5;
    private static final String[] TOP = {"+ Новый", "Вставить код"};
    private static final String[] BOTTOM = {"Загрузить", "Перезаписать", "Переименовать", "Скопировать код", "Удалить"};

    private final Screen parent;
    private EditBox nameBox;
    private List<String> names;
    private static String selected;
    private int scroll;
    private String status = "";
    private long deleteAsked, overwriteAsked;

    public ConfigScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    @Override
    protected void init() {
        String typed = nameBox == null ? "" : nameBox.getValue();
        nameBox = new EditBox(font, left() + 12, top() + 32, 160, 18, Component.literal("Имя конфига"));
        nameBox.setMaxLength(24);
        nameBox.setValue(typed);
        addRenderableWidget(nameBox);
        refresh();
    }

    private void refresh() {
        names = Profiles.list();
        if (selected != null && !names.contains(selected)) selected = null;
        scroll = Math.max(0, Math.min(scroll, names.size() - ROWS));
    }

    // прямоугольники кнопок: {x, y, ширина}
    private int[] topButton(int i) {
        return new int[] {left() + 178 + i * 82, top() + 32, 78};
    }

    private int[] bottomButton(int i) {
        if (i < 3) return new int[] {left() + 12 + i * 110, top() + 184, 106};
        return new int[] {left() + 12 + (i - 3) * 165, top() + 206, 161};
    }

    private static boolean over(int[] b, double mx, double my) {
        return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + 18;
    }

    private void button(GuiGraphicsExtractor g, int[] b, String label, boolean active, int mx, int my) {
        boolean hover = active && over(b, mx, my);
        Hud.round(g, b[0], b[1], b[2], 18, hover ? 0xFFEDEDF0 : 0xFF23232C);
        Component c = Hud.t(label);
        g.text(font, c, b[0] + (b[2] - font.width(c)) / 2, b[1] + 4,
            hover ? 0xFF0B0B0E : active ? Hud.TEXT : 0xFF5C5C66, false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF0B0B0E : 0x80000000);
        int x = left(), y = top();
        Hud.round(g, x - 1, y - 1, W + 2, H + 2, 0x30FFFFFF);
        Hud.round(g, x, y, W, H, 0xF6101015);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = left(), y = top();
        Hud.logo(g, x + 8, y + 5, 30, 18);
        g.text(font, Hud.t("Конфиги"), x + 43, y + 9, Hud.TEXT, false);
        g.text(font, Hud.t("✕"), x + W - 16, y + 9, Hud.MUTED, false);
        super.extractRenderState(g, mouseX, mouseY, delta); // поле ввода
        for (int i = 0; i < TOP.length; i++) button(g, topButton(i), TOP[i], true, mouseX, mouseY);

        if (names.isEmpty())
            g.text(font, Hud.t("Пока пусто. Впиши имя и нажми «+ Новый»."), x + 20, y + 62, Hud.MUTED, false);
        for (int i = 0; i < ROWS && i + scroll < names.size(); i++) {
            String name = names.get(i + scroll);
            int ry = y + 56 + i * ROW;
            boolean hover = mouseX >= x + 12 && mouseX < x + W - 12 && mouseY >= ry && mouseY < ry + ROW - 3;
            Hud.round(g, x + 12, ry, W - 24, ROW - 3,
                name.equals(selected) ? 0xFF2C2C38 : hover ? 0xFF22222B : 0xFF191920);
            if (name.equals(selected)) Hud.round(g, x + 20, ry + 8, 6, 6, Config.accent(255));
            g.text(font, Hud.t(name), x + 32, ry + 5, Hud.TEXT, false);
        }
        if (names.size() > ROWS) {
            Component more = Hud.t((scroll + 1) + "–" + (scroll + ROWS) + " из " + names.size());
            g.text(font, more, x + W - 34 - font.width(more), y + 9, Hud.MUTED, false);
        }
        g.text(font, Hud.t(status), x + 14, y + 173, Config.accent(255), false);
        for (int i = 0; i < BOTTOM.length; i++) {
            String label = BOTTOM[i];
            long now = System.currentTimeMillis();
            if (i == 1 && now - overwriteAsked < 3000) label = "Точно?";
            if (i == 4 && now - deleteAsked < 3000) label = "Точно удалить?";
            button(g, bottomButton(i), label, selected != null, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int x = left(), y = top();
        if (mx >= x + W - 24 && mx < x + W && my >= y && my < y + 24) {
            onClose();
            return true;
        }
        for (int i = 0; i < TOP.length; i++) {
            if (over(topButton(i), mx, my)) {
                MainMenu.click(1.1f);
                create(i == 1);
                return true;
            }
        }
        for (int i = 0; i < ROWS && i + scroll < names.size(); i++) {
            int ry = y + 56 + i * ROW;
            if (mx >= x + 12 && mx < x + W - 12 && my >= ry && my < ry + ROW - 3) {
                String name = names.get(i + scroll);
                if (doubleClick && name.equals(selected)) load();
                else if (!name.equals(selected)) {
                    selected = name;
                    deleteAsked = overwriteAsked = 0;
                }
                MainMenu.click(1.2f);
                return true;
            }
        }
        for (int i = 0; i < BOTTOM.length; i++) {
            if (selected != null && over(bottomButton(i), mx, my)) {
                MainMenu.click(1.1f);
                action(i);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void create(boolean fromClipboard) {
        String name = Profiles.freeName(Profiles.clean(nameBox.getValue()));
        boolean ok = fromClipboard
            ? Profiles.importCode(name, minecraft.keyboardHandler.getClipboard())
            : Profiles.save(name);
        if (ok) {
            selected = name;
            nameBox.setValue("");
            status = (fromClipboard ? "Добавлен из кода: " : "Создан: ") + name;
        } else status = fromClipboard ? "В буфере нет рабочего кода конфига" : "Не удалось сохранить";
        refresh();
        if (ok) scroll = Math.max(0, Math.min(names.indexOf(name), names.size() - ROWS));
    }

    private void load() {
        if (Profiles.load(selected)) {
            status = "Загружен: " + selected;
            Hud.notify("Конфиг загружен: " + selected);
        } else status = "Конфиг повреждён или не читается";
    }

    private void action(int i) {
        long now = System.currentTimeMillis();
        switch (i) {
            case 0 -> load();
            case 1 -> {
                if (now - overwriteAsked > 3000) overwriteAsked = now;
                else {
                    status = Profiles.save(selected) ? "Перезаписан: " + selected : "Не удалось сохранить";
                    overwriteAsked = 0;
                }
            }
            case 2 -> {
                String to = Profiles.clean(nameBox.getValue());
                if (to.isEmpty()) status = "Сначала впиши новое имя в поле сверху";
                else if (Profiles.exists(to)) status = "Такое имя уже есть";
                else if (Profiles.rename(selected, to)) {
                    selected = to;
                    nameBox.setValue("");
                    status = "Переименован: " + to;
                } else status = "Не удалось переименовать";
                refresh();
            }
            case 3 -> {
                String code = Profiles.export(selected);
                if (code != null) minecraft.keyboardHandler.setClipboard(code);
                status = code != null ? "Код скопирован, можно отправить другу" : "Не удалось прочитать конфиг";
            }
            default -> {
                if (now - deleteAsked > 3000) deleteAsked = now;
                else {
                    status = Profiles.delete(selected) ? "Удалён: " + selected : "Не удалось удалить";
                    deleteAsked = 0;
                    refresh();
                }
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, Math.min(names.size() - ROWS, scroll - (int) Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
