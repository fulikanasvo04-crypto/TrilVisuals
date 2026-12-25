package dev.tril.modules;

import java.util.ArrayList;
import java.util.List;

public final class Modules {
    public static final List<String> CATEGORIES = List.of("Visuals", "Utils", "Hud");
    public static final List<Module> ALL = new ArrayList<>();

    public static final Module LUME = add("Visuals", "Lume", false, "Светящиеся частицы вокруг вас", "Glowing motes around you").slider("Количество", "Amount", 24, 8, 60);

    public static final Module TARGET_ESP = add("Visuals", "TargetESP", true, "Маркер и эффекты вокруг видимой цели", "Marker and effects around visible target")
            .mode("mode", "Режим", "Mode", 2, new String[]{"Кольцо", "Души", "Ромб"}, new String[]{"Ring", "Souls", "Diamond"})
            .slider("speed", "Скорость", "Speed", 1.8f, 0.2f, 5.0f, 0.2f)
            .slider("size", "Размер %", "Size %", 100f, 40f, 200f, 5f)
            .color("color", "Цвет", "Color");

    public static final Module VIEW_MODEL = add("Visuals", "ViewModel", false, "Положение и размер рук от первого лица", "First-person hands position and scale")
            .slider("rx", "Правая X", "Right X", 0f, -1.5f, 1.5f, 0.05f)
            .slider("ry", "Правая Y", "Right Y", 0f, -1.5f, 1.5f, 0.05f)
            .slider("rz", "Правая Z", "Right Z", 0f, -1.5f, 1.5f, 0.05f)
            .slider("lx", "Левая X", "Left X", 0f, -1.5f, 1.5f, 0.05f)
            .slider("ly", "Левая Y", "Left Y", 0f, -1.5f, 1.5f, 0.05f)
            .slider("lz", "Левая Z", "Left Z", 0f, -1.5f, 1.5f, 0.05f)
            .slider("scale", "Размер %", "Scale %", 100f, 30f, 160f, 5f);

    public static final Module ITEM_SCROLLER = add("Visuals", "ItemScroller", true, "Быстрый перенос предметов Shift + колёсико/ЛКМ", "Fast item moving with Shift + wheel/LMB")
            .slider("delay", "Задержка", "Delay", 60f, 20f, 200f, 10f)
            .bool("wheel", "Колёсико", "Mouse wheel", true);

    public static final Module JUMP_CIRCLE = add("Visuals", "JumpCircle", true, "Волна в точке прыжка", "Wave where you jump");
    public static final Module TRAIL = add("Visuals", "Trail", false, "След за вами", "Trail behind you").slider("Длина", "Length", 20, 8, 40);
    public static final Module HIT_MARKER = add("Visuals", "HitMarker", true, "Крестик при ударе", "Cross on hit");
    public static final Module CROSSHAIR = add("Visuals", "Crosshair", false, "Свой прицел вместо ванильного", "Custom crosshair").slider("Размер", "Size", 5, 2, 12);
    public static final Module LOW_HP = add("Visuals", "LowHP", true, "Красная виньетка при малом здоровье", "Red vignette on low health").slider("HP", "HP", 8, 2, 16);
    public static final Module ZOOM = add("Visuals", "Zoom", true, "Плавное приближение на C", "Smooth zoom on C").slider("Кратность", "Factor", 4, 2, 8);

    public static final Module OPTIMIZATION = add("Utils", "Optimization", false, "Повышает FPS за счёт отключения эффектов", "Boosts FPS by disabling extra effects")
            .bool("particles", "Без частиц", "No particles", true)
            .bool("fire", "Без огня", "No fire overlay", true)
            .bool("weather", "Без погоды", "No weather", false)
            .slider("items", "Дальность дропа", "Drop dist", 32f, 8f, 64f, 4f);

    public static final Module AUTO_SWAP = add("Utils", "AutoSwap", false, "Легитный свап сферы, талисмана и тотема на G", "Legit swap of orb, talisman and totem on G")
            .mode("item1", "Предмет 1", "Item 1", 0, new String[]{"Сфера", "Талисман", "Тотем", "Яблоко"}, new String[]{"Orb", "Talisman", "Totem", "GApple"})
            .mode("item2", "Предмет 2", "Item 2", 2, new String[]{"Сфера", "Талисман", "Тотем", "Яблоко"}, new String[]{"Orb", "Talisman", "Totem", "GApple"})
            .slider("delay", "Задержка", "Delay", 75f, 40f, 200f, 5f)
            .bool("stop", "Остановка", "Stop move", true)
            .bool("hotbar", "Только хотбар", "Hotbar only", false)
            .bool("notify", "Уведомления", "Notify", true);

    public static final Module SPRINT = add("Utils", "AutoSprint", false, "Автобег при движении вперёд", "Sprints while moving forward");
    public static final Module KILL_MESSAGE = add("Utils", "KillMessage", false, "«gg» в чат после победы над игроком", "Sends gg after you defeat a player");
    public static final Module FRIENDS = add("Utils", "Friends", true, "Колёсико по игроку добавляет в друзья", "Middle click a player to add a friend");

    public static final Module WATERMARK = hud("WaterMark", "Ник, FPS, пинг и время", "Name, FPS, ping and time");
    public static final Module TARGET_HUD = hud("TargetHUD", "Информация о цели", "Target information");
    public static final Module BINDS = hud("HelperBinds", "Z, X, V выбирают трапку, перл, фейерверк в хотбаре", "Z, X, V select trap, pearl, rocket in hotbar");
    public static final Module POTIONS = hud("Potions", "Активные эффекты", "Active effects");
    public static final Module NEARBY = hud("NearBy", "Видимые игроки рядом", "Visible players nearby");
    public static final Module COOLDOWNS = hud("Cooldowns", "Перезарядка предметов", "Item cooldowns");
    public static final Module KEYCAPS = hud("KeyCaps", "Клавиши WASD и CPS мыши", "WASD keys and mouse CPS");
    public static final Module ARMOR = hud("ArmorHUD", "Прочность брони и предметов", "Armor and item durability");
    public static final Module INFO = hud("Info", "Координаты, сторона света, скорость", "Coordinates, facing, speed");
    public static final Module NOTIFY = hud("Notifications", "Уведомления клиента", "Client notifications");

    private static Module add(String category, String name, boolean on, String ru, String en) {
        Module m = new Module(category, name, on, ru, en);
        ALL.add(m);
        return m;
    }

    private static Module hud(String name, String ru, String en) {
        return add("Hud", name, true, ru, en).slider("Размер %", "Size %", 100, 70, 150);
    }
}
