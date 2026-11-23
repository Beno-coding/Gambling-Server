package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import de.gambling.core.world.LobbyBuilder;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Schwebende Bestenlisten in der Lobby (Bedwars-Siege, Reichste, Parkour), jede Minute aktualisiert. */
public final class LobbyBoards {

    private static final String TAG = "gc_board";
    private final GamblingCore plugin;
    private TextDisplay bedwars, rich, parkour;

    public LobbyBoards(GamblingCore plugin) {
        this.plugin = plugin;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::update, 60L, 20L * 60);
    }

    private TextDisplay spawn(World w, double x, double z) {
        Location l = new Location(w, x, LobbyBuilder.FLOOR + 3.6, z);
        return w.spawn(l, TextDisplay.class, td -> {
            td.setPersistent(false);
            td.addScoreboardTag(TAG);
            td.setBillboard(Display.Billboard.VERTICAL);
            td.setShadowed(true);
            td.setLineWidth(220);
            td.setBackgroundColor(Color.fromARGB(150, 10, 10, 20));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.1f, 1.1f, 1.1f), new Quaternionf()));
        });
    }

    private boolean ok(TextDisplay d) { return d != null && d.isValid(); }

    public void update() {
        World w = plugin.worlds().lobby();
        if (w == null) return;
        if (!ok(bedwars) || !ok(rich) || !ok(parkour)) {
            for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();
            // links/rechts neben dem Spawn und dahinter
            bedwars = spawn(w, -9.5, 11.5);
            rich = spawn(w, 10.5, 11.5);
            parkour = spawn(w, 0.5, 21.5);
        }
        StringBuilder sb = new StringBuilder("<aqua><b>BEDWARS</b> <gray>– Siege\n");
        List<String[]> bw = plugin.bedwars() == null ? List.of() : plugin.bedwars().topWins(5);
        for (int i = 0; i < bw.size(); i++)
            sb.append("\n").append(medal(i)).append(" <white>").append(bw.get(i)[0]).append(" <gold>").append(bw.get(i)[1]).append(" <dark_gray>(").append(bw.get(i)[2]).append(" Finals)");
        if (bw.isEmpty()) sb.append("\n<gray>Noch keine Runde gespielt");
        bedwars.text(Msg.mm(sb.toString()));

        sb = new StringBuilder("<gold><b>REICHSTE SPIELER</b>\n");
        var top = plugin.economy().top(5);
        for (int i = 0; i < top.size(); i++)
            sb.append("\n").append(medal(i)).append(" <white>").append(plugin.economy().name(top.get(i).getKey())).append(" ").append(Msg.money(top.get(i).getValue()));
        rich.text(Msg.mm(sb.toString()));

        sb = new StringBuilder("<green><b>PARKOUR</b> <gray>– Bestzeiten\n");
        List<Map.Entry<UUID, Long>> pk = plugin.parkour() == null ? List.of() : plugin.parkour().top(5);
        for (int i = 0; i < pk.size(); i++)
            sb.append("\n").append(medal(i)).append(" <white>").append(plugin.economy().name(pk.get(i).getKey())).append(" <aqua>").append(Parkour.formatTime(pk.get(i).getValue()));
        if (pk.isEmpty()) sb.append("\n<gray>Noch niemand im Ziel");
        parkour.text(Msg.mm(sb.toString()));
    }

    private static String medal(int i) {
        return switch (i) {
            case 0 -> "<#FFD700>#1";
            case 1 -> "<#C0C0C0>#2";
            case 2 -> "<#CD7F32>#3";
            default -> "<gray>#" + (i + 1);
        };
    }
}
