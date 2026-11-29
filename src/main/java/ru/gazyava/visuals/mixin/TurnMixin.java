package ru.gazyava.visuals.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.gazyava.visuals.CameraControl;

@Mixin(Entity.class)
public class TurnMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void gazyava$freelook(double dx, double dy, CallbackInfo ci) {
        if (CameraControl.active() && (Object) this == Minecraft.getInstance().player) {
            CameraControl.turn(dx, dy);
            ci.cancel();
        }
    }
}
