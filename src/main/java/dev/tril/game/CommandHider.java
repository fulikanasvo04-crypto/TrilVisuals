package dev.tril.game;

import dev.tril.modules.Modules;

import java.util.Locale;

/** Visually masks password arguments in sensitive chat commands. */
public final class CommandHider {
    private static final String[] PREFIXES = {
            "/login ", "/l ", "/reg ", "/register ", "/changepass ", "/cp ", "/auth "
    };

    private CommandHider() {}

    public static String mask(String text) {
        if (!Modules.COMMAND_HIDER.enabled || text == null || text.isEmpty()) return text;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String p : PREFIXES) {
            if (lower.startsWith(p)) {
                char dot = Modules.COMMAND_HIDER.getInt("char", 0) == 0 ? '•' : '*';
                String cmd = text.substring(0, p.length());
                String args = text.substring(p.length());
                StringBuilder out = new StringBuilder(cmd);
                for (int i = 0; i < args.length(); i++) {
                    char ch = args.charAt(i);
                    out.append(ch == ' ' ? ' ' : dot);
                }
                return out.toString();
            }
        }
        return text;
    }
}
