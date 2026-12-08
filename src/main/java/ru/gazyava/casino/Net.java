package ru.gazyava.casino;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class Net {
    public record Req(String s) implements CustomPacketPayload {
        public static final Type<Req> TYPE = new Type<>(Identifier.fromNamespaceAndPath("casino", "req"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Req> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Req::s, Req::new);
        @Override public Type<Req> type() { return TYPE; }
    }
    public record Res(String s) implements CustomPacketPayload {
        public static final Type<Res> TYPE = new Type<>(Identifier.fromNamespaceAndPath("casino", "res"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Res> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Res::s, Res::new);
        @Override public Type<Res> type() { return TYPE; }
    }
}
