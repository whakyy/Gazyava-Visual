package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Маршрут Автоарбузов: точки, между которыми идём по прямой полосе туда-обратно. Точки ставит команда .route add. */
final class Route {
    private Route() {}

    static final List<BlockPos> points = new ArrayList<>();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-route.txt");

    /** Включена галочка «Маршрут» в Автосборе и есть хотя бы две точки. */
    static boolean on() {
        return Module.AUTO_FARM.flagOn.length > 0 && Module.AUTO_FARM.flagOn[0] && points.size() >= 2;
    }

    static void load() {
        points.clear();
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                String[] s = line.trim().split(",");
                if (s.length == 3) points.add(new BlockPos(Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2])));
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("[GazyavaVisual] route load: " + e);
        }
    }

    static void save() {
        try {
            List<String> out = new ArrayList<>();
            for (BlockPos p : points) out.add(p.getX() + "," + p.getY() + "," + p.getZ());
            Files.write(FILE, out);
        } catch (IOException e) {
            System.err.println("[GazyavaVisual] route save: " + e);
        }
    }
}
