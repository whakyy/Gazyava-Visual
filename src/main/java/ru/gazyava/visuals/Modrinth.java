package ru.gazyava.visuals;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

/** Загрузка модов, ресурспаков и шейдеров с Modrinth. Все методы вызывать не из игрового потока. */
final class Modrinth {
    private static final String API = "https://api.modrinth.com/v2/", MC = "26.3";
    static final int PAGE = 20;
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();

    enum Kind {
        MOD("Моды", "mod", "mods", "fabric"),
        PACK("Ресурспаки", "resourcepack", "resourcepacks", "minecraft"),
        SHADER("Шейдеры", "shader", "shaderpacks", "iris");

        final String title, type, folder, loader;

        Kind(String title, String type, String folder, String loader) {
            this.title = title;
            this.type = type;
            this.folder = folder;
            this.loader = loader;
        }

        Path dir() { return FabricLoader.getInstance().getGameDir().resolve(folder); }
    }

    record Item(String id, String title, String description, long downloads) {}

    /** true, если у последнего поиска есть следующая страница. */
    static volatile boolean more;

    // моды на FPS показываем первыми
    private static final List<Item> FPS_MODS = List.of(
        new Item("AANobbMI", "FPS: Sodium", "Самый большой прирост FPS, на телефоне возможны баги", 0),
        new Item("gvQqBUqZ", "FPS: Lithium", "Ускоряет расчёты игры, меньше лагов", 0),
        new Item("uXXizFIs", "FPS: FerriteCore", "Меньше расход памяти", 0),
        new Item("NNAgCjsB", "FPS: Entity Culling", "Не рисует то, чего не видно", 0));

    static List<Item> search(Kind kind, String query, int offset) throws Exception {
        String facets = "[[\"project_type:" + kind.type + "\"],[\"versions:" + MC + "\"]"
            + (kind == Kind.MOD ? ",[\"categories:fabric\"],[\"client_side!=unsupported\"]" : "") + "]";
        JsonObject json = get("search?limit=" + PAGE + "&offset=" + offset + "&query=" + enc(query)
            + "&index=" + (query.isBlank() ? "downloads" : "relevance") + "&facets=" + enc(facets)).getAsJsonObject();
        List<Item> out = new ArrayList<>();
        boolean pinned = kind == Kind.MOD && query.isBlank();
        if (pinned && offset == 0) out.addAll(FPS_MODS);
        for (JsonElement e : json.getAsJsonArray("hits")) {
            JsonObject o = e.getAsJsonObject();
            String id = str(o, "project_id");
            if (pinned && FPS_MODS.stream().anyMatch(m -> m.id().equals(id))) continue;
            out.add(new Item(str(o, "project_id"), str(o, "title"), str(o, "description"), o.get("downloads").getAsLong()));
        }
        more = json.getAsJsonArray("hits").size() == PAGE;
        return out;
    }

    /** Скачивает проект (для модов вместе с обязательными зависимостями). Возвращает имя главного файла. */
    static String install(Kind kind, String projectId) throws Exception {
        String file = install(kind, projectId, null, new HashSet<>(), kind == Kind.MOD ? installedProjects() : Set.of());
        // без Iris шейдеры не работают
        if (kind == Kind.SHADER && !FabricLoader.getInstance().isModLoaded("iris")) install(Kind.MOD, "YL57xq9U");
        return file;
    }

    private static String install(Kind kind, String projectId, String versionId, Set<String> seen,
                                  Set<String> installed) throws Exception {
        JsonObject version;
        if (versionId != null) {
            version = get("version/" + enc(versionId)).getAsJsonObject();
            projectId = str(version, "project_id");
        } else {
            JsonArray versions = get("project/" + enc(projectId) + "/version?game_versions=" + enc("[\"" + MC + "\"]")
                + (kind == Kind.PACK ? "" : kind == Kind.MOD ? "&loaders=" + enc("[\"fabric\"]") : "")).getAsJsonArray();
            if (versions.isEmpty()) throw new IOException("нет версии под " + MC);
            // сначала стабильные версии: беты часто не дружат с другими модами
            version = versions.get(0).getAsJsonObject();
            for (JsonElement e : versions)
                if (str(e.getAsJsonObject(), "version_type").equals("release")) {
                    version = e.getAsJsonObject();
                    break;
                }
        }
        if (!seen.add(projectId) || installed.contains(projectId)) return null;

        if (kind == Kind.MOD) {
            for (JsonElement e : version.getAsJsonArray("dependencies")) {
                JsonObject d = e.getAsJsonObject();
                if (!str(d, "dependency_type").equals("required")) continue;
                String dep = str(d, "project_id"), pin = str(d, "version_id");
                if (installed.contains(dep) || dep.equals("P7dR8mSH")) continue; // Fabric API уже стоит
                // если автор указал точную версию зависимости — берём именно её
                if (!pin.isEmpty()) install(kind, null, pin, seen, installed);
                else if (!dep.isEmpty()) install(kind, dep, null, seen, installed);
            }
        }

        JsonArray files = version.getAsJsonArray("files");
        JsonObject file = files.get(0).getAsJsonObject();
        for (JsonElement e : files)
            if (e.getAsJsonObject().get("primary").getAsBoolean()) file = e.getAsJsonObject();

        String name = str(file, "filename"), url = str(file, "url");
        String ext = kind == Kind.MOD ? ".jar" : ".zip";
        if (name.contains("/") || name.contains("\\") || name.startsWith(".") || !name.endsWith(ext))
            throw new IOException("странное имя файла");
        if (!url.startsWith("https://cdn.modrinth.com/")) throw new IOException("странная ссылка");

        Path dir = kind.dir();
        Files.createDirectories(dir);
        Path target = dir.resolve(name);
        if (Files.exists(target)) return name;
        Path part = dir.resolve(name + ".part");
        try {
            HttpResponse<Path> response = HTTP.send(request(url), HttpResponse.BodyHandlers.ofFile(part));
            if (response.statusCode() != 200) throw new IOException("ошибка " + response.statusCode());
            if (!sha1(part).equals(str(file.getAsJsonObject("hashes"), "sha1")))
                throw new IOException("файл повреждён");
            Files.move(part, target);
        } finally {
            Files.deleteIfExists(part);
        }
        return name;
    }

    /** Какие проекты Modrinth уже лежат в mods — чтобы не поставить дубликат. */
    private static Set<String> installedProjects() throws Exception {
        JsonArray hashes = new JsonArray();
        if (Files.isDirectory(Kind.MOD.dir())) {
            try (DirectoryStream<Path> jars = Files.newDirectoryStream(Kind.MOD.dir(), "*.jar")) {
                for (Path jar : jars) hashes.add(sha1(jar));
            }
        }
        Set<String> out = new HashSet<>();
        if (hashes.isEmpty()) return out;
        JsonObject body = new JsonObject();
        body.add("hashes", hashes);
        body.addProperty("algorithm", "sha1");
        HttpRequest post = HttpRequest.newBuilder(URI.create(API + "version_files"))
            .timeout(Duration.ofSeconds(30)).header("User-Agent", "whakyy/Gazyava-Visual")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> response = HTTP.send(post, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("ошибка " + response.statusCode());
        for (var entry : JsonParser.parseString(response.body()).getAsJsonObject().entrySet())
            out.add(str(entry.getValue().getAsJsonObject(), "project_id"));
        return out;
    }

    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5))
            .header("User-Agent", "whakyy/Gazyava-Visual").build();
    }

    private static JsonElement get(String path) throws Exception {
        HttpResponse<String> response = HTTP.send(request(API + path), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("ошибка " + response.statusCode());
        return JsonParser.parseString(response.body());
    }

    private static String sha1(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) digest.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
