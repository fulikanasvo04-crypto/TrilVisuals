package dev.tril.ui;

import dev.tril.account.Accounts;
import dev.tril.account.MicrosoftAuth;
import dev.tril.config.Config;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

final class AltManager {
    private static final TextField nick = new TextField(16, "[A-Za-z0-9_]");
    private static final TextField client = new TextField(36, "[A-Za-z0-9-]");
    private static final Spring appear = new Spring(0);
    private static int page;

    static void draw(Canvas c, Minecraft mc, float dt) {
        appear.target = 1;
        float a = appear.update(dt, 14);
        float x = (c.width - 520) / 2, y = (c.height - 300) / 2 + (1 - a) * 20;
        c.alpha(a);
        c.panel(x, y, 520, 300);
        c.icon("back", x + 14, y + 14, 14, Canvas.TEXT);
        c.text("Alt Manager", x + 40, y + 21, 15, true, Canvas.TEXT);
        if (Input.leftClick && Input.over(x + 6, y + 6, 30, 30)) {
            MainMenu.alts = false;
            appear.value = 0;
            TextField.blur();
        }
        if (client.text.isEmpty() && !Config.data.clientId.isEmpty() && appear.value < 0.2f) client.text.append(Config.data.clientId);

        List<String> names = new ArrayList<>(Config.data.accounts);
        names.addAll(Accounts.microsoftNames());
        int pages = Math.max(1, (names.size() + 4) / 5);
        page = Math.min(page, pages - 1);
        float ly = y + 44;
        for (int i = page * 5; i < Math.min(names.size(), page * 5 + 5); i++, ly += 44) {
            String name = names.get(i);
            boolean active = name.equals(mc.getUser().getName());
            if (active) c.gradient(x + 14, ly, 220, 38, 9, Config.from(), Config.to());
            else c.rect(x + 14, ly, 220, 38, 9, Input.over(x + 14, ly, 220, 38) ? 0xFF262933 : 0xFF1B1D24);
            c.rect(x + 20, ly + 6, 26, 26, 6, 0x50000000);
            c.centered(name.substring(0, 1).toUpperCase(), x + 33, ly + 19.5f, 13, true, 0xFFFFFFFF);
            c.text(name, x + 54, ly + 19, 11.5f, true, Canvas.TEXT);
            if (active) c.icon("check", x + 188, ly + 13, 12, 0xFFFFFFFF);
            c.icon("trash", x + 210, ly + 12, 14, active ? 0xFFFFFFFF : Canvas.MUTED);
            if (Input.leftClick && Input.over(x + 206, ly + 6, 24, 26)) Accounts.remove(name);
            else if (Input.leftClick && Input.over(x + 14, ly, 192, 38)) Accounts.use(name);
        }
        if (pages > 1) {
            c.text((page + 1) + " / " + pages + "  >", x + 100, y + 277, 11, true, Canvas.MUTED);
            if (Input.leftClick && Input.over(x + 90, y + 265, 70, 24)) page = (page + 1) % pages;
        }

        float rx = x + 256;
        c.text(Text.t("Официальный аккаунт", "Official account"), rx, y + 54, 12, true, Config.accent());
        client.draw(c, rx, y + 66, 248, "Azure Client ID");
        c.gradient(rx, y + 98, 248, 30, 8, Config.from(), Config.to());
        c.centered(Text.t("Войти через Microsoft", "Sign in with Microsoft"), rx + 124, y + 113.5f, 11.5f, true, 0xFFFFFFFF);
        if (Input.leftClick && Input.over(rx, y + 98, 248, 30)) {
            Config.data.clientId = client.text.toString();
            Config.save();
            MicrosoftAuth.login(Config.data.clientId);
        }
        String status = MicrosoftAuth.status;
        int cut = status.indexOf('|');
        c.text(cut < 0 ? status : status.substring(0, cut), rx, y + 140, 9.5f, false, Canvas.MUTED);
        if (cut >= 0) c.text(status.substring(cut + 1), rx, y + 153, 11, true, Canvas.TEXT);

        c.text(Text.t("Оффлайн-ник", "Offline name"), rx, y + 178, 12, true, Config.accent());
        nick.draw(c, rx, y + 190, 248, Text.t("Ник (3–16 символов)", "Name (3–16 characters)"));
        c.rect(rx, y + 222, 248, 28, 8, Input.over(rx, y + 222, 248, 28) ? 0xFF2E313D : 0xFF232630);
        c.centered(Text.t("+ Добавить", "+ Add"), rx + 124, y + 236, 11.5f, true, Canvas.TEXT);
        if (Input.leftClick && Input.over(rx, y + 222, 248, 28) && nick.text.length() >= 3) {
            Accounts.add(nick.text.toString());
            nick.text.setLength(0);
        }
        c.gradient(rx, y + 260, 248, 26, 8, 0xC0166534, 0xC0B45309);
        c.icon("check", rx + 10, y + 267, 11, 0xFFFFFFFF);
        c.text(Text.t("Вошёл как ", "Signed in as ") + mc.getUser().getName(), rx + 28, y + 273.5f, 11, true, 0xFFFFFFFF);
        c.alpha(1);
    }
}
