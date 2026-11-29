package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;

public final class Effects {
    private static int age;

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        age++;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();

        if (Module.HALO.enabled) {
            for (int i = 0; i < 3; i++) {
                double a = age * 0.2 + i * Math.PI * 2 / 3;
                mc.level.addParticle(ParticleTypes.END_ROD,
                    x + Math.cos(a) * 0.45, y + 2.25, z + Math.sin(a) * 0.45, 0, 0, 0);
            }
        }
        if (Module.AURA.enabled) {
            for (int i = 0; i < 2; i++) {
                double a = age * 0.35 + i * Math.PI;
                mc.level.addParticle(ParticleTypes.WITCH,
                    x + Math.cos(a) * 0.8, y + (age % 30) / 15.0, z + Math.sin(a) * 0.8, 0, 0, 0);
            }
        }
        if (Module.TRAIL.enabled) {
            double dx = x - mc.player.xo, dz = z - mc.player.zo;
            if (dx * dx + dz * dz > 0.01)
                mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.1, z, 0, 0.01, 0);
        }
    }
}
