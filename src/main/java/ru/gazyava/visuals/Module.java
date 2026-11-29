package ru.gazyava.visuals;

public enum Module {
    WATERMARK("HUD", "Водяной знак", "Название, FPS и пинг", true),
    ARRAY_LIST("HUD", "Список функций", "Включённые функции справа", true),
    INFO("HUD", "Инфо", "Координаты, направление, скорость", true),
    KEYSTROKES("HUD", "Клавиши", "WASD, мышь с CPS и пробел", true),
    TARGET("HUD", "Цель", "Имя и здоровье того, на кого смотришь", true),
    POTIONS("Визуалы", "Зелья", "Активные эффекты и сколько осталось", true),
    DEATH("Визуалы", "Точка смерти", "Расстояние до места смерти", true),
    CROSSHAIR("Визуалы", "Точка в прицеле", "Маленькая акцентная точка", false),
    LOW_HP("Визуалы", "Мало HP", "Мягкая красная кромка", true),
    JUMP_CIRCLE("Эффекты", "Круги прыжка", "Кольцо частиц при прыжке (лучше видно в F5)", true),
    HALO("Эффекты", "Нимб", "Кольцо над головой (вид F5)", false),
    AURA("Эффекты", "Аура", "Спираль вокруг игрока", false),
    TRAIL("Эффекты", "След", "Частицы за тобой при беге", false);

    public final String category, title, description;
    public boolean enabled;
    public float anim;

    Module(String category, String title, String description, boolean enabled) {
        this.category = category;
        this.title = title;
        this.description = description;
        this.enabled = enabled;
    }
}
