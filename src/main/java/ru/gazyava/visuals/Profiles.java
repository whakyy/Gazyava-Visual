package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;

/** Именованные конфиги: файлы в config/gazyavavisual-configs и коды для обмена. */
final class Profiles {
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-configs");
    private static final String EXT = ".properties", PREFIX = "GV1:";

    private static Path file(String name) {
        return DIR.resolve(name + EXT);
    }

    static String clean(String name) {
        String s = name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        return s.length() > 24 ? s.substring(0, 24).trim() : s;
    }

    static boolean exists(String name) {
        return Files.exists(file(name));
    }

    /** Свободное имя на основе base. */
    static String freeName(String base) {
        if (!base.isEmpty() && !exists(base)) return base;
        for (int i = 1; ; i++) {
            String name = (base.isEmpty() ? "Конфиг" : base) + " " + i;
            if (!exists(name)) return name;
        }
    }

    static List<String> list() {
        List<String> names = new ArrayList<>();
        if (!Files.isDirectory(DIR)) return names;
        try (var files = Files.newDirectoryStream(DIR, "*" + EXT)) {
            for (Path f : files) {
                String n = f.getFileName().toString();
                names.add(n.substring(0, n.length() - EXT.length()));
            }
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] configs: " + e);
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    static boolean save(String name) {
        return write(name, Config.snapshot());
    }

    private static boolean write(String name, Properties p) {
        try {
            Files.createDirectories(DIR);
            try (Writer out = Files.newBufferedWriter(file(name), StandardCharsets.UTF_8)) {
                p.store(out, "Gazyava Visual");
            }
            return true;
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] configs: " + e);
            return false;
        }
    }

    private static Properties read(String name) throws IOException {
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file(name), StandardCharsets.UTF_8)) {
            p.load(in);
        }
        return p;
    }

    /** Применяет настройки; если они битые, возвращает всё как было. */
    private static boolean applySafely(Properties p) {
        Properties backup = Config.snapshot();
        try {
            Config.apply(p);
            Config.save();
            return true;
        } catch (IllegalArgumentException e) {
            Config.apply(backup);
            return false;
        }
    }

    static boolean load(String name) {
        try {
            return applySafely(read(name));
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    static boolean delete(String name) {
        try {
            return Files.deleteIfExists(file(name));
        } catch (IOException e) {
            return false;
        }
    }

    static boolean rename(String from, String to) {
        try {
            Files.move(file(from), file(to));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Код конфига, который можно отправить другу. */
    static String export(String name) {
        try {
            StringWriter out = new StringWriter();
            read(name).store(out, null);
            return PREFIX + Base64.getEncoder().encodeToString(out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Сохраняет конфиг из кода; возвращает false, если код не наш или испорчен. */
    static boolean importCode(String name, String code) {
        if (code == null) return false;
        code = code.trim();
        if (!code.startsWith(PREFIX) || code.length() > 20000) return false;
        try {
            Properties p = new Properties();
            p.load(new StringReader(new String(
                Base64.getDecoder().decode(code.substring(PREFIX.length())), StandardCharsets.UTF_8)));
            if (p.getProperty("theme") == null) return false;
            // проверяем значения пробным применением и сразу возвращаем текущие
            Properties backup = Config.snapshot();
            try {
                Config.apply(p);
            } finally {
                Config.apply(backup);
            }
            return write(name, p);
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }
}
