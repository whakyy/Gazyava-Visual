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
    private static final Identifier WHITE = GazyavaVisual.id("textures/cosmetic/white.png");
    private static final String[] CAPES = {"gazyava", "sunset", "night", "fire"};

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
            draw(pose, collector, WHITE, light, mesh -> Cosmetics.hat(mesh, Module.HAT3D.mode, color, time));
            pose.popPose();
        }
        if (Module.CAPE.enabled) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            int mode = Module.CAPE.mode;
            boolean tinted = mode >= CAPES.length;
            Identifier texture = tinted ? WHITE : GazyavaVisual.id("textures/cosmetic/cape_" + CAPES[mode] + ".png");
            int color = tinted ? colorOf(Module.CAPE) : 0xFFFFFFFF;
            float lean = 7f + state.capeLean / 2f + state.capeFlap;
            draw(pose, collector, texture, light, mesh -> cape(mesh, lean, time, color));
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
            draw(pose, collector, WHITE, light, mesh -> Cosmetics.pet(mesh, Module.PET.mode, color, time));
            pose.popPose();
        }
    }

    private static int colorOf(Module m) {
        return 0xFF000000 | Config.rgb(m.color < 0 ? Config.theme : m.color);
    }

    private static void draw(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light,
                             Consumer<Mesh> shape) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture),
            (entry, buffer) -> shape.accept(new Mesh(entry, buffer, light)));
    }

    /** Плащ из сегментов: наклоняется при беге и волнуется. */
    private static void cape(Mesh m, float lean, double time, int color) {
        int rows = 14;
        float length = 1.0f * (0.6f + Module.CAPE.size * 0.8f);
        float half = 0.31f;
        float y = 0.02f - (Module.CAPE.height - 0.5f) * 0.2f, z = 0.165f;
        for (int i = 0; i < rows; i++) {
            double wave = Math.sin(time * 3.2 - i * 0.45) * (0.6 + i * 0.22);
            double angle = Math.toRadians(Math.max(4, Math.min(110, lean + wave + i * 0.25)));
            float ny = y + (float) Math.cos(angle) * length / rows;
            float nz = z + (float) Math.sin(angle) * length / rows;
            float v0 = (float) i / rows, v1 = (float) (i + 1) / rows;
            float normalY = (float) -Math.sin(angle), normalZ = (float) Math.cos(angle);
            m.vertex(new float[] {-half, y, z}, 1, v0, color, 0, normalY, normalZ);
            m.vertex(new float[] {half, y, z}, 0, v0, color, 0, normalY, normalZ);
            m.vertex(new float[] {half, ny, nz}, 0, v1, color, 0, normalY, normalZ);
            m.vertex(new float[] {-half, ny, nz}, 1, v1, color, 0, normalY, normalZ);
            y = ny;
            z = nz;
        }
    }
}
