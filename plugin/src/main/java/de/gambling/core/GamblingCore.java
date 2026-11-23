package de.gambling.core;

import de.gambling.core.attack.AttackListener;
import de.gambling.core.attack.ClaimManager;
import de.gambling.core.attack.Jobs;
import de.gambling.core.attack.Teams;
import de.gambling.core.attack.Quests;
import de.gambling.core.attack.Market;
import de.gambling.core.attack.ShopListener;
import de.gambling.core.attack.AttackStateStore;
import de.gambling.core.attack.DailyCommand;
import de.gambling.core.attack.SellCommand;
import de.gambling.core.casino.CasinoListener;
import de.gambling.core.casino.GamesCommand;
import de.gambling.core.casino.DuelCommand;
import de.gambling.core.casino.Jackpot;
import de.gambling.core.casino.Lottery;
import de.gambling.core.casino.CrashGame;
import de.gambling.core.casino.CrashGui;
import de.gambling.core.world.CasinoBuilder;
import de.gambling.core.casino.table.TableManager;
import de.gambling.core.economy.Economy;
import de.gambling.core.economy.MoneyCommands;
import de.gambling.core.gui.GuiListener;
import de.gambling.core.hud.HudManager;
import de.gambling.core.pack.ResourcePackService;
import de.gambling.core.lobby.HubListener;
import de.gambling.core.lobby.Parkour;
import de.gambling.core.lobby.Spleef;
import de.gambling.core.lobby.TntWars;
import de.gambling.core.lobby.Bedwars;
import de.gambling.core.lobby.TravelCommands;
import de.gambling.core.util.Keys;
import de.gambling.core.world.AdminCommand;
import de.gambling.core.world.PortalListener;
import de.gambling.core.world.Travel;
import de.gambling.core.world.WorldManager;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

public final class GamblingCore extends JavaPlugin {

    private static GamblingCore instance;

    private Economy economy;
    private WorldManager worlds;
    private AttackStateStore attackStates;
    private Travel travel;
    private ResourcePackService resourcePack;
    private TableManager tables;
    private Jackpot jackpot;
    private CrashGame crash;
    private Jobs jobs;
    private Teams teams;
    private Quests quests;
    private Ranks ranks;
    private Parkour parkour;
    private Market market;
    private Lottery lottery;
    private Spleef spleef;
    private TntWars tnt;
    private Bedwars bedwars;
    private de.gambling.core.pvp.LegacyPvp legacyPvp;
    private de.gambling.core.lobby.Gunfight gunfight;

    public static GamblingCore get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        Keys.init(this);

        economy = new Economy(this);
        economy.load();

        attackStates = new AttackStateStore(this);
        worlds = new WorldManager(this);
        worlds.setup();
        travel = new Travel(this);
        parkour = new Parkour(this);
        parkour.setCourse(worlds.parkourCourse());

        var pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(parkour, this);
        pm.registerEvents(new HubListener(this), this);
        pm.registerEvents(new PortalListener(this), this);
        pm.registerEvents(new CasinoListener(this), this);
        pm.registerEvents(new AttackListener(this), this);
        ranks = new Ranks(this);
        quests = new Quests(this);
        pm.registerEvents(quests, this);
        market = new Market(this);
        market.setup();
        teams = new Teams(this);
        pm.registerEvents(teams, this);
        ClaimManager claims = new ClaimManager(this);
        pm.registerEvents(claims, this);
        pm.registerEvents(new ShopListener(this), this);
        jobs = new Jobs(this);
        pm.registerEvents(jobs, this);
        resourcePack = new ResourcePackService(this);
        resourcePack.start();
        pm.registerEvents(resourcePack, this);
        jackpot = new Jackpot(this);
        tables = new TableManager(this);
        tables.start();
        pm.registerEvents(tables, this);
        bedwars = new Bedwars(this);
        bedwars.setup();
        pm.registerEvents(bedwars, this);
        gunfight = new de.gambling.core.lobby.Gunfight(this);
        gunfight.setup();
        pm.registerEvents(gunfight, this);
        legacyPvp = new de.gambling.core.pvp.LegacyPvp(this);
        new de.gambling.core.lobby.LobbyBoards(this);
        pm.registerEvents(legacyPvp, this);
        tnt = new TntWars(this);
        tnt.setup();
        pm.registerEvents(tnt, this);
        spleef = new Spleef(this);
        spleef.setup(worlds.lobby());
        lottery = new Lottery(this);
        worlds.lobby().getChunkAt(-1, 0).setForceLoaded(true);
        lottery.showAt(new org.bukkit.Location(worlds.lobby(), -5.5, 103.6, 12.5));
        crash = new CrashGame(this, worlds.casino(), new org.bukkit.Location(worlds.casino(), -27.5, CasinoBuilder.FLOOR + 6, 0.5));
        HudManager hud = new HudManager(this);
        pm.registerEvents(hud, this);

        MoneyCommands money = new MoneyCommands(this);
        register("money", money);
        register("pay", money);
        register("baltop", money);
        register("eco", money);
        TravelCommands travelCmds = new TravelCommands(this);
        register("lobby", travelCmds);
        register("casino", travelCmds);
        register("attack", travelCmds);
        register("games", new GamesCommand(this));
        register("daily", new DailyCommand(this));
        register("sell", new SellCommand(this));
        register("gc", new AdminCommand(this));
        register("hud", hud);
        register("cf", new DuelCommand(this));
        register("job", jobs);
        register("team", teams);
        register("quests", quests);
        register("stand", market);
        register("lotto", lottery);
        register("spleef", spleef);
        register("tnt", tnt);
        register("bw", bedwars);
        register("gf", gunfight);
        register("start", (sender, cmd, label, args) -> {
            if (!(sender instanceof org.bukkit.entity.Player p)) return true;
            if (p.getWorld().getName().equals(de.gambling.core.lobby.Gunfight.WORLD)) p.performCommand("gf start");
            else p.sendMessage(de.gambling.core.util.Msg.mm(de.gambling.core.util.Msg.PREFIX + "Im Gunfight-Warteraum startet <yellow>/start</yellow> das Match. Sonst: <yellow>/tnt start</yellow> oder <yellow>/bw start</yellow>."));
            return true;
        });
        register("rang", (sender, cmd, label, args) -> {
            if (sender instanceof org.bukkit.entity.Player p) {
                long bal = economy.balance(p.getUniqueId());
                de.gambling.core.util.Msg.send(p, "Dein Rang: " + ranks.prefix(p.getUniqueId()));
                Ranks.Rank next = Ranks.next(bal);
                if (next != null) de.gambling.core.util.Msg.send(p, "Nächster Rang " + next.tag() + " ab " + de.gambling.core.util.Msg.money(next.min()) + " <gray>(noch " + de.gambling.core.util.Msg.coins(next.min() - bal) + ")");
                for (Ranks.Rank r : Ranks.RANKS) p.sendMessage(de.gambling.core.util.Msg.mm("  " + r.tag() + " <dark_gray>ab " + de.gambling.core.util.Msg.coins(r.min()) + " ⛃"));
            }
            return true;
        });
        register("tc", teams);
        for (String c : new String[]{"claim", "unclaim", "trust", "untrust", "claims"}) register(c, claims);
        register("crash", (sender, cmd, label, args) -> {
            if (!(sender instanceof org.bukkit.entity.Player p)) return true;
            if (!p.getWorld().equals(worlds.casino())) {
                de.gambling.core.util.Msg.send(p, "Crash gibt es im <gold>Casino</gold> – <yellow>/casino</yellow>");
                return true;
            }
            if (args.length > 0 && (args[0].equalsIgnoreCase("out") || args[0].equalsIgnoreCase("raus"))) crash.cashOut(p);
            else if (crash.hasBet(p) && !crash.betting()) crash.cashOut(p);
            else new CrashGui(this, p).open(p);
            return true;
        });

        // Regelmäßig speichern
        getServer().getScheduler().runTaskTimer(this, () -> economy.saveIfDirty(), 20L * 30, 20L * 30);
        getLogger().info("GamblingCore aktiv – viel Glück!");
    }

    @Override
    public void onDisable() {
        if (economy != null) economy.save();
        if (resourcePack != null) resourcePack.stop();
        if (tables != null) tables.stop();
        if (crash != null) crash.stop();
        if (jobs != null) jobs.save();
        if (quests != null) quests.save();
        if (jackpot != null) jackpot.save();
        if (attackStates != null) {
            // Spieler in der Attack-Welt behalten ihr Inventar (player.dat), nichts zu tun.
            attackStates.flush();
        }
    }

    private void register(String name, CommandExecutor exec) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Befehl fehlt in plugin.yml: " + name);
            return;
        }
        cmd.setExecutor(exec);
        if (exec instanceof TabCompleter tc) cmd.setTabCompleter(tc);
    }

    public Economy economy() { return economy; }
    public WorldManager worlds() { return worlds; }
    public AttackStateStore attackStates() { return attackStates; }
    public Travel travel() { return travel; }
    public ResourcePackService resourcePack() { return resourcePack; }
    public TableManager tables() { return tables; }
    public Jackpot jackpot() { return jackpot; }
    public CrashGame crash() { return crash; }
    public Teams teams() { return teams; }
    public Quests quests() { return quests; }
    public Ranks ranks() { return ranks; }
    public Parkour parkour() { return parkour; }
    public Market market() { return market; }
    public Lottery lottery() { return lottery; }
    public Spleef spleef() { return spleef; }
    public TntWars tnt() { return tnt; }
    public Bedwars bedwars() { return bedwars; }

    public de.gambling.core.lobby.Gunfight gunfight() { return gunfight; }

    public de.gambling.core.pvp.LegacyPvp legacyPvp() { return legacyPvp; }
}
