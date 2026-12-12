package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import ru.gazyava.visuals.mixin.OverlayAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Effects {
    static int combo;
    public static long swingStart;
    private static boolean wasAttack;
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
            combo = 0;
            More.reset();
            Fx.clear();
            return;
        }
        if (mc.isPaused()) return;
        boolean attack = mc.options.keyAttack.isDown() && Compat.screen(mc) == null;
        if (attack && !wasAttack) swingStart = System.currentTimeMillis();
        wasAttack = attack;
        Extras.tick(mc);
        More.tick(mc);
        updateWeather(mc);
        updateBright(mc);
        Vec3 pos = mc.player.position();
        if (mc.player.isDeadOrDying()) {
            deathPos = pos;
            deathDimension = mc.level.dimension();
        }
        boolean onGround = mc.player.onGround();
        if (Module.JUMP_CIRCLE.enabled && wasOnGround && !onGround && mc.player.getDeltaMovement().y > 0)
            Fx.jump(new Vec3(pos.x, mc.player.yo, pos.z));
        wasOnGround = onGround;
        if (mc.player.hurtTime > 0 || System.currentTimeMillis() - Fx.lastHit > 3000) combo = 0;
    }

    private static Object weatherLevel;
    private static float realRain, realThunder;

    /** Подменяет дождь и грозу только на клиенте; при выключении возвращает прежние. */
    private static void updateWeather(Minecraft mc) {
        if (!Module.WEATHER.enabled) {
            if (weatherLevel == mc.level) {
                mc.level.setRainLevel(realRain);
                mc.level.setThunderLevel(realThunder);
            }
            weatherLevel = null;
            return;
        }
        if (weatherLevel != mc.level) {
            weatherLevel = mc.level;
            realRain = mc.level.getRainLevel(1f);
            realThunder = mc.level.getThunderLevel(1f);
        }
        int mode = Module.WEATHER.mode;
        mc.level.setRainLevel(mode == 0 ? 0f : 1f);
        mc.level.setThunderLevel(mode == 2 ? 1f : 0f);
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

    static void hit(Entity target) {
        long now = System.currentTimeMillis();
        if (now - Fx.lastHit < 80) return;
        combo++;
        if (Module.HIT_SOUND.enabled) {
            var sounds = Minecraft.getInstance().getSoundManager();
            // чем длиннее комбо, тем выше тон
            float pitch = 1f + Math.min(combo, 12) * 0.05f;
            switch (Module.HIT_SOUND.mode) {
                case 0 -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, pitch));
                case 1 -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch));
                default -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch + 0.4f));
            }
        }
        Fx.hit(target.position().add(0, target.getBbHeight() * 0.6, 0));
        if ((Module.DAMAGE_NUMBERS.enabled || Module.KILL_FX.enabled || Module.KILLFEED.enabled) && target instanceof net.minecraft.world.entity.LivingEntity living) Fx.damage(living);
    }
}
