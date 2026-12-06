package ru.gazyava.visuals.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.gazyava.visuals.CombatAssist;

@Mixin(Entity.class)
public class HitboxMixin {
    // Прицел считает цель шире или уже на этот отступ
    @Inject(method = "getPickRadius", at = @At("HEAD"), cancellable = true)
    private void gazyava$hitbox(CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof Player pl && pl != Minecraft.getInstance().player && CombatAssist.hitboxMargin() != 0f)
            cir.setReturnValue(CombatAssist.hitboxMargin());
    }
}
