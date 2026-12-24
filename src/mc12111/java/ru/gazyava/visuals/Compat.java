package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Различия API между версиями Minecraft: эта реализация для 1.21.11. */
public final class Compat {
    private Compat() {}
    public static void click(Minecraft mc, net.minecraft.world.entity.player.Player p, int slot, int button, boolean swap) {
        mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, slot, button,
            swap ? net.minecraft.world.inventory.ClickType.SWAP : net.minecraft.world.inventory.ClickType.PICKUP, p);
    }
    public static void chat(Minecraft mc, String s) { mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(s), false); }
    public static void swing(Minecraft mc, net.minecraft.world.entity.player.Player p) { p.swing(net.minecraft.world.InteractionHand.MAIN_HAND); }
    public static Screen screen(Minecraft mc) { return mc.screen; }
    public static void setScreen(Minecraft mc, Screen s) { mc.setScreen(s); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.getMainCamera(); }
    public static InputConstants.Type keyType() { return InputConstants.Type.KEYSYM; }
    public static Screen options(Screen parent, Minecraft mc, boolean inGame) { return new OptionsScreen(parent, mc.options); }
    public static void viewProjection(Minecraft mc, Camera camera, org.joml.Matrix4f m) {
        float fov = mc.options.fov().get() / Math.max(1f, CameraControl.zoomFactor());
        float aspect = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        m.identity().perspective((float) Math.toRadians(fov), aspect, 0.05f, 1024f)
            .mul(new org.joml.Matrix4f().rotation(camera.rotation().conjugate(new org.joml.Quaternionf())));
    }
}
