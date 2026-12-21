package ru.gazyava.visuals;

/** Общие настройки: ползунки и переключатели. Значения всегда 0..1. */
public enum Opt {
    THICKNESS("Толщина линий", true, 0.33f),
    SPEED("Скорость анимации", true, 0.4f),
    OPACITY("HUD: плотность плашек (меньше = прозрачнее)", true, 0.65f),
    HUD_BLUR("HUD: размытие краёв", true, 0.6f),
    HUD_INTRO("HUD: анимация появления", false, 1f),
    HUD_SIZE("HUD: размер плашек", true, 0.4f),
    DEPTH("Объём эффектов", false, 1f),
    SHIMMER("Перелив цвета", false, 1f),
    HUE("Свой оттенок", true, 0.6f),
    SAT("Насыщенность", true, 0.55f),
    GRADIENT("Градиент эффектов", false, 0f),
    HUE2("Второй оттенок", true, 0.82f),
    WIND("Сила ветра", true, 0.35f),
    SOUNDS("Звуки меню", false, 1f),
    TOASTS("Уведомления", false, 1f),
    BLUR("Размытие фона (стекло)", false, 1f),
    COLUMN_MENU("Меню колонками (как в клиентах)", false, 1f),
    ARROW_SIZE("Стрелки: размер", true, 0.5f),
    ARROW_RADIUS("Стрелки: радиус от прицела", true, 0.5f),
    ARROW_RANGE("Стрелки: дальность 16–160 блоков", true, 0.3f),
    SPAWNER_RADIUS("Спавнеры: радиус 64–256 блоков", true, 0.33f);

    public final String title;
    public final boolean slider;
    public final float def;
    public float value;

    Opt(String title, boolean slider, float def) {
        this.title = title;
        this.slider = slider;
        this.def = def;
        this.value = def;
    }

    boolean on() { return value > 0.5f; }
    float range(float min, float max) { return min + (max - min) * value; }
}
