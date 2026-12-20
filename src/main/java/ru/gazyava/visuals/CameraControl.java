package ru.gazyava.visuals;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Зум, свободный обзор на 360 и кинокамера. */
public final class CameraControl {
    static KeyMapping zoomKey, lookKey, cinemaKey;
    private static final float[] ZOOMS = {3f, 5f, 8f};
    private static float zoom = 1f;
    private static long zoomTime;

    private static boolean looking, cinema;
    private static CameraType before;
    private static float yaw, pitch;
    private static long orbitTime;

    public static boolean active() { return looking || cinema; }
    public static boolean cinema() { return cinema; }

    /** Во сколько раз сузить обзор в этом кадре (плавно). */
    public static float zoomFactor() {
        boolean held = Module.ZOOM.enabled && zoomKey.isDown() && Compat.screen(Minecraft.getInstance()) == null;
        float target = held ? ZOOMS[Module.ZOOM.mode] : 1f;
        long now = System.currentTimeMillis();
        float dt = Math.min(100, now - zoomTime); // экспоненциально: без рывков при любом FPS
        zoom += (target - zoom) * (1f - (float) Math.exp(-dt / 70f));
        zoomTime = now;
        return zoom;
    }

    public static float yaw() {
        if (cinema) {
            // камера сама плавно облетает игрока
            long now = System.currentTimeMillis();
            yaw += Math.min(100, now - orbitTime) * 0.025f * Opt.SPEED.range(0.3f, 2f);
            orbitTime = now;
        }
        return yaw;
    }

    public static float pitch() { return pitch; }

    /** Движение мыши крутит камеру, а не игрока. */
    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) dy * 0.15f));
    }

    static void tick(Minecraft mc) {
        while (cinemaKey.consumeClick()) {
            if (Module.FREELOOK.enabled) cinema = !cinema;
        }
        if (mc.player == null) {
            looking = cinema = false;
            restore(mc);
            return;
        }
        if (!Module.FREELOOK.enabled) cinema = false;
        looking = Module.FREELOOK.enabled && lookKey.isDown() && Compat.screen(mc) == null;
        if (active()) {
            if (before == null) {
                before = mc.options.getCameraType();
                yaw = mc.player.getYRot();
                pitch = cinema ? 15f : mc.player.getXRot();
                orbitTime = System.currentTimeMillis();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else restore(mc);
    }

    private static void restore(Minecraft mc) {
        if (before == null) return;
        mc.options.setCameraType(before);
        before = null;
    }
}
