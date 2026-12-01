package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gazyava.visuals.Module;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class HandMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), require = 0)
    private void gazyava$shield(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose,
                                @Local(argsOnly = true) ItemStack stack) {
        pose.pushPose();
        if (Module.LOW_SHIELD.enabled && stack.is(Items.SHIELD)) pose.translate(0f, -0.25f, 0f);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"), require = 0)
    private void gazyava$shieldPop(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
    private void gazyava$push(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.pushPose();
        if (!Module.HAND.enabled) return;
        float[][] offsets = {{0, 0, -0.3f}, {0, 0, 0.15f}, {0, -0.18f, 0}, {0, 0.12f, 0}, {0.18f, 0, 0}};
        float[] o = offsets[Module.HAND.mode];
        pose.translate(o[0], o[1], o[2]);
    }

    @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
    private void gazyava$pop(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }
}
