package ru.gazyava.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import java.util.function.Consumer;

/** Косметика на своём персонаже: шляпы, плащи, питомцы. Своя и чужая (у кого тоже стоит мод). */
public class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final String[] CAPES = {"misery", "crimson", "ocean", "violet", "gold", "hypergamy"};

    /** Ткань и ветер у каждого игрока свои. */
    private static final class Body {
        final Cloth cape = new Cloth(18, 12);
        final Cloth scarf = new Cloth(14, 3);
        final Wind.State wind = new Wind.State();
    }

    private final java.util.Map<Integer, Body> bodies = new java.util.HashMap<>();

    public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    static boolean isSelf(AvatarRenderState state) {
        var player = Minecraft.getInstance().player;
        return player != null && state.id == player.getId();
    }

    private static net.minecraft.world.entity.player.Player playerOf(AvatarRenderState state) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getEntity(state.id) instanceof net.minecraft.world.entity.player.Player p ? p : null;
    }

    static boolean hasCape(AvatarRenderState state) {
        var p = playerOf(state);
        return p != null && Share.of(p.getName().getString(), isSelf(state)).containsKey(Module.CAPE);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        if (state.isSpectator) return; // в невидимости косметика остаётся
        var player = playerOf(state);
        if (player == null) return;
        if (Module.TEAM_ARMOR.enabled && Social.isTeammate(player)) teamArmor(pose, collector, light, player);
        var look = Share.of(player.getName().getString(), isSelf(state));
        if (look.isEmpty()) return;
        Body body = bodies.computeIfAbsent(state.id, id -> new Body());
        Share.Item hat = look.get(Module.HAT3D), wings = look.get(Module.WINGS), cloak = look.get(Module.CAPE),
            muffler = look.get(Module.SCARF), pet = look.get(Module.PET);
        double time = System.currentTimeMillis() % 1_000_000L / 1000.0;

        if (hat != null) {
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            // начало координат — макушка
            pose.translate(0f, -0.52f - (hat.height() - 0.5f) * 0.5f, 0f);
            float k = 0.5f + hat.size();
            pose.scale(k, k, k);
            int color = hat.color();
            draw(pose, collector, material(Cosmetics.hatMaterial(hat.mode())), light, mesh -> Cosmetics.hat(mesh, hat.mode(), color, time));
            pose.popPose();
        }
        if (wings != null && !(look.containsKey(Module.ELYTRA) && state.isFallFlying)) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0f, 0.2f - (wings.height() - 0.5f) * 0.4f, 0.14f);
            float k = 0.55f + wings.size() * 0.9f;
            pose.scale(k, k, k);
            int mode = wings.mode();
            // без своего цвета ангел всегда белый, демон всегда красный
            int color = wings.custom() || mode > Wings.DEMON ? wings.color()
                : mode == Wings.ANGEL ? 0xFFFFFFFF : 0xFFD0101C;
            boolean air = !player.onGround(), crouch = state.isCrouching;
            draw(pose, collector, material("felt"), light, mesh -> Wings.draw(mesh, mode, color, time, air, crouch));
            pose.popPose();
            if (mode == Wings.DEMON) {
                pose.pushPose();
                getParentModel().body.translateAndRotate(pose);
                draw(pose, collector, material("felt"), light, mesh -> Wings.tail(mesh, color, time));
                pose.popPose();
            }
            if (hat == null && (mode == Wings.DEMON || mode == Wings.ANGEL && !look.containsKey(Module.HALO))) {
                pose.pushPose();
                getParentModel().head.translateAndRotate(pose);
                draw(pose, collector, material("felt"), light, mesh -> {
                    if (mode == Wings.DEMON) Wings.horns(mesh, color);
                    else Wings.halo(mesh, time);
                });
                pose.popPose();
            }
        }
        boolean needWind = cloak != null || muffler != null;
        float[] wind = needWind ? Wind.relative(player, body.wind, player.getPreciseBodyRotation(
            Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false))) : null;
        if (cloak != null) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            int mode = cloak.mode();
            boolean tinted = mode == CAPES.length;
            String name = mode > CAPES.length
                ? "anim_" + new String[] {"fire", "rainbow", "galaxy", "virus"}[mode - CAPES.length - 1] + "_" + (int) (time * 9) % 8
                : tinted ? "plain" : CAPES[mode];
            Identifier texture = GazyavaVisual.id("textures/cosmetic/cape_" + name + ".png");
            int color = tinted ? cloak.color() : 0xFFFFFFFF;
            float length = 1.0f * (0.6f + cloak.size() * 0.8f);
            float y = 0.02f - (cloak.height() - 0.5f) * 0.2f;
            body.cape.update(0f, y, 0.165f, length, 0.29f, 0.345f, wind, wind[3], 0.158f);
            draw(pose, collector, texture, light, body.cape.snapshot(color));
            pose.popPose();
        }
        if (muffler != null) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0f, -(muffler.height() - 0.5f) * 0.2f, 0f);
            int main = muffler.color();
            boolean striped = muffler.mode() == 1;
            int second = striped ? 0xFFF2F2F2 : Mesh.shade(main, 0.75f);
            float length = 0.75f * (0.5f + muffler.size());
            // конец шарфа свисает за спиной чуть поверх плаща
            body.scarf.update(0.12f, 0.03f, 0.2f, length, 0.075f, 0.085f, wind, wind[3] * 1.3f, 0.19f);
            draw(pose, collector, material("felt"), light, mesh -> {
                for (int i = 0; i < 3; i++)
                    mesh.hoop(0.0f + i * 0.032f, 0.205f - i * 0.004f, 0.165f, 0.03f,
                        striped && i == 1 ? second : main, false);
            });
            draw(pose, collector, material("felt"), light, body.scarf.snapshot(main));
            pose.popPose();
        }
        if (pet != null) {
            pose.pushPose();
            // парит по «восьмёрке», а на бегу отстаёт и наклоняется
            float bob = (float) Math.sin(time * 2.4) * 0.055f;
            float drift = (float) Math.sin(time * 1.2) * 0.07f;
            float lag = Math.max(0f, Math.min(100f, state.capeLean)) / 100f;
            pose.translate(0.82f + drift, -0.12f + bob - (pet.height() - 0.5f), 0.15f + lag * 0.5f);
            // оглядывается по сторонам
            pose.mulPose(new Matrix4f().rotationY((float) Math.sin(time * 0.7) * 0.3f));
            pose.mulPose(new Matrix4f().rotationX(lag * 0.35f));
            pose.mulPose(new Matrix4f().rotationZ(drift * 0.8f));
            float k = (0.5f + pet.size()) * 1.1f;
            pose.scale(k, k, k);
            int color = pet.color();
            int petMode = pet.mode();
            draw(pose, collector, material(Cosmetics.petMaterial(petMode)), light,
                mesh -> Cosmetics.pet(mesh, petMode, color, time));
            if (Cosmetics.fluffy(petMode) && !Module.LITE_FX.enabled) {
                for (int i = 0; i < 6; i++) {
                    float distance = (i + 1) * 0.0045f;
                    draw(pose, collector, GazyavaVisual.id("textures/cosmetic/fur_" + i + ".png"), light,
                        mesh -> Cosmetics.pet(mesh.shell(distance), petMode, color, time));
                }
            }
            pose.popPose();
        }
    }

    /** Окраска брони тиммейтов: полупрозрачные цветные оболочки поверх надетых частей брони. */
    private void teamArmor(PoseStack pose, SubmitNodeCollector collector, int light,
                           net.minecraft.world.entity.player.Player p) {
        boolean head = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty();
        boolean chest = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty();
        boolean legs = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty();
        boolean feet = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isEmpty();
        if (!(head || chest || legs || feet)) return;
        int base = Module.TEAM_ARMOR.color == -1 ? 0x55FF77 : Module.TEAM_ARMOR.color & 0xFFFFFF;
        int c = (0x99 << 24) | base;
        var m = getParentModel();
        final float e = 0.075f, l = 0.045f;
        Identifier tex = material("felt");
        if (head) {
            pose.pushPose();
            m.head.translateAndRotate(pose);
            glass(pose, collector, tex, light, mesh -> mesh.box(-0.25f - e, -0.5f - e, -0.25f - e, 0.25f + e, 0.0f + e, 0.25f + e, c));
            pose.popPose();
        }
        if (chest) {
            pose.pushPose();
            m.body.translateAndRotate(pose);
            glass(pose, collector, tex, light, mesh -> mesh.box(-0.25f - e, -0.02f, -0.125f - e, 0.25f + e, 0.75f + 0.0f, 0.125f + e, c));
            pose.popPose();
            for (var arm : new net.minecraft.client.model.geom.ModelPart[]{m.rightArm, m.leftArm}) {
                boolean right = arm == m.rightArm;
                pose.pushPose();
                arm.translateAndRotate(pose);
                float x0 = right ? -0.1875f - e : -0.0625f, x1 = right ? 0.0625f : 0.1875f + e;
                glass(pose, collector, tex, light, mesh -> mesh.box(x0, -0.125f - e, -0.125f - e, x1, 0.4f, 0.125f + e, c));
                pose.popPose();
            }
        }
        if (legs || feet) {
            for (var leg : new net.minecraft.client.model.geom.ModelPart[]{m.rightLeg, m.leftLeg}) {
                pose.pushPose();
                leg.translateAndRotate(pose);
                if (legs) glass(pose, collector, tex, light, mesh -> mesh.box(-0.125f - l, -0.02f, -0.125f - l, 0.125f + l, 0.5f, 0.125f + l, c));
                if (feet) glass(pose, collector, tex, light, mesh -> mesh.box(-0.125f - e, 0.5f, -0.125f - e, 0.125f + e, 0.75f + 0.01f, 0.125f + e, c));
                pose.popPose();
            }
        }
    }

    private static Identifier material(String name) {
        return GazyavaVisual.id("textures/cosmetic/mat_" + name + ".png");
    }

    private static void draw(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light,
                             Consumer<Mesh> shape) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture),
            (entry, buffer) -> shape.accept(new Mesh(entry, buffer, light)));
    }

    private static void glass(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light,
                              Consumer<Mesh> shape) {
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(texture),
            (entry, buffer) -> shape.accept(new Mesh(entry, buffer, light)));
    }
}
