package ru.gazyava.visuals.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import ru.gazyava.visuals.Module;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ScreenEffectRenderer;

@Mixin(ScreenEffectRenderer.class)
public class FireMixin {
    @Inject(method = "submitFire", at = @At("HEAD"), require = 0)
    private static void gazyava$lower(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.pushPose();
        if (Module.LOW_FIRE.enabled) pose.translate(0f, -0.3f, 0f);
    }

    @Inject(method = "submitFire", at = @At("RETURN"), require = 0)
    private static void gazyava$restore(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }
}
