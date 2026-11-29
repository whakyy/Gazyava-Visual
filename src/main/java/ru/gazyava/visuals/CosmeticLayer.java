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
            draw(pose, collector, material(Cosmetics.hatMaterial(Module.HAT3D.mode)), light, mesh -> Cosmetics.hat(mesh, Module.HAT3D.mode, color, time));
            pose.popPose();
        }
        if (Module.CAPE.enabled) {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            int mode = Module.CAPE.mode;
            boolean tinted = mode >= CAPES.length;
            Identifier texture = GazyavaVisual.id("textures/cosmetic/cape_" + (tinted ? "plain" : CAPES[mode]) + ".png");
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
            draw(pose, collector, material(Cosmetics.petMaterial(Module.PET.mode)), light, mesh -> Cosmetics.pet(mesh, Module.PET.mode, color, time));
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

    /** Плащ из сетки: наклоняется при беге, волнуется и собирается в складки к низу. */
    private static void cape(Mesh m, float lean, double time, int color) {
        int rows = 18, cols = 14;
        float length = 1.0f * (0.6f + Module.CAPE.size * 0.8f);
        float[][][] p = new float[rows + 1][cols + 1][];
        float y = 0.02f - (Module.CAPE.height - 0.5f) * 0.2f, z = 0.165f;
        for (int i = 0; i <= rows; i++) {
            float down = (float) i / rows;
            float half = 0.29f + 0.055f * down;
            for (int j = 0; j <= cols; j++) {
                float across = (float) j / cols;
                float fold = (float) Math.sin(across * Math.PI * 5 + Math.sin(time * 1.7) * 0.6) * 0.028f * down;
                float curve = (float) Math.pow(across * 2 - 1, 2) * 0.025f * down;
                p[i][j] = new float[] {-half + 2 * half * across, y, z + fold + curve};
            }
            double wave = Math.sin(time * 3.2 - i * 0.35) * (0.5 + i * 0.17);
            double angle = Math.toRadians(Math.max(4, Math.min(110, lean + wave + i * 0.2)));
            y += (float) Math.cos(angle) * length / rows;
            z += (float) Math.sin(angle) * length / rows;
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                int[][] corner = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int[] c : corner) {
                    float[] n = capeNormal(p, c[0], c[1]);
                    // u развёрнут: сзади сторона -x видна справа
                    m.vertex(p[c[0]][c[1]], 1f - (float) c[1] / cols, (float) c[0] / rows, color, n[0], n[1], n[2]);
                }
            }
        }
    }

    private static float[] capeNormal(float[][][] p, int i, int j) {
        float[] l = p[i][Math.max(0, j - 1)], r = p[i][Math.min(p[0].length - 1, j + 1)];
        float[] t = p[Math.max(0, i - 1)][j], b = p[Math.min(p.length - 1, i + 1)][j];
        float ux = r[0] - l[0], uy = r[1] - l[1], uz = r[2] - l[2];
        float vx = b[0] - t[0], vy = b[1] - t[1], vz = b[2] - t[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        return len < 1e-8f ? new float[] {0, 0, 1} : new float[] {nx / len, ny / len, nz / len};
    }
}
