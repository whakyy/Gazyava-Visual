package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.resources.Identifier;

public class GazyavaVisual implements ClientModInitializer {
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("gazyavavisual", path);
    }

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, category));

        HudElementRegistry.addLast(id("hud"), Hud::render);

        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
            var options = Minecraft.getInstance().options;
            if (Module.CROSSHAIR.enabled && options.getCameraType().isFirstPerson()) Hud.crosshair(graphics);
            else original.extractRenderState(graphics, delta);
        });

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide()) Effects.hit(level, entity);
            return InteractionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menu.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new MenuScreen());
            }
            Effects.tick(client);
        });
    }
}
