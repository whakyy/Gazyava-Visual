package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Движение и дальность: автоспринт, скорость, полёт, ступеньки, дальность удара. Для своего мира и игры с друзьями. */
public final class Movement {
    private static final float[] SPEED = {1.06f, 1.12f, 1.25f};
    private static final double[] STEP = {1.0, 1.5, 2.5};
    private static final double[] REACH = {3.5, 4.5, 6.0};
    private static final float[] FLY = {1f, 2f, 4f};
    private static boolean stepOn, reachOn, flyOn;

    private Movement() {}

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null) {
            stepOn = reachOn = flyOn = false;
            return;
        }
        if (Module.AUTO_SPRINT.enabled && mc.options.keyUp.isDown() && !p.isUsingItem()
                && !p.horizontalCollision && p.getFoodData().getFoodLevel() > 6) p.setSprinting(true);

        if (Module.SPEED.enabled && p.onGround() && (p.zza != 0 || p.xxa != 0)) {
            Vec3 d = p.getDeltaMovement();
            float k = SPEED[Module.SPEED.mode];
            p.setDeltaMovement(d.x * k, d.y, d.z * k);
        }

        stepOn = attr(p.getAttribute(Attributes.STEP_HEIGHT), Module.STEP.enabled, STEP[Module.STEP.mode], 0.6, stepOn);
        reachOn = attr(p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), Module.REACH.enabled, REACH[Module.REACH.mode], 3.0, reachOn);

        var ab = p.getAbilities();
        if (Module.FLY.enabled) {
            ab.mayfly = true;
            ab.flying = true;
            ab.setFlyingSpeed(0.05f * FLY[Module.FLY.mode]);
            flyOn = true;
        } else if (flyOn) {
            flyOn = false;
            ab.setFlyingSpeed(0.05f);
            if (!p.isCreative() && !p.isSpectator()) {
                ab.mayfly = false;
                ab.flying = false;
            }
        }
    }

    private static boolean attr(AttributeInstance a, boolean on, double value, double normal, boolean wasOn) {
        if (a == null) return wasOn;
        if (on) {
            a.setBaseValue(value);
            return true;
        }
        if (wasOn) a.setBaseValue(normal);
        return false;
    }
}
