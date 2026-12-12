package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.*;

/** Вертикальная лента: свайп вверх/вниз — ролики, тап — пауза, двойной тап — лайк. */
public class TikTokScreen extends Screen {
    private static final List<TikTok.Video> FEED = new ArrayList<>();
    private static final Set<String> LIKED = new HashSet<>();
    private static int index;
    private static boolean muted;

    private final Screen parent;
    private final List<Identifier> frames = new ArrayList<>();
    private final List<Integer> delays = new ArrayList<>();
    private int frameW = 1, frameH = 1, serial, textureCount;
    private boolean loading, paused, pressed;
    private String error = "";
    private long frameAt, slideAt, likeAt, clock;
    private int slideDir, frame;
    private double startY, dragY;

    public TikTokScreen(Screen parent) {
        super(Component.literal("TikTok"));
        this.parent = parent;
    }

    // ---------- размеры ----------
    private int ch() { return height - 16; }
    private int cw() { return Math.min(width - 80, ch() * 9 / 16); }
    private int cx() { return (width - cw()) / 2; }

    @Override
    protected void init() {
        if (FEED.isEmpty()) more(); else open();
    }

    private void more() {
        if (loading) return;
        loading = true;
        error = "";
        background(() -> {
            try {
                List<TikTok.Video> list = TikTok.feed();
                minecraft.execute(() -> {
                    boolean first = FEED.isEmpty();
                    Set<String> have = new HashSet<>();
                    FEED.forEach(v -> have.add(v.id()));
                    list.stream().filter(v -> !have.contains(v.id())).forEach(FEED::add);
                    loading = false;
                    if (FEED.isEmpty()) error = "Пусто. Смени регион или нажми ↻";
                    else if (first && Compat.screen(minecraft) == this) open();
                });
            } catch (Exception e) {
                minecraft.execute(() -> {
                    loading = false;
                    error = "Не загрузилось: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                });
            }
        });
    }

    private static void background(Runnable r) {
        Thread t = new Thread(r, "misery-tiktok");
        t.setDaemon(true);
        t.start();
    }

    /** Открывает ролик index: сначала обложка, потом живое превью. */
    private void open() {
        release();
        paused = false;
        error = "";
        int now = ++serial;
        TikTok.Video v = FEED.get(index);
        if (!muted) TikTok.play(v.music()); else TikTok.stop();
        background(() -> {
            try {
                TikTok.Frames still = TikTok.still(v);
                minecraft.execute(() -> show(now, still));
            } catch (Exception e) {
                minecraft.execute(() -> { if (now == serial) error = "Нет обложки"; });
            }
            TikTok.Frames live = now == serial ? TikTok.animated(v) : null;
            if (live != null) minecraft.execute(() -> show(now, live));
        });
        if (index >= FEED.size() - 3) more();
    }

    private void show(int now, TikTok.Frames data) {
        if (now != serial) { data.close(); return; }
        clearTextures();
        for (NativeImage image : data.images) {
            Identifier id = GazyavaVisual.id("tiktok/" + textureCount++);
            frameW = image.getWidth();
            frameH = image.getHeight();
            minecraft.getTextureManager().register(id, new DynamicTexture(() -> "tiktok", image));
            frames.add(id);
        }
        delays.addAll(data.delays);
        error = "";
        frame = 0;
        frameAt = System.currentTimeMillis();
    }

    private void clearTextures() {
        frames.forEach(id -> minecraft.getTextureManager().release(id));
        frames.clear();
        delays.clear();
        frame = 0;
    }

    private void release() {
        serial++;
        clearTextures();
        TikTok.stop();
    }

    @Override
    public void removed() { release(); }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }

    private void step(int dir) {
        int next = index + dir;
        if (next < 0 || next >= FEED.size()) {
            if (dir > 0) more();
            return;
        }
        index = next;
        slideDir = dir;
        slideAt = System.currentTimeMillis();
        open();
    }

    // ---------- кнопки ----------
    private static final String[] SIDE = {"♥", "▶", "♪", "↻", "✕"};

    private int sideX() { return cx() + cw() + 8; }
    private int sideY(int i) { return height / 2 - SIDE.length * 17 + i * 34; }
    private int regionY() { return 8; }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void press(int i) {
        TikTok.Video v = FEED.isEmpty() ? null : FEED.get(index);
        MainMenu.click(1.2f);
        switch (i) {
            case 0 -> { if (v != null) like(v, false); }
            case 1 -> { if (v != null) ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(v.url())); }
            case 2 -> {
                muted = !muted;
                if (muted || v == null) TikTok.stop(); else TikTok.play(v.music());
            }
            case 3 -> reload();
            default -> onClose();
        }
    }

    private void reload() {
        if (loading) return;
        release();
        FEED.clear();
        index = 0;
        more();
    }

    private void like(TikTok.Video v, boolean onlyAdd) {
        if (LIKED.add(v.id())) likeAt = System.currentTimeMillis();
        else if (!onlyAdd) LIKED.remove(v.id());
    }

    // ---------- рисование ----------
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Ui.bg(g, width, height, minecraft.level != null);
    }

    private static String count(long n) {
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fМ", n / 1e6);
        if (n >= 1_000) return String.format(Locale.ROOT, "%.1fК", n / 1e3);
        return Long.toString(n);
    }

    private void center(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        Component c = Hud.t(s);
        g.text(font, c, x - font.width(c) / 2, y, color, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();
        long dt = clock == 0 ? 0 : now - clock;
        clock = now;
        if (!paused && frames.size() > 1 && now - frameAt >= delays.get(frame)) {
            frame = (frame + 1) % frames.size();
            frameAt = now;
        }
        int x = cx(), y = 8, w = cw(), h = ch();
        float p = Math.min(1f, (now - slideAt) / 220f);
        int shift = Math.round((1 - p) * (1 - p) * h * slideDir) + (pressed ? (int) (dragY / 2) : 0);

        for (int i = 4; i >= 1; i--) Hud.round(g, x - i, y - i, w + 2 * i, h + 2 * i, Config.accent(0x10));
        Hud.round(g, x, y, w, h, 0xFF08080B);
        g.enableScissor(x, y, x + w, y + h);
        int top = y + shift;
        if (!frames.isEmpty()) {
            g.blit(RenderPipelines.GUI_TEXTURED, frames.get(frame), x, top, 0f, 0f, w, h, w, h);
        } else {
            center(g, error.isEmpty() ? "Загрузка" + ".".repeat((int) (now / 300 % 4)) : "", x + w / 2, top + h / 2 - 4, Hud.TEXT);
        }
        g.fillGradient(x, top + h - 70, x + w, top + h, 0x00000000, 0xE0000000);
        if (!FEED.isEmpty()) {
            TikTok.Video v = FEED.get(index);
            g.text(font, Hud.t(Ui.fit(font, "@" + v.user(), w - 12)), x + 6, top + h - 40, 0xFFFFFFFF, true);
            g.text(font, Hud.t(Ui.fit(font, v.title(), w - 12)), x + 6, top + h - 28, Hud.TEXT, true);
            g.text(font, Hud.t(Ui.fit(font, "▶ " + count(v.plays()) + "  ♥ " + count(v.likes()) + "  ✉ " + count(v.comments()), w - 12)),
                x + 6, top + h - 16, Hud.MUTED, true);
            g.text(font, Hud.t(muted ? "звук выключен" : TikTok.sound), x + 6, top + 6, Hud.TEXT, true);
        }
        if (paused) center(g, "❚❚", x + w / 2, y + h / 2 - 4, 0xFFFFFFFF);
        long liked = now - likeAt;
        if (liked < 700) {
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + h / 2f - liked / 30f);
            float s = 3f + Math.min(1f, liked / 150f) * 2f;
            g.pose().scale(s, s);
            center(g, "♥", 0, -5, Ui.alpha(0xFFFF4D6D, 1f - liked / 700f));
            g.pose().popMatrix();
        }
        g.fill(x, y + h - 2, x + (FEED.isEmpty() ? 0 : w * (index + 1) / FEED.size()), y + h, Config.accent(255));
        g.disableScissor();
        if (!error.isEmpty()) center(g, Ui.fit(font, error, width - 10), width / 2, height / 2 - 4, 0xFFFF8A8A);

        boolean isLiked = !FEED.isEmpty() && LIKED.contains(FEED.get(index).id());
        String[] labels = {"Лайк", "Видео", muted ? "Тихо" : "Звук", "Обнов.", "Выход"};
        for (int i = 0; i < SIDE.length; i++) {
            int bx = sideX(), by = sideY(i);
            boolean hover = in(mouseX, mouseY, bx, by, 30, 32);
            Hud.round(g, bx + 4, by, 22, 22, hover ? Config.accent(0xC0) : 0x60000000);
            center(g, SIDE[i], bx + 15, by + 7, i == 0 && isLiked ? 0xFFFF4D6D : 0xFFFFFFFF);
            center(g, labels[i], bx + 15, by + 23, Hud.MUTED);
        }
        Ui.button(g, font, "Регион: " + TikTok.REGIONS[TikTok.region], 8, regionY(), 74, 18,
            in(mouseX, mouseY, 8, regionY(), 74, 18), false, false);
        if (cx() > 90) {
            g.text(font, Hud.t("Свайп — дальше"), 8, height - 34, Hud.MUTED, false);
            g.text(font, Hud.t("Тап — пауза"), 8, height - 24, Hud.MUTED, false);
            g.text(font, Hud.t("2 тапа — лайк"), 8, height - 14, Hud.MUTED, false);
        }
    }

    // ---------- управление ----------
    private long lastTap;

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        if (in(mx, my, 8, regionY(), 74, 18)) {
            if (!loading) {
                TikTok.region = (TikTok.region + 1) % TikTok.REGIONS.length;
                MainMenu.click(1.1f);
                reload();
            }
            return true;
        }
        for (int i = 0; i < SIDE.length; i++)
            if (in(mx, my, sideX(), sideY(i), 30, 32)) { press(i); return true; }
        if (in(mx, my, cx(), 8, cw(), ch())) {
            pressed = true;
            startY = my;
            dragY = 0;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!pressed) return super.mouseDragged(event, dx, dy);
        dragY = event.y() - startY;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!pressed) return super.mouseReleased(event);
        pressed = false;
        double moved = event.y() - startY;
        if (moved < -30) step(1);
        else if (moved > 30) step(-1);
        else if (!FEED.isEmpty()) {
            long now = System.currentTimeMillis();
            if (now - lastTap < 300) like(FEED.get(index), true);
            paused = !paused;
            TikTok.pause(paused);
            lastTap = now;
        }
        return true;
    }

    private long wheelAt;

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        long now = System.currentTimeMillis();
        if (now - wheelAt > 300 && vertical != 0) {
            wheelAt = now;
            step(vertical < 0 ? 1 : -1);
        }
        return true;
    }
}
