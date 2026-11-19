package de.gambling.core.pack;

import com.sun.net.httpserver.HttpServer;
import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Liefert das Casino-Resourcepack (Karten, Chips, Roulette, GUI-Hintergründe) aus.
 * Ein eingebauter Mini-Webserver stellt die Datei bereit, beim Join wird sie an den Spieler geschickt.
 */
public final class ResourcePackService implements Listener {

    private static final UUID PACK_ID = UUID.fromString("6b2f6a7e-6a1d-4c51-9d64-8f1c2a7d0c11");

    private final GamblingCore plugin;
    private final Map<UUID, Boolean> loaded = new ConcurrentHashMap<>();
    private final Map<UUID, String> joinHost = new ConcurrentHashMap<>();
    private byte[] data;
    private String sha1;
    private HttpServer http;

    public ResourcePackService(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("resource-pack.enabled", true);
    }

    public void start() {
        if (!enabled()) return;
        try {
            File f = new File(plugin.getDataFolder(), "resourcepack.zip");
            boolean custom = plugin.getConfig().getBoolean("resource-pack.use-custom-file", false);
            if (!custom || !f.exists()) {
                try (InputStream in = plugin.getResource("resourcepack.zip")) {
                    if (in == null) throw new IOException("resourcepack.zip fehlt im Plugin");
                    plugin.getDataFolder().mkdirs();
                    Files.write(f.toPath(), in.readAllBytes());
                }
            }
            data = Files.readAllBytes(f.toPath());
            sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));

            int port = plugin.getConfig().getInt("resource-pack.port", 8124);
            http = HttpServer.create(new InetSocketAddress(port), 0);
            http.createContext("/", ex -> {
                byte[] body = data;
                if (!ex.getRequestURI().getPath().endsWith(".zip")) {
                    ex.sendResponseHeaders(404, -1);
                    ex.close();
                    return;
                }
                ex.getResponseHeaders().add("Content-Type", "application/zip");
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            });
            http.setExecutor(Executors.newFixedThreadPool(2));
            http.start();
            plugin.getLogger().info("Resourcepack (" + data.length / 1024 + " KB, sha1 " + sha1.substring(0, 8)
                    + ") wird auf Port " + port + " bereitgestellt.");
            String pub = publicUrl();
            plugin.getLogger().info(pub.isEmpty()
                    ? "Resourcepack-Adresse: automatisch (Join-Adresse + Port " + port + "). Für playit.gg 'resource-pack.public-url' in der config.yml setzen!"
                    : "Resourcepack-Adresse für Spieler: " + pub);
        } catch (Exception e) {
            plugin.getLogger().severe("Resourcepack konnte nicht gestartet werden: " + e.getMessage()
                    + " – das Casino funktioniert trotzdem, nur ohne eigene Texturen.");
            data = null;
        }
    }

    public void stop() {
        if (http != null) http.stop(0);
    }

    /** Hat der Spieler unser Pack geladen? Nur dann werden z.B. GUI-Hintergründe genutzt. */
    public boolean has(Player p) {
        return Boolean.TRUE.equals(loaded.get(p.getUniqueId()));
    }

    String url(Player p) {
        String pub = publicUrl();
        String file = "gambling-" + sha1.substring(0, 12) + ".zip";
        if (pub != null && !pub.isBlank()) {
            return pub.endsWith(".zip") ? pub : (pub.endsWith("/") ? pub : pub + "/") + file;
        }
        String host = joinHost.getOrDefault(p.getUniqueId(), "localhost");
        return "http://" + host + ":" + plugin.getConfig().getInt("resource-pack.port", 8124) + "/" + file;
    }

    /** public-url aus der Config, tolerant: ohne "http://" und mit Leerzeichen wird es trotzdem verstanden. */
    String publicUrl() {
        String pub = plugin.getConfig().getString("resource-pack.public-url", "");
        if (pub == null) return "";
        pub = pub.trim();
        if (pub.isEmpty()) return "";
        if (!pub.startsWith("http://") && !pub.startsWith("https://")) pub = "http://" + pub;
        return pub;
    }

    public void send(Player p) {
        if (data == null) return;
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url(p)), sha1);
            p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .replace(true)
                    .required(plugin.getConfig().getBoolean("resource-pack.required", false))
                    .prompt(Msg.mm("<gold><b>Casino-Texturen</b>\n<gray>Echte Karten, Chips & Roulette-Rad.\n<yellow>Bitte annehmen!")));
        } catch (Exception e) {
            plugin.getLogger().warning("Resourcepack an " + p.getName() + " fehlgeschlagen: " + e.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLogin(PlayerLoginEvent e) {
        String h = e.getHostname();
        if (h != null && !h.isBlank()) {
            int i = h.lastIndexOf(':');
            String host = i > 0 ? h.substring(0, i) : h;
            // FML-/Proxy-Anhänge abschneiden
            int nul = host.indexOf('\0');
            if (nul >= 0) host = host.substring(0, nul);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            joinHost.put(e.getPlayer().getUniqueId(), host);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!enabled()) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (e.getPlayer().isOnline()) send(e.getPlayer());
        }, 20L);
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        Player p = e.getPlayer();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.put(p.getUniqueId(), true);
            case DECLINED -> {
                loaded.put(p.getUniqueId(), false);
                Msg.send(p, "<yellow>Ohne Resourcepack siehst du Papier statt echter Karten. <gray>Mehrspieler → Server bearbeiten → Server-Ressourcenpakete: <green>Aktiviert");
            }
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                loaded.put(p.getUniqueId(), false);
                plugin.getLogger().warning("Resourcepack-Download bei " + p.getName() + " fehlgeschlagen (" + e.getStatus()
                        + "). URL: " + url(p) + " – ist der Port " + plugin.getConfig().getInt("resource-pack.port", 8124)
                        + " erreichbar? Siehe docs/HOSTING.md");
            }
            default -> {}
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        loaded.remove(e.getPlayer().getUniqueId());
        joinHost.remove(e.getPlayer().getUniqueId());
    }

    /** Für Tests/Admin: Status setzen. */
    public void markLoaded(Player p, boolean v) {
        loaded.put(p.getUniqueId(), v);
    }
}
