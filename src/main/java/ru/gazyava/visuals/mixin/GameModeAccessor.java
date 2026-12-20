package ru.gazyava.visuals.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Нужен, чтобы убрать паузу между ломаниями блоков. */
@Mixin(MultiPlayerGameMode.class)
public interface GameModeAccessor {
    @Accessor("destroyDelay")
    void gazyava$setDestroyDelay(int value);
}
