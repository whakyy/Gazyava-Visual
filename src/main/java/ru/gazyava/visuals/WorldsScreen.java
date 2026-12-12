package ru.gazyava.visuals;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelSummary;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Своё меню одиночных миров: карточки с режимом, временем последнего входа, поиск и сортировка. */
public class WorldsScreen extends Screen {
    private static final int CH = 44, GAP = 6, TOP = 58;
    private static final String[] SORTS = {"По дате входа", "По названию"};
    private static int sort;

    private final Screen parent;
    private volatile List<LevelSummary> worlds = new ArrayList<>();
    private volatile boolean loading = true;
    private volatile String error = "";
    private EditBox search;
    private LevelSummary selected, lastClicked;
    private final java.util.Map<String, Float> hover = new java.util.HashMap<>();
    private boolean confirmDelete;
    private long confirmAt, lastClick;
    private float scroll, scrollTarget;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;

    public WorldsScreen(Screen parent) {
        super(Component.literal("Misery Client"));
        this.parent = parent;
    }

    private int cw() { return Math.min(width - 24, 440); }
    private int cx() { return (width - cw()) / 2; }

    @Override
    protected void init() {
        search = new EditBox(font, cx(), 32, Math.max(70, cw() - 130), 18, Component.literal("Поиск мира"));
        search.setMaxLength(40);
        search.setHint(Component.literal("Поиск мира"));
        addRenderableWidget(search);
        if (loading && worlds.isEmpty()) load();
    }

    private void load() {
        loading = true;
        error = "";
        var source = minecraft.getLevelSource();
        try {
            source.loadLevelSummaries(source.findLevelCandidates()).thenAccept(list -> {
                worlds = new ArrayList<>(list);
                loading = false;
            }).exceptionally(e -> {
                error = "Не удалось прочитать миры";
                loading = false;
                return null;
            });
        } catch (Exception e) {
            error = "Не удалось прочитать миры";
            loading = false;
        }
    }

    private List<LevelSummary> view() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        List<LevelSummary> list = new ArrayList<>();
        for (LevelSummary s : worlds)
            if (q.isEmpty() || s.getLevelName().toLowerCase(Locale.ROOT).contains(q) || s.getLevelId().toLowerCase(Locale.ROOT).contains(q)) list.add(s);
        if (sort == 0) list.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
        else list.sort(Comparator.comparing(s -> s.getLevelName().toLowerCase(Locale.ROOT)));
        return list;
    }

    private static String mode(LevelSummary s) {
        String n = s.getGameMode().name();
        return switch (n) {
            case "SURVIVAL" -> "Выживание";
            case "CREATIVE" -> "Творческий";
            case "ADVENTURE" -> "Приключение";
            case "SPECTATOR" -> "Наблюдатель";
            default -> n;
        };
    }

    private static boolean in(double px, double py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, false);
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
        text(g, "Одиночная игра", x + 38, 11, Hud.TEXT);
        List<LevelSummary> list = view();
        String count = "Миров: " + worlds.size();
        text(g, count, x + w - font.width(Hud.t(count)), 11, Hud.MUTED);
        g.fill(x, 28, x + w, 29, 0x20FFFFFF);
        int bx = x + Math.max(70, w - 130) + 4;
        Ui.button(g, font, SORTS[sort], bx, 32, w - Math.max(70, w - 130) - 4, 18, in(mouseX, mouseY, bx, 32, 126, 18), false, false);

        g.enableScissor(x - 4, TOP, x + w + 4, height - 36);
        for (int i = 0; i < list.size(); i++) {
            LevelSummary s = list.get(i);
            float p = Math.max(0f, Math.min(1f, (now - openedAt - i * 45L) / 300f));
            float ease = 1f - (1f - p) * (1f - p) * (1f - p);
            int cy = TOP + i * (CH + GAP) - Math.round(scroll), cxo = x + Math.round((1f - ease) * 26);
            if (cy + CH < TOP || cy > height - 36) continue;
            boolean hov = in(mouseX, mouseY, x, cy, w, CH) && mouseY >= TOP && mouseY < height - 36;
            float h = hover.getOrDefault(s.getLevelId(), 0f);
            h += ((hov ? 1f : 0f) - h) * step;
            hover.put(s.getLevelId(), h);
            boolean sel = s == selected || (selected != null && selected.getLevelId().equals(s.getLevelId()));
            if (sel) Hud.round(g, cxo - 1, cy - 1, w + 2, CH + 2, Ui.alpha(Config.accent(255), 0.7f * ease));
            Hud.round(g, cxo, cy, w, CH, Ui.alpha(Hud.mix(0xFF16161D, 0xFF24242F, h), ease));
            boolean hard = s.isHardcore();
            Ui.avatar(g, font, s.getLevelName(), cxo + 9, cy + 5, 34);
            int left = cxo + 52, avail = w - 52 - 12;
            text(g, Ui.fit(font, s.getLevelName(), avail), left, cy + 7, Ui.alpha(Hud.TEXT, ease));
            text(g, Ui.fit(font, s.getLevelId() + "  •  " + Ui.ago(s.getLastPlayed()), avail), left, cy + 19, Ui.alpha(Hud.MUTED, ease));
            String m = mode(s);
            int chipW = font.width(Hud.t(m)) + 10;
            Hud.round(g, left, cy + 30, chipW, 11, Ui.alpha(hard ? 0x40FF5566 : Config.accent(60), ease));
            text(g, m, left + 5, cy + 32, Ui.alpha(hard ? 0xFFFF8A8A : Hud.TEXT, ease));
            if (hard) text(g, "Хардкор", left + chipW + 6, cy + 32, Ui.alpha(0xFFFF8A8A, ease));
        }
        if (list.isEmpty())
            text(g, loading ? "Загружаю миры…" : !error.isEmpty() ? error : worlds.isEmpty() ? "Миров пока нет. Нажми «Создать мир»" : "Ничего не найдено", x + 4, TOP + 6, Hud.MUTED);
        g.disableScissor();
        float ms = maxScroll(list.size());
        if (ms > 0) {
            int area = height - 36 - TOP, bar = Math.max(20, (int) (area * area / (area + ms)));
            int by = TOP + (int) ((area - bar) * scroll / ms);
            g.fill(x + w + 2, by, x + w + 4, by + bar, 0x60FFFFFF);
        }

        int by = height - 28;
        boolean can = selected != null;
        int bw = (w - 3 * 4) / 4;
        Ui.button(g, font, "← Назад", x, by, bw, 18, in(mouseX, mouseY, x, by, bw, 18), false, false);
        Ui.button(g, font, "Создать мир", x + bw + 4, by, bw, 18, in(mouseX, mouseY, x + bw + 4, by, bw, 18), false, false);
        if (confirmDelete && now - confirmAt > 3000) confirmDelete = false;
        Ui.button(g, font, confirmDelete ? "Точно?" : "Удалить", x + 2 * (bw + 4), by, bw, 18,
            can && in(mouseX, mouseY, x + 2 * (bw + 4), by, bw, 18), false, can);
        Ui.button(g, font, "Играть", x + 3 * (bw + 4), by, w - 3 * (bw + 4), 18,
            can && in(mouseX, mouseY, x + 3 * (bw + 4), by, w - 3 * (bw + 4), 18), can, false);
    }

    private void play(LevelSummary s) {
        minecraft.createWorldOpenFlows().openWorld(s.getLevelId(), () -> Compat.setScreen(minecraft, this));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double px = event.x(), py = event.y();
        int x = cx(), w = cw();
        int bx = x + Math.max(70, w - 130) + 4;
        if (in(px, py, bx, 32, w - Math.max(70, w - 130) - 4, 18)) { sort = (sort + 1) % SORTS.length; MainMenu.click(1.1f); return true; }
        int by = height - 28, bw = (w - 3 * 4) / 4;
        if (in(px, py, x, by, bw, 18)) { onClose(); return true; }
        if (in(px, py, x + bw + 4, by, bw, 18)) {
            CreateWorldScreen.openFresh(minecraft, () -> Compat.setScreen(minecraft, this));
            return true;
        }
        if (selected != null && in(px, py, x + 2 * (bw + 4), by, bw, 18)) {
            if (!confirmDelete) { confirmDelete = true; confirmAt = System.currentTimeMillis(); }
            else {
                try (var access = minecraft.getLevelSource().createAccess(selected.getLevelId())) {
                    access.deleteLevel();
                    selected = null;
                    confirmDelete = false;
                    load();
                } catch (Exception e) {
                    error = "Не удалось удалить: мир занят или защищён";
                    confirmDelete = false;
                }
            }
            MainMenu.click(0.9f);
            return true;
        }
        if (selected != null && in(px, py, x + 3 * (bw + 4), by, w - 3 * (bw + 4), 18)) { play(selected); return true; }
        if (py < TOP || py > height - 36) return false;
        List<LevelSummary> list = view();
        for (int i = 0; i < list.size(); i++) {
            int cy = TOP + i * (CH + GAP) - Math.round(scroll);
            if (!in(px, py, x, cy, w, CH)) continue;
            LevelSummary s = list.get(i);
            long now = System.currentTimeMillis();
            if (s == lastClicked && now - lastClick < 400) { play(s); return true; }
            lastClicked = s;
            lastClick = now;
            selected = s;
            confirmDelete = false;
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
