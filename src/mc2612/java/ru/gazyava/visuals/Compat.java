package ru.gazyava.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Различия API между версиями Minecraft: эта реализация для 26.1.2. */
public final class Compat {
    private Compat() {}
    public static Screen screen(Minecraft mc) { return mc.screen; }
    public static void setScreen(Minecraft mc, Screen s) { mc.setScreen(s); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.getMainCamera(); }
    public static InputConstants.Type keyType() { return InputConstants.Type.KEYSYM; }
    public static Screen options(Screen parent, Minecraft mc, boolean inGame) { return new OptionsScreen(parent, mc.options, inGame); }
    public static void viewProjection(Minecraft mc, Camera camera, org.joml.Matrix4f m) {
        camera.getViewRotationProjectionMatrix(m);
    }
}
