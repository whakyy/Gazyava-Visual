package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Окошко с видео поверх игры: таскается за шапку, тянется за правый нижний угол. */
final class VideoWindow {
    private static final Identifier ID = GazyavaVisual.id("youtube/video");
    private static final int BAR = 14;
    static final int[] SIZES = {120, 200, 300};
    private static int x = 8, y = 30, w = 200, h;
    private static int drag; // 1 — двигаем, 2 — меняем размер
    private static double grabX, grabY;
    private static DynamicTexture texture;
    private static int tw, th;
    private static Video shown;

    static void size(int width) { w = width; }

    static void draw(GuiGraphicsExtractor g) {
        Video v = Video.current;
        if (v == null) return;
        if (v.music) {
            Music.panel(g, v);
            return;
        }
        if (shown != v) {
            shown = v;
            tw = 0;
        }
        Video.Frame frame = null;
        while (!v.frames.isEmpty() && v.frames.peek().time() <= v.clock + 0.02) frame = v.frames.poll();
        if (frame != null) upload(frame);

        Minecraft mc = Minecraft.getInstance();
        if (drag != 0) {
            double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
            if (drag == 1) {
                x = (int) (mx - grabX);
                y = (int) (my - grabY);
            } else w = (int) (mx - x + grabX);
            if (Compat.screen(mc) == null) drag = 0;
        }
        w = Math.max(110, Math.min(w, Math.min(g.guiWidth(), (g.guiHeight() - BAR) * 16 / 9)));
        h = w * 9 / 16;
        x = Math.max(0, Math.min(x, g.guiWidth() - w));
        y = Math.max(0, Math.min(y, g.guiHeight() - h - BAR));

        Hud.round(g, x - 2, y - 2, w + 4, h + BAR + 4, 0xF0111117);
        var title = Hud.t(Ui.fit(mc.font, v.title, w - 86));
        g.text(mc.font, title, x + 2, y + 3, Hud.TEXT, false);
        String[] keys = {"«", v.paused ? "▶" : "⏸", "»", "-", "+", "✕"};
        for (int i = 0; i < 6; i++) g.text(mc.font, keys[i], x + w - 78 + i * 13 + 3, y + 3, Config.accent(255), false);
        g.fill(x, y + BAR, x + w, y + BAR + h, 0xFF000000);
        if (tw > 0) {
            int dw = Math.min(w, h * tw / th), dh = dw * th / tw;
            g.blit(RenderPipelines.GUI_TEXTURED, ID, x + (w - dw) / 2, y + BAR + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
        }
        if (!v.status.isEmpty()) {
            var s = Hud.t(Ui.fit(mc.font, v.status, w - 6));
            g.text(mc.font, s, x + (w - mc.font.width(s)) / 2, y + BAR + h / 2 - 4, Hud.TEXT, true);
        }
        g.fill(x + w - 8, y + BAR + h - 2, x + w, y + BAR + h, Config.accent(255));
        g.fill(x + w - 2, y + BAR + h - 8, x + w, y + BAR + h, Config.accent(255));
    }

    private static void upload(Video.Frame f) {
        if (tw != f.width() || th != f.height()) {
            tw = f.width();
            th = f.height();
            texture = new DynamicTexture(() -> "youtube", new NativeImage(tw, th, false));
            Minecraft.getInstance().getTextureManager().register(ID, texture); // старую закроет сам
        }
        NativeImage image = texture.getPixels();
        int[] px = f.argb();
        for (int y = 0, i = 0; y < th; y++)
            for (int x = 0; x < tw; x++, i++) image.setPixel(x, y, px[i]);
        texture.upload();
    }

    static boolean press(double mx, double my) {
        Video v = Video.current;
        if (v != null && v.music) return Music.press(mx, my);
        if (v == null || mx < x || mx >= x + w || my < y || my >= y + h + BAR) return false;
        if (my < y + BAR && mx >= x + w - 78) {
            switch ((int) (mx - (x + w - 78)) / 13) {
                case 0 -> v.seek(-10);
                case 1 -> v.paused = !v.paused;
                case 2 -> v.seek(10);
                case 3 -> Video.volume = Math.max(0, Video.volume - 0.1f);
                case 4 -> Video.volume = Math.min(1, Video.volume + 0.1f);
                default -> Video.close();
            }
        } else if (mx > x + w - 14 && my > y + BAR + h - 14) {
            drag = 2;
            grabX = x + w - mx;
        } else {
            drag = 1;
            grabX = mx - x;
            grabY = my - y;
        }
        return true;
    }

    static void release() {
        drag = 0;
        Music.release();
    }
}
