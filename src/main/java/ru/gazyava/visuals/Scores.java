package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Рекорды игр. */
final class Scores {
    private static Properties data;

    private Scores() {}

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("misery-games.properties"); }

    static int get(String key) {
        if (data == null) {
            data = new Properties();
            try (Reader in = Files.newBufferedReader(file())) {
                data.load(in);
            } catch (Exception ignored) {}
        }
        try {
            return Integer.parseInt(data.getProperty(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static void set(String key, int value) {
        get(key);
        data.setProperty(key, Integer.toString(value));
        try (Writer out = Files.newBufferedWriter(file())) {
            data.store(out, "Misery Client");
        } catch (Exception ignored) {}
    }
}
