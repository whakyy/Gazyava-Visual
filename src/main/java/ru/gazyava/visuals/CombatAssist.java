package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Киллаура, аим-ассист и триггербот — для своего мира и игры с друзьями. Бьёт только с полной перезарядкой. */
public final class CombatAssist {
    private static final float[] AURA_RANGE = {3f, 4f, 5f};
    private static final float[] AIM_POWER = {0.08f, 0.16f, 0.30f};
    private static final float AIM_FOV = 60f, AIM_RANGE = 5f;

    private static final float[] HITBOX_MARGIN = {-0.1f, 0f, 0.15f, 0.3f, 0.6f};

    private CombatAssist() {}

    /** На сколько блоков с каждой стороны меняется хитбокс игроков (0, если модуль выключен). */
    public static float hitboxMargin() {
        return Module.HITBOX.enabled ? HITBOX_MARGIN[Module.HITBOX.mode] : 0f;
    }

    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null || !p.isAlive() || p.isSpectator()) return;
        if (Module.KILL_AURA.enabled) aura(mc, p);
        if (Module.AIM_ASSIST.enabled && mc.options.keyAttack.isDown()) aim(mc, p);
        if (Module.TRIGGER_BOT.enabled) trigger(mc, p);
    }

    private static boolean ready(Player p) {
        return p.getAttackStrengthScale(0f) >= 0.95f;
    }

    private static void hit(Minecraft mc, Player p, Entity e) {
        mc.gameMode.attack(p, e);
        p.swing(InteractionHand.MAIN_HAND);
    }

    private static float[] angles(Player p, Entity e) {
        Vec3 from = p.getEyePosition(), to = e.getBoundingBox().getCenter();
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI);
        return new float[]{yaw, pitch};
    }

    private static Player nearest(Minecraft mc, Player p, float range, float fov) {
        Player best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player e : mc.level.players()) {
            if (e == p || !e.isAlive() || e.isSpectator()) continue;
            double d = p.distanceTo(e);
            if (d > range || d >= bestDist || !p.hasLineOfSight(e)) continue;
            if (fov < 180f && Math.abs(Mth.wrapDegrees(angles(p, e)[0] - p.getYRot())) > fov) continue;
            best = e;
            bestDist = d;
        }
        return best;
    }

    private static void aura(Minecraft mc, Player p) {
        if (!ready(p)) return;
        Player target = nearest(mc, p, AURA_RANGE[Module.KILL_AURA.mode], 180f);
        if (target == null) return;
        float[] a = angles(p, target);
        p.setYRot(a[0]);
        p.setXRot(Mth.clamp(a[1], -90f, 90f));
        hit(mc, p, target);
    }

    private static void aim(Minecraft mc, Player p) {
        Player target = nearest(mc, p, AIM_RANGE, AIM_FOV);
        if (target == null) return;
        float[] a = angles(p, target);
        float k = AIM_POWER[Module.AIM_ASSIST.mode];
        p.setYRot(p.getYRot() + Mth.wrapDegrees(a[0] - p.getYRot()) * k);
        p.setXRot(Mth.clamp(p.getXRot() + (a[1] - p.getXRot()) * k, -90f, 90f));
    }

    private static void trigger(Minecraft mc, Player p) {
        Entity e = mc.crosshairPickEntity;
        if (e == null || !ready(p) || !e.isAlive()) return;
        if (Module.TRIGGER_BOT.mode == 0 ? !(e instanceof Player) : !(e instanceof LivingEntity)) return;
        if (p.distanceTo(e) > 3.2f) return;
        hit(mc, p, e);
    }
}
