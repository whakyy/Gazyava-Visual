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
    static KeyMapping emoteKey, menuKey;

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
        Module.SHARE.enabled = true; // включено, пока игрок сам не выключит
        Config.load();
        Route.load();
        Tg.load();
        Social.load();
        Music.load();
        Accounts.load();
        // наборы текстур: настоящий тотем бессмертия выглядит как выбранная упаковка (Настройки → Наборы ресурсов)
        var container = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("gazyavavisual").orElseThrow();
        for (String[] pack : new String[][] {{"hrumki", "Газява: тотем Хрумки"}, {"kiriki", "Газява: тотем Кирики"}, {"gazyava", "Газява: тотем Газява"},
                {"elytra_misery", "Misery: элитры Misery"}, {"elytra_fire", "Misery: элитры Огонь"}, {"elytra_ice", "Misery: элитры Лёд"},
                {"elytra_rainbow", "Misery: элитры Радуга"}, {"elytra_gold", "Misery: элитры Золото"}})
            net.fabricmc.fabric.api.resource.v1.ResourceLoader.registerBuiltinPack(id(pack[0]), container,
                net.minecraft.network.chat.Component.literal(pack[1]),
                net.fabricmc.fabric.api.resource.v1.pack.PackActivationType.NORMAL);
        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        KeyMapping menu = menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.menu", Compat.keyType(), InputConstants.KEY_RSHIFT, category));

        CameraControl.zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.zoom", Compat.keyType(), InputConstants.KEY_C, category));
        CameraControl.lookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.freelook", Compat.keyType(), InputConstants.KEY_LALT, category));
        CameraControl.cinemaKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.cinema", Compat.keyType(), InputConstants.KEY_O, category));
        emoteKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.emote", Compat.keyType(), InputConstants.KEY_H, category));
        Swap.totemKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.swap_totem", Compat.keyType(), InputConstants.KEY_G, category));
        Swap.elytraKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.gazyavavisual.swap_elytra", Compat.keyType(), InputConstants.KEY_R, category));

        ClientTickEvents.END_CLIENT_TICK.register(Repair::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Movement::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Swap::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Farm::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Melons::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Guard::tick);
        ClientTickEvents.END_CLIENT_TICK.register(AttackAura::tick);
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_CHAT.register(message -> !Cmd.command(message));

        HudElementRegistry.addLast(id("hud"), Hud::render);
        HudElementRegistry.addLast(id("youtube"), (graphics, delta) -> {
            var open = Compat.screen(Minecraft.getInstance());
            if (!(open instanceof YouTubeScreen || open instanceof MusicScreen)) VideoWindow.draw(graphics);
        });

        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
            var options = Minecraft.getInstance().options;
            if (Module.CROSSHAIR.enabled && options.getCameraType().isFirstPerson()) Hud.crosshair(graphics);
            else original.extractRenderState(graphics, delta);
        });

        // Автосбор: топор быстрый, ростки (семечки) бить нельзя ни при каких условиях
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
            level.isClientSide() && Melons.forbids(level, pos) ? InteractionResult.FAIL : InteractionResult.PASS);

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide()) Effects.hit(entity);
            return InteractionResult.PASS;
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
                event.button() != InputConstants.MOUSE_BUTTON_LEFT || !(VideoWindow.press(event.x(), event.y()) || Layout.press(event.x(), event.y())));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                Layout.release();
                VideoWindow.release();
                return true;
            });
        });

        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) addCosmetics(avatar, helper);
        });
        // свой плащ заменяет ванильный
        LivingEntityFeatureRenderEvents.ALLOW_CAPE_RENDER.register(
            state -> !CosmeticLayer.hasCape(state));

        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !Duel.handle(message.getString()));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT.register(
            (message, signed, sender, params, time) -> !Duel.handle(message.getString()));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            Repair.message(message.getString());
            if (!overlay) Extras.message(message);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // музыка играет и в меню, а видео без мира некуда показывать
            if (client.level == null && Video.current != null && !Video.current.music
                    && !(Compat.screen(client) instanceof YouTubeScreen)) Video.close();
            Music.tick();
            if (client.level != null) MainMenu.vanilla = false;
            else if (!MainMenu.vanilla && Compat.screen(client) instanceof TitleScreen)
                Compat.setScreen(client, new MainMenu());
            if (!MainMenu.vanilla && client.level == null) {
                if (Compat.screen(client) instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen)
                    Compat.setScreen(client, new ServersScreen(new MainMenu()));
                else if (Compat.screen(client) instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen)
                    Compat.setScreen(client, new WorldsScreen(new MainMenu()));
            }
            if (Compat.screen(client) == null) PauseMenu.vanilla = false;
            else if (Module.PAUSE_MENU.enabled && !PauseMenu.vanilla && client.level != null
                    && Compat.screen(client) instanceof PauseScreen pause && pause.showsPauseMenu())
                Compat.setScreen(client, new PauseMenu());
            while (menu.consumeClick()) {
                if (Compat.screen(client) == null) Compat.setScreen(client, ClickGuiScreen.create(null));
            }
            Boost.tick(client);
            Effects.tick(client);
            Share.tick(client);
            CameraControl.tick(client);
        });
    }
}
