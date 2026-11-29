package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import ru.gazyava.visuals.mixin.OverlayAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Effects {
    private static int age;
    private static boolean wasOnGround = true;
    static boolean brightAdded;
    private static int hitColorKey = -1;
    private static Object overlayOwner;
    static Vec3 deathPos;
    static ResourceKey<Level> deathDimension;

    public static void tick(Minecraft mc) {
        updateHitColor(mc);
        if (mc.player == null || mc.level == null) {
            brightAdded = false;
            return;
        }
        if (mc.isPaused()) return;
        updateBright(mc);
        age++;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();

        if (mc.player.isDeadOrDying()) {
            deathPos = new Vec3(x, y, z);
            deathDimension = mc.level.dimension();
        }
        boolean onGround = mc.player.onGround();
        if (Module.JUMP_CIRCLE.enabled && wasOnGround && !onGround && mc.player.getDeltaMovement().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16;
                spawn(mc, ParticleTypes.END_ROD,
                    x + Math.cos(a) * 0.4, y + 0.05, z + Math.sin(a) * 0.4,
                    Math.cos(a) * 0.08, 0, Math.sin(a) * 0.08);
            }
        }
        wasOnGround = onGround;

        if (Module.CHINA_HAT.enabled && !mc.options.getCameraType().isFirstPerson() && age % 3 == 0) {
            DustParticleOptions dust = new DustParticleOptions(Config.accent(255) & 0xFFFFFF, 0.5f);
            for (int ring = 0; ring < 5; ring++) {
                double radius = 0.65 - ring * 0.14;
                int points = 24 - ring * 4;
                for (int i = 0; i < points; i++) {
                    double a = i * Math.PI * 2 / points;
                    spawn(mc, dust, x + Math.cos(a) * radius,
                        y + mc.player.getBbHeight() + 0.05 + ring * 0.08, z + Math.sin(a) * radius, 0, 0, 0);
                }
            }
        }
        if (Module.HALO.enabled) {
            for (int i = 0; i < 3; i++) {
                double a = age * 0.2 + i * Math.PI * 2 / 3;
                spawn(mc, ParticleTypes.END_ROD,
                    x + Math.cos(a) * 0.45, y + 2.25, z + Math.sin(a) * 0.45, 0, 0, 0);
            }
        }
        if (Module.AURA.enabled) {
            for (int i = 0; i < 2; i++) {
                double a = age * 0.35 + i * Math.PI;
                spawn(mc, ParticleTypes.WITCH,
                    x + Math.cos(a) * 0.8, y + (age % 30) / 15.0, z + Math.sin(a) * 0.8, 0, 0, 0);
            }
        }
        if (Module.TRAIL.enabled) {
            double dx = x - mc.player.xo, dz = z - mc.player.zo;
            if (dx * dx + dz * dz > 0.01)
                spawn(mc, ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.1, z, 0, 0.01, 0);
        }
    }

    /** Ночное зрение только на клиенте; настоящий эффект не трогаем. */
    private static void updateBright(Minecraft mc) {
        MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
        if (brightAdded && (current == null || !current.isInfiniteDuration())) brightAdded = false;
        if (Module.FULLBRIGHT.enabled && current == null) {
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,
                MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
            brightAdded = true;
        } else if (!Module.FULLBRIGHT.enabled && brightAdded) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            brightAdded = false;
        }
    }

    /** Перекрашивает верхнюю половину текстуры оверлея (вспышка урона). */
    private static void updateHitColor(Minecraft mc) {
        if (mc.gameRenderer == null) return;
        int color = 0xB2FF0000; // ванильный
        if (Module.HIT_COLOR.enabled) {
            color = switch (Module.HIT_COLOR.mode) {
                case 1 -> 0xB2FFFFFF;
                case 2 -> 0xB233FF77;
                case 3 -> 0xB23377FF;
                default -> Config.accent(0xB2);
            };
        }
        Object owner = mc.gameRenderer.overlayTexture();
        if (owner == overlayOwner && color == hitColorKey) return;
        if (overlayOwner == null && !Module.HIT_COLOR.enabled) return;
        DynamicTexture texture = ((OverlayAccessor) owner).gazyava$texture();
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 16; x++) texture.getPixels().setPixel(x, y, color);
        texture.upload();
        overlayOwner = owner;
        hitColorKey = color;
    }

    /** Напрямую в движок: не зависит от настройки «Частицы» в игре. */
    private static void spawn(Minecraft mc, ParticleOptions particle, double x, double y, double z,
                              double vx, double vy, double vz) {
        mc.particleEngine.createParticle(particle, x, y, z, vx, vy, vz);
    }

    static void hit(Level level, Entity target) {
        if (!Module.HIT_PARTICLES.enabled) return;
        ParticleOptions particle = switch (Module.HIT_PARTICLES.mode) {
            case 1 -> ParticleTypes.ENCHANTED_HIT;
            case 2 -> ParticleTypes.END_ROD;
            case 3 -> ParticleTypes.HEART;
            default -> ParticleTypes.CRIT;
        };
        for (int i = 0; i < 14; i++) {
            spawn(Minecraft.getInstance(), particle, target.getRandomX(0.8), target.getRandomY(), target.getRandomZ(0.8),
                (Math.random() - 0.5) * 0.3, Math.random() * 0.2, (Math.random() - 0.5) * 0.3);
        }
    }
}
