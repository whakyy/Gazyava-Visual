package ru.gazyava.visuals.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;

/** На Android-лаунчерах буфер клавиш короче: клавиша вне диапазона роняла игру при выходе с экрана загрузки. */
@Mixin(KeyMapping.class)
public class KeyMixin {
    @WrapMethod(method = "setAll")
    private static void gazyava$safeSetAll(Operation<Void> original) {
        try {
            original.call();
        } catch (IndexOutOfBoundsException e) {
            System.err.println("[GazyavaVisual] setAll skipped: " + e);
        }
    }
}
