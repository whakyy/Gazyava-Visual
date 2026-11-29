package ru.gazyava.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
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
            draw(pose, collector, WHITE, light, mesh -> hat(mesh, Module.HAT3D.mode, color));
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
            float bob = (float) Math.sin(time * 2.4) * 0.06f;
            pose.translate(0.82f, -0.12f + bob - (Module.PET.height - 0.5f), 0.15f);
            float k = 0.5f + Module.PET.size;
            pose.scale(k, k, k);
            int color = colorOf(Module.PET);
            draw(pose, collector, WHITE, light, mesh -> pet(mesh, Module.PET.mode, color, time));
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

    private static void hat(Mesh m, int mode, int color) {
        int dark = 0xFF1B1B22, accent = color, deep = Mesh.shade(color, 0.55f);
        switch (mode) {
            case 0 -> { // колпак мага с изогнутым кончиком
                m.frustum(0, 0, 0.02f, 0.46f, -0.02f, 0.44f, deep);
                m.frustum(0, 0, -0.02f, 0.30f, -0.10f, 0.265f, 0xFFE8C65A);
                m.frustum(0, 0, -0.10f, 0.265f, -0.34f, 0.15f, deep);
                m.frustum(0, 0.03f, -0.34f, 0.15f, -0.52f, 0.075f, deep);
                m.spike(0, -0.52f, 0.05f, 0.05f, 0, -0.62f, 0.24f, deep);
                m.ball(0, -0.62f, 0.25f, 0.045f, 0.045f, 0.045f, 0xFFE8C65A);
            }
            case 1 -> { // цилиндр
                m.frustum(0, 0, 0.01f, 0.43f, -0.025f, 0.43f, dark);
                m.frustum(0, 0, -0.025f, 0.43f, -0.026f, 0.24f, dark);
                m.frustum(0, 0, -0.025f, 0.25f, -0.40f, 0.27f, dark);
                m.frustum(0, 0, -0.40f, 0.27f, -0.401f, 0.001f, Mesh.shade(dark, 1.4f));
                m.frustum(0, 0, -0.04f, 0.256f, -0.12f, 0.260f, accent);
            }
            case 2 -> { // ковбойская
                int leather = 0xFF8A5A32;
                m.frustum(0, 0, 0f, 0.28f, -0.01f, 0.52f, leather);
                m.frustum(0, 0, -0.01f, 0.52f, -0.07f, 0.56f, Mesh.shade(leather, 0.8f));
                m.frustum(0, 0, 0f, 0.28f, -0.25f, 0.22f, leather);
                m.ball(0, -0.25f, 0, 0.22f, 0.05f, 0.22f, leather);
                m.frustum(0, 0, -0.02f, 0.282f, -0.08f, 0.268f, accent);
            }
            case 3 -> { // китайская
                m.frustum(0, 0, 0.07f, 0.60f, -0.25f, 0.02f, accent);
                m.frustum(0, 0, 0.075f, 0.61f, 0.055f, 0.58f, deep);
                m.ball(0, -0.26f, 0, 0.04f, 0.04f, 0.04f, deep);
            }
            case 4 -> { // корона
                int gold = 0xFFF2C14E;
                m.frustum(0, 0, 0.01f, 0.27f, -0.11f, 0.29f, gold);
                for (int i = 0; i < 8; i++) {
                    float cx = (float) Math.cos(i * Math.PI / 4) * 0.28f, cz = (float) Math.sin(i * Math.PI / 4) * 0.28f;
                    m.spike(cx, -0.10f, cz, 0.04f, cx * 1.1f, -0.25f, cz * 1.1f, gold);
                    m.ball(cx * 1.01f, -0.05f, cz * 1.01f, 0.032f, 0.032f, 0.032f, accent);
                }
            }
            case 5 -> { // наушники: дуга и чашки по бокам
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI * i / 15;
                    m.ball((float) Math.cos(a) * 0.31f, 0.25f - (float) Math.sin(a) * 0.29f, 0, 0.045f, 0.04f, 0.05f, dark);
                }
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.32f, 0.28f, 0, 0.07f, 0.15f, 0.13f, dark);
                    m.ball(side * 0.375f, 0.28f, 0, 0.03f, 0.10f, 0.085f, accent);
                }
            }
            default -> { // кошачьи ушки
                for (int side = -1; side <= 1; side += 2) {
                    m.spike(side * 0.17f, 0.02f, 0, 0.09f, side * 0.24f, -0.22f, 0, dark);
                    m.spike(side * 0.17f, 0.0f, -0.045f, 0.05f, side * 0.225f, -0.16f, -0.05f, accent);
                }
            }
        }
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
            m.vertex(new float[] {-half, y, z}, 0, v0, color, 0, normalY, normalZ);
            m.vertex(new float[] {half, y, z}, 1, v0, color, 0, normalY, normalZ);
            m.vertex(new float[] {half, ny, nz}, 1, v1, color, 0, normalY, normalZ);
            m.vertex(new float[] {-half, ny, nz}, 0, v1, color, 0, normalY, normalZ);
            y = ny;
            z = nz;
        }
    }

    private static void pet(Mesh m, int mode, int color, double time) {
        int black = 0xFF15151A, white = 0xFFF4F4F8, pink = 0xFFFF9DB0;
        float flap = (float) Math.sin(time * 11) * 0.07f;
        switch (mode) {
            case 0 -> { // котик
                m.ball(0, 0.13f, 0.06f, 0.11f, 0.10f, 0.15f, color);
                m.ball(0, -0.01f, -0.07f, 0.13f, 0.115f, 0.115f, color);
                for (int side = -1; side <= 1; side += 2) {
                    m.spike(side * 0.075f, -0.09f, -0.07f, 0.04f, side * 0.105f, -0.19f, -0.07f, color);
                    m.ball(side * 0.05f, -0.025f, -0.175f, 0.022f, 0.028f, 0.015f, black);
                    m.ball(side * 0.065f, 0.22f, -0.03f, 0.035f, 0.03f, 0.045f, white);
                    m.ball(side * 0.065f, 0.22f, 0.14f, 0.035f, 0.03f, 0.045f, white);
                }
                m.ball(0, 0.025f, -0.185f, 0.018f, 0.012f, 0.012f, pink);
                float swing = (float) Math.sin(time * 3) * 0.07f;
                for (int i = 0; i < 6; i++)
                    m.ball(swing * i / 5f, 0.11f - i * 0.035f, 0.2f + i * 0.025f, 0.028f, 0.028f, 0.028f, color);
            }
            case 1 -> { // дракончик
                int belly = Mesh.shade(color, 1.35f), deep = Mesh.shade(color, 0.6f);
                m.ball(0, 0.1f, 0.03f, 0.10f, 0.10f, 0.14f, color);
                m.ball(0, 0.13f, -0.02f, 0.07f, 0.065f, 0.095f, belly);
                m.ball(0, -0.03f, -0.11f, 0.095f, 0.08f, 0.095f, color);
                m.ball(0, -0.005f, -0.2f, 0.055f, 0.04f, 0.05f, color);
                for (int side = -1; side <= 1; side += 2) {
                    m.spike(side * 0.05f, -0.09f, -0.09f, 0.022f, side * 0.08f, -0.18f, -0.03f, white);
                    m.ball(side * 0.05f, -0.05f, -0.19f, 0.018f, 0.022f, 0.014f, black);
                    float[] in = {side * 0.2f, 0.5f, 0.05f};
                    m.quad(new float[] {side * 0.08f, 0.04f, 0.0f}, new float[] {side * 0.33f, -0.12f + flap * 2, 0.04f},
                        new float[] {side * 0.30f, 0.05f + flap, 0.13f}, new float[] {side * 0.08f, 0.1f, 0.09f}, deep, in);
                }
                for (int i = 0; i < 5; i++) {
                    float r = 0.055f - i * 0.009f;
                    m.ball(0, 0.14f + i * 0.012f, 0.17f + i * 0.055f, r, r, r, color);
                }
            }
            case 2 -> { // призрак
                m.ball(0, 0, 0, 0.14f, 0.14f, 0.14f, white);
                m.frustum(0, 0, 0f, 0.14f, 0.17f, 0.13f, white);
                for (int i = 0; i < 6; i++) {
                    float cx = (float) Math.cos(i * Math.PI / 3) * 0.09f, cz = (float) Math.sin(i * Math.PI / 3) * 0.09f;
                    m.spike(cx, 0.16f, cz, 0.045f, cx, 0.25f + (float) Math.sin(time * 4 + i) * 0.025f, cz, white);
                }
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.05f, 0.0f, -0.135f, 0.026f, 0.038f, 0.015f, black);
                    m.ball(side * 0.085f, 0.06f, -0.12f, 0.022f, 0.012f, 0.012f, pink);
                    m.ball(side * 0.16f, 0.08f + flap, 0, 0.045f, 0.028f, 0.035f, white);
                }
            }
            case 3 -> { // пчёлка
                int yellow = 0xFFFFCF3A;
                m.ball(0, 0.03f, 0.02f, 0.11f, 0.105f, 0.15f, yellow);
                for (float z : new float[] {0.01f, 0.09f}) m.ball(0, 0.03f, z, 0.115f, 0.11f, 0.025f, black);
                m.spike(0, 0.03f, 0.16f, 0.02f, 0, 0.05f, 0.23f, black);
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.05f, 0.01f, -0.125f, 0.026f, 0.032f, 0.016f, black);
                    m.ball(side * 0.04f, -0.11f, -0.1f, 0.012f, 0.045f, 0.012f, black);
                    m.ball(side * 0.12f, -0.09f + flap, 0.04f, 0.09f, 0.012f, 0.055f, white);
                }
            }
            default -> { // дрон
                int metal = 0xFFB9BCC8;
                m.ball(0, 0.02f, 0, 0.14f, 0.12f, 0.12f, metal);
                m.box(-0.095f, -0.04f, -0.135f, 0.095f, 0.05f, -0.10f, black);
                for (int side = -1; side <= 1; side += 2) {
                    m.ball(side * 0.045f, 0.005f, -0.14f, 0.022f, 0.022f, 0.01f, color);
                    m.ball(side * 0.19f, 0.03f + flap * 0.4f, 0, 0.045f, 0.065f, 0.065f, color);
                }
                m.box(-0.008f, -0.19f, -0.008f, 0.008f, -0.09f, 0.008f, metal);
                m.ball(0, -0.2f, 0, 0.03f, 0.03f, 0.03f, color);
            }
        }
    }
}
