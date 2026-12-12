package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Смена аккаунта прямо в игре: локальный ник или Microsoft. */
public class AccountScreen extends Screen {
    private static final int W = 350, H = 230;
    private final Screen parent;
    private EditBox nick, client;
    private float scroll;

    public AccountScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        nick = box(x + 14, y + 52, 150, 16, "Ник для локального", 16);
        client = box(x + 14, y + 92, 236, 16, "Client ID приложения Azure", 40);
        client.setValue(Accounts.clientId);
        client.setResponder(s -> {
            Accounts.clientId = s.trim();
            Accounts.save();
        });
    }

    private EditBox box(int x, int y, int w, int h, String hint, int max) {
        EditBox b = new EditBox(font, x, y, w, h, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        addRenderableWidget(b);
        return b;
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    private static boolean in(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, int mx, int my) {
        Hud.round(g, x, y, w, 16, in(mx, my, x, y, w, 16) ? Config.accent(255) : Config.accent(150));
        text(g, s, x + (w - font.width(Hud.t(s))) / 2, y + 4, 0xFF111117);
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
        text(g, "Аккаунты", x + 66, y + 7, Hud.TEXT);
        text(g, "✕", x + W - 16, y + 7, Hud.MUTED);
        text(g, "Сейчас: " + Accounts.current(), x + 14, y + 32, Config.accent(255));
        button(g, "Добавить", x + 168, y + 52, 70, mouseX, mouseY);
        text(g, "Локальный: без лицензии, для одиночной и серверов без проверки", x + 14, y + 72, Hud.MUTED);
        button(g, Accounts.clientId.isEmpty() ? "Нужен ID" : "Войти Microsoft", x + 254, y + 92, 82, mouseX, mouseY);
        if (!Accounts.code.isEmpty()) {
            text(g, "Код: " + Accounts.code, x + 14, y + 114, Config.accent(255));
            text(g, Accounts.link, x + 120, y + 114, Hud.TEXT);
            button(g, "Копировать код", x + 14, y + 126, 92, mouseX, mouseY);
            button(g, "Копировать ссылку", x + 110, y + 126, 104, mouseX, mouseY);
        } else {
            text(g, Accounts.message.isEmpty() ? "Microsoft: вход по коду (Client ID бесплатного приложения Azure)" : Accounts.message,
                x + 14, y + 114, Hud.MUTED);
        }
        g.enableScissor(x + 8, y + 146, x + W - 8, y + H - 6);
        for (int i = 0; i < Accounts.list.size(); i++) {
            Accounts.Acc a = Accounts.list.get(i);
            int ry = y + 146 + i * 22 - Math.round(scroll);
            boolean active = a.name().equalsIgnoreCase(Accounts.current());
            Hud.round(g, x + 14, ry, W - 28, 20, in(mouseX, mouseY, x + 14, ry, W - 28, 20) || active ? 0xFF23232C : 0xFF191920);
            Hud.round(g, x + 22, ry + 7, 7, 7, active ? 0xFF55FF77 : 0xFF55555F);
            text(g, a.name(), x + 36, ry + 6, Hud.TEXT);
            text(g, a.ms() ? "Microsoft" : "Локальный", x + 170, ry + 6, a.ms() ? 0xFF7FB8FF : Hud.MUTED);
            text(g, "✕", x + W - 30, ry + 6, 0xFFFF7777);
        }
        if (Accounts.list.isEmpty()) text(g, "Пока нет сохранённых аккаунтов", x + 14, y + 156, Hud.MUTED);
        g.disableScissor();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double px = event.x(), py = event.y();
        int x = (width - W) / 2, y = (height - H) / 2;
        if (in(px, py, x + W - 22, y + 3, 18, 18) || in(px, py, x + 42, y + 3, 18, 18)) { onClose(); return true; }
        if (in(px, py, x + 168, y + 52, 70, 16)) {
            if (Accounts.addLocal(nick.getValue())) { Accounts.message = "Добавлен: " + nick.getValue().trim(); nick.setValue(""); }
            MainMenu.click(1.2f);
            return true;
        }
        if (in(px, py, x + 254, y + 92, 82, 16)) { Accounts.loginMicrosoft(); MainMenu.click(1.2f); return true; }
        if (!Accounts.code.isEmpty()) {
            if (in(px, py, x + 14, y + 126, 92, 16)) { minecraft.keyboardHandler.setClipboard(Accounts.code); Hud.notify("Код скопирован"); return true; }
            if (in(px, py, x + 110, y + 126, 104, 16)) { minecraft.keyboardHandler.setClipboard(Accounts.link); Hud.notify("Ссылка скопирована"); return true; }
        }
        if (py < y + 146) return false;
        for (int i = 0; i < Accounts.list.size(); i++) {
            int ry = y + 146 + i * 22 - Math.round(scroll);
            if (in(px, py, x + W - 36, ry, 22, 20)) { Accounts.remove(i); MainMenu.click(0.9f); return true; }
            if (in(px, py, x + 14, ry, W - 50, 20)) { Accounts.use(Accounts.list.get(i)); MainMenu.click(1.2f); return true; }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float max = Math.max(0, Accounts.list.size() * 22 - 76);
        scroll = (float) Math.max(0, Math.min(max, scroll - scrollY * 18));
        return true;
    }
}
