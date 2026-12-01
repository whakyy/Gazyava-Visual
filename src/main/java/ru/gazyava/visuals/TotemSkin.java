package ru.gazyava.visuals;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;

/** Выбор текстуры тотема: 0 — ванильная, дальше номер вида + 1. Переключается без перезагрузки ресурсов. */
public record TotemSkin() implements RangeSelectItemModelProperty {
    public static final MapCodec<TotemSkin> CODEC = MapCodec.unit(new TotemSkin());

    @Override
    public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
        return Module.TOTEM_SKIN.enabled ? Module.TOTEM_SKIN.mode + 1 : 0;
    }

    @Override
    public MapCodec<TotemSkin> type() {
        return CODEC;
    }
}
