package ru.gazyava.visuals;


/** Размер хитбоксов игроков для прицела. */
public final class CombatAssist {
    private static final float[] HITBOX_MARGIN = {-0.1f, 0f, 0.15f, 0.3f, 0.6f};

    private CombatAssist() {}

    /** На сколько блоков с каждой стороны меняется хитбокс игроков (0, если модуль выключен). */
    public static float hitboxMargin() {
        return Module.HITBOX.enabled ? HITBOX_MARGIN[Module.HITBOX.mode] : 0f;
    }
}
