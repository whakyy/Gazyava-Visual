package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Встроенный магазин: моды, ресурспаки и шейдеры прямо из игры. */
public class StoreScreen extends Screen {
    private static final int ROW = 28, ENTER = 257, KP_ENTER = 335;
    // состояние загрузок живёт дольше экрана
    private static final Map<String, String> STATE = new HashMap<>();
    private static Modrinth.Kind kind = Modrinth.Kind.MOD;
    private static String query = "", note = "";

    private final Screen parent;
    private List<Modrinth.Item> items = List.of();
    private EditBox box;
    private String status = "";
    private int offset, page, request;
    private boolean loaded;

    public StoreScreen(Screen parent) {
        super(Component.literal("Загрузки"));
        this.parent = parent;
    }

    private int w() { return Math.min(380, width - 12); }
    private int left() { return (width - w()) / 2; }
    private int perPage() { return Math.max(1, (height - 62 - 44) / ROW); }

    @Override
    protected void init() {
        box = new EditBox(font, left(), 36, w() - 64, 18, Component.literal("Поиск"));
        box.setMaxLength(60);
        box.setValue(query);
        box.setResponder(s -> query = s);
        addRenderableWidget(box);
        page = 0;
        if (!loaded) load(0);
    }

    private void load(int from) {
        loaded = true;
        int id = ++request;
        Modrinth.Kind k = kind;
        String q = query;
        offset = from;
        page = 0;
        items = List.of();
        status = "Загрузка...";
        CompletableFuture.supplyAsync(() -> {
            try {
                return Modrinth.search(k, q, from);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((result, error) -> minecraft.execute(() -> {
            if (id != request) return;
            if (error != null) status = "Нет связи с Modrinth. Нажми «Найти» ещё раз";
            else {
                items = result;
                status = result.isEmpty() ? "Ничего не найдено" : "";
            }
        }));
    }

    private void download(Modrinth.Item item) {
        Modrinth.Kind k = kind;
        String now = STATE.get(item.id());
        if ("...".equals(now) || "Готово".equals(now)) return;
        STATE.put(item.id(), "...");
        note = "Качаю: " + item.title();
        var game = minecraft;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Optional.ofNullable(Modrinth.install(k, item.id()));
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        }).whenComplete((file, error) -> game.execute(() -> {
            if (error != null) {
                STATE.put(item.id(), "Повтор");
                Throwable cause = error;
                while (cause.getCause() != null) cause = cause.getCause();
                note = "Не скачалось: " + cause.getMessage();
                return;
            }
            STATE.put(item.id(), "Готово");
            if (file.isEmpty()) note = "Уже установлено";
            else if (k == Modrinth.Kind.MOD) note = "Мод скачан. Заработает после перезапуска игры";
            else if (k == Modrinth.Kind.SHADER) note = "Шейдер скачан. Если ставился Iris, перезапусти игру";
            else {
                // ресурспак включаем сразу
                PackRepository packs = game.getResourcePackRepository();
                packs.reload();
                if (packs.addPack("file/" + file.get())) {
                    game.options.updateResourcePacks(packs);
                    note = "Ресурспак скачан и включён";
                } else note = "Ресурспак скачан";
            }
        }));
    }

    // нижняя панель: назад по странице, вперёд, выход
    private int footerX(int i) { return left() + i * (w() / 3); }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fillGradient(0, 0, width, height, 0xFF17171C, 0xFF050506);
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, boolean active, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 18;
        Hud.round(g, x, y, w, 18, active ? Config.accent(255) : hover ? 0x40FFFFFF : 0x20FFFFFF);
        Component c = Hud.t(label);
        g.text(font, c, x + (w - font.width(c)) / 2, y + 5, active ? 0xFF0B0B0E : Hud.TEXT, false);
    }

    private void line(GuiGraphicsExtractor g, String s, int x, int y, int max, int color) {
        s = s.replace('\n', ' ');
        if (font.width(Hud.t(s)) > max) {
            while (!s.isEmpty() && font.width(Hud.t(s + "...")) > max) s = s.substring(0, s.length() - 1);
            s += "...";
        }
        g.text(font, Hud.t(s), x, y, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int x = left(), tab = w() / 3;
        for (Modrinth.Kind k : Modrinth.Kind.values())
            button(g, k.title, x + k.ordinal() * tab, 10, tab - 3, k == kind, mouseX, mouseY);
        button(g, "Найти", x + w() - 60, 36, 60, false, mouseX, mouseY);

        for (int i = 0; i < perPage() && page + i < items.size(); i++) {
            Modrinth.Item item = items.get(page + i);
            int y = 60 + i * ROW;
            Hud.round(g, x, y, w(), ROW - 3, 0xFF191920);
            line(g, item.title(), x + 7, y + 3, w() - 84, Hud.TEXT);
            line(g, item.description(), x + 7, y + 14, w() - 84, Hud.MUTED);
            String state = STATE.getOrDefault(item.id(), "Скачать");
            button(g, state, x + w() - 70, y + 3, 66, state.equals("Готово"), mouseX, mouseY);
        }
        if (!status.isEmpty()) line(g, status, x, 66, w(), Hud.MUTED);
        line(g, note, x, height - 39, w(), Hud.MUTED);
        button(g, "< Пред.", footerX(0), height - 25, tab - 3, false, mouseX, mouseY);
        button(g, "Назад в меню", footerX(1), height - 25, tab - 3, false, mouseX, mouseY);
        button(g, "След. >", footerX(2), height - 25, tab - 3, false, mouseX, mouseY);
    }

    private void next() {
        if (page + perPage() < items.size()) page += perPage();
        else if (items.size() == Modrinth.PAGE) load(offset + Modrinth.PAGE);
    }

    private void previous() {
        if (page > 0) page = Math.max(0, page - perPage());
        else if (offset > 0) load(offset - Modrinth.PAGE);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x(), my = event.y();
            int x = left(), tab = w() / 3;
            if (mx >= x && mx < x + w()) {
                if (my >= 10 && my < 28) {
                    kind = Modrinth.Kind.values()[Math.min(2, (int) (mx - x) / Math.max(1, tab))];
                    MainMenu.click(1.1f);
                    load(0);
                    return true;
                }
                if (my >= 36 && my < 54 && mx >= x + w() - 60) {
                    MainMenu.click(1.1f);
                    load(0);
                    return true;
                }
                if (my >= height - 25 && my < height - 7) {
                    MainMenu.click(1f);
                    int i = Math.min(2, (int) (mx - x) / Math.max(1, tab));
                    if (i == 0) previous();
                    else if (i == 1) onClose();
                    else next();
                    return true;
                }
                for (int i = 0; i < perPage() && page + i < items.size(); i++) {
                    int y = 60 + i * ROW;
                    if (mx >= x + w() - 70 && my >= y + 3 && my < y + 21) {
                        MainMenu.click(1f);
                        download(items.get(page + i));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical < 0) next();
        else if (vertical > 0) previous();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == ENTER || event.key() == KP_ENTER) {
            load(0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }
}
