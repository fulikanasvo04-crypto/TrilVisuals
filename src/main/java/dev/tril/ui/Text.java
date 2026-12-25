package dev.tril.ui;

import dev.tril.config.Config;

public final class Text {
    public static String t(String ru, String en) { return Config.data.english ? en : ru; }
}
