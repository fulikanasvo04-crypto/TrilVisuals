package dev.tril.account;

import dev.tril.config.Config;
import dev.tril.mixin.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Offline names are saved; Microsoft sessions live in memory only, so no token touches the disk. */
public final class Accounts {
    private static final Map<String, User> microsoft = new LinkedHashMap<>();

    public static List<String> microsoftNames() { return List.copyOf(microsoft.keySet()); }

    static void addMicrosoft(User user) {
        microsoft.put(user.getName(), user);
        set(user);
    }

    public static void add(String name) {
        if (!Config.data.accounts.contains(name)) Config.data.accounts.add(name);
        use(name);
    }

    public static void use(String name) {
        User user = microsoft.get(name);
        set(user != null ? user : new User(name, UUIDUtil.createOfflinePlayerUUID(name), "", Optional.empty(), Optional.empty()));
        if (user == null) Config.data.account = name;
        Config.save();
    }

    public static void remove(String name) {
        microsoft.remove(name);
        Config.data.accounts.remove(name);
        if (name.equals(Config.data.account)) Config.data.account = "";
        Config.save();
    }

    private static void set(User user) {
        ((MinecraftAccessor) Minecraft.getInstance()).tril$setUser(user);
    }
}
