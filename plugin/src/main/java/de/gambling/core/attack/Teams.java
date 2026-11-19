package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Teams für Gambling-Attack: gemeinsam auf allen Team-Grundstücken bauen, Team-Chat (/tc),
 * Team-Tag im Chat und in der Tablist, kein Friendly Fire.
 */
public final class Teams implements Listener, CommandExecutor, TabCompleter {

    public static final class Team {
        public String name;
        public String color;
        public UUID owner;
        public final Set<UUID> members = new LinkedHashSet<>();
    }

    static final List<String> COLORS = List.of("red", "gold", "yellow", "green", "aqua", "blue", "light_purple", "white", "gray");

    private final GamblingCore plugin;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, String> invites = new HashMap<>();

    public Teams(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(k);
            if (s == null) continue;
            Team t = new Team();
            t.name = s.getString("name", k);
            t.color = s.getString("color", "aqua");
            t.owner = UUID.fromString(s.getString("owner"));
            for (String m : s.getStringList("members")) t.members.add(UUID.fromString(m));
            teams.put(t.name.toLowerCase(), t);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Team t : teams.values()) {
            String k = t.name.toLowerCase();
            y.set(k + ".name", t.name);
            y.set(k + ".color", t.color);
            y.set(k + ".owner", t.owner.toString());
            List<String> l = new ArrayList<>();
            for (UUID u : t.members) l.add(u.toString());
            y.set(k + ".members", l);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("teams.yml: " + e.getMessage());
        }
    }

    public Team teamOf(UUID id) {
        for (Team t : teams.values()) if (t.members.contains(id)) return t;
        return null;
    }

    public boolean sameTeam(UUID a, UUID b) {
        Team t = teamOf(a);
        return t != null && t.members.contains(b);
    }

    /** Farbiger Team-Tag als MiniMessage, z.B. "<red>[Drachen]</red> " – leer ohne Team. */
    public String tag(UUID id) {
        Team t = teamOf(id);
        return t == null ? "" : "<" + t.color + ">[" + t.name + "]</" + t.color + "> ";
    }

    // ------------------------------------------------------------------ Befehle

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (command.getName().equals("tc")) {
            Team t = teamOf(p.getUniqueId());
            if (t == null) { Msg.send(p, "<red>Du bist in keinem Team."); return true; }
            if (args.length == 0) { Msg.send(p, "/tc <nachricht>"); return true; }
            String msg = String.join(" ", args);
            for (UUID m : t.members) {
                Player o = Bukkit.getPlayer(m);
                if (o != null) o.sendMessage(Msg.mm("<" + t.color + ">[Team " + t.name + "]</" + t.color + "> <white>" + p.getName() + "<gray>: ")
                        .append(Component.text(msg, NamedTextColor.WHITE)));
            }
            return true;
        }
        if (args.length == 0) { help(p); return true; }
        UUID id = p.getUniqueId();
        Team mine = teamOf(id);
        switch (args[0].toLowerCase()) {
            case "create", "erstellen" -> {
                if (mine != null) { Msg.send(p, "<red>Du bist schon im Team " + mine.name + "."); return true; }
                if (args.length < 2 || !args[1].matches("[A-Za-z0-9_]{2,12}")) { Msg.send(p, "<red>/team create <name 2-12 Zeichen> [farbe]"); return true; }
                if (teams.containsKey(args[1].toLowerCase())) { Msg.send(p, "<red>Den Namen gibt es schon."); return true; }
                Team t = new Team();
                t.name = args[1];
                t.color = args.length > 2 && COLORS.contains(args[2].toLowerCase()) ? args[2].toLowerCase() : COLORS.get(teams.size() % COLORS.size());
                t.owner = id;
                t.members.add(id);
                teams.put(t.name.toLowerCase(), t);
                save();
                Msg.send(p, "Team " + tag(id) + "gegründet! Lade Freunde ein: <yellow>/team invite <spieler>");
            }
            case "invite", "einladen" -> {
                if (mine == null || !mine.owner.equals(id)) { Msg.send(p, "<red>Nur der Team-Chef kann einladen."); return true; }
                if (args.length < 2) { Msg.send(p, "<red>/team invite <spieler>"); return true; }
                Player o = Bukkit.getPlayerExact(args[1]);
                if (o == null) { Msg.send(p, "<red>Spieler nicht online."); return true; }
                if (mine.members.size() >= plugin.getConfig().getInt("teams.max-members", 6)) { Msg.send(p, "<red>Team ist voll."); return true; }
                invites.put(o.getUniqueId(), mine.name.toLowerCase());
                Msg.send(p, "Einladung an <yellow>" + o.getName() + "</yellow> gesendet.");
                o.sendMessage(Msg.mm(Msg.PREFIX + "<yellow>" + p.getName() + "</yellow> lädt dich ins Team " + tag(id) + "ein! ")
                        .append(Msg.mm("<green><b>[Beitreten]</b>").clickEvent(ClickEvent.runCommand("/team join " + mine.name))));
            }
            case "join", "beitreten" -> {
                if (mine != null) { Msg.send(p, "<red>Verlass erst dein Team (/team leave)."); return true; }
                String inv = invites.get(id);
                if (args.length < 2 || inv == null || !inv.equals(args[1].toLowerCase())) { Msg.send(p, "<red>Keine Einladung von diesem Team."); return true; }
                Team t = teams.get(inv);
                if (t == null) { Msg.send(p, "<red>Das Team gibt es nicht mehr."); return true; }
                invites.remove(id);
                t.members.add(id);
                save();
                broadcast(t, "<yellow>" + p.getName() + "</yellow> ist dem Team beigetreten!");
            }
            case "leave", "verlassen" -> {
                if (mine == null) { Msg.send(p, "<red>Du bist in keinem Team."); return true; }
                mine.members.remove(id);
                if (mine.members.isEmpty()) {
                    teams.remove(mine.name.toLowerCase());
                    Msg.send(p, "Team aufgelöst.");
                } else {
                    if (mine.owner.equals(id)) mine.owner = mine.members.iterator().next();
                    broadcast(mine, "<yellow>" + p.getName() + "</yellow> hat das Team verlassen.");
                    Msg.send(p, "Du hast das Team verlassen.");
                }
                save();
            }
            case "kick" -> {
                if (mine == null || !mine.owner.equals(id) || args.length < 2) { Msg.send(p, "<red>/team kick <spieler> (nur Team-Chef)"); return true; }
                UUID k = null;
                for (UUID m : mine.members) if (plugin.economy().name(m).equalsIgnoreCase(args[1])) k = m;
                if (k == null || k.equals(id)) { Msg.send(p, "<red>Nicht in deinem Team."); return true; }
                mine.members.remove(k);
                save();
                broadcast(mine, "<yellow>" + args[1] + "</yellow> wurde aus dem Team entfernt.");
            }
            case "info" -> {
                Team t = args.length > 1 ? teams.get(args[1].toLowerCase()) : mine;
                if (t == null) { Msg.send(p, "<red>Team nicht gefunden."); return true; }
                List<String> names = new ArrayList<>();
                for (UUID m : t.members) names.add((m.equals(t.owner) ? "★" : "") + plugin.economy().name(m));
                long money = 0;
                for (UUID m : t.members) money += plugin.economy().balance(m);
                Msg.send(p, "<" + t.color + "><b>" + t.name + "</b></" + t.color + "> <gray>– " + t.members.size() + " Mitglieder: <white>" + String.join(", ", names));
                Msg.send(p, "Team-Vermögen: " + Msg.money(money));
            }
            case "list", "liste" -> {
                if (teams.isEmpty()) { Msg.send(p, "Noch keine Teams."); return true; }
                for (Team t : teams.values()) Msg.send(p, "<" + t.color + ">" + t.name + "</" + t.color + "> <gray>(" + t.members.size() + ")");
            }
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        Msg.send(p, "<gold><b>Teams</b></gold> <gray>– gemeinsam bauen, Team-Chat, kein Friendly Fire");
        for (String s : List.of("/team create <name> [farbe]", "/team invite <spieler>", "/team join <team>", "/team leave",
                "/team kick <spieler>", "/team info [team]", "/team list", "/tc <nachricht> – Team-Chat"))
            p.sendMessage(Msg.mm("  <yellow>" + s));
    }

    private void broadcast(Team t, String mini) {
        for (UUID m : t.members) {
            Player o = Bukkit.getPlayer(m);
            if (o != null) Msg.send(o, "<" + t.color + ">[Team]</" + t.color + "> " + mini);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equals("tc")) return out;
        if (args.length == 1) {
            for (String s : List.of("create", "invite", "join", "leave", "kick", "info", "list")) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("invite") || args[0].equalsIgnoreCase("kick"))) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(p.getName());
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("join") || args[0].equalsIgnoreCase("info"))) {
            for (Team t : teams.values()) out.add(t.name);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            out.addAll(COLORS);
        }
        return out;
    }

    // ------------------------------------------------------------------ Chat & Kampf

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String tag = plugin.ranks().prefix(e.getPlayer().getUniqueId()) + tag(e.getPlayer().getUniqueId());
        e.renderer((source, displayName, message, viewer) ->
                Msg.mm(tag + "<white>" + source.getName() + " <dark_gray>»</dark_gray> ").append(message.colorIfAbsent(NamedTextColor.GRAY)));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = e.getDamager() instanceof Player a ? a
                : (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s) ? s : null;
        if (attacker != null && !attacker.equals(victim) && sameTeam(attacker.getUniqueId(), victim.getUniqueId())) e.setCancelled(true);
    }
}
