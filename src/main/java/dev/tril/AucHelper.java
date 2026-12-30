package dev.tril;

import dev.tril.config.Config;
import dev.tril.mixin.ContainerScreenAccessor;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.ui.Hud;
import dev.tril.ui.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Auction helper: unit prices from lot lore, highlighting and a price check for the held item. */
public final class AucHelper {
    private record Seen(double unit, long at) {}
    private record Price(double min, double avg, int lots) {}
    private record Lot(Slot slot, String name, double unit, double total) {}

    private static final Pattern NUMBER = Pattern.compile(
            "(\\d(?:[\\d.,' \\u00a0\\u202f]*\\d)?)(?:\\s*(кк|kk|к|k|м|m)(?![\\p{L}]))?", Pattern.CASE_INSENSITIVE);
    private static final long TTL = 10 * 60_000L;
    private static final int MAX_LOTS = 300, MAX_ITEMS = 500;
    private static final int BEST_FILL = 0x6033FF55, BEST_EDGE = 0xFF33FF55;
    private static final int GOOD_FILL = 0x30FFD84A, GOOD_EDGE = 0xFF5FD8FF;

    /** item name -> (lot signature -> price), oldest entries are dropped. */
    private static final Map<String, Map<String, Seen>> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Map<String, Seen>> eldest) {
            return size() > MAX_ITEMS;
        }
    };
    private static final Map<Slot, Integer> marks = new HashMap<>();
    private static Screen markedScreen;

    private static boolean wasDown;
    private static String badgeTitle, badgeLine, badgeStack;
    private static long badgeUntil;

    private AucHelper() {}

    // ── parsing ────────────────────────────────────────────────────────────

    private static String key(ItemStack stack) {
        return FtHelper.clean(stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
    }

    /** Lot price from one lore line, or -1. */
    static double parseNumber(String line) {
        Matcher match = NUMBER.matcher(line);
        if (!match.find()) return -1;
        String digits = match.group(1).replaceAll("[' \\u00a0\\u202f]", "");
        String suffix = match.group(2) == null ? "" : match.group(2).toLowerCase(Locale.ROOT);
        // a trailing group of one or two digits is a fraction, every other separator splits thousands
        int sep = Math.max(digits.lastIndexOf('.'), digits.lastIndexOf(','));
        String fraction = "";
        if (sep >= 0 && digits.length() - sep - 1 <= 2) {
            fraction = digits.substring(sep + 1);
            digits = digits.substring(0, sep);
        }
        digits = digits.replaceAll("[.,]", "");
        double value;
        try {
            value = Double.parseDouble(fraction.isEmpty() ? digits : digits + "." + fraction);
        } catch (NumberFormatException e) {
            return -1;
        }
        return switch (suffix) {
            case "кк", "kk", "м", "m" -> value * 1_000_000;
            case "к", "k" -> value * 1_000;
            default -> value;
        };
    }

    private static List<String> lore(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        List<String> lines = new ArrayList<>();
        if (lore != null) for (Component line : lore.lines()) lines.add(FtHelper.clean(line.getString()));
        return lines;
    }

    private static double price(List<String> lines) {
        double fallback = -1;
        for (String line : lines) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.contains("за 1") || low.contains("за ед") || low.contains("за шт")) continue;
            if (low.contains("цен") || low.contains("price")) {
                double value = parseNumber(line);
                if (value > 0) return value;
            } else if (fallback < 0 && line.contains("$")) {
                fallback = parseNumber(line.substring(line.indexOf('$')));
            }
        }
        return fallback;
    }

    private static String signature(ItemStack stack, List<String> lines, double total) {
        String seller = "";
        for (String line : lines) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.contains("прод") || low.contains("seller")) seller = line;
        }
        return seller + "|" + total + "|" + stack.getCount() + "|" + stack.getDamageValue();
    }

    private static Price lookup(String name) {
        Map<String, Seen> lots = cache.get(name);
        if (lots == null) return null;
        long now = System.currentTimeMillis();
        lots.values().removeIf(s -> now - s.at > TTL);
        if (lots.isEmpty()) return null;
        double min = Double.MAX_VALUE, sum = 0;
        for (Seen s : lots.values()) {
            min = Math.min(min, s.unit);
            sum += s.unit;
        }
        return new Price(min, sum / lots.size(), lots.size());
    }

    private static boolean auction(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container) || !(container.getMenu() instanceof ChestMenu))
            return false;
        String title = FtHelper.clean(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
        return title.contains("аукцион") || title.contains("поиск") || title.contains("auction");
    }

    // ── events ─────────────────────────────────────────────────────────────

    public static void tick(Minecraft mc) {
        poll(mc);
        marks.clear();
        markedScreen = null;
        Screen screen = mc.gui.screen();
        if (!Modules.AUC_HELPER.enabled || mc.player == null || !auction(screen)) return;

        ChestMenu menu = (ChestMenu) ((AbstractContainerScreen<?>) screen).getMenu();
        List<Lot> page = new ArrayList<>();
        long now = System.currentTimeMillis();
        int size = menu.getRowCount() * 9; // the player inventory below is not for sale
        for (int i = 0; i < size; i++) {
            Slot slot = menu.getSlot(i);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            List<String> lines = lore(stack);
            double total = price(lines);
            if (total <= 0) continue;
            String name = key(stack);
            double unit = total / stack.getCount();
            Map<String, Seen> lots = cache.computeIfAbsent(name, k -> new LinkedHashMap<>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Seen> eldest) {
                    return size() > MAX_LOTS;
                }
            });
            lots.put(signature(stack, lines, total), new Seen(unit, now));
            page.add(new Lot(slot, name, unit, total));
        }

        Map<String, Double> cheapest = new HashMap<>();
        for (Lot lot : page) cheapest.merge(lot.name, lot.unit, Math::min);
        for (Lot lot : page) {
            Price price = lookup(lot.name);
            if (price == null) continue;
            if (price.lots > 1 && lot.unit <= cheapest.get(lot.name)) marks.put(lot.slot, BEST_EDGE);
            else if (lot.unit < price.avg) marks.put(lot.slot, GOOD_EDGE);
        }
        markedScreen = screen;
    }

    public static void highlight(Screen screen, GuiGraphicsExtractor g) {
        if (screen != markedScreen || !Modules.AUC_HELPER.getBool("highlight", true)) return;
        ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
        for (var mark : marks.entrySet()) {
            int x = accessor.tril$leftPos() + mark.getKey().x, y = accessor.tril$topPos() + mark.getKey().y;
            int edge = mark.getValue();
            g.fill(x, y, x + 16, y + 16, edge == BEST_EDGE ? BEST_FILL : GOOD_FILL);
            g.fill(x, y, x + 16, y + 1, edge);
            g.fill(x, y + 15, x + 16, y + 16, edge);
            g.fill(x, y + 1, x + 1, y + 15, edge);
            g.fill(x + 15, y + 1, x + 16, y + 15, edge);
        }
    }

    public static void tooltip(ItemStack stack, List<Component> lines) {
        Minecraft mc = Minecraft.getInstance();
        if (!Modules.AUC_HELPER.enabled || !Modules.AUC_HELPER.getBool("tooltip", true)
                || mc.gui == null || !auction(mc.gui.screen())) return;
        Price price = lookup(key(stack));
        if (price == null) return;
        lines.add(Component.literal(Text.t("Мин. цена за 1 шт.: ", "Min price each: ") + money(price.min))
                .withStyle(ChatFormatting.GREEN));
        lines.add(Component.literal(Text.t("Средняя цена за 1 шт.: ", "Average price each: ") + money(price.avg))
                .withStyle(ChatFormatting.AQUA));
    }

    public static void poll(Minecraft mc) {
        Module m = Modules.AUC_HELPER;
        boolean down = FtHelper.keyDown(mc, m.get("price").index());
        if (down && !wasDown && m.enabled && mc.player != null && mc.gui.screen() == null) check(mc);
        wasDown = down;
    }

    private static void check(Minecraft mc) {
        ItemStack stack = mc.player.getMainHandItem();
        if (stack.isEmpty()) {
            Hud.notify(Text.t("Нет предмета!", "No item!"));
            return;
        }
        String name = FtHelper.clean(stack.getHoverName().getString());
        Price price = lookup(key(stack));
        if (price != null) {
            badgeTitle = name;
            badgeLine = Text.t("Мин: ", "Min: ") + money(price.min) + Text.t("  •  Средняя: ", "  •  Avg: ") + money(price.avg);
            badgeStack = Text.t("Стак x", "Stack x") + stack.getCount() + ": " + money(price.min * stack.getCount())
                    + " – " + money(price.avg * stack.getCount());
            badgeUntil = System.currentTimeMillis() + 4000;
        }
        boolean search = Modules.AUC_HELPER.getBool("search", false);
        if (search) {
            // only letters, digits, spaces and hyphens survive: decorations would break the search
            String query = name.replaceAll("[^\\p{L}\\p{N} \\-]", " ").replaceAll("\\s+", " ").trim();
            if (query.length() > 100) query = query.substring(0, 100);
            if (!query.isEmpty()) mc.player.connection.sendCommand("ah search " + query);
        } else if (price == null) {
            Hud.notify(Text.t("Цены нет в кэше: откройте /ah", "No cached price: open /ah"));
        }
    }

    private static String money(double value) {
        return "$" + String.format(Locale.US, "%,.0f", value).replace(',', ' ');
    }

    public static void draw(Canvas c) {
        if (!Modules.AUC_HELPER.enabled || System.currentTimeMillis() > badgeUntil) return;
        float w = Math.max(c.textWidth(badgeTitle, 12, true),
                Math.max(c.textWidth(badgeLine, 10.5f, false), c.textWidth(badgeStack, 10, false))) + 32;
        float x = c.width / 2 - w / 2, y = c.height * 0.20f;
        c.rect(x, y, w, 52, 9, Canvas.GRAPHITE);
        c.roundedOutline(x, y, w, 52, 9, 1.2f, Config.accent());
        c.centered(badgeTitle, c.width / 2, y + 12, 12, true, Config.accent());
        c.centered(badgeLine, c.width / 2, y + 28, 10.5f, false, Canvas.TEXT);
        c.centered(badgeStack, c.width / 2, y + 42, 10, false, Canvas.MUTED);
    }
}
