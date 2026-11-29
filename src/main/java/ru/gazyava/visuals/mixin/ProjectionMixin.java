package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.gazyava.visuals.Module;

/** Растяг: подменяет ширину в setupPerspective(near, far, fov, width, height). */
@Mixin(Projection.class)
public class ProjectionMixin {
    @ModifyVariable(method = "setupPerspective(FFFFF)V", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float gazyava$stretch(float width, @Local(argsOnly = true, ordinal = 4) float height) {
        if (!Module.ASPECT.enabled) return width;
        float[] ratios = {4f / 3f, 5f / 4f, 16f / 10f, 21f / 9f};
        return height * ratios[Module.ASPECT.mode];
    }
}
