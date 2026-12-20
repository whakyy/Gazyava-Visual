package ru.gazyava.visuals;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import ru.gazyava.visuals.mixin.GameModeAccessor;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Автоарбузы: ходит как живой игрок. Бежит к ближайшему арбузу, плавно наводит камеру, прыгает через препятствия,
 * ломает арбуз зажатой кнопкой удара (с настоящим взмахом руки и без паузы между блоками), подбирает дроп и идёт к следующему.
 */
public final class Melons {
    private Melons() {}

    private static BlockPos block;
    private static ItemEntity drop;
    private static int scanWait, aimWait, stuckTicks, unstick;
    private static Vec3 lastPos = Vec3.ZERO;
    private static boolean pressing;
    private static boolean strafeRight;
    /** Цели, до которых не добрались: пропускаем на минуту. */
    private static final Map<BlockPos, Long> skip = new HashMap<>();

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !Module.AUTO_MELON.enabled || Compat.screen(mc) != null) {
            release(mc);
            block = null;
            drop = null;
            return;
        }
        ((GameModeAccessor) mc.gameMode).gazyava$setDestroyDelay(0); // без паузы между блоками
        long now = System.currentTimeMillis();
        skip.values().removeIf(t -> now > t);
        if (block != null && !mc.level.getBlockState(block).is(Blocks.MELON)) {
            block = null;
            scanWait = 0; // следующий сразу
            aimWait = 0;
        }
        if (drop != null && (drop.isRemoved() || drop.distanceTo(p) > 14)) drop = null;
        if (block == null && drop == null) {
            if (scanWait > 0) {
                scanWait--;
                release(mc);
                return;
            }
            drop = nearestDrop(mc, p);
            if (drop == null) block = nearestMelon(mc, p);
            if (block == null && drop == null) {
                scanWait = 20;
                release(mc);
                return;
            }
            stuckTicks = 0;
            lastPos = p.position();
        }

        Vec3 eye = p.getEyePosition();
        Vec3 aim = drop != null ? drop.position().add(0, 0.2, 0) : Vec3.atCenterOf(block);
        double dist = eye.distanceTo(aim);
        double reach = Math.min(4.3, p.blockInteractionRange() - 0.3);
        boolean mining = drop == null && dist <= reach;

        lookAt(p, eye, aim, drop != null);

        if (mining) {
            // стоим и бьём, пока перекрестие на арбузе
            walk(mc, p, false, false, false, 0);
            int axe = axeSlot(p);
            if (axe >= 0 && p.getInventory().getSelectedSlot() != axe) p.getInventory().setSelectedSlot(axe);
            boolean onMelon = mc.hitResult instanceof BlockHitResult bh && mc.level.getBlockState(bh.getBlockPos()).is(Blocks.MELON);
            press(mc, onMelon);
            aimWait = onMelon ? 0 : aimWait + 1;
            if (aimWait > 50) giveUp(now);
            return;
        }
        press(mc, false);

        // идём: бежим издалека, прыгаем через препятствия, при застревании пробуем в обход
        boolean sprint = dist > 4.5 && p.getFoodData().getFoodLevel() > 6;
        boolean jump = p.horizontalCollision || (aim.y - p.getY() > 1.0 && dist < 3);
        if (unstick > 0) unstick--;
        walk(mc, p, true, sprint, jump, unstick > 0 ? (strafeRight ? 1 : -1) : 0);
        if (++stuckTicks >= 12) {
            if (p.position().distanceTo(lastPos) < 0.5) {
                unstick = 14;
                strafeRight = !strafeRight;
                if (++aimWait > 6) giveUp(now);
            } else aimWait = 0;
            lastPos = p.position();
            stuckTicks = 0;
        }
    }

    /** Камера плавно и чуть неровно, как рукой: чем дальше цель от прицела, тем быстрее доворот. */
    private static void lookAt(Player p, Vec3 eye, Vec3 aim, boolean flat) {
        double dx = aim.x - eye.x, dz = aim.z - eye.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
        float pitch = flat ? 20f : (float) -Math.toDegrees(Math.atan2(aim.y - eye.y, Math.hypot(dx, dz)));
        pitch = Mth.clamp(pitch, -85f, 85f);
        float dyaw = Mth.wrapDegrees(yaw - p.getYRot()), dpitch = pitch - p.getXRot();
        var rnd = ThreadLocalRandom.current();
        float k = 0.28f;
        p.setYRot(p.getYRot() + Mth.clamp(dyaw * k, -22f, 22f) + (float) (rnd.nextGaussian() * 0.12));
        p.setXRot(p.getXRot() + Mth.clamp(dpitch * k, -14f, 14f) + (float) (rnd.nextGaussian() * 0.08));
    }

    private static void walk(Minecraft mc, Player p, boolean forward, boolean sprint, boolean jump, int strafe) {
        var o = mc.options;
        o.keyUp.setDown(forward);
        o.keySprint.setDown(forward && sprint);
        o.keyJump.setDown(jump);
        o.keyLeft.setDown(strafe < 0);
        o.keyRight.setDown(strafe > 0);
    }

    private static void press(Minecraft mc, boolean down) {
        KeyMapping attack = mc.options.keyAttack;
        if (down != pressing) {
            pressing = down;
            attack.setDown(down);
        }
    }

    private static void release(Minecraft mc) {
        if (mc.options == null) return;
        var o = mc.options;
        if (pressing) {
            pressing = false;
            o.keyAttack.setDown(false);
        }
        if (o.keyUp.isDown() || o.keySprint.isDown() || o.keyJump.isDown() || o.keyLeft.isDown() || o.keyRight.isDown()) {
            o.keyUp.setDown(false);
            o.keySprint.setDown(false);
            o.keyJump.setDown(false);
            o.keyLeft.setDown(false);
            o.keyRight.setDown(false);
        }
    }

    private static void giveUp(long now) {
        if (block != null) skip.put(block, now + 60_000);
        block = null;
        drop = null;
        aimWait = 0;
        unstick = 0;
    }

    /** Кусочки арбуза рядом: сначала подбираем их. */
    private static ItemEntity nearestDrop(Minecraft mc, Player p) {
        ItemEntity best = null;
        double bestD = 1e9;
        for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6, 3, 6))) {
            if (!e.getItem().is(Items.MELON_SLICE) || e.distanceTo(p) < 0.6) continue;
            double d = e.distanceToSqr(p);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    private static BlockPos nearestMelon(Minecraft mc, Player p) {
        BlockPos base = p.blockPosition(), best = null;
        double bestD = 1e9;
        int r = 32;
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

    private static int axeSlot(Player p) {
        int best = -1;
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(ItemTags.AXES)) best = i;
        return best;
    }
}
