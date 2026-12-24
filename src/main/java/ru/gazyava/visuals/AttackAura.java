package ru.gazyava.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Attack Aura для пранка: бьёт только один ник (.aura Ник). Остальных игроков и мобов не трогает. */
public final class AttackAura {
    private AttackAura() {}

    private static final int SMOOTH = 1, NO_TURN = 2;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gazyavavisual-aura.txt");
    private static String target = load();

    private static String load() {
        try {
            return Files.exists(FILE) ? Files.readString(FILE).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** Дальность 1.5–3 блока: дальше обычного удара нельзя. */
    static float range(Module m) {
        return 1.5f + 1.5f * Mth.clamp(m.size, 0f, 1f);
    }

    /** .aura Ник — включить на друга, .aura off — выключить. */
    static void command(String a) {
        if (a.equalsIgnoreCase("off")) {
            Module.ATTACK_AURA.enabled = false;
            Hud.notify("Attack Aura выключена");
        } else if (!a.isEmpty()) {
            target = a;
            try {
                Files.writeString(FILE, target);
            } catch (IOException e) {
                System.err.println("[GazyavaVisual] aura: " + e);
            }
            Module.ATTACK_AURA.enabled = true;
            Hud.notify("Attack Aura на " + target);
        } else {
            Hud.notify(".aura Ник или .aura off. Цель: " + (target.isEmpty() ? "не задана" : target));
        }
        Config.save();
    }

    public static void tick(Minecraft mc) {
        Module m = Module.ATTACK_AURA;
        Player p = mc.player;
        if (!m.enabled || target.isEmpty() || p == null || mc.level == null || mc.gameMode == null
                || Compat.screen(mc) != null || !p.isAlive() || p.isSpectator()) return;
        if (m.flagOn[0] && !mc.options.keyAttack.isDown()) return;
        if (m.flagOn[1] && !p.getMainHandItem().is(ItemTags.SWORDS) && !p.getMainHandItem().is(ItemTags.AXES)) return;
        for (Player e : mc.level.players()) {
            if (e == p || !e.isAlive() || e.isSpectator() || !e.getScoreboardName().equalsIgnoreCase(target)
                    || p.distanceTo(e) > range(m) || !p.hasLineOfSight(e)) continue;
            if (!face(p, e, m)) return;
            if (p.getAttackStrengthScale(0f) < 0.95f) return;
            if (m.flagOn[2] && (p.onGround() || p.getDeltaMovement().y >= 0)) return;
            mc.gameMode.attack(p, e);
            Compat.swing(mc, p);
            return;
        }
    }

    /** Поворачивает игрока к цели по выбранному виду; true, если уже можно бить. */
    private static boolean face(Player p, Player e, Module m) {
        Vec3 from = p.getEyePosition(), to = e.getBoundingBox().getCenter();
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        float pitch = Mth.clamp((float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI), -90f, 90f);
        float turn = Mth.wrapDegrees(yaw - p.getYRot());
        if (m.mode == NO_TURN) return Math.abs(turn) <= 60f; // сам не крутит: бьёт, только если друг перед тобой
        if (m.mode == SMOOTH) {
            float step = 8f + 40f * Mth.clamp(m.height, 0f, 1f);
            p.setYRot(p.getYRot() + Mth.clamp(turn, -step, step));
            p.setXRot(p.getXRot() + Mth.clamp(pitch - p.getXRot(), -step, step));
            return Math.abs(turn) <= step + 5f;
        }
        p.setYRot(p.getYRot() + turn);
        p.setXRot(pitch);
        return true;
    }
}
