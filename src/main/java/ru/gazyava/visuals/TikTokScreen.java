package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.*;
import java.util.concurrent.*;

/** TikTok в игре: видео, поиск, профили, комментарии, лайки, подписки, сохранённое. */
public class TikTokScreen extends Screen {
    private static TikTok.Source home, current;
    private static boolean muted;
    private static final Map<String, CompletableFuture<byte[]>> CACHE = new LinkedHashMap<>();

    private final Screen parent;
    private Playback playing;
    private Identifier videoId, coverId;
    private DynamicTexture video;
    private int videoW, videoH, coverSerial;
    private double clock;
    private boolean started, paused, pressed, searching;
    private String error = "";
    private long lastFrameAt, slideAt, likeAt, lastTap, wheelAt;
    private int slideDir, loop;
    private double startY, dragY;
    private EditBox query;

    // боковая панель: комментарии, профиль, «поделиться»
    private record Action(String label, Runnable run) {}
    private String panelTitle;
    private final List<FormattedCharSequence> panelLines = new ArrayList<>();
    private List<Action> panelActions = List.of();
    private double panelScroll;
    private int panelSerial;
    private boolean panelDrag;

    public TikTokScreen(Screen parent) {
        super(Component.literal("TikTok"));
        this.parent = parent;
    }

    // ---------- проигрывание ----------

    /** Декодирует ролик в фоне и складывает кадры в очередь. */
    private static final class Playback extends Thread {
        final BlockingQueue<Mp4Video.Frame> frames = new ArrayBlockingQueue<>(4);
        final CompletableFuture<byte[]> data;
        volatile boolean stop;
        volatile double clock, length;
        volatile String error = "";

        Playback(CompletableFuture<byte[]> data) {
            super("misery-tiktok-video");
            setDaemon(true);
            this.data = data;
        }

        @Override
        public void run() {
            try {
                byte[] mp4 = data.get();
                double offset = 0;
                while (!stop) {
                    Mp4Video reader = new Mp4Video(mp4, 288);
                    Mp4Video.Frame f;
                    int count = 0;
                    while (!stop && (f = reader.next(clock - offset - 0.1)) != null) {
                        var shifted = new Mp4Video.Frame(f.argb(), f.width(), f.height(), f.time() + offset);
                        while (!stop && !frames.offer(shifted, 100, TimeUnit.MILLISECONDS)) {}
                        count++;
                    }
                    if (count == 0 || reader.duration <= 0) break;
                    length = reader.duration;
                    offset += reader.duration;
                }
            } catch (Throwable e) {
                System.err.println("[MiseryClient] tiktok play: " + e);
                if (!stop) error = "Видео не открылось — жми ▶";
            }
        }
    }

    private static CompletableFuture<byte[]> download(TikTok.Video v) {
        CompletableFuture<byte[]> f = CACHE.get(v.id());
        if (f == null || f.isCompletedExceptionally()) {
            f = new CompletableFuture<>();
            CompletableFuture<byte[]> result = f;
            background(() -> {
                try {
                    result.complete(TikTok.mp4(v));
                } catch (Throwable e) {
                    result.completeExceptionally(e);
                }
            });
            CACHE.put(v.id(), f);
            while (CACHE.size() > 3) CACHE.remove(CACHE.keySet().iterator().next());
        }
        return f;
    }

    private static void background(Runnable r) {
        Thread t = new Thread(r, "misery-tiktok");
        t.setDaemon(true);
        t.start();
    }

    private TikTok.Video video() {
        return current == null || current.index >= current.list.size() ? null : current.list.get(current.index);
    }

    private void start() {
        release();
        TikTok.Video v = video();
        if (v == null) return;
        paused = false;
        playing = new Playback(download(v));
        playing.start();
        int serial = coverSerial;
        background(() -> {
            try {
                NativeImage image = TikTok.cover(v);
                minecraft.execute(() -> {
                    if (serial != coverSerial) { image.close(); return; }
                    coverId = GazyavaVisual.id("tiktok/cover");
                    minecraft.getTextureManager().register(coverId, new DynamicTexture(() -> "tiktok cover", image));
                });
            } catch (Exception ignored) {}
        });
        // следующий ролик качаем заранее
        if (current.index + 1 < current.list.size()) download(current.list.get(current.index + 1));
        if (current.index >= current.list.size() - 3) more(current);
    }

    private void release() {
        coverSerial++;
        if (playing != null) playing.stop = true;
        playing = null;
        TikTok.stop();
        if (videoId != null) minecraft.getTextureManager().release(videoId);
        if (coverId != null) minecraft.getTextureManager().release(coverId);
        videoId = coverId = null;
        video = null;
        started = false;
        clock = 0;
        loop = 0;
    }

    private void sound() {
        TikTok.Video v = video();
        if (muted || v == null) TikTok.stop(); else TikTok.play(v.music());
    }

    private void advance() {
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrameAt) / 1000.0);
        lastFrameAt = now;
        Playback p = playing;
        if (p == null) { // список догрузился, пока экран был закрыт
            if (video() != null) start();
            return;
        }
        if (!started) {
            if (p.frames.isEmpty()) return;
            started = true;
            sound();
            if (paused) TikTok.pause(true);
        } else if (!paused) clock += dt;
        Mp4Video.Frame frame = null;
        while (!p.frames.isEmpty() && p.frames.peek().time() <= clock + 0.001) frame = p.frames.poll();
        // декодер не успевает — часы ждут его
        if (frame == null && p.frames.isEmpty() && !paused) clock -= dt / 2;
        p.clock = clock;
        if (p.length > 0 && (int) (clock / p.length) > loop) { // ролик пошёл по кругу — звук тоже
            loop = (int) (clock / p.length);
            sound();
        }
        if (frame != null) upload(frame);
    }

    private void upload(Mp4Video.Frame f) {
        if (video == null || videoW != f.width() || videoH != f.height()) {
            if (videoId != null) minecraft.getTextureManager().release(videoId);
            videoW = f.width();
            videoH = f.height();
            videoId = GazyavaVisual.id("tiktok/video");
            video = new DynamicTexture(() -> "tiktok video", new NativeImage(videoW, videoH, false));
            minecraft.getTextureManager().register(videoId, video);
        }
        NativeImage image = video.getPixels();
        int[] px = f.argb();
        for (int y = 0, i = 0; y < videoH; y++)
            for (int x = 0; x < videoW; x++, i++) image.setPixel(x, y, px[i]);
        video.upload();
    }

    // ---------- вкладки ----------

    private void show(TikTok.Source source) {
        release();
        current = source;
        error = "";
        closePanel();
        search(false);
        if (source.list.isEmpty()) {
            if (source.done) error = "Тут пока пусто";
            else more(source);
        } else start();
    }

    private void more(TikTok.Source source) {
        if (source.loading || source.done) return;
        source.loading = true;
        background(() -> {
            try {
                List<TikTok.Video> list = source.load();
                minecraft.execute(() -> {
                    boolean first = source.list.isEmpty();
                    Set<String> have = new HashSet<>();
                    source.list.forEach(v -> have.add(v.id()));
                    for (TikTok.Video v : list) if (have.add(v.id())) source.list.add(v);
                    source.loading = false;
                    if (source != current || Compat.screen(minecraft) != this) return;
                    if (source.list.isEmpty()) {
                        if (source.done) error = "Ничего не найдено";
                        else more(source);
                    } else if (first) {
                        error = "";
                        start();
                    }
                });
            } catch (Exception e) {
                minecraft.execute(() -> {
                    source.loading = false;
                    if (source == current) error = "Не загрузилось: " + e.getMessage();
                });
            }
        });
    }

    private void step(int dir) {
        if (current == null) return;
        int next = current.index + dir;
        if (next < 0 || next >= current.list.size()) {
            if (dir > 0) more(current);
            return;
        }
        current.index = next;
        slideDir = dir;
        slideAt = System.currentTimeMillis();
        closePanel();
        start();
    }

    // ---------- панель ----------

    private int pw() { return Math.max(150, Math.min(210, width - cx() - cw() - 4)); }
    private int px() { return width - pw() - 4; }

    private void panel(String title, List<String> lines, Action... actions) {
        panelTitle = title;
        panelLines.clear();
        for (String line : lines)
            if (!line.isBlank()) panelLines.addAll(font.split(Hud.t(line), pw() - 12));
        panelActions = List.of(actions);
        panelScroll = 0;
    }

    private void closePanel() {
        panelSerial++;
        panelTitle = null;
    }

    private interface Load { List<String> get() throws Exception; }

    private void panelLoad(String title, Load load, Action... actions) {
        panel(title, List.of("Загрузка…"), actions);
        int serial = ++panelSerial;
        background(() -> {
            List<String> lines;
            try {
                lines = load.get();
            } catch (Exception e) {
                lines = List.of("Не загрузилось: " + e.getMessage());
            }
            List<String> result = lines;
            minecraft.execute(() -> { if (serial == panelSerial && panelTitle != null) panel(title, result, actions); });
        });
    }

    private void openComments(TikTok.Video v) {
        panelLoad("Комментарии " + count(v.comments()), () -> {
            List<String> out = new ArrayList<>();
            for (TikTok.Comment c : TikTok.comments(v))
                out.add("§7@" + c.user() + "  ♥ " + count(c.likes()) + "§r\n" + c.text().replace("§", ""));
            return out.isEmpty() ? List.of("Комментариев нет") : out;
        });
    }

    private void openProfile(String user) {
        boolean follows = TikTok.library().following.contains(user);
        panelLoad("@" + user, () -> TikTok.profile(user).stream().map(s -> s.replace("§", "")).toList(),
            new Action(follows ? "Отписаться" : "Подписаться", () -> {
                TikTok.follow(user);
                openProfile(user);
            }),
            new Action("Все ролики", () -> show(TikTok.user(user))));
    }

    private void openShare(TikTok.Video v) {
        List<Action> actions = new ArrayList<>();
        actions.add(new Action("Скопировать ссылку", () -> {
            minecraft.keyboardHandler.setClipboard(v.url());
            panel("Поделиться", List.of("Ссылка скопирована"));
        }));
        if (minecraft.player != null) actions.add(new Action("Отправить в чат", () -> {
            minecraft.player.connection.sendChat(v.url());
            panel("Поделиться", List.of("Отправлено в чат"));
        }));
        actions.add(new Action("Открыть в браузере", () -> browser(v)));
        panel("Поделиться", List.of(v.url()), actions.toArray(Action[]::new));
    }

    private void browser(TikTok.Video v) {
        ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(v.url()));
    }

    // ---------- экран ----------

    private int ch() { return height - 8; }
    private int cw() { return Math.min(width - 130, ch() * 9 / 16); }
    private int cx() { return (width - cw()) / 2; }

    @Override
    protected void init() {
        query = new EditBox(font, width / 2 - 85, 36, 130, 18, Component.literal("Поиск"));
        query.setMaxLength(60);
        query.setHint(Component.literal("Поиск в TikTok"));
        addWidget(query);
        search(false);
        closePanel();
        lastFrameAt = System.currentTimeMillis();
        minecraft.getMusicManager().stopPlaying();
        if (home == null) home = TikTok.feed();
        show(current == null ? home : current);
    }

    private void search(boolean open) {
        searching = open;
        query.visible = open;
        query.setFocused(open);
        setFocused(open ? query : null);
    }

    private void submit(String text) {
        if (!text.isBlank()) show(TikTok.search(text.trim()));
    }

    @Override
    public void removed() {
        release();
        CACHE.clear();
    }

    @Override
    public void onClose() { Compat.setScreen(minecraft, parent); }

    @Override
    public boolean isPauseScreen() { return false; }

    private static final String[] NAV = {"⌂ Главная", "☺ Подписки", "⚲ Поиск", "★ Сохранённое", "♥ Лайки", "⌖", "✉ Сообщения", "✕ Выход"};
    private static final String[] SUGGEST = {"мемы", "майнкрафт", "приколы", "котики", "игры", "футбол"};

    private int navW() { return Math.min(80, cx() - 8); }
    private int navH() { return Math.min(24, (height - 8) / NAV.length); }
    private int actionStep() { return Math.min(30, (height - 8) / 7); }
    private int actionY(int i) { return height / 2 - actionStep() * 7 / 2 + i * actionStep(); }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void nav(int i) {
        MainMenu.click(1.1f);
        switch (i) {
            case 0 -> show(home);
            case 1 -> {
                show(TikTok.following());
                if (TikTok.library().following.isEmpty()) error = "Открой профиль автора и подпишись";
            }
            case 2 -> search(!searching);
            case 3 -> show(TikTok.fixed("Сохранённое", TikTok.library().saved));
            case 4 -> show(TikTok.fixed("Лайки", TikTok.library().liked));
            case 5 -> {
                TikTok.region = (TikTok.region + 1) % TikTok.REGIONS.length;
                home = TikTok.feed();
                show(home);
            }
            // вход и переписка — на стороне самого TikTok, мод пароль не видит
            case 6 -> ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create("https://www.tiktok.com/messages"));
            default -> onClose();
        }
    }

    private void action(int i) {
        TikTok.Video v = video();
        if (v == null) return;
        MainMenu.click(1.2f);
        switch (i) {
            case 0 -> openProfile(v.user());
            case 1 -> like(v, false);
            case 2 -> openComments(v);
            case 3 -> TikTok.toggle(TikTok.library().saved, v);
            case 4 -> openShare(v);
            case 5 -> { if (v.musicId().matches("\\d+")) show(TikTok.sound(v.musicId())); }
            default -> {
                muted = !muted;
                sound();
                if (paused) TikTok.pause(true);
            }
        }
    }

    private void like(TikTok.Video v, boolean onlyAdd) {
        boolean has = TikTok.has(TikTok.library().liked, v);
        if (!has) likeAt = System.currentTimeMillis();
        if (!has || !onlyAdd) TikTok.toggle(TikTok.library().liked, v);
    }

    // ---------- рисование ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0xFF000000);
    }

    private static String count(long n) {
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fМ", n / 1e6);
        if (n >= 1_000) return String.format(Locale.ROOT, "%.1fК", n / 1e3);
        return Long.toString(n);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Hud.t(s), x, y, color, true);
    }

    private void center(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        text(g, s, x - font.width(Hud.t(s)) / 2, y, color);
    }

    /** Картинка целиком внутри рамки, без искажений. */
    private void picture(GuiGraphicsExtractor g, Identifier id, int iw, int ih, int x, int y, int w, int h) {
        int dw = w, dh = ih * w / iw;
        if (dh > h) { dh = h; dw = iw * h / ih; }
        g.blit(RenderPipelines.GUI_TEXTURED, id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        advance();
        long now = System.currentTimeMillis();
        int x = cx(), y = 4, w = cw(), h = ch();
        float p = Math.min(1f, (now - slideAt) / 220f);
        int top = y + Math.round((1 - p) * (1 - p) * h * slideDir) + (pressed ? (int) (dragY / 2) : 0);
        TikTok.Video v = video();

        g.fill(x, y, x + w, y + h, 0xFF101014);
        g.enableScissor(x, y, x + w, y + h);
        if (videoId != null) picture(g, videoId, videoW, videoH, x, top, w, h);
        else {
            if (coverId != null) picture(g, coverId, 9, 16, x, top, w, h);
            String state = playing != null && !playing.error.isEmpty() ? playing.error
                : error.isEmpty() ? "Загрузка" + ".".repeat((int) (now / 300 % 4)) : "";
            center(g, Ui.fit(font, state, w - 4), x + w / 2, top + h / 2 - 4, 0xFFFFFFFF);
        }
        g.fillGradient(x, y + h - 56, x + w, y + h, 0x00000000, 0xE0000000);
        if (v != null) {
            text(g, Ui.fit(font, "@" + v.user(), w - 10), x + 5, top + h - 38, 0xFFFFFFFF);
            text(g, Ui.fit(font, v.title().replace("§", ""), w - 10), x + 5, top + h - 26, Hud.TEXT);
            text(g, Ui.fit(font, "♪ " + v.sound().replace("§", "") + "  ▶ " + count(v.plays()), w - 10), x + 5, top + h - 14, Hud.MUTED);
        }
        if (current != null) center(g, Ui.fit(font, current.title, w - 8), x + w / 2, y + 5, 0xFFFFFFFF);
        if (paused) center(g, "❚❚", x + w / 2, y + h / 2 - 4, 0xFFFFFFFF);
        long liked = now - likeAt;
        if (liked < 700) {
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + h / 2f - liked / 30f);
            float s = 3f + Math.min(1f, liked / 150f) * 2f;
            g.pose().scale(s, s);
            center(g, "♥", 0, -5, Ui.alpha(0xFFFE2C55, 1f - liked / 700f));
            g.pose().popMatrix();
        }
        if (playing != null && playing.length > 0)
            g.fill(x, y + h - 2, x + (int) (w * (clock % playing.length) / playing.length), y + h, 0xFFFE2C55);
        g.disableScissor();
        if (!error.isEmpty()) center(g, Ui.fit(font, error, width - 10), width / 2, height / 2 + 8, 0xFFFF8A8A);

        // меню слева
        int nw = navW(), nh = navH();
        for (int i = 0; i < NAV.length; i++) {
            int ny = 4 + i * nh;
            if (in(mouseX, mouseY, 4, ny, nw, nh - 2)) Hud.round(g, 4, ny, nw, nh - 2, 0x30FFFFFF);
            String label = i == 5 ? "⌖ Регион " + TikTok.REGIONS[TikTok.region] : NAV[i];
            text(g, Ui.fit(font, label, nw - 6), 8, ny + (nh - 2) / 2 - 4, i == 2 && searching ? 0xFFFE2C55 : Hud.TEXT);
        }

        // кнопки справа
        if (v != null) {
            int ax = x + w + 4;
            TikTok.Library lib = TikTok.library();
            boolean isLiked = TikTok.has(lib.liked, v), isSaved = TikTok.has(lib.saved, v);
            String[] icons = {"", "♥", "✉", "★", "↗", "♪", muted ? "✕" : "♫"};
            String[] labels = {lib.following.contains(v.user()) ? "✓" : "+", count(v.likes() + (isLiked ? 1 : 0)),
                count(v.comments()), isSaved ? "Есть" : "Сохр.", count(v.shares()), "Звук", muted ? "Тихо" : "Вкл"};
            for (int i = 0; i < icons.length; i++) {
                int ay = actionY(i);
                if (i == 0) Ui.avatar(g, font, v.user(), ax + 9, ay, 14);
                else {
                    Hud.round(g, ax + 9, ay, 14, 14, in(mouseX, mouseY, ax, ay, 32, actionStep()) ? 0x60FFFFFF : 0x28FFFFFF);
                    center(g, icons[i], ax + 16, ay + 3, i == 1 && isLiked ? 0xFFFE2C55 : i == 3 && isSaved ? 0xFFFACE15 : 0xFFFFFFFF);
                }
                center(g, labels[i], ax + 16, ay + 15, Hud.MUTED);
            }
        }

        if (searching) {
            g.nextStratum();
            int bx = width / 2 - 92;
            Hud.round(g, bx, 26, 184, 112, 0xF2161616);
            query.extractRenderState(g, mouseX, mouseY, delta);
            Ui.button(g, font, "Найти", width / 2 + 49, 36, 38, 18, in(mouseX, mouseY, width / 2 + 49, 36, 38, 18), true, false);
            for (int i = 0; i < SUGGEST.length; i++) {
                int sx = bx + 7 + i % 2 * 87, sy = 62 + i / 2 * 24;
                Ui.button(g, font, "#" + SUGGEST[i], sx, sy, 83, 20, in(mouseX, mouseY, sx, sy, 83, 20), false, false);
            }
        }

        if (panelTitle != null) {
            g.nextStratum();
            int px = px(), pw = pw(), bottom = height - 4 - panelActions.size() * 22;
            Hud.round(g, px, 4, pw, height - 8, 0xF2161616);
            text(g, Ui.fit(font, panelTitle, pw - 24), px + 6, 10, 0xFFFFFFFF);
            text(g, "✕", px + pw - 12, 10, Hud.MUTED);
            g.enableScissor(px, 24, px + pw, bottom - 2);
            panelScroll = Math.max(0, Math.min(panelScroll, Math.max(0, panelLines.size() * 11 - (bottom - 30))));
            for (int i = 0; i < panelLines.size(); i++) {
                int ly = 26 + i * 11 - (int) panelScroll;
                if (ly > 12 && ly < bottom) g.text(font, panelLines.get(i), px + 6, ly, Hud.TEXT, false);
            }
            g.disableScissor();
            for (int i = 0; i < panelActions.size(); i++) {
                int by = bottom + i * 22;
                Ui.button(g, font, panelActions.get(i).label(), px + 6, by, pw - 12, 19,
                    in(mouseX, mouseY, px + 6, by, pw - 12, 19), i == 0, false);
            }
        }
    }

    // ---------- управление ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        if (panelTitle != null && in(mx, my, px(), 4, pw(), height - 8)) {
            if (my < 24 && mx > px() + pw() - 24) { closePanel(); return true; }
            int bottom = height - 4 - panelActions.size() * 22;
            for (int i = 0; i < panelActions.size(); i++)
                if (in(mx, my, px() + 6, bottom + i * 22, pw() - 12, 19)) {
                    MainMenu.click(1.1f);
                    panelActions.get(i).run().run();
                    return true;
                }
            panelDrag = true;
            startY = my;
            return true;
        }
        if (searching) {
            int bx = width / 2 - 92;
            if (in(mx, my, width / 2 + 49, 36, 38, 18)) { submit(query.getValue()); return true; }
            for (int i = 0; i < SUGGEST.length; i++)
                if (in(mx, my, bx + 7 + i % 2 * 87, 62 + i / 2 * 24, 83, 20)) { submit(SUGGEST[i]); return true; }
            if (in(mx, my, bx, 26, 184, 112)) return super.mouseClicked(event, doubleClick);
        }
        for (int i = 0; i < NAV.length; i++)
            if (in(mx, my, 4, 4 + i * navH(), navW(), navH() - 2)) { nav(i); return true; }
        if (searching) { search(false); return true; }
        if (video() != null)
            for (int i = 0; i < 7; i++)
                if (in(mx, my, cx() + cw() + 4, actionY(i), 32, actionStep())) { action(i); return true; }
        if (in(mx, my, cx(), 4, cw(), ch())) {
            pressed = true;
            startY = my;
            dragY = 0;
            return true;
        }
        closePanel();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (panelDrag) {
            panelScroll -= event.y() - startY;
            startY = event.y();
            return true;
        }
        if (!pressed) return super.mouseDragged(event, dx, dy);
        dragY = event.y() - startY;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        panelDrag = false;
        if (!pressed) return super.mouseReleased(event);
        pressed = false;
        double moved = event.y() - startY;
        if (moved < -30) step(1);
        else if (moved > 30) step(-1);
        else if (video() != null) {
            long now = System.currentTimeMillis();
            if (now - lastTap < 300) like(video(), true);
            paused = !paused;
            TikTok.pause(paused);
            lastTap = now;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (panelTitle != null && mouseX >= px()) {
            panelScroll -= vertical * 22;
            return true;
        }
        long now = System.currentTimeMillis();
        if (now - wheelAt > 300 && vertical != 0) {
            wheelAt = now;
            step(vertical < 0 ? 1 : -1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (searching) {
            if (key == InputConstants.KEY_RETURN) { submit(query.getValue()); return true; }
        } else if (key == InputConstants.KEY_DOWN || key == InputConstants.KEY_UP) {
            step(key == InputConstants.KEY_DOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(event);
    }
}
