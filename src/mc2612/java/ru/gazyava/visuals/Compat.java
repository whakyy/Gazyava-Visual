package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Различия API между версиями Minecraft: эта реализация для 26.1.2. */
public final class Compat {
    private Compat() {}
    /** В 26.1.2 метод назывался то так, то так, поэтому ищем по имени. */
    public static void click(Minecraft mc, net.minecraft.world.entity.player.Player p, int slot, int button, boolean swap) {
        for (var m : mc.gameMode.getClass().getMethods()) {
            String n = m.getName();
            if ((n.equals("handleContainerInput") || n.equals("handleInventoryMouseClick")) && m.getParameterCount() == 5) {
                try {
                    Object mode = null;
                    for (Object c : m.getParameterTypes()[3].getEnumConstants())
                        if (((Enum<?>) c).name().equals(swap ? "SWAP" : "PICKUP")) mode = c;
                    m.invoke(mc.gameMode, p.inventoryMenu.containerId, slot, button, mode, p);
                } catch (ReflectiveOperationException e) {
                    System.err.println("[GazyavaVisual] click: " + e);
                }
                return;
            }
        }
    }
    public static void chat(Minecraft mc, String s) { mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(s)); }
    public static void swing(Minecraft mc, net.minecraft.world.entity.player.Player p) { p.swing(net.minecraft.world.InteractionHand.MAIN_HAND); }
    public static Screen screen(Minecraft mc) { return mc.screen; }
    public static void setScreen(Minecraft mc, Screen s) { mc.setScreen(s); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.getMainCamera(); }
    public static InputConstants.Type keyType() { return InputConstants.Type.KEYSYM; }
    public static Screen options(Screen parent, Minecraft mc, boolean inGame) { return new OptionsScreen(parent, mc.options, inGame); }
    public static void viewProjection(Minecraft mc, Camera camera, org.joml.Matrix4f m) {
        camera.getViewRotationProjectionMatrix(m);
    }
}
