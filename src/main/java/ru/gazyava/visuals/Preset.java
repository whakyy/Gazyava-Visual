package ru.gazyava.visuals;

import java.util.EnumSet;
import static ru.gazyava.visuals.Module.*;

/** Готовые наборы: включают свои функции, остальные выключают. Виды и цвет не меняются. */
public enum Preset {
    BEAUTY("Набор: Красота", EnumSet.of(WATERMARK, PAUSE_MENU, HAT3D, CAPE, PET, SCARF, HALO, JUMP_CIRCLE, WINGS, TRAIL)),
    PVP("Набор: Бой", EnumSet.of(WATERMARK, TARGET, ARMOR, POTIONS, TOTEMS, COMBO, CROSSHAIR,
        HIT_MARKER, HIT_PARTICLES, HIT_SOUND, LOW_HP, DURABILITY)),
    CALM("Набор: Минимум", EnumSet.of(WATERMARK, ARMOR, POTIONS)),
    FPS("Набор: FPS", EnumSet.of(WATERMARK, BOOST, LITE_FX));

    public final String title;
    private final EnumSet<Module> modules;

    Preset(String title, EnumSet<Module> modules) {
        this.title = title;
        this.modules = modules;
    }

    void apply() {
        for (Module m : Module.values()) if (this == FPS || !m.category.equals("Оптимизация")) m.enabled = modules.contains(m);
        Hud.notify(title + " — применён");
    }
}
