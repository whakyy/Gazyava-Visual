package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.resources.Identifier;

public class GazyavaVisual implements ClientModInitializer {
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("gazyavavisual", path);
    }

    @SuppressWarnings("unchecked")
    private static void addCosmetics(AvatarRenderer<?> avatar,
                                     LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
        helper.register(new CosmeticLayer((RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) avatar));
    }

    @Override
    public void onInitializeClient() {
        Config.load();
        Social.load();
        // наборы текстур: настоящий тотем бессмертия выглядит как выбранная упаковка (Настройки → Наборы ресурсов)
        var container = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("gazyavavisual").orElseThrow();
        for (String[] pack : new String[][] {{"hrumki", "Газява: тотем Хрумки"}, {"kiriki", "Газява: тотем Кирики"}, {"gazyava", "Газява: тотем Газява"}})
            net.fabricmc.fabric.api.resource.v1.ResourceLoader.registerBuiltinPack(id(pack[0]), container,
                net.minecraft.network.chat.Component.literal(pack[1]),
                net.fabricmc.fabric.api.resource.v1.pack.PackActivationType.NORMAL);
        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, category));

        CameraControl.zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.zoom", InputConstants.Type.KEYBOARD, InputConstants.KEY_C, category));
        CameraControl.lookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.freelook", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, category));
        CameraControl.cinemaKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.cinema", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, category));

        KeyMapping musicPause = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.music_pause", InputConstants.Type.KEYBOARD, InputConstants.KEY_LBRACKET, category));
        KeyMapping musicNext = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.music_next", InputConstants.Type.KEYBOARD, InputConstants.KEY_RBRACKET, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (musicPause.consumeClick()) if (Module.MUSIC.enabled) Music.toggle();
            while (musicNext.consumeClick()) if (Module.MUSIC.enabled) Music.next();
            Music.tick();
        });

        HudElementRegistry.addLast(id("hud"), Hud::render);

        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
            var options = Minecraft.getInstance().options;
            if (Module.CROSSHAIR.enabled && options.getCameraType().isFirstPerson()) Hud.crosshair(graphics);
            else original.extractRenderState(graphics, delta);
        });

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide()) Effects.hit(entity);
            return InteractionResult.PASS;
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
                event.button() != InputConstants.MOUSE_BUTTON_LEFT || !Layout.press(event.x(), event.y()));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                Layout.release();
                return true;
            });
        });

        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) addCosmetics(avatar, helper);
        });
        // свой плащ заменяет ванильный
        LivingEntityFeatureRenderEvents.ALLOW_CAPE_RENDER.register(
            state -> !(Module.CAPE.enabled && CosmeticLayer.isSelf(state)));

        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) Extras.message(message);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) MainMenu.vanilla = false;
            else if (!MainMenu.vanilla && client.gui.screen() instanceof TitleScreen)
                client.gui.setScreen(new MainMenu());
            if (client.gui.screen() == null) PauseMenu.vanilla = false;
            else if (Module.PAUSE_MENU.enabled && !PauseMenu.vanilla && client.level != null
                    && client.gui.screen() instanceof PauseScreen pause && pause.showsPauseMenu())
                client.gui.setScreen(new PauseMenu());
            while (menu.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new MenuScreen());
            }
            Boost.tick(client);
            Effects.tick(client);
            CameraControl.tick(client);
        });
    }
}
