package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Пранк-аура: киллаура только по одному нику (.prank Ник). Остальных игроков и мобов не трогает. */
public final class Prank {
    private Prank() {}

    private static final float RANGE = 3f;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-prank.txt");
    private static String target = load();

    private static String load() {
        try {
            return Files.exists(FILE) ? Files.readString(FILE).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** .prank Ник — включить на друга, .prank off — выключить. */
    static void command(String a) {
        if (a.equalsIgnoreCase("off")) {
            Module.PRANK.enabled = false;
            Hud.notify("Пранк-аура выключена");
        } else if (!a.isEmpty()) {
            target = a;
            try {
                Files.writeString(FILE, target);
            } catch (IOException e) {
                System.err.println("[GazyavaVisual] prank: " + e);
            }
            Module.PRANK.enabled = true;
            Hud.notify("Пранк-аура на " + target);
        } else {
            Hud.notify(".prank Ник или .prank off. Цель: " + (target.isEmpty() ? "не задана" : target));
        }
        Config.save();
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (!Module.PRANK.enabled || target.isEmpty() || p == null || mc.level == null || mc.gameMode == null
                || Compat.screen(mc) != null || !p.isAlive() || p.isSpectator()
                || p.getAttackStrengthScale(0f) < 0.95f) return;
        for (Player e : mc.level.players()) {
            if (e == p || !e.isAlive() || e.isSpectator() || !e.getScoreboardName().equalsIgnoreCase(target)
                    || p.distanceTo(e) > RANGE || !p.hasLineOfSight(e)) continue;
            Vec3 from = p.getEyePosition(), to = e.getBoundingBox().getCenter();
            double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
            p.setYRot((float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90f);
            p.setXRot(Mth.clamp((float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI), -90f, 90f));
            mc.gameMode.attack(p, e);
            p.swing(InteractionHand.MAIN_HAND);
            return;
        }
    }
}
