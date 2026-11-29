package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gazyava.visuals.CameraControl;

@Mixin(Camera.class)
public class CameraMixin {
    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void gazyava$zoom(float partial, CallbackInfoReturnable<Float> cir) {
        float factor = CameraControl.zoomFactor();
        if (factor > 1.001f) cir.setReturnValue(cir.getReturnValueF() / factor);
    }

    @ModifyExpressionValue(method = "alignWithEntity(F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float gazyava$yaw(float original) {
        return CameraControl.active() ? CameraControl.yaw() : original;
    }

    @ModifyExpressionValue(method = "alignWithEntity(F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float gazyava$pitch(float original) {
        return CameraControl.active() ? CameraControl.pitch() : original;
    }
}
