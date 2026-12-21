package ru.gazyava.visuals;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.gazyava.visuals.mixin.GameModeAccessor;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Автоарбузы: ходит как игрок, строго ПРЯМО по полосе (3 блока шириной, без вилянья в стороны).
 * Ломает только арбузы (ростки никогда: удар идёт только когда перекрестие точно на арбузе).
 * Когда впереди в полосе арбузов нет, переходит на другую полосу и продолжает.
 */
public final class Melons {
    private Melons() {}

    private static final int AHEAD = 48;

    /** Автосбор в виде «Арбузы». */
    static boolean active() {
        return Module.AUTO_FARM.enabled && Module.AUTO_FARM.mode == 1;
    }

    private static BlockPos block;
    private static ItemEntity drop;
    private static int scanWait, aimWait, stuckTicks, stuckCount, jumpTicks;
    private static Vec3 lastPos = Vec3.ZERO;
    private static boolean pressing, holding, moving, laneSet, cruise;
    /** Маршрут: к какой точке идём сейчас, куда двигаемся по списку и сама точка. */
    private static int legTo = -1, legDir = 1;
    private static BlockPos legEnd;
    /** Направление полосы (один из шагов не ноль) и координата центра полосы поперёк. */
    private static int stepX, stepZ, laneCoord;
    /** Цели, до которых не добрались: пропускаем на минуту. */
    private static final Map<BlockPos, Long> skip = new HashMap<>();

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || !active() || Compat.screen(mc) != null) {
            release(mc);
            block = null;
            drop = null;
            if (!active()) {
                laneSet = false;
                cruise = false;
                legTo = -1;
            }
            return;
        }
        if (Movement.eating()) { // пока едим, не ходим и не бьём
            release(mc);
            return;
        }
        ((GameModeAccessor) mc.gameMode).gazyava$setDestroyDelay(0); // без паузы между блоками
        long now = System.currentTimeMillis();
        skip.values().removeIf(t -> now > t);
        boolean route = Route.on();
        if (route ? legTo < 0 || legTo >= Route.points.size() : legTo >= 0) {
            laneSet = false;
            legTo = -1;
            cruise = false;
        }
        if (!laneSet) startLane(p);

        if (block != null) {
            if (!mc.level.getBlockState(block).is(Blocks.MELON)) {
                block = null;
                scanWait = 0; // следующий сразу
                aimWait = 0;
            } else if (fwd(block.getX() + 0.5, block.getZ() + 0.5, p) < -2.5) { // проскочили: не вернёмся
                skip.put(block, now + 60_000);
                block = null;
            }
        }
        if (drop != null && (drop.isRemoved() || drop.distanceTo(p) > 14)) drop = null;
        if (block == null && drop == null) {
            if (scanWait > 0) {
                scanWait--;
                if (!cruise) {
                    release(mc);
                    return;
                }
            } else {
                block = laneMelon(mc, p);
                if (block == null) drop = nearestDrop(mc, p);
                if (block == null && drop == null) {
                    if (route) {
                        // арбузов в полосе нет: идём к концу отрезка, у конца берём следующий
                        if (arrived(p)) nextLeg();
                        if (!cruise) {
                            stuckTicks = 0;
                            stuckCount = 0;
                            lastPos = p.position();
                        }
                        cruise = true;
                        scanWait = 4;
                    } else {
                        BlockPos far = nearestMelon(mc, p);
                        if (far != null) {
                            switchLane(p, far);
                            block = laneMelon(mc, p);
                        }
                        if (block == null) {
                            scanWait = 20;
                            release(mc);
                            return;
                        }
                    }
                }
                if (block != null || drop != null) {
                    cruise = false;
                    stuckTicks = 0;
                    stuckCount = 0;
                    lastPos = p.position();
                }
            }
        }

        Vec3 eye = p.getEyePosition();
        double reach = Math.min(4.3, p.blockInteractionRange() - 0.3);
        Vec3 aim = null;
        boolean mining = false;
        if (drop != null) {
            aim = drop.position().add(0, 0.2, 0);
        } else if (block != null) {
            aim = findAim(mc, p, eye, block, reach);
            mining = aim != null;
        }

        if (mining) {
            // стоим и бьём, пока перекрестие именно на арбузе
            lookAt(p, eye, aim);
            walk(mc, false, false, false);
            moving = false;
            int axe = axeSlot(p);
            if (axe >= 0 && p.getInventory().getSelectedSlot() != axe) p.getInventory().setSelectedSlot(axe);
            boolean onMelon = mc.hitResult instanceof BlockHitResult bh
                && bh.getType() == HitResult.Type.BLOCK
                && mc.level.getBlockState(bh.getBlockPos()).is(Blocks.MELON);
            press(mc, onMelon);
            aimWait = onMelon ? 0 : aimWait + 1;
            if (aimWait > 50) giveUp(now);
            return;
        }
        press(mc, false);

        float yaw, pitch;
        boolean freeWalk = false;
        if (drop != null) {
            // подбор дропа: идём к нему напрямую
            double dx = aim.x - eye.x, dz = aim.z - eye.z;
            yaw = yawOf(dx, dz);
            pitch = 20f;
            freeWalk = true;
        } else {
            double off = perp(p.getX(), p.getZ()) - (laneCoord + 0.5);
            if (Math.abs(off) > 0.9) {
                // выходим на полосу: прямо поперёк, потом ровно вдоль неё
                double s = -Math.signum(off);
                yaw = stepX != 0 ? yawOf(0, s) : yawOf(s, 0);
            } else {
                yaw = yawOf(stepX, stepZ);
            }
            pitch = 15f;
        }
        turn(p, yaw, pitch, freeWalk);
        boolean aligned = Math.abs(Mth.wrapDegrees(yaw - p.getYRot())) < 8f;
        double dist = drop != null ? eye.distanceTo(aim) : block != null ? eye.distanceTo(Vec3.atCenterOf(block)) : 99;
        boolean sprint = dist > 6 && p.getFoodData().getFoodLevel() > 6;
        if (jumpTicks > 0) jumpTicks--;
        boolean jump = aligned && (p.horizontalCollision || jumpTicks > 0);
        walk(mc, aligned, sprint, jump);
        moving = aligned;
        if (moving && ++stuckTicks >= 12) {
            if (p.position().distanceTo(lastPos) < 0.5) {
                jumpTicks = 12;
                if (++stuckCount > 3) giveUp(now);
            } else stuckCount = 0;
            lastPos = p.position();
            stuckTicks = 0;
        }
    }

    // ---------- полоса ----------

    private static void startLane(Player p) {
        if (Route.on()) {
            startLeg(p);
            return;
        }
        Direction d = p.getDirection();
        stepX = d.getStepX();
        stepZ = d.getStepZ();
        if (stepX == 0 && stepZ == 0) stepZ = 1;
        laneCoord = stepX != 0 ? p.blockPosition().getZ() : p.blockPosition().getX();
        laneSet = true;
    }

    /** Маршрут: начинаем с ближайшей точки и идём к соседней. */
    private static void startLeg(Player p) {
        var pts = Route.points;
        int near = 0;
        double best = 1e18;
        for (int i = 0; i < pts.size(); i++) {
            double d = pts.get(i).distSqr(p.blockPosition());
            if (d < best) {
                best = d;
                near = i;
            }
        }
        legDir = near == pts.size() - 1 ? -1 : 1;
        setLeg(near, near + legDir);
    }

    /** Отрезок from → to: полоса идёт вдоль той оси, где точки дальше всего друг от друга. */
    private static void setLeg(int from, int to) {
        var pts = Route.points;
        BlockPos a = pts.get(from), b = pts.get(to);
        legTo = to;
        legEnd = b;
        int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            stepX = Integer.signum(dx);
            stepZ = 0;
            laneCoord = a.getZ();
        } else {
            stepX = 0;
            stepZ = Integer.signum(dz);
            laneCoord = a.getX();
        }
        if (stepX == 0 && stepZ == 0) stepX = 1;
        laneSet = true;
    }

    /** Дошли до точки: следующая по списку, в конце списка разворот. */
    private static void nextLeg() {
        int from = legTo, to = legTo + legDir;
        if (to < 0 || to >= Route.points.size()) {
            legDir = -legDir;
            to = from + legDir;
        }
        setLeg(from, to);
    }

    private static boolean arrived(Player p) {
        return legEnd == null || fwd(legEnd.getX() + 0.5, legEnd.getZ() + 0.5, p) <= 1.0;
    }

    /** Новая полоса через арбуз far; направление выбираем в сторону арбузов вдоль той же оси. */
    private static void switchLane(Player p, BlockPos far) {
        laneCoord = stepX != 0 ? far.getZ() : far.getX();
        double f = fwd(far.getX() + 0.5, far.getZ() + 0.5, p);
        if (f < -1.0) {
            stepX = -stepX;
            stepZ = -stepZ;
        }
    }

    /** Расстояние вперёд по полосе от игрока (отрицательное: позади). */
    private static double fwd(double x, double z, Player p) {
        return stepX != 0 ? (x - p.getX()) * stepX : (z - p.getZ()) * stepZ;
    }

    private static double perp(double x, double z) {
        return stepX != 0 ? z : x;
    }

    /** Ближайший арбуз ВПЕРЕДИ в полосе (центр ±1 блок), без пропущенных. */
    private static BlockPos laneMelon(Minecraft mc, Player p) {
        BlockPos base = p.blockPosition(), best = null;
        double bestScore = 1e9;
        int lim = legTo >= 0 && legEnd != null
            ? (int) Math.max(0, Math.min(AHEAD, Math.ceil(fwd(legEnd.getX() + 0.5, legEnd.getZ() + 0.5, p)) + 1)) : AHEAD;
        for (int f = -1; f <= lim; f++)
            for (int k = -1; k <= 1; k++)
                for (int dy = -3; dy <= 4; dy++) {
                    int x = stepX != 0 ? base.getX() + stepX * f : laneCoord + k;
                    int z = stepX != 0 ? laneCoord + k : base.getZ() + stepZ * f;
                    BlockPos pos = new BlockPos(x, base.getY() + dy, z);
                    if (!mc.level.getBlockState(pos).is(Blocks.MELON) || skip.containsKey(pos)) continue;
                    double score = f * 10 + Math.abs(k) * 3 + Math.abs(dy);
                    if (score < bestScore) {
                        bestScore = score;
                        best = pos;
                    }
                }
        return best;
    }

    // ---------- прицел и движение ----------

    private static final double[][] SAMPLES = {
        {0.5, 0.5, 0.5}, {0.1, 0.5, 0.5}, {0.9, 0.5, 0.5}, {0.5, 0.1, 0.5}, {0.5, 0.9, 0.5}, {0.5, 0.5, 0.1}, {0.5, 0.5, 0.9}
    };

    /** Точка арбуза, которую видно из глаз без ростков/других блоков на пути, и до которой достаём рукой. */
    private static Vec3 findAim(Minecraft mc, Player p, Vec3 eye, BlockPos pos, double reach) {
        for (double[] s : SAMPLES) {
            Vec3 pt = new Vec3(pos.getX() + s[0], pos.getY() + s[1], pos.getZ() + s[2]);
            if (eye.distanceTo(pt) > reach) continue;
            BlockHitResult r = mc.level.clip(new ClipContext(eye, pt, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            if (r.getType() == HitResult.Type.BLOCK && r.getBlockPos().equals(pos)) return pt;
        }
        return null;
    }

    private static float yawOf(double dx, double dz) {
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
    }

    private static void lookAt(Player p, Vec3 eye, Vec3 aim) {
        double dx = aim.x - eye.x, dz = aim.z - eye.z;
        float pitch = (float) -Math.toDegrees(Math.atan2(aim.y - eye.y, Math.hypot(dx, dz)));
        turn(p, yawOf(dx, dz), Mth.clamp(pitch, -85f, 85f), true);
    }

    /** Камера плавно, как рукой; при ходьбе по полосе без дрожания, чтобы шли ровно. */
    private static void turn(Player p, float yaw, float pitch, boolean jitter) {
        float dyaw = Mth.wrapDegrees(yaw - p.getYRot()), dpitch = pitch - p.getXRot();
        var rnd = ThreadLocalRandom.current();
        float k = 0.28f;
        p.setYRot(p.getYRot() + Mth.clamp(dyaw * k, -22f, 22f) + (jitter ? (float) (rnd.nextGaussian() * 0.12) : 0f));
        p.setXRot(p.getXRot() + Mth.clamp(dpitch * k, -14f, 14f) + (jitter ? (float) (rnd.nextGaussian() * 0.08) : 0f));
    }

    /** Только вперёд, бег и прыжок. Без боковых шагов. Клавиши трогаем только если сами их держали. */
    private static void walk(Minecraft mc, boolean forward, boolean sprint, boolean jump) {
        boolean any = forward || jump;
        if (!any && !holding) return;
        var o = mc.options;
        o.keyUp.setDown(forward);
        o.keySprint.setDown(forward && sprint);
        o.keyJump.setDown(jump);
        holding = any;
    }

    private static void press(Minecraft mc, boolean down) {
        KeyMapping attack = mc.options.keyAttack;
        if (down != pressing) {
            pressing = down;
            attack.setDown(down);
        }
    }

    /** Отпускаем только то, что нажали сами: свои W и пробел игрока не трогаем. */
    private static void release(Minecraft mc) {
        if (mc.options == null) return;
        var o = mc.options;
        if (pressing) {
            pressing = false;
            o.keyAttack.setDown(false);
        }
        if (holding) {
            holding = false;
            o.keyUp.setDown(false);
            o.keySprint.setDown(false);
            o.keyJump.setDown(false);
        }
        moving = false;
    }

    private static void giveUp(long now) {
        if (cruise && legTo >= 0 && Route.on()) nextLeg();
        if (block != null) skip.put(block, now + 60_000);
        block = null;
        drop = null;
        aimWait = 0;
        stuckCount = 0;
        jumpTicks = 0;
    }

    // ---------- поиск целей ----------

    /** Кусочки арбуза рядом: подбираем, когда в полосе арбузов не осталось. */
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
