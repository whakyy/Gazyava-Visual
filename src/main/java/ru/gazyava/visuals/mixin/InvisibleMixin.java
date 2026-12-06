package ru.gazyava.visuals.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gazyava.visuals.Module;

@Mixin(Entity.class)
public class InvisibleMixin {
    // Игра рисует невидимку полупрозрачным призраком, если для нас он "не скрыт" (как союзника в команде)
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void gazyava$seeInvisible(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        if (Module.SEE_INVISIBLE.enabled && (Object) this instanceof Player) cir.setReturnValue(false);
    }
}
