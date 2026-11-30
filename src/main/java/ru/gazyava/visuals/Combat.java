package ru.gazyava.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Цифры урона и эффект убийства: следим за здоровьем тех, кого ударил игрок. */
final class Combat {
    private static final class Watch {
        float health;
        long hitAt;
    }

    private record Number(Vec3 pos, float amount, long time) {}
    private record Kill(Vec3 pos, long time) {}

    private static final Map<LivingEntity, Watch> watched = new HashMap<>();
    private static final List<Number> numbers = new ArrayList<>();
    private static final List<Kill> kills = new ArrayList<>();

    static void track(LivingEntity target) {
        Watch w = watched.computeIfAbsent(target, e -> {
            Watch created = new Watch();
            created.health = e.getHealth();
            return created;
        });
        w.hitAt = System.currentTimeMillis();
    }

    static void clear() {
        watched.clear();
        numbers.clear();
        kills.clear();
    }

    static void tick() {
        long now = System.currentTimeMillis();
        for (var it = watched.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            LivingEntity e = entry.getKey();
            Watch w = entry.getValue();
            float health = Math.max(0, e.getHealth());
            if (Module.DAMAGE_NUMBERS.enabled && w.health - health > 0.05f)
                numbers.add(new Number(e.position().add((Math.random() - 0.5) * 0.7, e.getBbHeight() * 0.85,
                    (Math.random() - 0.5) * 0.7), w.health - health, now));
            w.health = health;
            if (e.isDeadOrDying()) {
                if (Module.KILL_EFFECT.enabled) {
                    kills.add(new Kill(e.position(), now));
                    Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f));
                }
                it.remove();
            } else if (e.isRemoved() || now - w.hitAt > 4000) it.remove();
        }
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, long now) {
        numbers.removeIf(n -> now - n.time > 900);
        kills.removeIf(k -> now - k.time > 1400);

        for (Kill kill : kills) {
            Fx.style(Module.KILL_EFFECT, kill.pos);
            draw(kill, (now - kill.time) / 1400f, now);
        }
        int scale = Math.max(1, (int) mc.getWindow().getGuiScale());
        Config.override = -1;
        for (Number n : numbers) {
            float k = (now - n.time) / 900f;
            float[] p = Fx.project(n.pos.add(0, k * 0.8, 0));
            if (p == null) continue;
            var label = Hud.t("-" + (Math.round(n.amount * 10) / 10f));
            // сначала «выпрыгивает», потом тает
            float size = scale * (1f + Math.max(0, 0.2f - k) * 3f);
            int alpha = (int) (255 * Math.min(1f, (1 - k) * 2));
            if (alpha < 10) continue;
            g.pose().pushMatrix();
            g.pose().translate(p[0], p[1]);
            g.pose().scale(size, size);
            g.text(mc.font, label, -mc.font.width(label) / 2, -5,
                alpha << 24 | (n.amount >= 6 ? 0xFF5A5A : 0xFFE066), true);
            g.pose().popMatrix();
        }
    }

    private static void draw(Kill kill, float k, long now) {
        Vec3 p = kill.pos.add(0, 0.05, 0);
        float out = 1 - (1 - k) * (1 - k) * (1 - k);
        int main = Config.accent((int) (255 * (1 - k))), glow = Config.accent((int) (65 * (1 - k)));
        switch (Module.KILL_EFFECT.mode) {
            case 0 -> {
                Random random = new Random(kill.time + now / 70); // молния дрожит
                for (int bolt = 0; bolt < 2 && k < 0.6f; bolt++) {
                    Vec3 prev = p;
                    for (int i = 1; i <= 12; i++) {
                        Vec3 next = p.add((random.nextDouble() - 0.5) * 0.8, i * 0.65, (random.nextDouble() - 0.5) * 0.8);
                        Fx.line(prev, next, glow, 16);
                        Fx.line(prev, next, main, 3.5f);
                        prev = next;
                    }
                }
                Fx.ring(p, out * 2, 56, 0, glow, 12);
                Fx.ring(p, out * 2, 56, 0, main, 3);
            }
            case 1 -> {
                for (int i = 0; i < 3; i++) {
                    double r = out * (3 - i * 0.7);
                    Fx.ring(p.add(0, i * 0.35, 0), r, 64, 0, glow, 11);
                    Fx.ring(p.add(0, i * 0.35, 0), r, 64, 0, main, 3);
                }
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI / 8;
                    Fx.line(Fx.at(p, out * 1.2, a, 1), Fx.at(p, out * 2.2, a, 1 + Math.sin(i * 2.3) * 0.8), main, 2.5f);
                }
            }
            default -> {
                for (int s = 0; s < 3; s++) {
                    Vec3 prev = null;
                    for (int i = 0; i < 24; i++) {
                        double a = s * Math.PI * 2 / 3 + k * 9 + i * 0.22;
                        Vec3 next = Fx.at(p, 0.9 * (1 - k * 0.6), a, out * 3.5 - i * 0.09);
                        if (prev != null && next.y >= p.y) Fx.line(prev, next, Config.accent((int) ((1 - k) * (255 - i * 9))), 3);
                        prev = next;
                    }
                    Fx.star(Fx.at(p, 0.9 * (1 - k * 0.6), s * Math.PI * 2 / 3 + k * 9, out * 3.5), 7, main);
                }
            }
        }
    }
}
