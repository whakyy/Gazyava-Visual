package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Различия API между версиями Minecraft: эта реализация для 26.3. */
public final class Compat {
    private Compat() {}
    public static void click(Minecraft mc, net.minecraft.world.entity.player.Player p, int slot, int button, boolean swap) {
        mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, slot, button,
            swap ? net.minecraft.world.inventory.ContainerInput.SWAP : net.minecraft.world.inventory.ContainerInput.PICKUP, p);
    }
    public static void chat(Minecraft mc, String s) { mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(s)); }
    public static void swing(Minecraft mc, net.minecraft.world.entity.player.Player p) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        p.swing(hand, p.getItemInHand(hand).getAttackAnimation(), false);
        mc.player.connection.send(net.minecraft.network.protocol.game.ServerboundPunchPacket.INSTANCE);
    }
    public static Screen screen(Minecraft mc) { return mc.gui.screen(); }
    public static void setScreen(Minecraft mc, Screen s) { mc.gui.setScreen(s); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.mainCamera(); }
    public static InputConstants.Type keyType() { return InputConstants.Type.KEYBOARD; }
    public static Screen options(Screen parent, Minecraft mc, boolean inGame) { return new OptionsScreen(parent, mc.options); }
    public static void viewProjection(Minecraft mc, Camera camera, org.joml.Matrix4f m) {
        camera.getViewRotationProjectionMatrix(m);
    }
}
