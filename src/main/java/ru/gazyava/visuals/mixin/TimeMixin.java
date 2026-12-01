package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.gazyava.visuals.Module;

/** Своё время суток: меняется только то, что видит клиент. */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public class TimeMixin {
    @ModifyReturnValue(method = "totalTicks", at = @At("RETURN"), require = 0)
    private long gazyava$time(long original) {
        if (!Module.TIME.enabled) return original;
        long[] times = {12500, 18000, 6000, 23300};
        return original - Math.floorMod(original, 24000L) + times[Module.TIME.mode];
    }
}
