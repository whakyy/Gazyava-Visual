package ru.gazyava.visuals;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.openal.AL10;
import org.lwjgl.system.MemoryUtil;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/** Лента TikTok: список роликов (tikwm.com), живые превью (через wsrv.nl) и звук через OpenAL. */
final class TikTok {
    private TikTok() {}

    static final String[] REGIONS = {"KZ", "RU", "BY", "UA", "US"};
    static int region;

    record Video(String id, String user, String name, String title, String anim, String cover, String music,
                 long likes, long comments, long plays) {
        String url() { return "https://www.tiktok.com/@" + user + "/video/" + id; }
    }

    static final class Frames {
        final List<NativeImage> images = new ArrayList<>();
        final List<Integer> delays = new ArrayList<>();
        void close() { images.forEach(NativeImage::close); images.clear(); delays.clear(); }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();

    private static byte[] get(String url, int limit) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40))
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) MiseryClient").build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) throw new IOException("ошибка " + response.statusCode());
            byte[] data = in.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("файл слишком большой");
            return data;
        }
    }

    /** Следующая порция ленты. Не вызывать из игрового потока. */
    static List<Video> feed() throws Exception {
        byte[] body = get("https://www.tikwm.com/api/feed/list?count=12&region=" + REGIONS[region], 4_000_000);
        JsonObject json = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!json.has("data") || !json.get("data").isJsonArray()) throw new IOException("сервис занят, нажми ↻");
        List<Video> out = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("data")) {
            JsonObject o = e.getAsJsonObject();
            JsonObject author = o.has("author") && o.get("author").isJsonObject() ? o.getAsJsonObject("author") : new JsonObject();
            String id = str(o, "video_id"), user = str(author, "unique_id");
            // только безопасные символы: из них собирается ссылка
            if (!id.matches("\\d+") || !user.matches("[\\w.\\-]+")) continue;
            String cover = link(str(o, "origin_cover"));
            if (cover.isEmpty()) cover = link(str(o, "cover"));
            out.add(new Video(id, user, str(author, "nickname"), str(o, "title"), link(str(o, "ai_dynamic_cover")), cover,
                link(str(o, "music")), num(o, "digg_count"), num(o, "comment_count"), num(o, "play_count")));
        }
        return out;
    }

    private static String link(String s) {
        if (s.startsWith("/")) return "https://www.tikwm.com" + s;
        return s.startsWith("https://") ? s : "";
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static long num(JsonObject o, String key) {
        try { return Long.parseLong(str(o, key)); } catch (NumberFormatException e) { return 0; }
    }

    // ---------- превью ----------

    private static String proxy(String url, boolean animated) {
        return "https://wsrv.nl/?w=216&h=384&fit=cover&url=" + URLEncoder.encode(url, StandardCharsets.UTF_8)
            + (animated ? "&n=-1&output=gif" : "&output=png");
    }

    static Frames still(Video v) throws Exception {
        Frames f = new Frames();
        f.images.add(NativeImage.read(new ByteArrayInputStream(get(proxy(v.cover(), false), 3_000_000))));
        f.delays.add(1000);
        return f;
    }

    /** Кадры живого превью или null, если его нет. */
    static Frames animated(Video v) {
        if (v.anim().isEmpty()) return null;
        Frames f = new Frames();
        try (ImageInputStream in = ImageIO.createImageInputStream(
                new ByteArrayInputStream(get(proxy(v.anim(), true), 8_000_000)))) {
            ImageReader reader = ImageIO.getImageReaders(in).next();
            reader.setInput(in);
            int count = Math.min(40, reader.getNumImages(true));
            BufferedImage canvas = null;
            for (int i = 0; i < count; i++) {
                BufferedImage part = reader.read(i);
                int x = 0, y = 0, delay = 100;
                boolean clear = false;
                Node root = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
                    NamedNodeMap a = n.getAttributes();
                    if (n.getNodeName().equals("ImageDescriptor")) {
                        x = Integer.parseInt(a.getNamedItem("imageLeftPosition").getNodeValue());
                        y = Integer.parseInt(a.getNamedItem("imageTopPosition").getNodeValue());
                    } else if (n.getNodeName().equals("GraphicControlExtension")) {
                        delay = Integer.parseInt(a.getNamedItem("delayTime").getNodeValue()) * 10;
                        clear = a.getNamedItem("disposalMethod").getNodeValue().equals("restoreToBackgroundColor");
                    }
                }
                if (canvas == null) canvas = new BufferedImage(part.getWidth() + x, part.getHeight() + y, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = canvas.createGraphics();
                g.drawImage(part, x, y, null);
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(canvas, "png", png);
                f.images.add(NativeImage.read(new ByteArrayInputStream(png.toByteArray())));
                f.delays.add(Math.max(40, delay));
                if (clear) {
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(x, y, part.getWidth(), part.getHeight());
                }
                g.dispose();
            }
            reader.dispose();
        } catch (Throwable e) {
            System.err.println("[MiseryClient] tiktok preview: " + e);
        }
        if (f.images.size() > 1) return f;
        f.close();
        return null;
    }

    // ---------- звук ----------

    private static volatile int generation, source;
    static volatile boolean paused;
    static volatile String sound = "";

    static void stop() {
        generation++;
        sound = "";
    }

    static void pause(boolean value) {
        paused = value;
        int s = source;
        if (s != 0) try {
            if (value) AL10.alSourcePause(s); else AL10.alSourcePlay(s);
        } catch (Throwable ignored) {}
    }

    static void play(String url) {
        int gen = ++generation;
        paused = false;
        sound = "";
        if (url.isEmpty()) return;
        Thread t = new Thread(() -> run(gen, url), "misery-tiktok-sound");
        t.setDaemon(true);
        t.start();
    }

    private static void run(int gen, String url) {
        int src = 0;
        int[] bufs = new int[4];
        try {
            sound = "звук грузится…";
            byte[] mp3 = get(url, 12_000_000);
            if (gen != generation) return;
            boolean isMp3 = mp3.length > 3 && (mp3[0] == 'I' && mp3[1] == 'D' && mp3[2] == '3'
                || (mp3[0] & 0xFF) == 0xFF && (mp3[1] & 0xE6) == 0xE2);
            if (!isMp3) { sound = "звук только в полном видео"; return; }
            src = AL10.alGenSources();
            source = src;
            AL10.alSourcef(src, AL10.AL_GAIN, 0.7f);
            ArrayDeque<Integer> free = new ArrayDeque<>();
            for (int i = 0; i < bufs.length; i++) free.add(bufs[i] = AL10.alGenBuffers());
            Bitstream bits = new Bitstream(new ByteArrayInputStream(mp3));
            Decoder decoder = new Decoder();
            boolean any = false;
            sound = "♪ играет";
            while (gen == generation) {
                while (!free.isEmpty()) {
                    short[] chunk = new short[1 << 16];
                    int len = 0, rate = 44100, channels = 2;
                    for (int f = 0; f < 20; f++) {
                        Header h = bits.readFrame();
                        if (h == null) break;
                        SampleBuffer sb = (SampleBuffer) decoder.decodeFrame(h, bits);
                        rate = sb.getSampleFrequency();
                        channels = sb.getChannelCount();
                        System.arraycopy(sb.getBuffer(), 0, chunk, len, sb.getBufferLength());
                        len += sb.getBufferLength();
                        bits.closeFrame();
                    }
                    if (len == 0) { // конец — по кругу, как в тиктоке
                        if (!any) return;
                        any = false;
                        bits = new Bitstream(new ByteArrayInputStream(mp3));
                        decoder = new Decoder();
                        continue;
                    }
                    any = true;
                    ShortBuffer data = MemoryUtil.memAllocShort(len);
                    data.put(chunk, 0, len).flip();
                    int b = free.poll();
                    AL10.alBufferData(b, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, data, rate);
                    MemoryUtil.memFree(data);
                    AL10.alSourceQueueBuffers(src, b);
                }
                int processed = AL10.alGetSourcei(src, AL10.AL_BUFFERS_PROCESSED);
                while (processed-- > 0) free.add(AL10.alSourceUnqueueBuffers(src));
                if (!paused && AL10.alGetSourcei(src, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(src);
                Thread.sleep(25);
            }
        } catch (Throwable e) {
            if (gen == generation) sound = "звук недоступен";
            System.err.println("[MiseryClient] tiktok sound: " + e);
        } finally {
            try {
                if (src != 0) {
                    AL10.alSourceStop(src);
                    AL10.alSourcei(src, AL10.AL_BUFFER, 0);
                    AL10.alDeleteSources(src);
                    for (int b : bufs) if (b != 0) AL10.alDeleteBuffers(b);
                    if (source == src) source = 0;
                }
            } catch (Throwable ignored) {}
        }
    }
}
