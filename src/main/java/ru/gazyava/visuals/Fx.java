package ru.gazyava.visuals;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Свои 3D-эффекты без частиц: точки мира переводятся в экран и соединяются сглаженными линиями. */
public final class Fx {
    private record Timed(Vec3 pos, long time) {}

    private static final ArrayDeque<Timed> jumps = new ArrayDeque<>();
    private static final ArrayDeque<Timed> hits = new ArrayDeque<>();
    private static final ArrayDeque<Timed> trail = new ArrayDeque<>();
    private record Pending(LivingEntity entity, float hp, long time) {}
    private record Number(Vec3 pos, String text, long time, float damage) {}
    private static final ArrayList<Pending> pending = new ArrayList<>();
    private static final ArrayList<Number> numbers = new ArrayList<>();
    private record Burst(Vec3 pos, long time, int kind) {}
    private static final ArrayList<Burst> bursts = new ArrayList<>();
    private static final java.util.HashSet<Integer> popped = new java.util.HashSet<>();
    private static final Matrix4f matrix = new Matrix4f();
    private static GuiGraphicsExtractor g;
    private static Vec3 cam;
    private static int sw, sh, scale;
    static long lastHit;
    private static double phase;
    private static long lastFrame;
    private static float centerDepth;
    private static boolean mcFirstPerson;
    private static Vec3 origin;
    private static double sizeK = 1, shiftY;
    private static float widthK = 1;

    /** Размер, высота и цвет текущего эффекта. pivot == null — размер меняет только толщину. */
    private static void style(Module m, Vec3 pivot) {
        float k = 0.5f + m.size;
        origin = pivot;
        sizeK = pivot == null ? 1 : k;
        widthK = pivot == null ? k : 1;
        shiftY = (m.height - 0.5) * 1.0;
        Config.override = m.color;
    }

    private static void noStyle() {
        origin = null;
        sizeK = 1;
        widthK = 1;
        shiftY = 0;
        Config.override = -1;
    }

    static void jump(Vec3 pos) { jumps.add(new Timed(pos, System.currentTimeMillis())); }

    static void hit(Vec3 pos) {
        lastHit = System.currentTimeMillis();
        hits.add(new Timed(pos, lastHit));
    }

    /** Запоминает здоровье цели; через пару тиков разница станет цифрой урона. */
    static void damage(LivingEntity e) {
        if (pending.size() < 16) pending.add(new Pending(e, e.getHealth(), System.currentTimeMillis()));
    }

    static void clear() {
        pending.clear();
        numbers.clear();
        bursts.clear();
        popped.clear();
        jumps.clear();
        hits.clear();
        trail.clear();
        Spawners.clear();
    }

    static void render(GuiGraphicsExtractor graphics, Minecraft mc, float partial) {
        boolean body = !mc.options.getCameraType().isFirstPerson()
            && (Module.HALO.enabled || Module.AURA.enabled || Module.WINGS.enabled);
        if (!body && !Module.TRAIL.enabled && !Module.TARGET_RING.enabled && !Module.ESP.enabled && !Module.SPAWNER_ESP.enabled && !Module.TEAM.on(0)
            && !Module.BLOCK_GLOW.enabled && !Module.AMBIENT.enabled && !Module.ARROW_TRAIL.enabled && More.emotes.isEmpty()
            && !Module.NAMETAGS.enabled && !Module.TOTEM_POP.enabled && !Module.MARKS.enabled
            && jumps.isEmpty() && hits.isEmpty() && pending.isEmpty() && numbers.isEmpty() && bursts.isEmpty()) {
            trail.clear();
            return;
        }
        g = graphics;
        Camera camera = Compat.camera(mc);
        cam = camera.position();
        mcFirstPerson = mc.options.getCameraType().isFirstPerson();
        Compat.viewProjection(mc, camera, matrix);
        scale = Math.max(1, (int) mc.getWindow().getGuiScale());
        sw = g.guiWidth() * scale;
        sh = g.guiHeight() * scale;
        long now = System.currentTimeMillis();
        jumps.removeIf(t -> now - t.time > 800);
        hits.removeIf(t -> now - t.time > 600);
        trail.removeIf(t -> now - t.time > 900);
        numbers.removeIf(n -> now - n.time > 1000);
        bursts.removeIf(b -> now - b.time > 900);
        pending.removeIf(pe -> {
            if (now - pe.time < 150) return false;
            float lost = pe.hp - pe.entity.getHealth();
            String victim = pe.entity.getName().getString();
            if (lost > 0.05f) More.lastHit(victim, lost);
            if (!pe.entity.isAlive() || pe.entity.getHealth() <= 0f) More.kills++;
            if (lost > 0.05f) Extras.log("−" + String.format(java.util.Locale.ROOT, "%.1f", lost) + "  " + victim, 0xFFC947);
            if (!pe.entity.isAlive() || pe.entity.getHealth() <= 0f) {
                if (Module.KILL_FX.enabled) {
                    bursts.add(new Burst(pe.entity.position().add(0, pe.entity.getBbHeight() * 0.5, 0), now, 0));
                    mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.3f));
                }
                Extras.log("☠ " + victim, 0xFF5566);
            }
            if (lost > 0.05f && Module.DAMAGE_NUMBERS.enabled) {
                String text = lost == Math.rint(lost) ? String.valueOf((int) lost) : String.format(java.util.Locale.ROOT, "%.1f", lost);
                Vec3 at = pe.entity.position().add((Math.random() - 0.5) * 0.5, pe.entity.getBbHeight() + 0.2, (Math.random() - 0.5) * 0.5);
                numbers.add(new Number(at, text, now, lost));
            }
            return true;
        });

        g.pose().pushMatrix();
        g.pose().scale(1f / scale, 1f / scale);
        // накапливаем фазу, чтобы смена скорости не дёргала эффекты
        phase += Math.min(100, now - lastFrame) / 700.0 * Opt.SPEED.range(0.3f, 2f);
        lastFrame = now;
        double spin = phase;
        Vec3 p = mc.player.getPosition(partial);
        double top = mc.player.getBbHeight();

        Vector4f center = new Vector4f((float) (p.x - cam.x), (float) (p.y + top / 2 - cam.y),
            (float) (p.z - cam.z), 1f).mul(matrix);
        centerDepth = center.w;

        for (Timed t : jumps) {
            style(Module.JUMP_CIRCLE, t.pos);
            drawJump(t, (now - t.time) / 800f);
        }
        for (Timed t : hits) {
            style(Module.HIT_PARTICLES, t.pos);
            drawHit(t, (now - t.time) / 600f);
        }
        if (Module.TARGET_RING.enabled && mc.crosshairPickEntity instanceof LivingEntity target)
        {
            Vec3 feet = target.getPosition(partial);
            style(Module.TARGET_RING, feet);
            drawTarget(target, feet, now);
        }

        if (Module.TOTEM_POP.enabled) detectPops(mc);
        for (Burst b : bursts) drawBurst(b, (now - b.time) / 900f);
        if (Module.MARKS.enabled && !Social.marks.isEmpty()) drawMarks(mc);
        if (Module.NAMETAGS.enabled) drawNametags(mc, partial);
        if (Module.ESP.enabled) drawEsp(mc, partial);
        if (Module.SPAWNER_ESP.enabled) drawSpawners(mc);
        if (Module.TEAM.on(0)) drawTeam(mc, partial);
        drawMore(mc, partial, now, p, top);
        if (!numbers.isEmpty()) drawNumbers(mc, now);

        if (Module.TRAIL.enabled) {
            Timed last = trail.peekLast();
            if (last == null || last.pos.distanceToSqr(p) > 0.01) trail.add(new Timed(p, now));
        } else trail.clear();

        if (!mc.options.getCameraType().isFirstPerson() && !mc.player.isInvisible()) {
            if (Module.TRAIL.enabled) {
                style(Module.TRAIL, null);
                drawTrail(now);
            }
            if (Module.HALO.enabled) {
                Vec3 halo = p.add(0, top + (Module.HAT3D.enabled ? 0.8 : 0.32)
                    + Math.sin(now / 400.0) * 0.03, 0);
                style(Module.HALO, halo);
                drawHalo(halo, spin);
            }
            if (Module.AURA.enabled) {
                style(Module.AURA, p);
                drawAura(p, spin);
            }
        }
        noStyle();
        g.pose().popMatrix();
    }

    private static void drawHalo(Vec3 c, double spin) {
        int main = Config.accent(255), glow = Config.accent(60);
        switch (Module.HALO.mode) {
            case 0 -> {
                ring(c, 0.34, 56, 0, glow, 7);
                ring(c, 0.34, 56, 0, main, 2.5f);
            }
            case 1 -> {
                ring(c, 0.38, 56, 0, main, 2);
                ring(c.add(0, 0.07, 0), 0.25, 48, 0, main, 2);
            }
            case 2 -> {
                ring(c, 0.3, 48, spin, main, 2);
                Vec3 prev = at(c, 0.3, spin, 0.05);
                for (int i = 1; i <= 16; i++) {
                    Vec3 next = at(c, 0.3, spin + i * Math.PI / 8, i % 2 == 0 ? 0.05 : 0.24);
                    line(prev, next, main, 2);
                    prev = next;
                }
            }
            default -> {
                ring(c, 0.4, 48, 0, glow, 2);
                for (int i = 0; i < 6; i++) star(at(c, 0.4, spin + i * Math.PI / 3, 0), 5, main);
            }
        }
    }

    private static void drawJump(Timed t, float k) {
        double r = 0.2 + 1.3 * (1 - Math.pow(1 - k, 3));
        int c = Config.accent((int) (255 * (1 - k))), glow = Config.accent((int) (70 * (1 - k)));
        Vec3 pos = t.pos.add(0, 0.05, 0);
        switch (Module.JUMP_CIRCLE.mode) {
            case 0 -> {
                ring(pos, r, 72, 0, glow, 9);
                ring(pos, r, 72, 0, c, 2.5f);
            }
            case 1 -> {
                for (int i = 0; i < 3; i++) ring(pos, r * (1 - i * 0.22), 64, 0, c, 2);
            }
            case 2 -> {
                Vec3 prev = at(pos, r, k * 2, 0);
                for (int i = 1; i <= 10; i++) {
                    Vec3 next = at(pos, i % 2 == 0 ? r : r * 0.45, k * 2 + i * Math.PI / 5, 0);
                    line(prev, next, c, 2.5f);
                    prev = next;
                }
            }
            case 3 -> {
                ring(pos, r, 6, k * 2, c, 3);
                ring(pos, r * 0.65, 6, -k * 2, c, 2);
            }
            default -> { // волна: три кольца расходятся одно за другим
                for (int i = 0; i < 3; i++) {
                    double rr = r * (1 - i * 0.28);
                    if (rr > 0.15) ring(pos, rr, 72, 0, Config.accent((int) ((255 - i * 70) * (1 - k))), 2.5f);
                }
            }
        }
        for (int i = 0; i < 8; i++) star(at(pos, r * 0.95, i * Math.PI / 4 + k * 1.5, k * 0.45), 3, c); // искры
    }

    private static void drawAura(Vec3 p, double spin) {
        switch (Module.AURA.mode) {
            case 0 -> {
                for (int s = 0; s < 2; s++) {
                    Vec3 prev = null;
                    for (int i = 0; i <= 50; i++) {
                        Vec3 next = at(p, 0.7, spin * 2 + s * Math.PI + i * 0.2, i * 0.036);
                        if (prev != null) {
                            line(prev, next, Config.accent((255 - i * 4) / 5), 6);
                            line(prev, next, Config.accent(255 - i * 4), 2);
                        }
                        prev = next;
                    }
                }
            }
            case 1 -> {
                for (int i = 0; i < 3; i++)
                    ring(p.add(0, 0.9 + Math.sin(spin * 1.5 + i * 2.1) * 0.8, 0), 0.65, 48, 0, Config.accent(200), 2);
            }
            case 3 -> {
                for (int i = 0; i < 3; i++)
                    ghost(at(p, 0.95, spin * 1.2 + i * 2.09, 0.5 + Math.sin(spin * 2 + i) * 0.25), 1.0, Config.accent(220));
            }
            default -> {
                for (int i = 0; i < 14; i++)
                    star(at(p, 0.6 + (i % 3) * 0.15, spin + i * 2.4, (i * 0.29 + spin * 0.15) % 2.0), 4, Config.accent(230));
            }
        }
    }

    private static void drawTrail(long now) {
        Timed prev = null;
        int idx = 0;
        for (Timed t : trail) {
            idx++;
            if (prev != null) {
                int a = (int) Math.max(0, 255 * (1 - (now - t.time) / 900f));
                int c = Config.accent(a);
                switch (Module.TRAIL.mode) {
                    case 0 -> {
                        line(prev.pos.add(0, 0.5, 0), t.pos.add(0, 0.5, 0), Config.accent(a / 4), 12);
                        line(prev.pos.add(0, 0.5, 0), t.pos.add(0, 0.5, 0), c, 3);
                    }
                    case 1 -> {
                        line(prev.pos.add(0, 0.15, 0), t.pos.add(0, 0.15, 0), c, 2.5f);
                        line(prev.pos.add(0, 1.3, 0), t.pos.add(0, 1.3, 0), c, 2.5f);
                    }
                    case 2 -> star(t.pos.add(0, 0.2 + (t.time % 7) * 0.1, 0), 4, c);
                    case 3 -> {
                        if (idx % 7 == 0) ghost(t.pos.add(0, 0.2 + (now - t.time) / 900f * 0.7, 0), 0.9, c);
                    }
                    default -> {
                        int rc = (a << 24) | (Config.hsb((t.time % 3000) / 3000f) & 0xFFFFFF);
                        line(prev.pos.add(0, 0.5, 0), t.pos.add(0, 0.5, 0), (a / 4 << 24) | (rc & 0xFFFFFF), 12);
                        line(prev.pos.add(0, 0.5, 0), t.pos.add(0, 0.5, 0), rc, 3);
                    }
                }
            }
            prev = t;
        }
    }

    private static void drawHit(Timed t, float k) {
        if (!Module.HIT_PARTICLES.enabled) return;
        int c = Config.accent((int) (255 * (1 - k)));
        int mode = Module.HIT_PARTICLES.mode;
        if (mode == 2) {
            ring(t.pos, 0.2 + k, 48, 0, c, 3);
            return;
        }
        if (mode == 4) {
            int a = (int) (255 * Math.max(0f, 1 - k * 1.6f));
            if (a < 8) return;
            java.util.Random r = new java.util.Random(t.time);
            int steps = 9;
            Vec3 prev = t.pos.add(0, 3.5, 0);
            for (int i = 1; i <= steps; i++) {
                double f = 1 - i / (double) steps;
                Vec3 next = i == steps ? t.pos
                    : new Vec3(t.pos.x + (r.nextDouble() - 0.5) * 0.9 * (f + 0.2), t.pos.y + 3.5 * f, t.pos.z + (r.nextDouble() - 0.5) * 0.9 * (f + 0.2));
                line(prev, next, Config.accent(a / 2), 7);
                line(prev, next, (a << 24) | 0xFFFFFF, 2.5f);
                prev = next;
            }
            ring(t.pos, 0.15 + k * 0.8, 24, 0, Config.accent(a), 2.5f);
            return;
        }
        for (int i = 0; i < 14; i++) {
            double a = i * 2.4 + t.time % 100, lift = Math.sin(i * 1.7);
            Vec3 dir = new Vec3(Math.cos(a), lift, Math.sin(a));
            Vec3 now = t.pos.add(dir.scale(0.2 + k)).add(0, -k * k * 0.6, 0);
            if (mode == 0) line(now, now.add(dir.scale(0.2 * (1 - k))), c, 2.5f);
            else if (mode == 1) star(now, 6, c);
            else heart(now, c);
        }
    }

    /** Контур тиммейтов (своя команда и друзья). Сквозь стены не показываем. */
    private static void drawTeam(Minecraft mc, float partial) {
        style(Module.TEAM, null);
        boolean custom = Module.TEAM.color != -1;
        double maxDist = Module.LITE_FX.enabled ? 32 : 64;
        int shown = 0;
        for (var e : mc.level.players()) {
            if (!Social.isTeammate(e) || e.isInvisible() || !e.isAlive() || e.distanceTo(mc.player) > maxDist
                || !mc.player.hasLineOfSight(e)) continue;
            if (++shown > 16) break;
            Vec3 pos = e.getPosition(partial);
            double dist = pos.distanceTo(mc.player.position());
            int alpha = (int) (240 * Math.max(0.35, 1 - dist / maxDist));
            int color = custom ? Config.accent(alpha) : (alpha << 24) | 0x55FF77;
            var box = e.getBoundingBox().move(pos.subtract(e.position()));
            double[] xs = {box.minX, box.maxX}, ys = {box.minY, box.maxY}, zs = {box.minZ, box.maxZ};
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 2; j++) {
                    line(new Vec3(xs[0], ys[i], zs[j]), new Vec3(xs[1], ys[i], zs[j]), color, 2.5f);
                    line(new Vec3(xs[j], ys[i], zs[0]), new Vec3(xs[j], ys[i], zs[1]), color, 2.5f);
                    line(new Vec3(xs[i], ys[0], zs[j]), new Vec3(xs[i], ys[1], zs[j]), color, 2.5f);
                }
            }
        }
        noStyle();
    }

    /** Тип цели для стрелок: 0 не показываем, 1 игрок, 2 животное, 3 моб, 4 житель, 5 предмет. */
    private static int espKind(Entity e) {
        if (e instanceof net.minecraft.world.entity.player.Player) return Module.ESP.flagOn[0] ? 1 : 0;
        if (e instanceof net.minecraft.world.entity.item.ItemEntity) return Module.ESP.flagOn[4] ? 5 : 0;
        if (!(e instanceof LivingEntity)) return 0;
        String path = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        if (path.equals("armor_stand")) return 0;
        if (path.equals("villager") || path.equals("wandering_trader")) return Module.ESP.flagOn[3] ? 4 : 0;
        String category = e.getType().getCategory().name();
        if (category.equals("MONSTER")) return Module.ESP.flagOn[2] ? 3 : 0;
        if (category.equals("MISC")) return 0;
        return Module.ESP.flagOn[1] ? 2 : 0;
    }

    private static final int[] ESP_COLORS = {0, 0xFF2A2A, 0x4FC3FF, 0xFF9F2A, 0xC77DFF, 0xFFE14A};

    /** Контуры и стрелки к целям. Игроков показываем только на виду (друзей и сквозь стены), остальных и сквозь стены. */
    private static void drawEsp(Minecraft mc, float partial) {
        style(Module.ESP, null);
        int mode = Module.ESP.mode;
        int shown = 0, items = 0;
        double maxDist = Opt.ARROW_RANGE.range(16f, 160f);
        if (Module.LITE_FX.enabled) maxDist = Math.min(maxDist, 24);
        for (Entity e : mc.level.getEntitiesOfClass(Entity.class, mc.player.getBoundingBox().inflate(maxDist * 1.6))) {
            if (e == mc.player || e.isInvisible() || !e.isAlive()) continue;
            int kind = espKind(e);
            if (kind == 0) continue;
            boolean friend = kind == 1 && Social.isFriend(e.getName().getString());
            boolean seen = mc.player.hasLineOfSight(e);
            // игроков: друзей видно стрелкой и сквозь стены, чужих только на виду
            if (kind == 1 && !seen && !(friend && mode != 0)) continue;
            if (kind == 5 && ++items > 8) continue;
            if (++shown > 32) break;
            Vec3 pos = e.getPosition(partial);
            double dist = pos.distanceTo(mc.player.position());
            double limit = friend ? maxDist * 1.6 : kind == 5 ? Math.min(maxDist, 24) : maxDist;
            if (dist > limit) continue;
            int alpha = (int) (235 * Math.max(friend ? 0.55 : 0.25, 1 - dist / limit));
            int rgb = friend ? 0x55FF77 : ESP_COLORS[kind];
            boolean hurt = e instanceof LivingEntity living && living.hurtTime > 0;
            int color = hurt ? (alpha << 24) | 0xFFFFFF
                : friend ? (Math.max(alpha, 200) << 24) | 0x55FF77
                : kind == 1 ? Config.accent(alpha) : (alpha << 24) | rgb;
            if (mode != 1 && seen && kind != 5) {
                var box = e.getBoundingBox().move(pos.subtract(e.position()));
                double[] xs = {box.minX, box.maxX}, ys = {box.minY, box.maxY}, zs = {box.minZ, box.maxZ};
                for (int i = 0; i < 2; i++) {
                    for (int j = 0; j < 2; j++) {
                        line(new Vec3(xs[0], ys[i], zs[j]), new Vec3(xs[1], ys[i], zs[j]), color, friend ? 3.4f : 2f);
                        line(new Vec3(xs[j], ys[i], zs[0]), new Vec3(xs[j], ys[i], zs[1]), color, friend ? 3.4f : 2f);
                        line(new Vec3(xs[i], ys[0], zs[j]), new Vec3(xs[i], ys[1], zs[j]), color, friend ? 3.4f : 2f);
                    }
                }
            }
            int arrowColor = (Math.max(alpha, 190) << 24) | rgb;
            if (mode != 0) arrow(mc, pos.add(0, e.getBbHeight() / 2, 0), arrowColor, friend, dist,
                friend ? e.getName().getString() : null);
        }
        noStyle();
    }

    /** Спавнеры: контур блока сквозь стены, расстояние и стрелки к ближайшим. */
    private static void drawSpawners(Minecraft mc) {
        Spawners.scan(mc);
        boolean boxes = Module.SPAWNER_ESP.flagOn[0], arrows = Module.SPAWNER_ESP.flagOn[1];
        int n = 0;
        for (Spawners.Hit h : Spawners.found) {
            if (++n > (Module.LITE_FX.enabled ? 8 : 24)) break;
            int rgb = h.trial() ? 0xFF9F2A : 0xB070FF;
            int alpha = (int) ((h.live() ? 235 : 150) * Math.max(0.35, 1 - h.dist() / Spawners.radius()));
            int color = (alpha << 24) | rgb;
            var c = h.pos();
            if (boxes) {
                double[] xs = {c.getX(), c.getX() + 1}, ys = {c.getY(), c.getY() + 1}, zs = {c.getZ(), c.getZ() + 1};
                for (int i = 0; i < 2; i++) {
                    for (int j = 0; j < 2; j++) {
                        line(new Vec3(xs[0], ys[i], zs[j]), new Vec3(xs[1], ys[i], zs[j]), color, 2.4f);
                        line(new Vec3(xs[j], ys[i], zs[0]), new Vec3(xs[j], ys[i], zs[1]), color, 2.4f);
                        line(new Vec3(xs[i], ys[0], zs[j]), new Vec3(xs[i], ys[1], zs[j]), color, 2.4f);
                    }
                }
                float[] p = project(Spawners.center(c).add(0, 0.9, 0));
                if (p != null) {
                    var text = net.minecraft.network.chat.Component.literal((h.trial() ? "испыт. " : "спавнер ") + Math.round(h.dist()) + "м" + (h.live() ? "" : " ~"));
                    g.pose().pushMatrix();
                    g.pose().translate(p[0], p[1]);
                    g.pose().scale(scale * 0.8f, scale * 0.8f);
                    g.text(mc.font, text, -mc.font.width(text) / 2, -4, (Math.max(alpha, 140) << 24) | rgb, true);
                    g.pose().popMatrix();
                }
            }
            if (arrows && n <= 6) arrow(mc, Spawners.center(c), (Math.max(alpha, 190) << 24) | rgb, false, h.dist(), null);
        }
    }

    /** Стрелка вокруг прицела в сторону цели. Друзья: зелёные, крупнее, дальше от центра, с пульсом и именем. */
    private static void arrow(Minecraft mc, Vec3 target, int color, boolean friend, double dist, String name) {
        Vector4f q = new Vector4f((float) (target.x - cam.x), (float) (target.y - cam.y), (float) (target.z - cam.z), 1f).mul(matrix);
        float dx = q.x, dy = -q.y;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4f) { dx = 0; dy = 1; len = 1; } // строго сзади: показываем вниз
        dx /= len;
        dy /= len;
        float pulse = friend ? 1f + 0.18f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 1f;
        float size = (friend ? 11f : 7f) * scale * pulse * Opt.ARROW_SIZE.range(0.5f, 1.5f) * (float) Math.max(0.75, Math.min(1.25, 14 / Math.max(6, dist)));
        float r = (friend ? 46f : 36f) * scale * Opt.ARROW_RADIUS.range(0.5f, 1.5f);
        float cx = sw / 2f, cy = sh / 2f;
        float tx = cx + dx * (r + size), ty = cy + dy * (r + size);
        float bx = cx + dx * r, by = cy + dy * r;
        float px = -dy * size * 0.62f, py = dx * size * 0.62f;
        float w = (friend ? 2.6f : 2f) * scale / 3f * widthK;
        segment(g, tx, ty, bx + px, by + py, color, w);
        segment(g, tx, ty, bx - px, by - py, color, w);
        segment(g, bx + px, by + py, bx - px, by - py, color, w);
        // середина стрелки, чтобы читалась как заливка
        segment(g, tx, ty, bx, by, (color & 0xFFFFFF) | (((color >>> 24) / 2) << 24), w * 1.4f);
        if (name != null) {
            var text = net.minecraft.network.chat.Component.literal("★ " + name + " " + Math.round(dist) + "м");
            float lx = cx + dx * (r + size * 2.4f), ly = cy + dy * (r + size * 2.4f);
            g.pose().pushMatrix();
            g.pose().translate(lx, ly);
            g.pose().scale(scale * 0.8f, scale * 0.8f);
            g.text(mc.font, text, -mc.font.width(text) / 2, -4, 0xFF55FF77, true);
            g.pose().popMatrix();
        }
    }

    /** Цифры урона всплывают над целью и тают. */
    private static void drawNumbers(Minecraft mc, long now) {
        for (Number n : numbers) {
            float k = (now - n.time) / 1000f;
            float[] p = project(n.pos.add(0, k * 0.9, 0));
            if (p == null) continue;
            int alpha = Math.max(8, (int) (255 * Math.min(1f, (1 - k) * 2.2f)));
            int rgb = n.damage >= 8 ? 0xFF4A4A : n.damage >= 4 ? 0xFFC947 : 0xFFFFFF;
            float s = scale * Math.max(0.9f, Math.min(2.4f, 7f / p[2]));
            var text = net.minecraft.network.chat.Component.literal(n.text);
            g.pose().pushMatrix();
            g.pose().translate(p[0], p[1]);
            g.pose().scale(s, s);
            g.text(mc.font, text, -mc.font.width(text) / 2, -4, (alpha << 24) | rgb, true);
            g.pose().popMatrix();
        }
    }

    /** Тотем срабатывает: регенерация II и поглощение появляются сразу, по ним и узнаём. */
    private static void detectPops(Minecraft mc) {
        for (var pl : mc.level.players()) {
            var regen = pl.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
            boolean has = regen != null && regen.getAmplifier() >= 1 && regen.getDuration() > 700
                && pl.getEffect(net.minecraft.world.effect.MobEffects.ABSORPTION) != null;
            if (has && popped.add(pl.getId())) {
                bursts.add(new Burst(pl.position().add(0, pl.getBbHeight() * 0.6, 0), System.currentTimeMillis(), 1));
                if (pl == mc.player) Extras.selfPop();
            } else if (!has) popped.remove(pl.getId());
        }
    }

    private static void drawBurst(Burst b, float k) {
        int a = (int) (255 * Math.max(0f, 1 - k));
        if (a < 8) return;
        if (b.kind == 1) {
            style(Module.TOTEM_POP, null);
            int gold = (a << 24) | 0xFFD84A;
            ring(b.pos, 0.3 + k * 1.6, 32, 0, gold, 3);
            for (int i = 0; i < 10; i++)
                star(at(b.pos, 0.4 + k * 1.8, i * Math.PI * 2 / 10 + k * 2, 0.2 + k * 1.2 + Math.sin(i) * 0.2), 1.6f, gold);
            noStyle();
            return;
        }
        style(Module.KILL_FX, b.pos);
        int mode = Module.KILL_FX.mode;
        if (mode == 0) {
            java.util.Random r = new java.util.Random(b.time);
            Vec3 ground = b.pos.add(0, -0.8, 0), prev = ground.add(0, 4.5, 0);
            for (int i = 1; i <= 10; i++) {
                double f = 1 - i / 10.0;
                Vec3 next = i == 10 ? ground : new Vec3(ground.x + (r.nextDouble() - 0.5) * 1.1 * (f + 0.2), ground.y + 4.5 * f, ground.z + (r.nextDouble() - 0.5) * 1.1 * (f + 0.2));
                line(prev, next, Config.accent(a / 2), 8);
                line(prev, next, (a << 24) | 0xFFFFFF, 3f);
                prev = next;
            }
            ring(ground, 0.2 + k * 1.4, 28, 0, Config.accent(a), 3);
        } else if (mode == 1) {
            for (int i = 0; i < 14; i++) {
                double ang = i * Math.PI * 2 / 14 + i * 0.7;
                star(at(b.pos, 0.3 + k * (1.2 + (i % 3) * 0.5), ang, k * (0.6 + (i % 4) * 0.4) - k * k * 0.5), 1.8f, Config.accent(a));
            }
        } else {
            for (int i = 0; i < 3; i++) {
                float kk = k - i * 0.15f;
                if (kk > 0) ring(b.pos, 0.2 + kk * 2.2, 36, i, Config.accent((int) (a * 0.9)), 3);
            }
        }
        noStyle();
    }

    /** Метки по координатам: луч, предмет, название и расстояние. */
    private static void drawMarks(Minecraft mc) {
        String dim = mc.level.dimension().toString();
        noStyle();
        for (Social.Mark m : Social.marks) {
            if (!m.dim().equals(dim)) continue;
            Vec3 pos = new Vec3(m.x(), m.y(), m.z());
            line(pos, pos.add(0, 3, 0), Config.accent(190), 3);
            ring(pos, 0.4, 16, 0, Config.accent(150), 2);
            float[] q = project(pos.add(0, 3.5, 0));
            if (q == null) continue;
            float s = scale * Math.max(0.9f, Math.min(1.8f, 12f / q[2]));
            var name = net.minecraft.network.chat.Component.literal(m.name());
            var far = net.minecraft.network.chat.Component.literal(Math.round(pos.distanceTo(mc.player.position())) + " м");
            int w = Math.max(mc.font.width(name), mc.font.width(far)) + 8;
            g.pose().pushMatrix();
            g.pose().translate(q[0], q[1]);
            g.pose().scale(s, s);
            g.item(Social.stack(m.item()), -8, -40);
            g.fill(-w / 2, -22, w / 2, 0, 0x99101018);
            g.text(mc.font, name, -mc.font.width(name) / 2, -20, 0xFFFFFFFF, true);
            g.text(mc.font, far, -mc.font.width(far) / 2, -10, Config.accent(255), false);
            g.pose().popMatrix();
        }
    }

    /** Имя, здоровье и броня над игроками. */
    private static void drawNametags(Minecraft mc, float partial) {
        int shown = 0;
        for (var pl : mc.level.players()) {
            if (pl == mc.player || pl.isInvisible() || !pl.isAlive()) continue;
            Vec3 pos = pl.getPosition(partial);
            double dist = pos.distanceTo(mc.player.position());
            if (dist > 48 || ++shown > 16) continue;
            float[] q = project(pos.add(0, pl.getBbHeight() + 0.95, 0));
            if (q == null) continue;
            float s = scale * Math.max(0.8f, Math.min(1.6f, 9f / q[2]));
            float hp = Math.max(0f, Math.min(1f, pl.getHealth() / Math.max(1f, pl.getMaxHealth())));
            boolean friend = Social.isFriend(pl.getName().getString());
            var name = net.minecraft.network.chat.Component.literal((friend ? "★ " : "") + pl.getName().getString());
            var info = net.minecraft.network.chat.Component.literal(String.format(java.util.Locale.ROOT, "%.1f HP   %d AP", pl.getHealth(), pl.getArmorValue()));
            int w = Math.max(mc.font.width(name), mc.font.width(info)) + 10;
            g.pose().pushMatrix();
            g.pose().translate(q[0], q[1]);
            g.pose().scale(s, s);
            g.fill(-w / 2, -22, w / 2, 0, 0x99101018);
            g.fill(-w / 2, -2, -w / 2 + Math.round((w) * hp), 0, Config.accent(255));
            g.text(mc.font, name, -mc.font.width(name) / 2, -20, friend ? 0xFF55FF77 : 0xFFFFFFFF, true);
            g.text(mc.font, info, -mc.font.width(info) / 2, -10, 0xFFCCCCDD, false);
            g.pose().popMatrix();
        }
    }

    private static void drawTarget(Entity e, Vec3 p, long now) {
        double r = e.getBbWidth() * 0.9, h = e.getBbHeight();
        double wave = (Math.sin(now / 350.0) + 1) / 2;
        int main = Config.accent(230);
        switch (Module.TARGET_RING.mode) {
            case 0 -> {
                ring(p.add(0, h * wave, 0), r, 56, 0, Config.accent(40), 9);
                for (int i = 0; i < 5; i++)
                    ring(p.add(0, h * wave - i * 0.045 * Math.cos(now / 350.0), 0), r, 56, 0, Config.accent(230 - i * 48), 2.5f);
            }
            case 1 -> {
                ring(p.add(0, h * wave, 0), r, 56, 0, main, 2.5f);
                ring(p.add(0, h * (1 - wave), 0), r, 56, 0, main, 2.5f);
            }
            case 3 -> { // три призрака по орбите с хвостами
                ring(p, r * 1.3, 48, 0, Config.accent(70), 2);
                for (int i = 0; i < 3; i++) {
                    double a0 = now / 700.0 + i * 2.09, y = h * 0.45 + Math.sin(now / 400.0 + i) * 0.2;
                    for (int k = 1; k <= 7; k++)
                        line(at(p, r * 1.3, a0 - (k - 1) * 0.1, y), at(p, r * 1.3, a0 - k * 0.1, y), Ui.alpha(main, 0.55f - k * 0.07f), 3f - k * 0.3f);
                    ghost(at(p, r * 1.3, a0, y - 0.15), 1.15, main, i * 1.7);
                }
            }
            case 4 -> { // хоровод из шести маленьких призраков
                ring(p, r * 1.25, 48, 0, Config.accent(90), 2);
                ring(p.add(0, 0.02, 0), r * 1.25 + 0.12, 48, 0, Config.accent(40), 5);
                for (int i = 0; i < 6; i++)
                    ghost(at(p, r * 1.25, now / 900.0 + i * Math.PI / 3, 0.1 + Math.sin(now / 350.0 + i * 1.3) * 0.08), 0.8, main, i * 0.9);
            }
            case 5 -> { // призраки поднимаются спиралью
                for (int i = 0; i < 6; i++) {
                    double f = (now / 3200.0 + i / 6.0) % 1.0;
                    int c = Ui.alpha(main, (float) Math.sin(f * Math.PI));
                    ghost(at(p, r * 1.2 + 0.15 * Math.sin(f * 6), f * Math.PI * 4 + i, f * h * 0.95), 1.0 - 0.35 * f, c, i * 1.1);
                }
                ring(p, r * 1.2, 40, 0, Config.accent(60), 2);
            }
            case 6 -> { // большой дух над головой и малые вокруг
                Vec3 head = p.add(0, h + 0.55 + Math.sin(now / 500.0) * 0.07, 0);
                ghost(head, 2.3, main, 0);
                for (int i = 0; i < 4; i++)
                    ghost(at(head.add(0, 0.1, 0), 0.75, now / 800.0 + i * Math.PI / 2, Math.sin(now / 450.0 + i) * 0.15), 0.55, Ui.alpha(main, 0.75f), i * 0.8);
                ring(p, r, 48, 0, Config.accent(80), 2);
                line(p.add(0, h, 0), head, Config.accent(60), 2f);
            }
            case 7 -> { // души: светлые огоньки с хвостами поднимаются вверх
                for (int i = 0; i < 9; i++) {
                    double f = (now / 2800.0 + i / 9.0) % 1.0;
                    double base = i * 0.7;
                    Vec3 prev = null;
                    for (int k = 0; k <= 8; k++) {
                        double ff = Math.max(0, f - k * 0.025);
                        Vec3 pos = at(p, r * (0.55 + 0.55 * ff), base + ff * 7 + now / 2200.0, ff * h * 1.15);
                        if (prev != null) line(prev, pos, Ui.alpha(main, (float) (Math.sin(f * Math.PI) * (1 - k / 9.0))), 3.2f - k * 0.3f);
                        if (k == 0) star(pos, 1.3f, Ui.alpha(0xFFFFFFFF, (float) Math.sin(f * Math.PI)));
                        prev = pos;
                    }
                }
                ring(p, r * 0.9, 40, 0, Config.accent(70), 2);
            }
            default -> {
                for (int i = 0; i < 4; i++) {
                    double a = now / 500.0 + i * Math.PI / 2;
                    for (double y : new double[] {0, h}) {
                        Vec3 corner = at(p, r, a, y);
                        line(corner, at(p, r, a + 0.4, y), Config.accent(240), 3);
                        line(corner, corner.add(0, y == 0 ? 0.3 : -0.3, 0), Config.accent(240), 3);
                    }
                }
            }
        }
    }

    private static void ghost(Vec3 base, double s, int color) { ghost(base, s, color, 0); }

    /** Призрак лицом к камере: парящее тело с волнистым подолом, свечение, мигающие глаза, рот и машущие руки. */
    private static void ghost(Vec3 base, double s, int color, double seed) {
        if (cam == null || (color >>> 24) < 6) return;
        Vec3 d = cam.subtract(base);
        double len = Math.hypot(d.x, d.z);
        if (len < 1e-3) return;
        Vec3 right = new Vec3(-d.z / len, 0, d.x / len);
        double t = System.currentTimeMillis() / 1000.0 + seed;
        base = base.add(0, Math.sin(t * 2.2) * 0.03 * s, 0);
        boolean lite = Module.LITE_FX.enabled;
        double w = 0.19, headY = 0.36;
        int soft = Ui.alpha(color, 0.2f), pale = Hud.mix(color, 0xFFFFFFFF, 0.65f);
        java.util.ArrayList<Vec3> out = new java.util.ArrayList<>();
        int waves = lite ? 4 : 8;
        for (int i = 0; i <= waves; i++) { // подол, раскачивается
            double x = -w + 2 * w * i / waves;
            out.add(base.add(right.scale(x * s)).add(0, (0.02 + 0.045 * (1 + Math.sin(i * 2.1 + t * 5)) / 2) * s * (i % 2 == 0 ? 1 : 0.2), 0));
        }
        for (int i = 0; i <= (lite ? 6 : 12); i++) { // голова-полукруг справа налево
            double a = Math.PI * i / (lite ? 6 : 12);
            out.add(base.add(right.scale(Math.cos(a) * w * s)).add(0, (headY + Math.sin(a) * w) * s, 0));
        }
        out.add(out.get(0));
        // тело: лёгкая «заливка» вертикальными полосами
        if (!lite) {
            for (double x = -w + 0.035; x < w; x += 0.045) {
                double top = headY + Math.sqrt(Math.max(0, w * w - x * x));
                line(base.add(right.scale(x * s)).add(0, 0.07 * s, 0), base.add(right.scale(x * s)).add(0, top * s, 0), Ui.alpha(color, 0.1f), 4f);
            }
        }
        for (int i = 0; i + 1 < out.size(); i++) {
            if (!lite) line(out.get(i), out.get(i + 1), soft, 6f);
            line(out.get(i), out.get(i + 1), color, 2f);
        }
        // глаза с морганием
        double open = t % 3.7 < 0.12 ? 0.012 : 0.06;
        for (int e = -1; e <= 1; e += 2) {
            Vec3 eye = base.add(right.scale(e * 0.07 * s)).add(0, (headY + 0.03) * s, 0);
            line(eye, eye.add(0, open * s, 0), pale, 4f);
        }
        // рот-«о», то открывается, то закрывается
        double mr = 0.018 + 0.014 * (1 + Math.sin(t * 2.6)) / 2;
        Vec3 mc = base.add(0, 0.27 * s, 0);
        Vec3 pm = mc.add(right.scale(mr * s));
        for (int i = 1; i <= 8; i++) {
            double a = i * Math.PI / 4;
            Vec3 nm = mc.add(right.scale(Math.cos(a) * mr * s)).add(0, Math.sin(a) * mr * 1.2 * s, 0);
            line(pm, nm, pale, 2f);
            pm = nm;
        }
        // руки машут
        for (int sd = -1; sd <= 1; sd += 2) {
            double wv = Math.sin(t * 4 + sd * 1.4);
            Vec3 sh = base.add(right.scale(sd * w * s)).add(0, 0.2 * s, 0);
            Vec3 mid = sh.add(right.scale(sd * 0.07 * s)).add(0, (0.0 + 0.03 * wv) * s, 0);
            Vec3 hand = mid.add(right.scale(sd * 0.06 * s)).add(0, (0.06 + 0.05 * wv) * s, 0);
            line(sh, mid, color, 2f);
            line(mid, hand, color, 2f);
        }
    }

    private static Vec3 at(Vec3 c, double r, double angle, double dy) {
        return new Vec3(c.x + Math.cos(angle) * r, c.y + dy, c.z + Math.sin(angle) * r);
    }

    private static void ring(Vec3 c, double r, int parts, double rot, int color, float width) {
        if (Module.LITE_FX.enabled && parts > 12) parts /= 2;
        Vec3 prev = at(c, r, rot, 0);
        for (int i = 1; i <= parts; i++) {
            Vec3 next = at(c, r, rot + i * Math.PI * 2 / parts, 0);
            line(prev, next, color, width);
            prev = next;
        }
    }

    /** Экранные пиксели точки или null, если она за камерой. */
    private static float[] project(Vec3 v) {
        if (origin != null) v = origin.add(v.subtract(origin).scale(sizeK));
        v = v.add(0, shiftY, 0);
        Vector4f q = new Vector4f((float) (v.x - cam.x), (float) (v.y - cam.y), (float) (v.z - cam.z), 1f).mul(matrix);
        if (q.w < 0.1f) return null;
        return new float[] {(q.x / q.w + 1) / 2 * sw, (1 - q.y / q.w) / 2 * sh, q.w};
    }

    private static void line(Vec3 a, Vec3 b, int color, float width) {
        float[] p = project(a), q = project(b);
        if (p == null || q == null) return;
        float w = width * scale / 3f * Opt.THICKNESS.range(0.5f, 2f) * widthK;
        int alpha = color >>> 24, rgb = color & 0xFFFFFF;
        if (!Module.LITE_FX.enabled && Opt.DEPTH.on() && !mcFirstPerson) {
            // дальняя половина эффекта тусклее и тоньше
            float far = Math.max(0f, Math.min(1f, ((p[2] + q[2]) / 2 - centerDepth) * 1.6f + 0.35f));
            alpha = (int) (alpha * (1f - 0.65f * far));
            w *= 1.15f - 0.4f * far;
        }
        if (!Module.LITE_FX.enabled && Opt.GRADIENT.on()) {
            float mix = (float) (Math.sin((a.y * 2.5 + a.x + a.z) * 1.8 - phase * 2) + 1) / 2;
            rgb = Hud.mix(rgb, Config.hsb(Opt.HUE2.value), mix);
        }
        if (!Module.LITE_FX.enabled && Opt.SHIMMER.on()) {
            float wave = (float) Math.max(0, Math.sin((a.x + a.y * 2 + a.z) * 3.5 - phase * 4));
            rgb = Hud.mix(rgb, 0xFFFFFF, wave * wave * 0.65f);
        }
        segment(g, p[0], p[1], q[0], q[1], alpha << 24 | rgb, w);
    }

    /** Линия в пикселях с мягкими краями. */
    static void segment(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int color, float width) {
        float len = (float) Math.hypot(x2 - x1, y2 - y1);
        if (len < 0.3f || len > 6000 || (color >>> 24) == 0) return;
        int w = Math.max(1, Math.round(width));
        int soft = ((color >>> 25) << 24) | (color & 0xFFFFFF);
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(y2 - y1, x2 - x1));
        g.pose().scale(len / (float) Math.ceil(len), 1f);
        int n = (int) Math.ceil(len), up = -(w / 2);
        g.fill(0, up, n, up + w, color);
        if (!Module.LITE_FX.enabled) { // мягкие края — это ещё две заливки на каждую линию
            g.fill(0, up - 1, n, up, soft);
            g.fill(0, up + w, n, up + w + 1, soft);
        }
        g.pose().popMatrix();
    }

    private static final java.util.HashMap<Integer, ArrayDeque<Timed>> arrowTrails = new java.util.HashMap<>();
    private record Mote(Vec3 pos, Vec3 vel, long born) {}
    private static final ArrayList<Mote> motes = new ArrayList<>();
    private static long lastMote;

    private static void boxLines(net.minecraft.world.phys.AABB box, int color, float width) {
        double[] xs = {box.minX, box.maxX}, ys = {box.minY, box.maxY}, zs = {box.minZ, box.maxZ};
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                line(new Vec3(xs[0], ys[i], zs[j]), new Vec3(xs[1], ys[i], zs[j]), color, width);
                line(new Vec3(xs[j], ys[i], zs[0]), new Vec3(xs[j], ys[i], zs[1]), color, width);
                line(new Vec3(xs[i], ys[0], zs[j]), new Vec3(xs[i], ys[1], zs[j]), color, width);
            }
        }
    }

    /** Подсветка блока, частицы воздуха, следы стрел и эмоции. */
    private static void drawMore(Minecraft mc, float partial, long now, Vec3 p, double top) {
        if (Module.BLOCK_GLOW.enabled && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bh
                && bh.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            var pos = bh.getBlockPos();
            var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
            if (!shape.isEmpty()) {
                style(Module.BLOCK_GLOW, null);
                var box = shape.bounds().move(pos).inflate(0.003);
                float pulse = (float) (0.5 + 0.5 * Math.sin(now / 260.0));
                boxLines(box, Config.accent((int) (110 + 145 * pulse)), 2.4f);
                boxLines(box.inflate(0.03 * pulse), Config.accent((int) (50 * pulse)), 5f);
                noStyle();
            }
        }
        if (Module.AMBIENT.enabled) {
            float dt = Math.min(0.1f, (now - lastMote) / 1000f);
            lastMote = now;
            int max = Module.LITE_FX.enabled ? 14 : 36, mode = Module.AMBIENT.mode;
            motes.removeIf(m -> now - m.born > 6000 || m.pos.distanceToSqr(p) > 144);
            while (motes.size() < max) {
                Vec3 at = p.add((Math.random() - 0.5) * 14, Math.random() * 5 - 1, (Math.random() - 0.5) * 14);
                Vec3 v = switch (mode) {
                    case 1 -> new Vec3((Math.random() - 0.5) * 0.15, -0.25 - Math.random() * 0.2, (Math.random() - 0.5) * 0.15);
                    case 2 -> new Vec3(0.3 + Math.random() * 0.3, -0.3, (Math.random() - 0.5) * 0.3);
                    default -> new Vec3((Math.random() - 0.5) * 0.3, 0.05 + Math.random() * 0.15, (Math.random() - 0.5) * 0.3);
                };
                motes.add(new Mote(at, v, now - (long) (Math.random() * 3000)));
            }
            style(Module.AMBIENT, null);
            for (int i = 0; i < motes.size(); i++) {
                Mote m = motes.get(i);
                Vec3 np = m.pos.add(m.vel.scale(dt));
                motes.set(i, new Mote(np, m.vel, m.born));
                float age = (now - m.born) / 6000f;
                int alpha = (int) (230 * Math.sin(Math.PI * Math.max(0f, Math.min(1f, age))));
                int color = mode == 1 ? (alpha << 24) | 0xB8B8C0 : mode == 2 ? (alpha << 24) | 0x7FD05A : Config.accent(alpha);
                star(np, 0.6f, color);
            }
            noStyle();
        } else motes.clear();
        if (Module.ARROW_TRAIL.enabled) {
            java.util.HashSet<Integer> seen = new java.util.HashSet<>();
            for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, mc.player.getBoundingBox().inflate(64))) {
                String kind = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
                if (!kind.contains("arrow") && !kind.contains("trident")) continue;
                seen.add(e.getId());
                var q = arrowTrails.computeIfAbsent(e.getId(), k -> new ArrayDeque<>());
                Vec3 ep = e.getPosition(partial);
                if (q.isEmpty() || q.peekLast().pos.distanceToSqr(ep) > 0.01) q.add(new Timed(ep, now));
            }
            arrowTrails.keySet().removeIf(id -> !seen.contains(id) && arrowTrails.get(id).stream().allMatch(t -> now - t.time > 700));
            for (var q : arrowTrails.values()) {
                q.removeIf(t -> now - t.time > 700);
                Timed prev = null;
                for (Timed t : q) {
                    if (prev != null) line(prev.pos, t.pos, Config.accent((int) (230 * (1 - (now - t.time) / 700f))), 2.2f);
                    prev = t;
                }
            }
        } else arrowTrails.clear();
        More.emotes.removeIf(a -> now - a[0] > 2200);
        if (!More.emotes.isEmpty() && !mcFirstPerson) {
            for (long[] a : More.emotes) {
                float age = (now - a[0]) / 2200f;
                int alpha = (int) (255 * (1 - age * age));
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3 + age * 5 * (Module.EMOTE.mode == 2 ? 2 : 1);
                    double rad = Module.EMOTE.mode == 2 ? 0.35 + age * 0.9 : 0.45;
                    Vec3 at = p.add(Math.cos(ang) * rad, top + 0.35 + age * (Module.EMOTE.mode == 2 ? 0.2 : 1.1), Math.sin(ang) * rad);
                    if (Module.EMOTE.mode == 0) heart(at, (alpha << 24) | 0xFF5577);
                    else star(at, 1.4f, Config.accent(alpha));
                }
            }
        }
    }

    private static void star(Vec3 v, float size, int color) {
        float[] p = project(v);
        if (p == null) return;
        float s = size * scale / 1.5f;
        segment(g, p[0] - s, p[1], p[0] + s, p[1], color, scale * 0.7f);
        segment(g, p[0], p[1] - s, p[0], p[1] + s, color, scale * 0.7f);
    }

    private static void heart(Vec3 v, int color) {
        float[] p = project(v);
        if (p == null) return;
        float s = 3f * scale;
        float[][] h = {{0, 1.2f}, {-1.2f, 0}, {-1.1f, -0.8f}, {-0.5f, -1}, {0, -0.4f}, {0.5f, -1}, {1.1f, -0.8f}, {1.2f, 0}, {0, 1.2f}};
        for (int i = 1; i < h.length; i++)
            segment(g, p[0] + h[i - 1][0] * s, p[1] + h[i - 1][1] * s, p[0] + h[i][0] * s, p[1] + h[i][1] * s, color, scale * 0.7f);
    }
}
