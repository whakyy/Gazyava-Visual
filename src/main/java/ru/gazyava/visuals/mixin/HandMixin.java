package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gazyava.visuals.Module;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class HandMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
    private void gazyava$push(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.pushPose();
        if (Module.HAND.enabled) {
            float[][] offsets = {{0, 0, -0.3f}, {0, 0, 0.15f}, {0, -0.18f, 0}, {0, 0.12f, 0}, {0.18f, 0, 0}};
            float[] o = offsets[Module.HAND.mode];
            pose.translate(o[0], o[1], o[2]);
        }
        if (!Module.SWORD_ANIM.enabled) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float p = mc.player.swinging ? (mc.player.swingTime + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / mc.player.getCurrentSwingDuration() : 0f;
        if (p <= 0f || p >= 1f) return;
        float s = (float) Math.sin(p * Math.PI);
        switch (Module.SWORD_ANIM.mode) {
            case 0 -> { // широкий взмах сбоку
                pose.translate(-0.25f * s, 0.05f * s, -0.1f * s);
                pose.mulPose(new Matrix4f().rotationZ((float) Math.toRadians(-40 * s)));
            }
            case 1 -> pose.translate(0f, 0f, -0.55f * s); // выпад вперёд
            case 2 -> pose.mulPose(new Matrix4f().rotationZ((float) Math.toRadians(35 * Math.sin(p * Math.PI * 2)))); // маятник
            default -> { // рубящий сверху вниз
                pose.translate(0f, 0.2f * (1f - p) - 0.2f * p, -0.15f * s);
                pose.mulPose(new Matrix4f().rotationX((float) Math.toRadians(55 * s)));
            }
        }
    }

    @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
    private void gazyava$pop(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }
}
