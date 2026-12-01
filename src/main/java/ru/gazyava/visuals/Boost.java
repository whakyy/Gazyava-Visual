package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** FPS Буст: режет настройки графики и возвращает прежние при выключении. */
final class Boost {
    // старые значения лежат на диске, чтобы вернуться даже после перезапуска игры
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-boost.properties");
    private static final Properties saved = new Properties();
    private static int applied = -2; // -2 ещё не читали, -1 выключен, иначе режим

    static void tick(Minecraft mc) {
        int want = Module.BOOST.enabled ? Module.BOOST.mode : -1;
        if (want == applied) return;
        if (applied == -2) {
            read();
            applied = Integer.parseInt(saved.getProperty("mode", "-1"));
            if (want == applied && (want < 0 || saved.getProperty("vsync") != null)) return;
        }
        Options o = mc.options;
        step(o.renderDistance(), "render", want, 10, 6, 4);
        step(o.simulationDistance(), "simulation", want, 8, 6, 5);
        step(o.entityDistanceScaling(), "entities", want, 1.0, 0.75, 0.5);
        step(o.biomeBlendRadius(), "blend", want, 1, 0, 0);
        step(o.entityShadows(), "shadows", want, false, false, false);
        step(o.cloudStatus(), "clouds", want, "FAST", "OFF", "OFF");
        step(o.particles(), "particles", want, "DECREASED", "MINIMAL", "MINIMAL");
        step(o.ambientOcclusion(), "ao", want, true, false, false);
        step(o.mipmapLevels(), "mipmap", want, 2, 0, 0);
        step(o.enableVsync(), "vsync", want, false, false, false);
        o.save();
        applied = want;
        if (want < 0) saved.clear();
        else saved.setProperty("mode", String.valueOf(want));
        write();
    }

    private static <T> void step(OptionInstance<T> option, String key, int mode, Object... values) {
        T current = option.get();
        if (mode < 0) {
            String old = saved.getProperty(key);
            if (old != null) option.set(parse(current, old));
            return;
        }
        if (saved.getProperty(key) == null)
            saved.setProperty(key, current instanceof Enum<?> e ? e.name() : String.valueOf(current));
        T target = parse(current, String.valueOf(values[mode]));
        // числа только уменьшаем: у кого и так меньше — не трогаем
        T original = parse(current, saved.getProperty(key));
        if (target instanceof Number n && ((Number) original).doubleValue() < n.doubleValue()) target = original;
        option.set(target);
    }

    @SuppressWarnings("unchecked")
    private static <T> T parse(T sample, String text) {
        if (sample instanceof Integer) return (T) Integer.valueOf(text);
        if (sample instanceof Double) return (T) Double.valueOf(text);
        if (sample instanceof Boolean) return (T) Boolean.valueOf(text);
        for (Object constant : ((Enum<?>) sample).getDeclaringClass().getEnumConstants())
            if (((Enum<?>) constant).name().equals(text)) return (T) constant;
        return sample;
    }

    private static void read() {
        if (!Files.exists(FILE)) return;
        try (InputStream in = Files.newInputStream(FILE)) {
            saved.load(in);
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] boost load: " + e);
        }
    }

    private static void write() {
        try (OutputStream out = Files.newOutputStream(FILE)) {
            saved.store(out, "Gazyava Visual boost");
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] boost save: " + e);
        }
    }
}
