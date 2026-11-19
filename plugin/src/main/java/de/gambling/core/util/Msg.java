package de.gambling.core.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

import java.text.NumberFormat;
import java.util.Locale;

/** Nachrichten im MiniMessage-Format mit einheitlichem Prefix. */
public final class Msg {
    public static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<dark_gray>[<gradient:gold:yellow><b>Gambling</b></gradient><dark_gray>] <gray>";

    private Msg() {}

    public static Component mm(String s, TagResolver... r) {
        return MM.deserialize(s, r);
    }

    /** Wie {@link #mm} aber ohne Kursiv (für Item-Namen/Lore). */
    public static Component item(String s, TagResolver... r) {
        return MM.deserialize("<!i>" + s, r);
    }

    public static void send(CommandSender to, String s, TagResolver... r) {
        to.sendMessage(MM.deserialize(PREFIX + s, r));
    }

    public static String coins(long amount) {
        return NumberFormat.getIntegerInstance(Locale.GERMANY).format(amount);
    }

    /** "1.234 Coins" in Gold. */
    public static String money(long amount) {
        return "<gold>" + coins(amount) + " ⛃</gold>";
    }
}
