package dev.tril.modules;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class Modules {
    public static final List<String> CATEGORIES = List.of("Visuals", "Utils", "Hud");
    public static final List<Module> ALL = new ArrayList<>();

    public static final Module LUME = lume();
    public static final Module TARGET_ESP = esp();
    public static final Module HAND_SHADERS = handShaders();
    public static final Module SKY_SHADERS = skyShaders();
    public static final Module COSMETICS = cosmetics();
    public static final Module KILL_EFFECT = killEffect();
    public static final Module BLOCK_OVERLAY = blockOverlay();
    public static final Module FIRE_FLY = fireFly();
    public static final Module JUMP_CIRCLE = jumpCircle();
    public static final Module TRAIL = trail();
    public static final Module HIT_MARKER = hitMarker();
    public static final Module CROSSHAIR = crosshair();
    public static final Module NO_RENDER = add("Visuals", "NoRender", false, "Отключает лишние эффекты на экране", "Hides distracting visual effects")
            .toggle("particles", "Частицы", "Particles", true)
            .toggle("fire", "Огонь на экране", "Screen fire", true)
            .toggle("explosions", "Взрывы", "Explosions", true)
            .toggle("weather", "Погода", "Weather", true)
            .toggle("fog", "Туман", "Fog", true)
            .toggle("hurtcam", "Тряска камеры от урона", "Hurt camera", true)
            .toggle("falling", "Падающие блоки", "Falling blocks", true)
            .toggle("items", "Выброшенные предметы", "Dropped items", true);
    public static final Module LOW_HP = add("Visuals", "LowHP", true, "Красная виньетка при малом здоровье", "Red vignette on low health").slider("hp", "HP", "HP", 8, 2, 16, 1);
    public static final Module ZOOM = add("Visuals", "Zoom", true, "Плавное приближение на C", "Smooth zoom on C").slider("factor", "Кратность", "Factor", 4, 2, 8, 1);
    public static final Module FREELOOK = freelook();
    public static final Module FULLBRIGHT = fullbright();

    public static final Module VIEW_MODEL = add("Visuals", "ViewModel", false, "Изменяет положение и размер рук и предметов от первого лица", "Moves and scales first person hands")
            .slider("rx", "Правая X", "Right X", 0, -2, 2, 0.05f).slider("ry", "Правая Y", "Right Y", 0, -2, 2, 0.05f).slider("rz", "Правая Z", "Right Z", 0, -2, 2, 0.05f)
            .slider("lx", "Левая X", "Left X", 0, -2, 2, 0.05f).slider("ly", "Левая Y", "Left Y", 0, -2, 2, 0.05f).slider("lz", "Левая Z", "Left Z", 0, -2, 2, 0.05f)
            .slider("size", "Размер %", "Size %", 100, 10, 200, 1)
            .toggle("skullFix", "Фикс шаров/голов", "Fix spheres/heads", true)
            .slider("skullHeight", "Высота шара/головы", "Sphere/Head Y", 0f, -0.4f, 0.6f, 0.05f);
    public static final Module ITEM_SCROLLER = add("Visuals", "ItemScroller", false, "Позволяет быстро перемещать предметы в инвентаре зажатием мыши и колесиком", "Move items quickly with mouse drag and wheel")
            .slider("delay", "Задержка, мс", "Delay, ms", 80, 30, 200, 5).toggle("wheel", "Колесико мыши", "Mouse wheel", true);

    public static final Module HITBOX = hitbox();

    public static final Module SWING = add("Visuals", "SwingAnimation", false, "Своя плавная анимация удара", "Custom smooth swing animation")
            .mode("mode", "Режим", "Mode", 0,
                    new String[]{"Плавный", "Блок-хит", "Сбоку", "Крутилка", "Рассечение", "Скольжение", "Дуга"},
                    new String[]{"Smooth", "BlockHit", "Swipe", "Spin", "Slash", "Glide", "Fountain"})
            .slider("speed", "Скорость", "Speed", 1f, 0.3f, 3f, 0.1f)
            .slider("power", "Сила %", "Power %", 100, 20, 200, 5)
            .toggle("sword", "Только с мечом", "Only sword", true);

    public static final Module SPRINT = add("Utils", "AutoSprint", false, "Автобег при движении вперед", "Sprints while moving forward");
    public static final Module KILL_MESSAGE = killMessage();
    public static final Module FRIENDS = add("Utils", "Friends", true, "Колесико по игроку добавляет в друзья", "Middle click a player to add a friend");
    public static final Module OPTIMIZATION = add("Utils", "Optimization", false, "Максимальный буст FPS на слабых ПК без потери видимости PvP", "Max FPS boost for weak PCs without hurting PvP clarity")
            .toggle("particles", "Без ванильных частиц", "No vanilla particles", true)
            .toggle("keep_crits", "Оставлять криты", "Keep crit particles", true)
            .toggle("fire", "Без огня и оверлеев", "No fire & overlays", true)
            .toggle("weather", "Без погоды", "No weather", true)
            .toggle("shadows", "Без теней сущностей", "No entity shadows", true)
            .toggle("falling", "Без песка / стендов", "No falling / stands", true)
            .toggle("fog", "Без тумана", "No fog", true)
            .slider("drops", "Дальность дропа", "Drop distance", 32, 5, 64, 1)
            .slider("entities", "Дальность сущностей", "Entity distance", 48, 12, 96, 2)
            .toggle("unfocused_fps", "Лимит FPS без фокуса", "Unfocused FPS limit", true);

    public static final Module AUTO_COMMAND = add("Utils", "AutoCommand", false, "3 слота команд по биндам на клавиши", "3 quick command slots bound to keys")
            .text("cmd1", "Команда 1", "Command 1", "/spawn", 64)
            .key("key1", "Бинд 1", "Bind 1")
            .text("cmd2", "Команда 2", "Command 2", "/home", 64)
            .key("key2", "Бинд 2", "Bind 2")
            .text("cmd3", "Команда 3", "Command 3", "/ec", 64)
            .key("key3", "Бинд 3", "Bind 3")
            .toggle("notify", "Уведомления", "Notifications", true);

    public static final Module DEATH_COORDS = add("Utils", "DeathCoords", true, "Вывод координат смерти X, Y, Z в чат", "Prints death coordinates X, Y, Z in chat");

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

    public static final Module DAMAGE_POP = damagePop();
    public static final Module SPEED_LINES = speedLines();
    public static final Module COMPASS = add("Utils", "Compass", false, "Стеклянный компас сверху со сторонами света и градусами", "Sleek glass top compass with cardinal directions and degrees")
            .slider("width", "Ширина", "Width", 280, 180, 420, 10)
            .slider("y", "Отступ сверху", "Top offset", 10, 4, 80, 2)
            .slider("alpha", "Прозрачность %", "Opacity %", 82, 25, 100, 1)
            .toggle("deg", "Показывать градусы", "Show degrees", true);
    public static final Module HIT_FLASH = hitFlash();
    public static final Module AMBIENCE = ambience();
    public static final Module SESSION_STATS = add("Utils", "SessionStats", false, "Статистика сессии: время, убийства, удары, криты и серии", "Session stats: playtime, kills, hits, crits and killstreaks")
            .toggle("hud", "Показывать карточку", "Show HUD card", true)
            .toggle("toasts", "Тосты серий убийств", "Killstreak toasts", true)
            .slider("size", "Размер %", "Size %", 100, 70, 140, 1);
    public static final Module QUICK_COORDS = add("Utils", "QuickCoords", false, "Копирует координаты XYZ и направление по бинду", "Copies formatted XYZ coords and facing direction on a key")
            .key("bind", "Клавиша", "Hotkey")
            .toggle("copy", "Копировать в буфер", "Copy to clipboard", true)
            .toggle("send", "Отправлять в чат сервера", "Send to server chat", false)
            .toggle("notify", "Уведомления", "Notifications", true);

    public static final Module FT_HELPER = ftHelper();
    public static final Module AUC_HELPER = add("Utils", "AucHelper", false,
            "Цены на аукционе: подсветка лотов и проверка предмета в руке",
            "Auction prices: lot highlighting and held item check")
            .toggle("highlight", "Подсветка лотов", "Highlight lots", true)
            .toggle("tooltip", "Цены в подсказке", "Prices in tooltip", true)
            .key("price", "Узнать цену в руке", "Check held price")
            .toggle("search", "Авто-поиск /ah search", "Auto /ah search", false);

    public static final Module WATERMARK = hud("WaterMark", "Стеклянный логотип TrilVisuals, ник, FPS, пинг, время и IP", "TrilVisuals glass logo, name, FPS, ping, time and IP")
            .toggle("nick", "Ник", "Nickname", true)
            .toggle("fps", "FPS", "FPS", true)
            .toggle("ping", "Пинг", "Ping", true)
            .toggle("time", "Время", "Time", true)
            .toggle("ip", "IP сервера", "Server IP", false);
    public static final Module TARGET_HUD = hud("TargetHUD", "Информация о цели", "Target information")
            .mode("mode", "Режим", "Mode", 0,
                    new String[]{"Обычный", "Круглый", "Стекло", "Неон", "Compact Card", "Modern Glass+"},
                    new String[]{"Default", "Circle", "Modern Glass", "Neon Minimal", "Compact Card", "Modern Glass+"});
    public static final Module CRYSTAL_EFFECT = crystalEffect();
    public static final Module CUSTOM_ENCHANT = customEnchant();
    public static final Module CUSTOM_HIT_COLOR = customHitColor();
    public static final Module CUSTOM_WORLD = customWorld();
    public static final Module COOLDOWN_TIMER = cooldownTimer();
    public static final Module BETTER_MC = betterMc();
    public static final Module ASPECT_RATIO = add("Visuals", "AspectRatio", false,
            "Растягивает соотношение сторон мира (как в CS/PvP)", "Stretches the world aspect ratio")
            .slider("ratio", "Соотношение", "Ratio", 1.33f, 0.80f, 2.20f, 0.01f);
    public static final Module KILL_SOUND = killSound();
    public static final Module TOTEM_EFFECTS = totemEffects();
    public static final Module TOTEM_BAR = hud("TotemBar",
            "Стильный индикатор количества тотемов над хотбаром",
            "Modern NanoVG totem counter above the hotbar")
            .toggle("hideZero", "Скрывать при 0", "Hide at 0", false)
            .toggle("pulse", "Пульсация при 1 тотеме", "Pulse at 1 totem", true);
    public static final Module FAST_PLACE = add("Utils", "FastPlace", false,
            "Убирает задержку при установке блоков", "Removes block placement delay")
            .slider("delay", "Задержка (тики)", "Delay (ticks)", 0, 0, 4, 1)
            .toggle("blocksOnly", "Только блоки", "Blocks only", true);
    public static final Module AUTO_SPEC = autoSpec();
    public static final Module AUTO_SWAP = autoSwap();
    public static final Module COMMAND_HIDER = add("Utils", "CommandHider", true,
            "Скрывает пароли в командах /login, /reg, /changepass",
            "Masks passwords in /login, /reg, /changepass")
            .mode("char", "Символ", "Mask char", 0,
                    new String[]{"Точка •", "Звёздочка *"},
                    new String[]{"Dot •", "Asterisk *"});
    public static final Module CHEST_FARM = chestFarm();
    public static final Module BINDS = hud("HelperBinds", "Z, X, V выбирают трапку, перл, фейерверк в хотбаре", "Z, X, V select trap, pearl, rocket in hotbar");
    public static final Module POTIONS = hud("Potions", "Активные эффекты", "Active effects");
    public static final Module NEARBY = hud("NearBy", "Видимые игроки рядом", "Visible players nearby");
    public static final Module COOLDOWNS = hud("Cooldowns", "Перезарядка предметов", "Item cooldowns");
    public static final Module ARMOR = hud("Armor", "Прочность брони", "Armor durability");
    public static final Module INFO = hud("Info", "Координаты и скорость", "Coordinates and speed");
    public static final Module NOTIFY = hud("Notifications", "Уведомления о событиях", "Event notifications");
    public static final Module KEYCAPS = hud("KeyCaps", "Отображение нажатых клавиш", "Pressed keys overlay");

    private static Module ftHelper() {
        Module m = add("Utils", "FtHelper", false, "Бинды расходников, траектория перла, зоны предметов и кулдауны",
                "Consumable binds, pearl path, item zones and cooldowns")
                .key("dust", "Явная пыль", "Revealing dust")
                .key("disorient", "Дезориентация", "Disorientation")
                .key("trap", "Трапка", "Trap")
                .key("plast", "Пласт", "Layer")
                .slider("back", "Возврат слота, тики", "Slot return, ticks", 1, 1, 2, 1)
                .toggle("notify", "Уведомления", "Notifications", true)
                .toggle("trajectory", "Траектория перла", "Pearl trajectory", true)
                .slider("width", "Толщина линии", "Line width", 2f, 1f, 4f, 0.5f)
                .toggle("trapzone", "Зона трапки / пласта", "Trap / layer zone", true)
                .mode("size", "Размер зоны", "Zone size", 0, new String[]{"3x3", "5x5"}, new String[]{"3x3", "5x5"})
                .toggle("disozone", "Зона дезориентации", "Disorientation zone", true)
                .slider("radius", "Радиус, блоки", "Radius, blocks", 10, 3, 15, 1)
                .toggle("cooldowns", "Кулдауны", "Cooldowns", true);
        m.get("width").visible = () -> m.get("trajectory").on();
        m.get("size").visible = () -> m.get("trapzone").on();
        m.get("radius").visible = () -> m.get("disozone").on();
        return m;
    }

    private static Module handShaders() {
        Module m = add("Visuals", "HandShaders", false, "Неоновый шейдер, контур и блики на руках от первого лица", "Neon shader, rim glow and sparkles for first-person hands")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Тема", "Перелив", "Пульс", "Неон-контур", "Звёздный", "Кастом", "Сияние", "Голограмма",
                                "Nothing", "Заливка", "Шейдер", "Зеркало", "Шейдер + Зеркало"},
                        new String[]{"Theme", "Chroma", "Pulse", "Neon Rim", "Starlight", "Custom", "Aurora", "Hologram",
                                "Nothing", "Fill", "Shader", "Mirror", "Shader + Mirror"})
                .slider("speed", "Скорость", "Speed", 1.5f, 0.2f, 5f, 0.1f)
                .slider("glow", "Сила свечения", "Glow strength", 85, 0, 150, 5)
                .slider("alpha", "Прозрачность %", "Opacity %", 65, 15, 100, 1)
                .toggle("autoTheme", "Авто цвет под тему", "Auto theme color", true)
                .toggle("autoItem", "Авто цвет под предмет", "Auto item color", false)
                .toggle("glowEnabled", "Глов", "Glow", true)
                .toggle("outline", "Обводка", "Outline", false)
                .slider("outlineWidth", "Толщина обводки", "Outline width", 2.0f, 1.0f, 5.0f, 0.1f)
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 90, 0, 255, 1).slider("b", "B", "B", 180, 0, 255, 1);
        m.get("outlineWidth").visible = () -> m.get("outline").on();
        for (String id : new String[]{"r", "g", "b"}) {
            m.get(id).visible = () -> m.get("mode").index() == 5 || (!m.get("autoTheme").on() && !m.get("autoItem").on());
        }
        return m;
    }

    private static Module skyShaders() {
        Module m = add("Visuals", "SkyShaders", false, "Атмосферное небо, космос, закат, сияние и падающие звёзды", "Atmospheric sky dome with cosmos, sunset, aurora and meteors")
                .mode("mode", "Режим", "Mode", 1,
                        new String[]{"Градиент", "Космос", "Закат", "Сияние", "Кастом", "Сакура-закат"},
                        new String[]{"Theme", "Deep Space", "Sunset", "Aurora", "Custom", "Sakura Dusk"})
                .slider("alpha", "Яркость %", "Brightness %", 80, 15, 100, 1)
                .slider("stars", "Звёзды", "Star count", 180, 0, 320, 5)
                .slider("starBright", "Яркость звёзд", "Star glow %", 95, 10, 150, 5)
                .slider("speed", "Скорость неба", "Sky speed", 1.0f, 0.1f, 3.0f, 0.1f)
                .toggle("shooting", "Падающие звёзды", "Shooting stars", true)
                .toggle("fogTint", "Окрас тумана", "Horizon fog tint", true)
                .slider("r", "R", "R", 120, 0, 255, 1).slider("g", "G", "G", 60, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("mode").index() == 4;
        return m;
    }

    private static Module cosmetics() {
        Module m = add("Visuals", "Cosmetics", false, "3D-косметика: крылья, шапки, аксессуары и плащ", "3D cosmetics: wings, hats, accessories and cape")
                .mode("wing", "Крылья", "Wings", 1,
                        new String[]{"Выкл", "Ангельские", "Демонические", "Кибер", "Драконьи", "Бабочка"},
                        new String[]{"Off", "Angel", "Demon", "Cyber", "Dragon", "Butterfly"})
                .mode("head", "Шапка", "Hat", 2,
                        new String[]{"Выкл", "Китайская шляпа", "Нимб", "Рожки", "Корона", "Кошачьи ушки"},
                        new String[]{"Off", "China Hat", "Halo", "Horns", "Crown", "Cat Ears"})
                .mode("halomode", "Вид нимба", "Halo style", 0,
                        new String[]{"Кольцо", "Корона", "Двойной", "Аура-звёзды", "Солнечный"},
                        new String[]{"Ring", "Crown", "Double", "Star Aura", "Solar"})
                .mode("acc", "Аксессуар", "Accessory", 1,
                        new String[]{"Выкл", "Мини-кристалл", "Огонь и лёд", "Катана", "Питомец-сфера"},
                        new String[]{"Off", "Mini Crystal", "Fire & Ice", "Katana", "Orb Pet"})
                .toggle("cape", "Плащ", "Cape", false)
                .mode("capemode", "Стиль плаща", "Cape style", 1,
                        new String[]{"Градиент", "Звёздный", "Туманность"},
                        new String[]{"Gradient", "Starlight", "Nebula"})
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"})
                .slider("r", "R", "R", 170, 0, 255, 1).slider("g", "G", "G", 90, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1)
                .slider("size", "Размер %", "Size %", 100, 50, 160, 1)
                .slider("speed", "Скорость анимации %", "Animation speed %", 100, 20, 250, 5)
                .toggle("first", "От первого лица", "Show in first person", false);
        m.get("halomode").visible = () -> m.get("head").index() == 2;
        m.get("capemode").visible = () -> m.get("cape").on();
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 2;
        return m;
    }

    private static Module killMessage() {
        Module m = add("Utils", "KillMessage", false, "Автосообщение в чат после победы над игроком", "Sends a message after defeating a player")
                .mode("mode", "Стиль", "Style", 0,
                        new String[]{"Классика", "Токсик / Флекс", "Кастом"},
                        new String[]{"Classic", "Flex / Toxic", "Custom"})
                .text("custom", "Шаблон ({name})", "Template ({name})", "gg {name}! | TrilVisuals", 96)
                .toggle("no_friends", "Не писать друзьям", "Ignore friends", true);
        m.get("custom").visible = () -> m.get("mode").index() == 2;
        return m;
    }

    private static Module lume() {
        Module m = add("Visuals", "Particles", false, "Неоновые частицы с оптическим свечением при ударе и ходьбе", "Additive glowing particles on hit and walk")
                .mode("mode", "Режим", "Mode", 0, new String[]{"При ударе", "При ходьбе", "Оба"}, new String[]{"On hit", "On walk", "Both"})
                .mode("shape", "Вид", "Shape", 0,
                        new String[]{"Звёзды", "Сферы", "Искры", "Снежинки", "Сакура", "Сердца", "Кристаллы"},
                        new String[]{"Stars", "Orbs", "Sparks", "Snowflakes", "Sakura", "Hearts", "Crystals"})
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Перелив", "Сакура", "Кастом"},
                        new String[]{"Theme", "Chroma", "Sakura", "Custom"})
                .slider("count", "Количество", "Amount", 28, 8, 70, 1)
                .slider("size", "Размер %", "Size %", 110, 40, 250, 5)
                .slider("glow", "Свечение %", "Glow %", 85, 0, 150, 5);
        return rgb(m, 3);
    }

    private static Module killEffect() {
        Module m = add("Visuals", "KillEffect", true, "Зрелищный эффект на месте смерти противника", "Visual effect where an enemy dies")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Дрон", "Молния", "Вознесение", "Салют", "Вихрь"},
                        new String[]{"Drone", "Lightning", "Ascension", "Firework", "Vortex"})
                .slider("scale", "Размер %", "Scale %", 105, 60, 180, 5)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"});
        return rgb(m, 2);
    }

    private static Module blockOverlay() {
        Module m = add("Visuals", "BlockOverlay", false, "Кастомная и шейдерная подсветка блока под прицелом", "Custom and shader highlight for targeted block")
                .mode("mode", "Режим", "Mode", 2,
                        new String[]{"Контур", "Заливка + Контур", "Шейдер: Градиент", "Шейдер: Перелив", "Шейдер: Пульс", "Шейдер: Голограмма"},
                        new String[]{"Outline", "Fill + Outline", "Shader: Gradient", "Shader: Chroma", "Shader: Pulse", "Shader: Hologram"})
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Кастом"}, new String[]{"Theme", "Custom"})
                .slider("r", "R", "R", 120, 0, 255, 1).slider("g", "G", "G", 200, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1)
                .slider("fill", "Заливка %", "Fill Alpha %", 24, 0, 100, 1)
                .slider("width", "Толщина линий", "Line Width", 2.0f, 0.5f, 5.0f, 0.5f)
                .slider("speed", "Скорость шейдера", "Shader Speed", 1.5f, 0.2f, 4.0f, 0.1f)
                .toggle("brackets", "Угловые скобки", "Corner brackets", true);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 1;
        return m;
    }

    private static Module fireFly() {
        Module m = add("Visuals", "FireFly", false, "Атмосферные светлячки со шлейфом вокруг игрока", "Ambient glowing fireflies drifting around you")
                .slider("count", "Количество", "Count", 40, 15, 100, 1)
                .slider("radius", "Радиус спавна", "Spawn Radius", 8, 3, 14, 0.5f)
                .slider("size", "Размер", "Size", 100, 50, 200, 5)
                .slider("speed", "Скорость полёта", "Flight Speed", 1.0f, 0.3f, 3.0f, 0.1f)
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Тёплый золотой", "Перелив", "Кастом"},
                        new String[]{"Theme", "Warm Gold", "Chroma", "Custom"});
        return rgb(m, 3);
    }

    private static Module esp() {
        Module m = add("Visuals", "TargetESP", true, "Подсветка текущей цели", "Highlights current target")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Кольцо", "Души", "Ромб", "Цепи", "Молнии", "Атом", "Спираль", "Руны", "Куб",
                                "Крылья", "Корона", "Сакура", "Призраки", "Портал", "Созвездие",
                                "Вихрь", "Сферы", "Прицел"},
                        new String[]{"Ring", "Souls", "Diamond", "Chains", "Lightning", "Atom", "Helix", "Sigil", "Box",
                                "Wings", "Crown", "Sakura", "Ghosts", "Portal", "Constellation",
                                "Vortex", "Orbitals", "Reticle"})
                .slider("speed", "Скорость", "Speed", 1.5f, 0, 5, 0.1f)
                .slider("size", "Размер %", "Size %", 100, 30, 200, 1)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Кастом", "Перелив"}, new String[]{"Theme", "Custom", "Chroma"})
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 100, 0, 255, 1).slider("b", "B", "B", 255, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 1;
        return m;
    }

    private static Module hitbox() {
        Module m = add("Visuals", "CustomHitBox", false, "Светящиеся кастомные хитбоксы с углами и линией глаз", "Glowing custom hitboxes with brackets and eye line")
                .mode("mode", "Стиль", "Style", 0,
                        new String[]{"Неон", "Скобки", "Голограмма", "Минимал"},
                        new String[]{"Neon", "Corners", "Hologram", "Minimal"})
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"})
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 100, 0, 255, 1).slider("b", "B", "B", 40, 0, 255, 1)
                .slider("fill", "Заливка %", "Fill alpha %", 14, 0, 100, 1)
                .slider("width", "Толщина линий", "Line width", 1.8f, 0.5f, 5, 0.5f)
                .toggle("eye", "Линия глаз", "Eye line", true)
                .toggle("hurt", "Краснеть при ударе", "Red on hit", true)
                .toggle("players", "Игроки", "Players", true).toggle("mobs", "Мобы", "Mobs", true);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("color").index() == 2;
        return m;
    }

    private static Module jumpCircle() {
        Module m = add("Visuals", "JumpCircle", true, "Светящаяся волна и всплеск в точке прыжка", "Glowing wave and burst where you jump")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Неон", "Двойной", "Звезда", "Сакура", "Руны"},
                        new String[]{"Neon", "Double", "Nova", "Sakura", "Runic"})
                .slider("radius", "Радиус", "Radius", 1.8f, 0.5f, 4.5f, 0.1f)
                .slider("speed", "Скорость", "Speed", 1f, 0.3f, 3f, 0.1f)
                .slider("width", "Толщина", "Thickness", 3.5f, 1, 8, 0.5f)
                .toggle("fill", "Свечение внутри", "Inner glow", true)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"});
        return rgb(m, 2);
    }

    private static Module trail() {
        Module m = add("Visuals", "Trail", false, "Светящийся неоновый след за игроком", "Glowing neon trail behind you")
                .slider("length", "Длина", "Length", 24, 8, 44, 1) // must stay first: v() is the length
                .mode("mode", "Стиль", "Style", 0,
                        new String[]{"Неон", "Линия", "Частицы", "Пунктир", "Лента"},
                        new String[]{"Neon", "Line", "Particles", "Dashed", "Ribbon"})
                .slider("width", "Толщина", "Width", 4, 1, 10, 0.5f)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Перелив", "Кастом"}, new String[]{"Theme", "Chroma", "Custom"});
        return rgb(m, 2);
    }

    private static Module hitMarker() {
        Module m = add("Visuals", "HitMarker", true, "Чёткая светящаяся отметка при ударе", "Crisp glowing marker on hit")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Классика", "Круг", "Звезда", "Ромб"},
                        new String[]{"Classic", "Ring", "Star", "Diamond"})
                .slider("size", "Размер", "Size", 11, 5, 30, 1)
                .slider("time", "Длительность, мс", "Duration, ms", 320, 100, 800, 25)
                .mode("color", "Цвет", "Color", 1, new String[]{"Тема", "Белый", "Красный при крите", "Кастом"}, new String[]{"Theme", "White", "Red on crit", "Custom"});
        return rgb(m, 3);
    }

    private static Module crosshair() {
        Module m = add("Visuals", "Crosshair", false, "Стильный кастомный прицел с откликом на удар", "Stylish custom crosshair with hit feedback")
                .slider("size", "Размер", "Size", 5, 2, 12, 1)
                .mode("mode", "Стиль", "Style", 0,
                        new String[]{"Крест", "Круг", "Точка", "Динамичный", "Скобки", "Ромб"},
                        new String[]{"Cross", "Circle", "Dot", "Dynamic", "Brackets", "Diamond"})
                .slider("gap", "Зазор", "Gap", 3, 0, 10, 0.5f)
                .slider("thick", "Толщина", "Thickness", 1.6f, 0.5f, 4, 0.1f)
                .toggle("dot", "Точка в центре", "Center dot", true)
                .toggle("outline", "Обводка", "Outline", true)
                .toggle("cooldown", "Показывать кулдаун удара", "Show attack cooldown", true)
                .mode("color", "Цвет", "Color", 0, new String[]{"Тема", "Белый", "Кастом"}, new String[]{"Theme", "White", "Custom"});
        return rgb(m, 2);
    }

    private static Module damagePop() {
        Module m = add("Utils", "DamagePop", false, "Всплывающие светящиеся цифры урона и критов", "Floating glowing damage and crit numbers")
                .mode("style", "Стиль", "Style", 0,
                        new String[]{"Неон", "Чистый", "Ретро"},
                        new String[]{"Neon", "Clean", "Retro"})
                .slider("scale", "Размер %", "Scale %", 100, 60, 180, 5)
                .slider("life", "Время, мс", "Duration, ms", 950, 500, 1500, 50)
                .toggle("crits", "Подпись CRIT!", "CRIT! badge", true)
                .mode("color", "Цвет", "Color", 1,
                        new String[]{"Тема", "Урон", "Кастом"},
                        new String[]{"Theme", "Damage", "Custom"});
        return rgb(m, 2);
    }

    private static Module speedLines() {
        Module m = add("Utils", "SpeedLines", false, "Аниме/PvP линии скорости на краях экрана при беге и элитрах", "Radial anime/PvP speed lines while sprinting or gliding")
                .slider("minSpeed", "Мин. скорость", "Min speed", 7, 4, 18, 0.5f)
                .slider("alpha", "Яркость %", "Opacity %", 55, 15, 100, 1)
                .slider("density", "Плотность", "Density", 26, 10, 48, 2)
                .mode("color", "Цвет", "Color", 1,
                        new String[]{"Белый", "Тема", "Перелив", "Кастом"},
                        new String[]{"White", "Theme", "Chroma", "Custom"});
        return rgb(m, 3);
    }

    private static Module hitFlash() {
        Module m = add("Utils", "HitFlash", false, "Мягкая вспышка по краям экрана при ударе, крите и уроне", "Subtle screen-edge pulse on hit, crit, or taking damage")
                .toggle("onHit", "При ударе", "On hit", true)
                .toggle("onCrit", "При крите", "On crit", true)
                .toggle("onHurt", "При уроне", "On hurt", true)
                .slider("strength", "Сила %", "Strength %", 45, 15, 100, 5)
                .mode("color", "Цвет удара", "Hit color", 0,
                        new String[]{"Тема", "Кастом"},
                        new String[]{"Theme", "Custom"});
        return rgb(m, 1);
    }

    private static Module ambience() {
        Module m = add("Utils", "Ambience", false, "Лёгкий киношный цветокор и виньетка без потери FPS", "Zero-FPS-cost cinematic color tint and vignette")
                .mode("mode", "Пресет", "Preset", 0,
                        new String[]{"Тёплый закат", "Кибер-ночь", "Сакура", "Лёд", "Винтаж", "Кастом"},
                        new String[]{"Warm Sunset", "Cyber Night", "Sakura Dream", "Crystal Ice", "Vintage", "Custom"})
                .slider("strength", "Оттенок %", "Tint %", 18, 0, 65, 1)
                .slider("vignette", "Виньетка %", "Vignette %", 28, 0, 80, 1)
                .slider("r", "R", "R", 255, 0, 255, 1).slider("g", "G", "G", 160, 0, 255, 1).slider("b", "B", "B", 120, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("mode").index() == 5;
        return m;
    }

    private static Module freelook() {
        Module m = add("Visuals", "Freelook", false, "Свободный обзор камерой на 360° без поворота персонажа", "Look around 360° without turning your character")
                .key("bind", "Клавиша обзора", "Look key")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Удержание", "Переключение"},
                        new String[]{"Hold", "Toggle"})
                .toggle("thirdPerson", "Авто F5 при обзоре", "Auto 3rd person", true)
                .toggle("invertY", "Инверсия Y", "Invert Y", false);
        m.get("bind").value = GLFW.GLFW_KEY_LEFT_ALT;
        return m;
    }

    private static Module fullbright() {
        Module m = add("Visuals", "Fullbright", false, "Полная яркость в темноте и пещерах без иконки эффекта", "Full brightness in caves and darkness without HUD icon")
                .mode("mode", "Режим", "Mode", 0,
                        new String[]{"Ночное зрение", "Свет + Экран"},
                        new String[]{"Night Vision", "NV + Screen Boost"})
                .slider("boost", "Подсветка экрана %", "Screen boost %", 14, 0, 40, 2);
        m.get("boost").visible = () -> m.get("mode").index() == 1;
        return m;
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

    private static Module crystalEffect() {
        Module m = add("Visuals", "CrystalEffect", false,
                "Неоновая ударная волна и светящиеся частицы при взрыве кристалла",
                "Neon shockwave and glowing shards on end crystal explosion")
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Перелив", "Кастом"},
                        new String[]{"Theme", "Chroma", "Custom"})
                .slider("size", "Размер %", "Size %", 100, 50, 220, 5)
                .slider("duration", "Время, мс", "Duration, ms", 950, 400, 2000, 50)
                .slider("particles", "Частицы", "Particles", 28, 8, 64, 2)
                .slider("glow", "Свечение %", "Glow %", 100, 30, 180, 5)
                .toggle("hideVanilla", "Скрыть серый дым", "Hide vanilla smoke", true);
        return rgb(m, 2);
    }

    private static Module customEnchant() {
        Module m = add("Visuals", "CustomEnchantment", false,
                "Меняет цвет, скорость и интенсивность блеска зачарований",
                "Customizes enchantment glint color, speed and intensity")
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Перелив", "Кастом"},
                        new String[]{"Theme", "Chroma", "Custom"})
                .slider("intensity", "Яркость %", "Intensity %", 120, 20, 200, 5)
                .slider("speed", "Скорость", "Speed", 1.2f, 0.2f, 4.0f, 0.1f);
        return rgb(m, 2);
    }

    private static Module customHitColor() {
        Module m = add("Visuals", "CustomHitColor", false,
                "Кастомная подсветка сущностей при ударе с плавным затуханием",
                "Custom entity hurt highlight color with smooth fade")
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Неон-красный", "Кастом"},
                        new String[]{"Theme", "Neon Red", "Custom"})
                .slider("bright", "Яркость %", "Brightness %", 100, 25, 160, 5)
                .slider("alpha", "Сила %", "Strength %", 65, 10, 100, 5)
                .toggle("fade", "Плавное затухание", "Smooth fade", true)
                .slider("fadeMs", "Затухание, мс", "Fade, ms", 420, 150, 900, 25);
        m.get("fadeMs").visible = () -> m.get("fade").on();
        return rgb(m, 2);
    }

    private static Module customWorld() {
        Module m = add("Visuals", "CustomWorld", false,
                "Шейдерное небо с туманностями и объёмным настраиваемым туманом",
                "Shader sky dome with nebulae and customizable volumetric fog")
                .mode("sky", "Небо", "Sky style", 0,
                        new String[]{"Космос", "Закат", "Аврора", "Сакура", "Кастом"},
                        new String[]{"Cosmos", "Sunset", "Aurora", "Sakura", "Custom"})
                .slider("stars", "Звёзды", "Stars", 220, 0, 360, 10)
                .slider("nebula", "Туманность %", "Nebula %", 75, 0, 100, 5)
                .toggle("fog", "Объёмный туман", "Volumetric fog", true)
                .slider("fogStart", "Старт тумана", "Fog start", 28, 4, 160, 2)
                .slider("fogEnd", "Конец тумана", "Fog end", 128, 24, 320, 4)
                .slider("fogDensity", "Плотность %", "Fog density %", 42, 0, 90, 2)
                .toggle("haze", "Световой горизонт", "Atmospheric haze", true)
                .slider("r", "R", "R", 130, 0, 255, 1)
                .slider("g", "G", "G", 75, 0, 255, 1)
                .slider("b", "B", "B", 255, 0, 255, 1);
        for (String id : new String[]{"r", "g", "b"}) m.get(id).visible = () -> m.get("sky").index() == 4;
        for (String id : new String[]{"fogStart", "fogEnd", "fogDensity"}) m.get(id).visible = () -> m.get("fog").on();
        return m;
    }

    private static Module cooldownTimer() {
        Module m = add("Visuals", "CooldownTimer", true,
                "2D-таймер и прогресс перезарядки поверх предметов",
                "Modern 2D cooldown seconds and progress overlay on items")
                .mode("style", "Вид", "Style", 2,
                        new String[]{"Круг", "Полоса", "Круг + Полоса"},
                        new String[]{"Circle", "Bar", "Both"})
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Белый", "По времени", "Кастом"},
                        new String[]{"Theme", "White", "Dynamic", "Custom"})
                .toggle("inventory", "В инвентаре", "In inventory", true)
                .slider("fontSize", "Шрифт", "Font size", 7.8f, 6.0f, 11.0f, 0.2f);
        return rgb(m, 3);
    }

    private static Module betterMc() {
        return add("Visuals", "BetterMinecraft", true,
                "Плавные экраны, слоты хотбара, инерция рук и камеры",
                "Smooth screen scale, hotbar slide, hand and camera inertia")
                .toggle("screens", "Плавные экраны", "Smooth screens", true)
                .toggle("hotbar", "Плавный хотбар", "Smooth hotbar", true)
                .toggle("hands", "Инерция рук", "Hand inertia", true)
                .toggle("camera", "Мягкая камера", "Camera smoothing", true)
                .slider("speed", "Скорость", "Speed", 14, 6, 26, 1)
                .slider("sway", "Сила инерции %", "Sway %", 100, 20, 200, 5);
    }

    private static Module killSound() {
        return add("Visuals", "KillSound", false,
                "Проигрывает звук при убийстве игрока или сущности",
                "Plays a custom sound on killing a player or entity")
                .mode("sound", "Звук", "Sound", 0,
                        new String[]{"Орб", "Колокол", "Кристалл", "Трезубец", "Наковальня", "Стекло"},
                        new String[]{"Orb", "Bell", "Amethyst", "Trident", "Anvil", "Glass"})
                .slider("volume", "Громкость %", "Volume %", 80, 5, 100, 5)
                .slider("pitch", "Тон", "Pitch", 1.15f, 0.5f, 2.0f, 0.05f)
                .toggle("playersOnly", "Только игроки", "Players only", false);
    }

    private static Module totemEffects() {
        Module m = add("Visuals", "TotemEffects", false,
                "Эффектная волна, частицы и подсветка экрана при тотеме",
                "Glowing burst particles and screen pulse on totem pop")
                .mode("color", "Цвет", "Color", 0,
                        new String[]{"Тема", "Золото", "Кастом"},
                        new String[]{"Theme", "Gold", "Custom"})
                .toggle("hideVanilla", "Скрыть ванильный тотем", "Hide vanilla popup", true)
                .slider("screenGlow", "Экранный эффект %", "Screen glow %", 65, 0, 100, 5)
                .slider("particles", "Частицы", "Particles", 34, 10, 72, 2)
                .slider("size", "Размер %", "Size %", 100, 50, 180, 5);
        return rgb(m, 2);
    }

    private static Module autoSpec() {
        return add("Utils", "AutoSpec", false,
                "Отправляет /spec (или свою команду) по нажатию клавиши",
                "Sends /spec (or custom command) on hotkey press")
                .key("bind", "Клавиша", "Hotkey")
                .text("cmd", "Команда", "Command", "/spec", 64)
                .toggle("notify", "Уведомления", "Notifications", true);
    }

    private static Module autoSwap() {
        return add("Utils", "AutoSwap", false,
                "Быстрая смена предмета в левой руке по клавише",
                "Fast offhand item swap on a hotkey")
                .key("bind", "Клавиша", "Hotkey")
                .mode("item1", "Предмет 1", "Primary", 0,
                        new String[]{"Тотем", "Щит", "Шар (Голова)", "Золотое яблоко"},
                        new String[]{"Totem", "Shield", "Head/Orb", "Golden Apple"})
                .mode("item2", "Предмет 2", "Secondary", 3,
                        new String[]{"Тотем", "Щит", "Шар (Голова)", "Золотое яблоко"},
                        new String[]{"Totem", "Shield", "Head/Orb", "Golden Apple"})
                .slider("delay", "Задержка, мс", "Delay, ms", 50, 50, 250, 10)
                .toggle("notify", "Уведомления", "Notifications", true);
    }

    private static Module chestFarm() {
        return add("Utils", "ChestFarm", false,
                "Автоматически забирает ресурсы из открытого сундука фермы",
                "Auto-loots resources from open farm chests")
                .slider("delay", "Задержка, мс", "Delay, ms", 70, 20, 300, 5)
                .text("filter", "Фильтр (через ,)", "Filter (comma)", "", 96)
                .toggle("skipJunk", "Игнор мусора", "Skip junk", true)
                .toggle("autoClose", "Закрыть когда пусто", "Close when done", false);
    }
}
