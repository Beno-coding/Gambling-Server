package de.gambling.core.world;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Zentrale Teleports zwischen Lobby, Casino und Gambling-Attack. */
public final class Travel {

    private final GamblingCore plugin;
    private final Map<UUID, Long> lastCombat = new HashMap<>();

    public Travel(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public void markCombat(Player p) {
        lastCombat.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private boolean inCombat(Player p) {
        long cd = plugin.getConfig().getLong("attack.combat-cooldown-seconds", 10) * 1000L;
        Long t = lastCombat.get(p.getUniqueId());
        return t != null && System.currentTimeMillis() - t < cd;
    }

    private boolean leaveAttackAllowed(Player p) {
        if (plugin.worlds().isAttack(p.getWorld()) && inCombat(p) && !p.hasPermission("gambling.admin")) {
            Msg.send(p, "<red>Du bist im Kampf! Warte ein paar Sekunden.");
            return false;
        }
        return true;
    }

    public boolean toLobby(Player p) {
        if (!leaveAttackAllowed(p)) return false;
        boolean sameWorld = p.getWorld().equals(plugin.worlds().lobby());
        go(p, plugin.worlds().lobbySpawn());
        if (sameWorld && !de.gambling.core.lobby.HubListener.isBuilder(p)) {
            // z.B. aus dem Parkour zurück: normales Lobby-Hotbar
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> de.gambling.core.lobby.HubKit.give(p), 2L);
        }
        p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<gradient:gold:yellow><b>LOBBY</b>"), Msg.mm("<gray>Willkommen zurück")));
        return true;
    }

    public boolean toCasino(Player p) {
        if (!leaveAttackAllowed(p)) return false;
        go(p, plugin.worlds().casinoSpawn());
        p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<gold><b>CASINO</b>"), Msg.mm("<yellow>Dein Kontostand: " + Msg.money(plugin.economy().balance(p.getUniqueId())))));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
        return true;
    }

    public boolean toAttack(Player p) {
        if (plugin.worlds().isAttack(p.getWorld())) {
            Msg.send(p, "Du bist schon in der Gambling-Attack Welt.");
            return false;
        }
        Location target = plugin.attackStates().lastLocation(p);
        if (target == null) target = plugin.worlds().attackSpawn();
        go(p, target);
        p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<green><b>GAMBLING-ATTACK</b>"), Msg.mm("<gray>Viel Spaß beim Farmen!")));
        return true;
    }

    public boolean toParkour(Player p) {
        if (!leaveAttackAllowed(p)) return false;
        Location l = plugin.parkour().spawn();
        p.teleportAsync(l, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(ok -> {
            if (!ok) return;
            plugin.parkour().giveItems(p);
            p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<aqua><b>PARKOUR</b>"), Msg.mm("<gray>Tritt auf die Goldplatte zum Starten")));
        });
        return true;
    }

    private void go(Player p, Location l) {
        p.teleportAsync(l, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(ok -> {
            if (ok) p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
        });
    }
}
