package dev.tril.game;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

/** Changes names only in the text that is drawn on this client. */
public final class NameProtect {
    private static final String[] NAMES = {"TrilUser", "Hidden", "Streamer"};
    /** Zero width in the vanilla font. */
    private static final char PAD = '\u200C';

    /** For the mod's own HUD. */
    public static String apply(String text) { return process(text, false); }

    /**
     * For vanilla text: the result has exactly the same length as the input, because line wrapping
     * reuses character positions. A replacement longer than the real name is therefore cut.
     */
    public static String applySameLength(String text) { return process(text, true); }

    private static String process(String text, boolean sameLength) {
        if (!Modules.NAME_PROTECT.enabled || text == null || text.isEmpty()) return text;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) return text;
        String own = mc.getUser().getName();
        text = replace(text, own, NAMES[Modules.NAME_PROTECT.get("mode").index()], sameLength);
        if (Modules.NAME_PROTECT.get("friends").on())
            for (String friend : Config.data.friends)
                if (!friend.equals(own)) text = replace(text, friend, "Friend", sameLength);
        return text;
    }

    private static String replace(String text, String name, String with, boolean sameLength) {
        if (name.isEmpty()) return text;
        int at = text.indexOf(name);
        if (at < 0) return text;
        if (sameLength) {
            with = with.length() > name.length() ? with.substring(0, name.length())
                    : with + String.valueOf(PAD).repeat(name.length() - with.length());
        }
        StringBuilder out = new StringBuilder();
        int from = 0;
        for (; at >= 0; at = text.indexOf(name, at + name.length())) {
            int end = at + name.length();
            // whole names only; a letter right after the colour code sign is not part of a word
            boolean startOk = at == 0 || !word(text.charAt(at - 1)) || at >= 2 && text.charAt(at - 2) == '\u00A7';
            if (!startOk || end < text.length() && word(text.charAt(end))) continue;
            out.append(text, from, at).append(with);
            from = end;
        }
        return out.append(text.substring(from)).toString();
    }

    private static boolean word(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }
}
