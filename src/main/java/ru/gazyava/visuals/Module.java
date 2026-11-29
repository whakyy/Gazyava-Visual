package ru.gazyava.visuals;

public enum Module {
    WATERMARK("HUD", "Водяной знак", "Название мода и FPS", true),
    ARRAY_LIST("HUD", "Список функций", "Включённые функции радугой справа", true),
    INFO("HUD", "Инфо-панель", "Координаты, направление, скорость", true),
    KEYSTROKES("HUD", "Клавиши", "WASD и пробел с подсветкой", true),
    TARGET("HUD", "Target HUD", "Имя и здоровье того, на кого смотришь", true),
    CROSSHAIR("Визуалы", "Неон-прицел", "Крутящиеся точки вокруг прицела", true),
    VIGNETTE("Визуалы", "Неон-рамка", "Свечение по краям экрана", false),
    LOW_HP("Визуалы", "Тревога HP", "Красная пульсация при низком здоровье", true),
    HALO("Эффекты", "Нимб", "Кольцо частиц над головой (вид F5)", false),
    AURA("Эффекты", "Аура", "Спираль частиц вокруг игрока", false),
    TRAIL("Эффекты", "След", "Искры за тобой при беге", false),
    MENU_SNOW("Меню", "Звёзды в меню", "Летящие частицы на фоне меню", true);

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
