package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.gazyava.visuals.Extras;
import ru.gazyava.visuals.Module;

@Mixin(EnvironmentAttributeProbe.class)
public class SkyMixin {
    @ModifyReturnValue(method = "getValue", at = @At("RETURN"), require = 0)
    private Object gazyava$sky(Object original, @Local(argsOnly = true) EnvironmentAttribute<?> attribute) {
        if (!Module.SKY.enabled || attribute != EnvironmentAttributes.SKY_COLOR && attribute != EnvironmentAttributes.FOG_COLOR)
            return original;
        int c = Extras.skyColor();
        return new Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }
}
