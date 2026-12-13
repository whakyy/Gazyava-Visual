package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;

/** Ветер с порывами и поток воздуха от движения игрока. */
final class Wind {
    /** Сглаженная скорость одного игрока. */
    static final class State {
        private float vx, vy, vz;
        private long last;
    }

    /** Скорость воздуха относительно игрока в осях модели; w[3] — сила турбулентности. */
    static float[] relative(net.minecraft.world.entity.player.Player player, State s, float bodyYaw) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        float k = Math.min(1f, (now - s.last) / 120f);
        s.last = now;
        // скорость игрока в блоках в секунду, сглаженная между тиками
        s.vx += ((float) (player.getX() - player.xo) * 20 - s.vx) * k;
        s.vy += ((float) (player.getY() - player.yo) * 20 - s.vy) * k;
        s.vz += ((float) (player.getZ() - player.zo) * 20 - s.vz) * k;

        double t = now % 10_000_000L / 1000.0;
        float rain = mc.level == null ? 0 : mc.level.getRainLevel(1f);
        double gust = 0.65 + 0.35 * Math.sin(t * 0.7) * Math.sin(t * 1.9 + 1.3) + 0.2 * Math.max(0, Math.sin(t * 0.31));
        float strength = (float) (Opt.WIND.range(0f, 9f) * gust * (1 + rain * 0.9));
        double direction = Math.sin(t * 0.07) * 1.2;
        double ax = Math.cos(direction) * strength - s.vx, az = Math.sin(direction) * strength - s.vz;

        double yaw = Math.toRadians(bodyYaw);
        double forward = ax * -Math.sin(yaw) + az * Math.cos(yaw);
        double right = ax * -Math.cos(yaw) + az * -Math.sin(yaw);
        return new float[] {
            clamp((float) -right), clamp(s.vy), clamp((float) -forward), strength * 0.28f + Math.min(2.5f, (float) Math.hypot(s.vx, s.vz) * 0.22f)
        };
    }

    // vy со знаком плюс: ось модели смотрит вниз, поэтому при падении поток уносит ткань вверх
    private static float clamp(float v) {
        return Math.max(-14f, Math.min(14f, v));
    }
}
