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

/** Косметика на своём персонаже: шляпы, плащи, питомцы. Видна только у себя. */
public class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final String[] CAPES = {"misery", "crimson", "ocean", "violet", "gold", "hypergamy"};

    private final Cloth cape = new Cloth(18, 12);
    private final Cloth scarf = new Cloth(14, 3);

    public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    static boolean isSelf(AvatarRenderState state) {
        var player = Minecraft.getInstance().player;
        return player != null && state.id == player.getId();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        if (!isSelf(state) || state.isInvisible || state.isSpectator) return;
        double time = System.currentTimeMillis() % 1_000_000L / 1000.0;

        if (Module.HAT3D.enabled) {
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            // начало координат — макушка
            pose.translate(0f, -0.52f - (Module.HAT3D.height - 0.5f) * 0.5f, 0f);
            float k = 0.5f + Module.HAT3D.size;
            pose.scale(k, k, k);
            int color = colorOf(Module.HAT3D);
            draw(pose, collector, material(Cosmetics.hatMaterial(Module.HAT3D.mode)), light, mesh -> Cosmetics.hat(mesh, Module.HAT3D.mode, color, time));
            pose.popPose();
        }
        if (Module.WINGS.enabled && !(Module.ELYTRA.enabled && state.isFallFlying)) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0f, 0.2f - (Module.WINGS.height - 0.5f) * 0.4f, 0.14f);
            float k = 0.55f + Module.WINGS.size * 0.9f;
            pose.scale(k, k, k);
            int mode = Module.WINGS.mode;
            // без своего цвета ангел всегда белый, демон всегда красный
            int color = Module.WINGS.color >= 0 || mode > Wings.DEMON ? colorOf(Module.WINGS)
                : mode == Wings.ANGEL ? 0xFFFFFFFF : 0xFFD0101C;
            boolean air = !Minecraft.getInstance().player.onGround(), crouch = state.isCrouching;
            draw(pose, collector, material("felt"), light, mesh -> Wings.draw(mesh, mode, color, time, air, crouch));
            pose.popPose();
            if (mode == Wings.DEMON) {
                pose.pushPose();
                getParentModel().body.translateAndRotate(pose);
                draw(pose, collector, material("felt"), light, mesh -> Wings.tail(mesh, color, time));
                pose.popPose();
            }
            if (!Module.HAT3D.enabled && (mode == Wings.DEMON || mode == Wings.ANGEL && !Module.HALO.enabled)) {
                pose.pushPose();
                getParentModel().head.translateAndRotate(pose);
                draw(pose, collector, material("felt"), light, mesh -> {
                    if (mode == Wings.DEMON) Wings.horns(mesh, color);
                    else Wings.halo(mesh, time);
                });
                pose.popPose();
            }
        }
        boolean needWind = Module.CAPE.enabled || Module.SCARF.enabled;
        float[] wind = needWind ? Wind.relative(Minecraft.getInstance().player.getPreciseBodyRotation(
            Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false))) : null;
        if (Module.CAPE.enabled) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            int mode = Module.CAPE.mode;
            boolean tinted = mode == CAPES.length;
            String name = mode > CAPES.length
                ? "anim_" + new String[] {"fire", "rainbow", "galaxy", "virus"}[mode - CAPES.length - 1] + "_" + (int) (time * 9) % 8
                : tinted ? "plain" : CAPES[mode];
            Identifier texture = GazyavaVisual.id("textures/cosmetic/cape_" + name + ".png");
            int color = tinted ? colorOf(Module.CAPE) : 0xFFFFFFFF;
            float length = 1.0f * (0.6f + Module.CAPE.size * 0.8f);
            float y = 0.02f - (Module.CAPE.height - 0.5f) * 0.2f;
            cape.update(0f, y, 0.165f, length, 0.29f, 0.345f, wind, wind[3], 0.158f);
            draw(pose, collector, texture, light, cape.snapshot(color));
            pose.popPose();
        }
        if (Module.SCARF.enabled) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0f, -(Module.SCARF.height - 0.5f) * 0.2f, 0f);
            int main = colorOf(Module.SCARF);
            boolean striped = Module.SCARF.mode == 1;
            int second = striped ? 0xFFF2F2F2 : Mesh.shade(main, 0.75f);
            float length = 0.75f * (0.5f + Module.SCARF.size);
            // конец шарфа свисает за спиной чуть поверх плаща
            scarf.update(0.12f, 0.03f, 0.2f, length, 0.075f, 0.085f, wind, wind[3] * 1.3f, 0.19f);
            draw(pose, collector, material("felt"), light, mesh -> {
                for (int i = 0; i < 3; i++)
                    mesh.hoop(0.0f + i * 0.032f, 0.205f - i * 0.004f, 0.165f, 0.03f,
                        striped && i == 1 ? second : main, false);
            });
            draw(pose, collector, material("felt"), light, scarf.snapshot(main));
            pose.popPose();
        }
        if (Module.PET.enabled) {
            pose.pushPose();
            // парит по «восьмёрке», а на бегу отстаёт и наклоняется
            float bob = (float) Math.sin(time * 2.4) * 0.055f;
            float drift = (float) Math.sin(time * 1.2) * 0.07f;
            float lag = Math.max(0f, Math.min(100f, state.capeLean)) / 100f;
            pose.translate(0.82f + drift, -0.12f + bob - (Module.PET.height - 0.5f), 0.15f + lag * 0.5f);
            // оглядывается по сторонам
            pose.mulPose(new Matrix4f().rotationY((float) Math.sin(time * 0.7) * 0.3f));
            pose.mulPose(new Matrix4f().rotationX(lag * 0.35f));
            pose.mulPose(new Matrix4f().rotationZ(drift * 0.8f));
            float k = (0.5f + Module.PET.size) * 1.1f;
            pose.scale(k, k, k);
            int color = colorOf(Module.PET);
            int petMode = Module.PET.mode;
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

    private static Identifier material(String name) {
        return GazyavaVisual.id("textures/cosmetic/mat_" + name + ".png");
    }

    private static int colorOf(Module m) {
        return 0xFF000000 | Config.rgb(m.color < 0 ? Config.theme : m.color);
    }

    private static void draw(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light,
                             Consumer<Mesh> shape) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture),
            (entry, buffer) -> shape.accept(new Mesh(entry, buffer, light)));
    }
}
