package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import ru.gazyava.visuals.mixin.GameModeAccessor;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;

/** Автоарбузы: сам идёт к ближайшему арбузу, ломает его и идёт к следующему. Стебли не трогает. */
public final class Melons {
    private Melons() {}

    private static BlockPos target;
    private static boolean walking;
    private static int scanWait, stuck;
    private static double lastDist;
    /** Арбузы, до которых не дошли: пропускаем на время. */
    private static final Map<BlockPos, Long> skip = new HashMap<>();

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !Module.AUTO_MELON.enabled || Compat.screen(mc) != null) {
            stopWalk(mc);
            target = null;
            return;
        }
        long now = System.currentTimeMillis();
        skip.values().removeIf(t -> now > t);
        if (target != null && !mc.level.getBlockState(target).is(Blocks.MELON)) target = null;
        if (target == null) {
            if (scanWait-- > 0) {
                stopWalk(mc);
                return;
            }
            scanWait = 10;
            target = nearest(mc, p);
            stuck = 0;
            lastDist = 1e9;
            if (target == null) {
                stopWalk(mc);
                return;
            }
        }
        Vec3 eye = p.getEyePosition(), c = Vec3.atCenterOf(target);
        double dist = eye.distanceTo(c);
        double dx = c.x - p.getX(), dz = c.z - p.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
        float pitch = (float) -Math.toDegrees(Math.atan2(c.y - eye.y, Math.hypot(dx, dz)));
        // камера плавно доворачивается, а не прыгает на цель
        p.setYRot(p.getYRot() + clamp(Mth.wrapDegrees(yaw - p.getYRot()) * 0.22f, 14f));
        p.setXRot(p.getXRot() + clamp((Math.max(-60, Math.min(60, pitch)) - p.getXRot()) * 0.22f, 10f));
        if (dist <= Math.min(4.2, p.blockInteractionRange() - 0.4)) {
            stopWalk(mc);
            int axe = axeSlot(p);
            if (axe >= 0) p.getInventory().setSelectedSlot(axe);
            ((GameModeAccessor) mc.gameMode).gazyava$setDestroyDelay(0); // без паузы между арбузами
            mc.gameMode.startDestroyBlock(target, Direction.UP);
            mc.gameMode.continueDestroyBlock(target, Direction.UP);
            return;
        }
        mc.gameMode.stopDestroyBlock();
        mc.options.keyUp.setDown(true);
        mc.options.keyJump.setDown(p.horizontalCollision);
        walking = true;
        // не приближаемся: застряли, бросаем этот арбуз на минуту
        if (dist > lastDist - 0.02) stuck++;
        else stuck = 0;
        lastDist = Math.min(lastDist, dist);
        if (stuck > 80) {
            skip.put(target, now + 60_000);
            target = null;
            stopWalk(mc);
        }
    }

    private static BlockPos nearest(Minecraft mc, Player p) {
        BlockPos base = p.blockPosition(), best = null;
        double bestD = 1e9;
        int r = 24;
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -4; dy <= 4; dy++)
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = base.offset(dx, dy, dz);
                    if (!mc.level.getBlockState(pos).is(Blocks.MELON) || skip.containsKey(pos)) continue;
                    double d = pos.distSqr(base);
                    if (d < bestD) {
                        bestD = d;
                        best = pos;
                    }
                }
        return best;
    }

    private static float clamp(float v, float max) {
        return Math.max(-max, Math.min(max, v));
    }

    private static int axeSlot(Player p) {
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(ItemTags.AXES)) return i;
        return -1;
    }

    private static void stopWalk(Minecraft mc) {
        if (!walking) return;
        walking = false;
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
    }
}
