package dev.tril.modules;

import java.util.ArrayList;
import java.util.List;

public final class Modules {
    public static final List<String> CATEGORIES = List.of("Visuals", "Utils", "Hud");
    public static final List<Module> ALL = new ArrayList<>();

    public static final Module LUME = add("Visuals", "Particles", false, "Частицы при ударе и ходьбе", "Particles on hit and walk")
            .mode("mode", "Режим", "Mode", 0, new String[]{"При ударе", "При ходьбе", "Оба"}, new String[]{"On hit", "On walk", "Both"})
            .mode("shape", "Вид", "Shape", 0, new String[]{"Звезды", "Сферы", "Искры", "Снежинки"}, new String[]{"Stars", "Orbs", "Sparkles", "Snowflakes"})
            .slider("count", "Количество", "Amount", 24, 8, 60, 1)
            .slider("size", "Размер %", "Size %", 100, 40, 250, 5)
            .slider("glow", "Свечение %", "Glow %", 60, 0, 100, 5);
    public static final Module TARGET_ESP = esp();
    public static final Module HAND_SHADERS = add("Visuals", "HandShaders", false, "Неоновый шейдер и подсветка рук от первого лица", "Neon shader glow for first-person hands")
            .mode("mode", "Режим", "Mode", 0, new String[]{"Тема", "Перелив", "Пульс", "Кастом"}, new String[]{"Theme", "Chroma", "Pulse", "Custom"})
            .slider("alpha", "Яркость %", "Intensity %", 55, 15, 100, 1)
            .slider("speed", "Скорость", "Speed", 1.5f, 0.2f, 5f, 0.1f)
            .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 90, 0, 255, 1).slider("b", "B", "B", 180, 0, 255, 1);
    public static final Module SKY_SHADERS = add("Visuals", "SkyShaders", false, "Кастомное шейдерное небо и звёздный купол", "Custom shader sky and star dome")
            .mode("mode", "Режим", "Mode", 0, new String[]{"Градиент", "Космос", "Закат", "Кастом"}, new String[]{"Gradient", "Cosmos", "Sunset", "Custom"})
            .slider("alpha", "Яркость %", "Brightness %", 65, 15, 100, 1)
            .slider("stars", "Звёзды", "Stars", 90, 0, 250, 1)
            .slider("r", "R", "R", 120, 0, 255, 1).slider("g", "G", "G", 60, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1);
    public static final Module COSMETICS = add("Visuals", "Cosmetics", false, "3D-косметика на игроке", "3D cosmetics on your player")
            .toggle("halo", "Нимб", "Halo", true).toggle("cape", "Плащ", "Cape", true).toggle("wings", "Крылья", "Wings", true)
            .mode("wingmode", "Тип крыльев", "Wing style", 0, new String[]{"Ангельские", "Демонические", "Неоновые"}, new String[]{"Angel", "Demon", "Neon"})
            .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"})
            .slider("r", "R", "R", 170, 0, 255, 1).slider("g", "G", "G", 90, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1)
            .slider("size", "Размер %", "Size %", 100, 50, 160, 1).toggle("first", "От первого лица", "Show in first person", false);
    public static final Module JUMP_CIRCLE = jumpCircle();
    public static final Module TRAIL = trail();
    public static final Module HIT_MARKER = hitMarker();
    public static final Module CROSSHAIR = crosshair();
    public static final Module LOW_HP = add("Visuals", "LowHP", true, "Красная виньетка при малом здоровье", "Red vignette on low health").slider("hp", "HP", "HP", 8, 2, 16, 1);
    public static final Module ZOOM = add("Visuals", "Zoom", true, "Плавное приближение на C", "Smooth zoom on C").slider("factor", "Кратность", "Factor", 4, 2, 8, 1);

    public static final Module VIEW_MODEL = add("Visuals", "ViewModel", false, "Изменяет положение и размер рук и предметов от первого лица", "Moves and scales first person hands")
            .slider("rx", "Правая X", "Right X", 0, -2, 2, 0.05f).slider("ry", "Правая Y", "Right Y", 0, -2, 2, 0.05f).slider("rz", "Правая Z", "Right Z", 0, -2, 2, 0.05f)
            .slider("lx", "Левая X", "Left X", 0, -2, 2, 0.05f).slider("ly", "Левая Y", "Left Y", 0, -2, 2, 0.05f).slider("lz", "Левая Z", "Left Z", 0, -2, 2, 0.05f)
            .slider("size", "Размер %", "Size %", 100, 10, 200, 1);
    public static final Module ITEM_SCROLLER = add("Visuals", "ItemScroller", false, "Позволяет быстро перемещать предметы в инвентаре зажатием мыши и колесиком", "Move items quickly with mouse drag and wheel")
            .slider("delay", "Задержка, мс", "Delay, ms", 80, 30, 200, 5).toggle("wheel", "Колесико мыши", "Mouse wheel", true);

    public static final Module HITBOX = hitbox();

    public static final Module SWING = add("Visuals", "SwingAnimation", false, "Своя анимация удара", "Custom swing animation")
            .mode("mode", "Режим", "Mode", 0, new String[]{"Плавный", "Блок-хит", "Сбоку", "Крутилка"}, new String[]{"Smooth", "BlockHit", "Swipe", "Spin"})
            .slider("speed", "Скорость", "Speed", 1f, 0.3f, 3f, 0.1f)
            .slider("power", "Сила %", "Power %", 100, 20, 200, 5)
            .toggle("sword", "Только с мечом", "Only sword", true);

    public static final Module SPRINT = add("Utils", "AutoSprint", false, "Автобег при движении вперед", "Sprints while moving forward");
    public static final Module KILL_MESSAGE = add("Utils", "KillMessage", false, "«gg» в чат после победы над игроком", "Sends gg after you defeat a player");
    public static final Module FRIENDS = add("Utils", "Friends", true, "Колесико по игроку добавляет в друзья", "Middle click a player to add a friend");
    public static final Module OPTIMIZATION = add("Utils", "Optimization", false, "Оптимизирует FPS за счет отключения лишних эффектов и частиц", "Boosts FPS by disabling effects and particles")
            .toggle("particles", "Без частиц", "No particles", true).toggle("fire", "Без огня на экране", "No fire overlay", true)
            .toggle("weather", "Без погоды", "No weather", true).toggle("shadows", "Без теней существ", "No entity shadows", true)
            .slider("drops", "Дальность дропа", "Drop distance", 32, 5, 64, 1);
    public static final Module AUTO_SWAP = add("Utils", "AutoSwap", false, "Легитный свап шара/сферы, талисмана и тотема по бинду с имитацией действий игрока", "Swaps sphere, talisman or totem on a key")
            .mode("first", "Предмет 1", "Item 1", 0, new String[]{"Сфера/Шар", "Талисман", "Тотем", "Зол. яблоко"}, new String[]{"Sphere", "Talisman", "Totem", "Golden apple"})
            .mode("second", "Предмет 2", "Item 2", 0, new String[]{"Тотем", "Талисман", "Сфера/Шар", "Зол. яблоко"}, new String[]{"Totem", "Talisman", "Sphere", "Golden apple"})
            .key("bind", "Клавиша свапа", "Swap key").slider("delay", "Задержка, мс", "Delay, ms", 80, 40, 200, 5)
            .toggle("stop", "Остановка при свапе", "Stop while swapping", true).toggle("hotbar", "Только из хотбара", "Hotbar only", false)
            .toggle("notify", "Уведомления", "Notifications", true);

    public static final Module ELYTRA_SWAP = add("Utils", "ElytraSwap", false, "Свап нагрудника и элитр строго по бинду", "Swaps chestplate and elytra on a key")
            .key("bind", "Клавиша свапа", "Swap key")
            .slider("delay", "Задержка, мс", "Delay, ms", 80, 30, 200, 5)
            .toggle("notify", "Уведомления", "Notifications", true);
    public static final Module PEARL = pearl();
    public static final Module NAME_PROTECT = add("Utils", "NameProtect", false, "Визуальная замена ника на клиенте", "Hides names on your screen")
            .mode("mode", "Имя", "Name", 0, new String[]{"TrilUser", "Hidden", "Streamer"}, new String[]{"TrilUser", "Hidden", "Streamer"})
            .toggle("friends", "Скрывать друзей", "Hide friends", true);
    public static final Module AUTO_RESPAWN = add("Utils", "AutoRespawn", false, "Автоматическое возрождение после смерти", "Respawns you after death")
            .slider("delay", "Задержка, мс", "Delay, ms", 500, 0, 1000, 50);

    public static final Module WATERMARK = hud("WaterMark", "Ник, FPS, пинг и время", "Name, FPS, ping and time");
    public static final Module TARGET_HUD = hud("TargetHUD", "Информация о цели", "Target information");
    public static final Module BINDS = hud("HelperBinds", "Z, X, V выбирают трапку, перл, фейерверк в хотбаре", "Z, X, V select trap, pearl, rocket in hotbar");
    public static final Module POTIONS = hud("Potions", "Активные эффекты", "Active effects");
    public static final Module NEARBY = hud("NearBy", "Видимые игроки рядом", "Visible players nearby");
    public static final Module COOLDOWNS = hud("Cooldowns", "Перезарядка предметов", "Item cooldowns");
    public static final Module ARMOR = hud("Armor", "Прочность брони", "Armor durability");
    public static final Module INFO = hud("Info", "Координаты и скорость", "Coordinates and speed");
    public static final Module NOTIFY = hud("Notifications", "Уведомления о событиях", "Event notifications");
    public static final Module KEYCAPS = hud("KeyCaps", "Отображение нажатых клавиш", "Pressed keys overlay");

    private static Module esp() {
        Module m = add("Visuals", "TargetESP", true, "Подсветка текущей цели", "Highlights current target")
                .mode("mode", "Режим", "Mode", 0, new String[]{"Кольцо", "Души", "Ромб", "Цепи", "Молнии", "Атом", "Спираль", "Руны", "Куб"},
                        new String[]{"Ring", "Souls", "Diamond", "Chains", "Lightning", "Atom", "Helix", "Sigil", "Box"})
                .slider("speed", "Скорость", "Speed", 1.5f, 0, 5, 0.1f)
                .slider("size", "Размер %", "Size %", 100, 30, 200, 1)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Кастом", "Перелив"}, new String[]{"Theme", "Custom", "Chroma"}) // new values go last: the index is saved
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 100, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 1;
        return m;
    }

    private static Module hitbox() {
        Module m = add("Visuals", "CustomHitBox", false, "Кастомные хитбоксы целей и сущностей", "Custom entity hitboxes")
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"})
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 100, 0, 255, 1).slider("b", "B", "B", 40, 0, 255, 1)
                .slider("fill", "Заливка %", "Fill alpha %", 12, 0, 100, 1)
                .slider("width", "Толщина линий", "Line width", 1.5f, 0.5f, 5, 0.5f)
                .toggle("hurt", "Краснеть при ударе", "Red on hit", true)
                .toggle("players", "Игроки", "Players", true).toggle("mobs", "Мобы", "Mobs", true);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 2;
        return m;
    }

    private static Module jumpCircle() {
        Module m = add("Visuals", "JumpCircle", true, "Волна в точке прыжка", "Wave where you jump")
                .mode("mode", "Режим", "Mode", 0, new String[]{"Неон", "Двойной", "Звезда"}, new String[]{"Neon", "Double", "Star"})
                .slider("radius", "Радиус", "Radius", 1.6f, 0.5f, 4f, 0.1f)
                .slider("speed", "Скорость", "Speed", 1f, 0.3f, 3f, 0.1f)
                .slider("width", "Толщина", "Thickness", 3, 1, 8, 0.5f)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"});
        return rgb(m, 2);
    }

    private static Module trail() {
        Module m = add("Visuals", "Trail", false, "След за вами", "Trail behind you")
                .slider("length", "Длина", "Length", 20, 8, 40, 1) // must stay first: v() is the length
                .mode("mode", "Стиль", "Style", 0, new String[]{"Неон", "Линия", "Частицы", "Пунктир"}, new String[]{"Neon", "Line", "Particles", "Dashed"})
                .slider("width", "Толщина", "Width", 4, 1, 10, 0.5f)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"});
        return rgb(m, 2);
    }

    private static Module hitMarker() {
        Module m = add("Visuals", "HitMarker", true, "Отметка при ударе", "Marker on hit")
                .mode("mode", "Режим", "Mode", 0, new String[]{"Классика", "Круг", "Звезда"}, new String[]{"Classic", "Ring", "Star"})
                .slider("size", "Размер", "Size", 10, 5, 30, 1)
                .slider("time", "Длительность, мс", "Duration, ms", 300, 100, 800, 25)
                .mode("color", "Цвет", "Color", 1, new String[]{"Тема", "Белый", "Красный при крите", "Кастом"}, new String[]{"Theme", "White", "Red on crit", "Custom"});
        return rgb(m, 3);
    }

    private static Module crosshair() {
        Module m = add("Visuals", "Crosshair", false, "Свой прицел вместо ванильного", "Custom crosshair")
                .slider("size", "Размер", "Size", 5, 2, 12, 1) // id "main": keeps saved configs
                .mode("mode", "Стиль", "Style", 0, new String[]{"Крест", "Круг", "Точка", "Динамичный"}, new String[]{"Cross", "Circle", "Dot", "Dynamic"})
                .slider("gap", "Зазор", "Gap", 3, 0, 10, 0.5f)
                .slider("thick", "Толщина", "Thickness", 1.6f, 0.5f, 4, 0.1f)
                .toggle("outline", "Обводка", "Outline", true)
                .toggle("cooldown", "Показывать кулдаун удара", "Show attack cooldown", true)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Белый", "Кастом"}, new String[]{"Theme", "White", "Custom"});
        return rgb(m, 2);
    }

    /** R, G, B sliders that show up only while the colour mode is "custom". */
    private static Module rgb(Module m, int customIndex) {
        m.slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 100, 0, 255, 1).slider("b", "B", "B", 40, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == customIndex;
        return m;
    }

    private static Module pearl() {
        Module m = add("Utils", "MiddleClickPearl", false, "Бросок эндер-перла по нажатию кнопки", "Throws an ender pearl on a key")
                .key("bind", "Клавиша перла", "Pearl key")
                .slider("delay", "Задержка возврата, мс", "Return delay, ms", 150, 50, 500, 10)
                .toggle("notify", "Уведомления", "Notifications", true);
        m.get("bind").value = 2; // middle mouse button
        return m;
    }

    private static Module hud(String name, String ru, String en) {
        return add("Hud", name, true, ru, en).slider("size", "Размер %", "Size %", 100, 70, 150, 1);
    }

    private static Module add(String category, String name, boolean enabled, String ru, String en) {
        Module m = new Module(category, name, enabled, ru, en);
        ALL.add(m);
        return m;
    }
}
