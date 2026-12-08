package ru.gazyava.casino;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public class CasinoClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Casino.open = () -> Minecraft.getInstance().gui.setScreen(new PhoneScreen());
        ClientPlayNetworking.registerGlobalReceiver(Net.Res.TYPE, (payload, ctx) -> PhoneScreen.receive(payload.s()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PhoneScreen.reset());
    }
}
