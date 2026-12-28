package dev.tril.game;

import dev.tril.modules.Modules;

import java.util.Locale;

/** Visually masks password arguments in sensitive chat commands. */
public final class CommandHider {
    private static final String[] PREFIXES = {
            "/login ", "/l ", "/reg ", "/register ", "/changepass ", "/changepassword ", "/passwd ", "/cp ", "/auth "
    };

    private CommandHider() {}

    public static String mask(String text) {
        return maskSegment(text, text);
    }

    /** Masks password arguments even if the EditBox has scrolled horizontally past the command prefix. */
    public static String maskSegment(String fullText, String shown) {
        if (!Modules.COMMAND_HIDER.enabled || fullText == null || fullText.isEmpty() || shown == null || shown.isEmpty()) {
            return shown;
        }
        String lower = fullText.toLowerCase(Locale.ROOT);
        for (String p : PREFIXES) {
            if (!lower.startsWith(p)) continue;
            char dot = Modules.COMMAND_HIDER.getInt("char", 0) == 0 ? '•' : '*';
            if (shown.toLowerCase(Locale.ROOT).startsWith(p)) {
                return maskChars(shown.substring(0, p.length()), shown.substring(p.length()), dot);
            }
            // Horizontally scrolled slice of the same command: mask everything after the command prefix
            int idx = fullText.indexOf(shown);
            if (idx >= p.length()) {
                return maskChars("", shown, dot);
            }
            if (idx >= 0 && idx + shown.length() > p.length()) {
                int split = p.length() - idx;
                return maskChars(shown.substring(0, split), shown.substring(split), dot);
            }
            return maskChars("", shown, dot);
        }
        return shown;
    }

    private static String maskChars(String prefix, String args, char dot) {
        StringBuilder out = new StringBuilder(prefix.length() + args.length());
        out.append(prefix);
        for (int i = 0; i < args.length(); i++) {
            char ch = args.charAt(i);
            out.append(ch == ' ' ? ' ' : dot);
        }
        return out.toString();
    }
}
