package ru.gazyava.visuals;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import javazoom.jl.decoder.Bitstream;
import net.fabricmc.loader.api.FabricLoader;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.openal.AL10;
import org.lwjgl.system.MemoryUtil;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/** Данные TikTok через tikwm.com, обложки через wsrv.nl, звук через OpenAL. */
final class TikTok {
    private TikTok() {}

    static final String[] REGIONS = {"KZ", "RU", "BY", "UA", "US"};
    static int region;

    record Video(String id, String user, String name, String title, String cover, String play, String music,
                 String musicId, String sound, long likes, long comments, long plays, long shares) {
        String url() { return "https://www.tiktok.com/@" + user + "/video/" + id; }
    }

    record Comment(String user, String text, long likes) {}

    /** Откуда берутся ролики вкладки: лента, поиск, профиль, звук, подписки, сохранённое. */
    static final class Source {
        final String title;
        final List<Video> list = new ArrayList<>();
        int index;
        boolean loading, done;
        String cursor = "0";
        private final Pager pager;

        private Source(String title, Pager pager) {
            this.title = title;
            this.pager = pager;
        }

        /** Следующая порция. Не вызывать из игрового потока. */
        List<Video> load() throws Exception { return pager.load(this); }
    }

    private interface Pager { List<Video> load(Source s) throws Exception; }

    static Source feed() {
        return new Source("Для тебя", s -> videos(api("feed/list?count=12&region=" + REGIONS[region])));
    }

    static Source search(String query) {
        return paged("Поиск: " + query, "feed/search?keywords=" + enc(query));
    }

    static Source user(String user) {
        return paged("@" + user, "user/posts?unique_id=" + enc("@" + user));
    }

    static Source sound(String musicId) {
        return paged("Этот звук", "music/posts?music_id=" + enc(musicId));
    }

    private static Source paged(String title, String path) {
        return new Source(title, s -> {
            JsonElement data = api(path + "&count=12&cursor=" + s.cursor);
            if (data.isJsonObject()) {
                JsonObject o = data.getAsJsonObject();
                s.cursor = str(o, "cursor").matches("\\d+") ? str(o, "cursor") : "0";
                s.done = !str(o, "hasMore").equals("true") && !str(o, "hasMore").equals("1");
            } else s.done = true;
            return videos(data);
        });
    }

    static Source fixed(String title, List<Video> videos) {
        Source s = new Source(title, x -> List.of());
        s.list.addAll(videos);
        s.done = true;
        return s;
    }

    /** По одному автору из подписок за раз. */
    static Source following() {
        List<String> users = new ArrayList<>(library().following);
        Source source = new Source("Подписки", s -> {
            int i = Integer.parseInt(s.cursor);
            if (i >= users.size()) { s.done = true; return List.of(); }
            s.cursor = Integer.toString(i + 1);
            s.done = i + 1 >= users.size();
            return videos(api("user/posts?count=8&cursor=0&unique_id=" + enc("@" + users.get(i))));
        });
        source.done = users.isEmpty();
        return source;
    }

    static List<Comment> comments(Video v) throws Exception {
        JsonElement data = api("comment/list?count=40&cursor=0&url=" + enc(v.url()));
        List<Comment> out = new ArrayList<>();
        if (data.isJsonObject() && data.getAsJsonObject().get("comments") instanceof JsonArray list)
            for (JsonElement e : list) {
                JsonObject o = e.getAsJsonObject();
                out.add(new Comment(str(obj(o, "user"), "unique_id"), str(o, "text"), num(o, "digg_count")));
            }
        return out;
    }

    static List<String> profile(String user) throws Exception {
        JsonObject data = api("user/info?unique_id=" + enc("@" + user)).getAsJsonObject();
        JsonObject u = obj(data, "user"), st = obj(data, "stats");
        List<String> out = new ArrayList<>();
        out.add(str(u, "nickname"));
        out.add("Подписчики: " + num(st, "followerCount"));
        out.add("Подписки: " + num(st, "followingCount"));
        out.add("Лайки: " + num(st, "heartCount"));
        out.add("Видео: " + num(st, "videoCount"));
        out.add(str(u, "signature"));
        return out;
    }

    // ---------- лайки, сохранённое, подписки (хранятся только в моде) ----------

    static final class Library {
        List<Video> liked = new ArrayList<>(), saved = new ArrayList<>();
        List<String> following = new ArrayList<>();
    }

    private static Library library;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("misery-tiktok.json"); }

    static Library library() {
        if (library == null) {
            try {
                library = new Gson().fromJson(Files.readString(file()), Library.class);
            } catch (Exception ignored) {}
            if (library == null || library.liked == null || library.saved == null || library.following == null)
                library = new Library();
        }
        return library;
    }

    static boolean has(List<Video> list, Video v) {
        return list.stream().anyMatch(x -> x.id().equals(v.id()));
    }

    static boolean toggle(List<Video> list, Video v) {
        boolean added = !list.removeIf(x -> x.id().equals(v.id()));
        if (added) list.add(0, v);
        save();
        return added;
    }

    static void follow(String user) {
        if (!library().following.remove(user)) library.following.add(user);
        save();
    }

    private static void save() {
        try {
            Files.writeString(file(), new Gson().toJson(library()));
        } catch (Exception e) {
            System.err.println("[MiseryClient] tiktok save: " + e);
        }
    }

    // ---------- сеть ----------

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

    private static long lastCall;

    /** Запрос к tikwm; бесплатный доступ даёт один запрос в секунду. */
    private static synchronized JsonElement api(String path) throws Exception {
        for (int attempt = 0; ; attempt++) {
            long wait = lastCall + 1100 - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(wait);
            byte[] body = get("https://www.tikwm.com/api/" + path, 4_000_000);
            lastCall = System.currentTimeMillis();
            JsonObject json = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            if (str(json, "code").equals("0") && json.has("data")) return json.get("data");
            String msg = str(json, "msg");
            if (attempt < 2 && msg.contains("Limit")) continue;
            throw new IOException(msg.isEmpty() ? "сервис не отвечает" : msg);
        }
    }

    private static List<Video> videos(JsonElement data) {
        JsonElement list = data.isJsonObject() ? data.getAsJsonObject().get("videos") : data;
        List<Video> out = new ArrayList<>();
        if (list instanceof JsonArray array)
            for (JsonElement e : array) {
                Video v = video(e.getAsJsonObject());
                if (v != null) out.add(v);
            }
        return out;
    }

    private static Video video(JsonObject o) {
        JsonObject author = obj(o, "author"), info = obj(o, "music_info");
        String id = str(o, "video_id"), user = str(author, "unique_id");
        if (id.isEmpty()) id = str(o, "id");
        // только безопасные символы: из них собирается ссылка
        if (!id.matches("\\d+") || !user.matches("[\\w.\\-]+")) return null;
        String cover = link(str(o, "origin_cover"));
        if (cover.isEmpty()) cover = link(str(o, "cover"));
        return new Video(id, user, str(author, "nickname"), str(o, "title"), cover, link(str(o, "play")),
            link(str(o, "music")), str(info, "id"), str(info, "title"),
            num(o, "digg_count"), num(o, "comment_count"), num(o, "play_count"), num(o, "share_count"));
    }

    /** mp4 ролика; если старая ссылка умерла, берёт свежую. */
    static byte[] mp4(Video v) throws Exception {
        if (!v.play().isEmpty())
            try {
                return get(v.play(), 60_000_000);
            } catch (IOException e) {
                System.err.println("[MiseryClient] tiktok video: " + e);
            }
        Video fresh = video(api("?url=" + enc(v.url())).getAsJsonObject());
        if (fresh == null || fresh.play().isEmpty()) throw new IOException("нет видео");
        return get(fresh.play(), 60_000_000);
    }

    private static String link(String s) {
        if (s.startsWith("/")) return "https://www.tikwm.com" + s;
        return s.startsWith("https://") ? s : "";
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static JsonObject obj(JsonObject o, String key) {
        return o.get(key) instanceof JsonObject child ? child : new JsonObject();
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static long num(JsonObject o, String key) {
        try { return Long.parseLong(str(o, key)); } catch (NumberFormatException e) { return 0; }
    }

    /** Обложка (PNG), пока грузится видео. */
    static NativeImage cover(Video v) throws Exception {
        return NativeImage.read(new ByteArrayInputStream(get(
            "https://wsrv.nl/?w=216&h=384&fit=cover&output=png&url=" + enc(v.cover()), 3_000_000)));
    }

    // ---------- звук ----------

    private static volatile int generation, source;
    static volatile boolean paused;
    static volatile String sound = "";

    private static String cachedUrl = "";
    private static byte[] cachedMp3;

    private static synchronized byte[] mp3(String url) throws Exception {
        if (!url.equals(cachedUrl)) {
            cachedMp3 = get(url, 12_000_000);
            cachedUrl = url;
        }
        return cachedMp3;
    }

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
            byte[] mp3 = mp3(url);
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
