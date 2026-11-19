package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Jobs: Miner, Holzfäller, Farmer, Jäger, Fischer. Jede passende Aktion bringt Coins + Job-XP.
 * Pro Level +5 % Lohn (max. Level 20). Selbst platzierte Blöcke zahlen nichts.
 * Dazu: Spielzeit-Bonus für aktive Spieler in der Gambling-Attack Welt.
 */
public final class Jobs implements Listener, CommandExecutor {

    public enum Job {
        MINER("Miner", Material.IRON_PICKAXE, "Erze abbauen"),
        HOLZFAELLER("Holzfäller", Material.IRON_AXE, "Baumstämme fällen"),
        FARMER("Farmer", Material.IRON_HOE, "Reife Pflanzen ernten"),
        JAEGER("Jäger", Material.IRON_SWORD, "Monster besiegen"),
        FISCHER("Fischer", Material.FISHING_ROD, "Fische angeln");

        public final String label;
        public final Material icon;
        public final String desc;

        Job(String label, Material icon, String desc) {
            this.label = label;
            this.icon = icon;
            this.desc = desc;
        }
    }

    static final Map<Material, Double> MINER = new HashMap<>(), WOOD = new HashMap<>(), FARM = new HashMap<>();
    static final Map<EntityType, Double> HUNT = new HashMap<>();

    static {
        MINER.put(Material.COAL_ORE, 1.0); MINER.put(Material.DEEPSLATE_COAL_ORE, 1.2);
        MINER.put(Material.COPPER_ORE, 1.0); MINER.put(Material.DEEPSLATE_COPPER_ORE, 1.2);
        MINER.put(Material.IRON_ORE, 3.0); MINER.put(Material.DEEPSLATE_IRON_ORE, 3.5);
        MINER.put(Material.GOLD_ORE, 5.0); MINER.put(Material.DEEPSLATE_GOLD_ORE, 6.0); MINER.put(Material.NETHER_GOLD_ORE, 2.0);
        MINER.put(Material.REDSTONE_ORE, 2.0); MINER.put(Material.DEEPSLATE_REDSTONE_ORE, 2.5);
        MINER.put(Material.LAPIS_ORE, 4.0); MINER.put(Material.DEEPSLATE_LAPIS_ORE, 4.5);
        MINER.put(Material.EMERALD_ORE, 20.0); MINER.put(Material.DEEPSLATE_EMERALD_ORE, 22.0);
        MINER.put(Material.DIAMOND_ORE, 25.0); MINER.put(Material.DEEPSLATE_DIAMOND_ORE, 28.0);
        MINER.put(Material.NETHER_QUARTZ_ORE, 1.5); MINER.put(Material.ANCIENT_DEBRIS, 80.0);
        MINER.put(Material.STONE, 0.05); MINER.put(Material.DEEPSLATE, 0.07); MINER.put(Material.NETHERRACK, 0.03);
        for (Material m : Material.values()) {
            if (m.isLegacy()) continue;
            String n = m.name();
            if ((n.endsWith("_LOG") || n.endsWith("_STEM")) && !n.startsWith("STRIPPED")) WOOD.put(m, 0.6);
        }
        FARM.put(Material.WHEAT, 0.5); FARM.put(Material.CARROTS, 0.5); FARM.put(Material.POTATOES, 0.5);
        FARM.put(Material.BEETROOTS, 0.6); FARM.put(Material.NETHER_WART, 0.8); FARM.put(Material.COCOA, 0.6);
        FARM.put(Material.PUMPKIN, 1.0); FARM.put(Material.MELON, 1.0); FARM.put(Material.SUGAR_CANE, 0.3);
        HUNT.put(EntityType.ZOMBIE, 2.0); HUNT.put(EntityType.SKELETON, 2.5); HUNT.put(EntityType.SPIDER, 2.0);
        HUNT.put(EntityType.CREEPER, 3.0); HUNT.put(EntityType.ENDERMAN, 5.0); HUNT.put(EntityType.WITCH, 6.0);
        HUNT.put(EntityType.BLAZE, 6.0); HUNT.put(EntityType.WITHER_SKELETON, 8.0); HUNT.put(EntityType.SLIME, 1.0);
        HUNT.put(EntityType.DROWNED, 2.5); HUNT.put(EntityType.HUSK, 2.0); HUNT.put(EntityType.STRAY, 2.5);
        HUNT.put(EntityType.PHANTOM, 4.0); HUNT.put(EntityType.PILLAGER, 4.0); HUNT.put(EntityType.GHAST, 8.0);
        HUNT.put(EntityType.ZOMBIFIED_PIGLIN, 1.5); HUNT.put(EntityType.PIGLIN_BRUTE, 10.0); HUNT.put(EntityType.ENDER_DRAGON, 2000.0);
        HUNT.put(EntityType.WITHER, 1500.0); HUNT.put(EntityType.WARDEN, 500.0); HUNT.put(EntityType.ELDER_GUARDIAN, 200.0);
    }

    private final GamblingCore plugin;
    private final File file;
    private final NamespacedKey placedKey;
    private final Map<UUID, Job> job = new HashMap<>();
    private final Map<UUID, Long> xp = new HashMap<>();
    private final Map<UUID, Long> lastSwitch = new HashMap<>();
    /** gesammelte Bruchteile (damit 0,05 pro Stein nicht verloren gehen) */
    private final Map<UUID, Double> pending = new HashMap<>();
    private final Map<UUID, Integer> activeMinutes = new HashMap<>();
    private final Map<UUID, org.bukkit.Location> lastPos = new HashMap<>();

    public Jobs(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jobs.yml");
        this.placedKey = new NamespacedKey(plugin, "placed");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                String j = y.getString(k + ".job");
                if (j != null) job.put(id, Job.valueOf(j));
                xp.put(id, y.getLong(k + ".xp"));
                lastSwitch.put(id, y.getLong(k + ".switched"));
            } catch (IllegalArgumentException ignored) {
            }
        }
        // Lohn alle 5 Sekunden auszahlen (Sammelbuchung), Spielzeit jede Minute
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::flush, 100L, 100L);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::playtime, 1200L, 1200L);
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        Set<UUID> ids = new HashSet<>(job.keySet());
        ids.addAll(xp.keySet());
        for (UUID id : ids) {
            if (job.get(id) != null) y.set(id + ".job", job.get(id).name());
            y.set(id + ".xp", xp.getOrDefault(id, 0L));
            y.set(id + ".switched", lastSwitch.getOrDefault(id, 0L));
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("jobs.yml: " + e.getMessage());
        }
    }

    public static int level(long xp) {
        return (int) Math.min(20, Math.floor(Math.sqrt(xp / 50.0)) + 1);
    }

    public static long xpFor(int level) {
        return (long) (50L * (level - 1) * (level - 1));
    }

    public Job jobOf(UUID id) { return job.get(id); }

    // ------------------------------------------------------------------ Verdienen

    private void earn(Player p, Job j, double base) {
        if (base <= 0 || job.get(p.getUniqueId()) != j) return;
        if (!plugin.worlds().isAttack(p.getWorld())) return;
        long oldXp = xp.getOrDefault(p.getUniqueId(), 0L);
        int lvl = level(oldXp);
        double pay = base * (1 + 0.05 * (lvl - 1)) * plugin.getConfig().getDouble("jobs.multiplier", 1.0);
        pending.merge(p.getUniqueId(), pay, Double::sum);
        long newXp = oldXp + Math.max(1, Math.round(base * 2));
        xp.put(p.getUniqueId(), newXp);
        if (level(newXp) > lvl) {
            Msg.send(p, "<gold><b>Level up!</b></gold> " + j.label + " ist jetzt Level <yellow>" + level(newXp) + "</yellow> (+" + (5 * (level(newXp) - 1)) + " % Lohn)");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
        }
    }

    private void flush() {
        for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long whole = (long) Math.floor(e.getValue());
            if (whole <= 0) continue;
            plugin.economy().deposit(e.getKey(), whole);
            e.setValue(e.getValue() - whole);
            Player p = plugin.getServer().getPlayer(e.getKey());
            Job j = job.get(e.getKey());
            if (p != null && j != null) p.sendActionBar(Msg.mm("<gold>+" + Msg.money(whole) + " <gray>(" + j.label + ")"));
        }
    }

    private void playtime() {
        long reward = plugin.getConfig().getLong("jobs.playtime-reward", 50);
        int every = plugin.getConfig().getInt("jobs.playtime-minutes", 30);
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (!plugin.worlds().isAttack(p.getWorld())) continue;
            // nur wer sich bewegt hat (kein AFK)
            var last = lastPos.put(p.getUniqueId(), p.getLocation());
            if (last != null && last.getWorld().equals(p.getWorld()) && last.distanceSquared(p.getLocation()) < 4) continue;
            int m = activeMinutes.merge(p.getUniqueId(), 1, Integer::sum);
            if (m % every == 0) {
                plugin.economy().deposit(p.getUniqueId(), reward);
                Msg.send(p, "<green>Spielzeit-Bonus:</green> +" + Msg.money(reward) + " <gray>(" + every + " Minuten aktiv)");
            }
        }
    }

    // ------------------------------------------------------------------ Platzierte Blöcke markieren

    private static long pack(Block b) {
        return ((long) (b.getX() & 15) << 16) | ((long) (b.getZ() & 15) << 12) | (b.getY() + 2048L) << 20;
    }

    private boolean placed(Block b) {
        long[] arr = b.getChunk().getPersistentDataContainer().get(placedKey, PersistentDataType.LONG_ARRAY);
        if (arr == null) return false;
        long k = pack(b);
        for (long v : arr) if (v == k) return true;
        return false;
    }

    private void setPlaced(Block b, boolean on) {
        Chunk c = b.getChunk();
        long[] arr = c.getPersistentDataContainer().getOrDefault(placedKey, PersistentDataType.LONG_ARRAY, new long[0]);
        long k = pack(b);
        List<Long> l = new ArrayList<>();
        for (long v : arr) if (v != k) l.add(v);
        if (on) l.add(k);
        if (l.size() > 4096) l = l.subList(l.size() - 4096, l.size());
        long[] out = new long[l.size()];
        for (int i = 0; i < out.length; i++) out[i] = l.get(i);
        c.getPersistentDataContainer().set(placedKey, PersistentDataType.LONG_ARRAY, out);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Material m = e.getBlock().getType();
        if (MINER.containsKey(m) || WOOD.containsKey(m) || m == Material.PUMPKIN || m == Material.MELON) setPlaced(e.getBlock(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Material m = b.getType();
        Player p = e.getPlayer();
        if (p.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        boolean wasPlaced = placed(b);
        if (wasPlaced) setPlaced(b, false);
        if (wasPlaced) return;
        if (MINER.containsKey(m)) earn(p, Job.MINER, MINER.get(m));
        else if (WOOD.containsKey(m)) earn(p, Job.HOLZFAELLER, WOOD.get(m));
        else if (FARM.containsKey(m)) {
            boolean ripe = !(b.getBlockData() instanceof Ageable a) || a.getAge() >= a.getMaximumAge();
            // Zuckerrohr nur ab dem zweiten Block
            if (m == Material.SUGAR_CANE && b.getRelative(0, -1, 0).getType() != Material.SUGAR_CANE) ripe = false;
            if (ripe) earn(p, Job.FARMER, FARM.get(m));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        Player k = e.getEntity().getKiller();
        if (k == null) return;
        Double v = HUNT.get(e.getEntityType());
        if (v != null) earn(k, Job.JAEGER, v);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(e.getCaught() instanceof Item it)) return;
        Material m = it.getItemStack().getType();
        double v = switch (m) {
            case COD -> 2.0;
            case SALMON -> 3.0;
            case TROPICAL_FISH -> 6.0;
            case PUFFERFISH -> 5.0;
            default -> 4.0; // Schätze & Müll
        };
        earn(e.getPlayer(), Job.FISCHER, v);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        flush();
        save();
    }

    // ------------------------------------------------------------------ /job

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        new JobGui(p).open(p);
        return true;
    }

    private final class JobGui extends Gui {
        JobGui(Player p) {
            super(3, Msg.mm("<dark_gray>Jobs"));
            UUID id = p.getUniqueId();
            Job cur = job.get(id);
            long x = xp.getOrDefault(id, 0L);
            int slot = 11;
            for (Job j : Job.values()) {
                boolean active = j == cur;
                List<String> lore = new ArrayList<>();
                lore.add(j.desc);
                if (active) {
                    int lvl = level(x);
                    lore.add("");
                    lore.add("<green>Dein aktueller Job");
                    lore.add("Level <yellow>" + lvl + "</yellow> <gray>(+" + (5 * (lvl - 1)) + " % Lohn)");
                    if (lvl < 20) lore.add("<dark_gray>XP " + x + " / " + xpFor(lvl + 1));
                } else lore.add("<yellow>Klick zum Wechseln");
                ItemStack icon = Items.of(j.icon, (active ? "<green><b>" : "<white><b>") + j.label, lore.toArray(String[]::new));
                if (active) Items.glow(icon);
                set(slot++, icon, e -> {
                    if (active) return;
                    long cd = plugin.getConfig().getLong("jobs.switch-cooldown-minutes", 60) * 60_000L;
                    long since = System.currentTimeMillis() - lastSwitch.getOrDefault(id, 0L);
                    if (cur != null && since < cd) {
                        Msg.send(p, "<red>Jobwechsel erst in " + ((cd - since) / 60_000 + 1) + " Minuten wieder möglich.");
                        return;
                    }
                    job.put(id, j);
                    xp.put(id, 0L);
                    lastSwitch.put(id, System.currentTimeMillis());
                    save();
                    p.closeInventory();
                    Msg.send(p, "Du arbeitest jetzt als <gold>" + j.label + "</gold>! <gray>" + j.desc + " bringt Coins.");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1f);
                });
            }
            set(4, Items.of(Material.BOOK, "<yellow>Jobs", "Wähle einen Job – passende Arbeit in der",
                    "Gambling-Attack Welt bringt Coins.", "Pro Level +5 % Lohn (max. Level 20).",
                    "Wechsel kostet deinen Fortschritt.", "", "<gray>Spielzeit-Bonus: alle 30 aktiven Minuten Coins"));
            fill(Items.filler());
        }
    }

}
