package de.gambling.core.util;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/** Zentrale PersistentDataContainer-Keys. */
public final class Keys {
    public static NamespacedKey ITEM;   // Hub-Items (navigator, games, ...)
    public static NamespacedKey GAME;   // Casino-NPCs / Interaktionsflächen
    public static NamespacedKey BUILD;  // Von uns gebaute Entities (für Rebuild)

    public static final String BUILD_TAG = "gc_build";

    private Keys() {}

    public static void init(Plugin plugin) {
        ITEM = new NamespacedKey(plugin, "item");
        GAME = new NamespacedKey(plugin, "game");
        BUILD = new NamespacedKey(plugin, "build");
    }
}
