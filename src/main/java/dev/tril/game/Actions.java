package dev.tril.game;

import java.util.ArrayDeque;

/** UI clicks happen while the frame is being presented; screen changes wait for the next tick. */
public final class Actions {
    private static final ArrayDeque<Runnable> queue = new ArrayDeque<>();

    public static void later(Runnable action) { queue.add(action); }

    static void run() {
        for (Runnable r; (r = queue.poll()) != null; ) r.run();
    }
}
