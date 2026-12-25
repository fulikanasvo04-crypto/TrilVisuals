# TrilVisuals 1.0.0: Minecraft 26.2, Fabric, Java 25

Сборка: `./gradlew build` (JDK 25), jar в `build/libs`. Либо загрузите проект на GitHub: workflow `build` соберёт jar.
Нужен Fabric API.

## Управление
- Правый Shift: ClickGUI. ПКМ по модулю: настройка.
- C: Zoom. Z / X / V: выбрать трапку (незеритовый лом) / эндер-перл / фейерверк в хотбаре.
- Колёсико по игроку: добавить или убрать друга.
- HUD перетаскивается при открытом чате или ClickGUI.

## Ограничения
- Только OpenGL. На Vulkan остаётся ванильное меню, оверлей не рисуется.
- Сглаживание: антиалиасинг NanoVG, не MSAA.
- Ник 3–16 символов (предел Minecraft).
- Вход Microsoft: нужен свой Azure Client ID (публичный клиент с разрешённым device code flow),
  одобренный Mojang для Minecraft API. Токены не сохраняются на диск.
- NearBy и TargetESP показывают только тех, кто в прямой видимости.
- Броня в TargetHUD обозначена значками, а не 3D-иконками предметов.
- Не включены: Arrows, ElytraSwap, ServerHelper, BowOptimizer.

## Проверка
Код скомпилирован с настоящим LWJGL 3.4.1 и заглушками вместо Minecraft/Fabric; меню, Alt Manager,
ClickGUI и HUD отрисованы вне игры. Сборка Gradle и запуск в Minecraft не проверялись.
