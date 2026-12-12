package ru.gazyava.visuals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Ссылка на ролик → потоки H.264 и AAC, которые читаются кусками по HTTP. */
final class YouTube {
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Pattern ID = Pattern.compile("(?:v=|youtu\\.be/|shorts/|live/|embed/)([A-Za-z0-9_-]{11})|^([A-Za-z0-9_-]{11})$");

    /** video == audio, если поток один (360p со звуком). */
    record Media(Remote video, Remote audio, String title) {}

    private record Client(int id, String ua, String json) {}

    private static final Client[] CLIENTS = {
        new Client(101, "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko)",
            "{'clientName':'VISIONOS','clientVersion':'1.02','deviceMake':'Apple','deviceModel':'RealityDevice17,1','osName':'visionOS','osVersion':'26.5.23O471'}"),
        new Client(28, "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            "{'clientName':'ANDROID_VR','clientVersion':'1.65.10','deviceMake':'Oculus','deviceModel':'Quest 3','androidSdkVersion':32,'osName':'Android','osVersion':'12L'}"),
        new Client(3, "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip",
            "{'clientName':'ANDROID','clientVersion':'21.26.364','androidSdkVersion':30,'osName':'Android','osVersion':'11'}"),
        new Client(5, "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "{'clientName':'IOS','clientVersion':'21.26.4','deviceMake':'Apple','deviceModel':'iPhone16,2','osName':'iPhone','osVersion':'18.3.2.22D82'}")};

    static String id(String link) {
        var m = ID.matcher(link.trim());
        return !m.find() ? null : m.group(1) != null ? m.group(1) : m.group(2);
    }

    static Media open(String id) throws Exception {
        String why = "нет связи с YouTube (нужен VPN?)";
        for (Client c : CLIENTS) {
            try {
                JsonObject r = player(c, id, null);
                if (!ok(r) && r.has("responseContext") && r.getAsJsonObject("responseContext").has("visitorData"))
                    r = player(c, id, r.getAsJsonObject("responseContext").get("visitorData").getAsString());
                if (!ok(r)) {
                    var st = r.getAsJsonObject("playabilityStatus");
                    why = st.has("reason") ? st.get("reason").getAsString() : st.get("status").getAsString();
                    continue;
                }
                String title = r.has("videoDetails") ? r.getAsJsonObject("videoDetails").get("title").getAsString() : id;
                JsonObject data = r.getAsJsonObject("streamingData");
                String muxed = url(data, "formats", 18), video = null;
                if (muxed != null) {
                    Remote both = new Remote(muxed, c.ua);
                    return new Media(both, both, title);
                }
                for (int itag : new int[] {134, 133, 160})
                    if (video == null) video = url(data, "adaptiveFormats", itag);
                String audio = url(data, "adaptiveFormats", 140);
                if (video != null && audio != null) return new Media(new Remote(video, c.ua), new Remote(audio, c.ua), title);
                why = "YouTube не отдал подходящий формат";
            } catch (Exception e) {
                System.err.println("[MiseryClient] youtube " + c.id + ": " + e);
            }
        }
        throw new Exception(why);
    }

    private static boolean ok(JsonObject r) {
        return r.getAsJsonObject("playabilityStatus").get("status").getAsString().equals("OK");
    }

    private static String url(JsonObject data, String list, int itag) {
        if (data == null || !data.has(list)) return null;
        for (JsonElement e : data.getAsJsonArray(list)) {
            JsonObject f = e.getAsJsonObject();
            if (f.get("itag").getAsInt() == itag && f.has("url")) return f.get("url").getAsString();
        }
        return null;
    }

    private static JsonObject player(Client c, String id, String visitor) throws Exception {
        JsonObject client = JsonParser.parseString(c.json).getAsJsonObject();
        client.addProperty("hl", "ru");
        if (visitor != null) client.addProperty("visitorData", visitor);
        JsonObject context = new JsonObject(), body = new JsonObject();
        context.add("client", client);
        body.add("context", context);
        body.addProperty("videoId", id);
        body.addProperty("contentCheckOk", true);
        body.addProperty("racyCheckOk", true);
        var request = HttpRequest.newBuilder(URI.create("https://www.youtube.com/youtubei/v1/player?prettyPrint=false"))
            .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json").header("User-Agent", c.ua)
            .header("X-Youtube-Client-Name", String.valueOf(c.id))
            .header("X-Youtube-Client-Version", client.get("clientVersion").getAsString())
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (visitor != null) request.header("X-Goog-Visitor-Id", visitor);
        return JsonParser.parseString(HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString()).body()).getAsJsonObject();
    }

    /** Файл по ссылке с произвольным доступом: кэш кусков и чтение на кусок вперёд. */
    static final class Remote {
        private static final int CHUNK = 1 << 19;
        private final String url, ua;
        private final Map<Integer, CompletableFuture<byte[]>> cache = new ConcurrentHashMap<>();
        volatile long length = Long.MAX_VALUE;

        Remote(String url, String ua) throws Exception {
            this.url = url;
            this.ua = ua;
            chunk(0).get(); // сразу проверяем, что ссылка живая
        }

        private CompletableFuture<byte[]> chunk(int i) {
            var old = cache.get(i);
            if (old != null && !old.isCompletedExceptionally()) return old;
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", ua)
                .header("Range", "bytes=" + (long) i * CHUNK + "-" + ((long) (i + 1) * CHUNK - 1)).build();
            var future = HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).thenApply(r -> {
                if (r.statusCode() != 206) throw new IllegalStateException("HTTP " + r.statusCode());
                r.headers().firstValue("Content-Range")
                    .ifPresent(v -> length = Long.parseLong(v.substring(v.indexOf('/') + 1)));
                return r.body();
            });
            cache.put(i, future);
            if (cache.size() > 16) cache.keySet().removeIf(k -> k < i - 8 || k > i + 8);
            return future;
        }

        byte[] read(long offset, int count) throws Exception {
            byte[] out = new byte[count];
            for (int done = 0; done < count; ) {
                int i = (int) ((offset + done) / CHUNK), from = (int) ((offset + done) % CHUNK);
                var future = chunk(i);
                if ((long) (i + 1) * CHUNK < length) chunk(i + 1);
                byte[] data = future.get();
                int n = Math.min(count - done, data.length - from);
                if (n <= 0) throw new java.io.EOFException();
                System.arraycopy(data, from, out, done, n);
                done += n;
            }
            return out;
        }
    }
}
