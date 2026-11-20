package de.gambling.core.lobby;

import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static de.gambling.core.lobby.Bedwars.*;
import de.gambling.core.lobby.Bedwars.BTeam;

/** Item-Shop (Kategorien) und Team-Verbesserungen für Bedwars. */
final class BwShop {

    private final Bedwars bw;

    BwShop(Bedwars bw) { this.bw = bw; }

    // ------------------------------------------------------------------ Angebote

    enum Cat {
        QUICK("Schnellkauf", Material.NETHER_STAR), BLOCKS("Blöcke", Material.TERRACOTTA), MELEE("Nahkampf", Material.GOLDEN_SWORD),
        ARMOR("Rüstung", Material.CHAINMAIL_BOOTS), TOOLS("Werkzeuge", Material.STONE_PICKAXE), RANGED("Fernkampf", Material.BOW),
        POTIONS("Tränke", Material.BREWING_STAND), UTILITY("Extras", Material.TNT);
        final String label;
        final Material icon;
        Cat(String label, Material icon) { this.label = label; this.icon = icon; }
    }

    /** id bestimmt die Kauf-Logik, icon/amount/price ggf. dynamisch (Werkzeuge). */
    record Offer(String id, Cat cat, Material icon, int amount, Material cur, int price, String name, String desc) {}

    static final List<Offer> OFFERS = List.of(
            // Blöcke
            new Offer("wool", Cat.BLOCKS, Material.WHITE_WOOL, 16, IRON, 4, "Wolle", "Schnell gebaut, in Teamfarbe"),
            new Offer("clay", Cat.BLOCKS, Material.TERRACOTTA, 16, IRON, 12, "Ton", "Fester als Wolle"),
            new Offer("glass", Cat.BLOCKS, Material.GLASS, 4, IRON, 12, "Sprengfestes Glas", "Hält TNT und Feuerbälle aus"),
            new Offer("endstone", Cat.BLOCKS, Material.END_STONE, 12, IRON, 24, "Endstein", "Sehr explosionsfest"),
            new Offer("ladder", Cat.BLOCKS, Material.LADDER, 8, IRON, 4, "Leitern", "Für Türme und Bett-Schutz"),
            new Offer("wood", Cat.BLOCKS, Material.OAK_PLANKS, 16, GOLD, 4, "Holz", "Gut gegen Spitzhacken"),
            new Offer("obsidian", Cat.BLOCKS, Material.OBSIDIAN, 4, EM, 4, "Obsidian", "Der härteste Bett-Schutz"),
            // Nahkampf
            new Offer("stone_sword", Cat.MELEE, Material.STONE_SWORD, 1, IRON, 10, "Steinschwert", "Ersetzt das Holzschwert"),
            new Offer("iron_sword", Cat.MELEE, Material.IRON_SWORD, 1, GOLD, 7, "Eisenschwert", ""),
            new Offer("diamond_sword", Cat.MELEE, Material.DIAMOND_SWORD, 1, EM, 4, "Diamantschwert", ""),
            new Offer("kb_stick", Cat.MELEE, Material.STICK, 1, GOLD, 5, "Rückstoß-Stock", "Rückstoß I – schubs sie runter"),
            // Rüstung
            new Offer("armor1", Cat.ARMOR, Material.CHAINMAIL_BOOTS, 1, IRON, 30, "Kettenrüstung", "Dauerhaft (bleibt nach dem Tod)"),
            new Offer("armor2", Cat.ARMOR, Material.IRON_BOOTS, 1, GOLD, 12, "Eisenrüstung", "Dauerhaft (bleibt nach dem Tod)"),
            new Offer("armor3", Cat.ARMOR, Material.DIAMOND_BOOTS, 1, EM, 6, "Diamantrüstung", "Dauerhaft (bleibt nach dem Tod)"),
            // Werkzeuge
            new Offer("pick", Cat.TOOLS, Material.WOODEN_PICKAXE, 1, IRON, 10, "Spitzhacke", "Stufenweise, nach dem Tod -1 Stufe"),
            new Offer("axe", Cat.TOOLS, Material.WOODEN_AXE, 1, IRON, 10, "Axt", "Stufenweise, nach dem Tod -1 Stufe"),
            new Offer("shears", Cat.TOOLS, Material.SHEARS, 1, IRON, 20, "Schere", "Dauerhaft – Wolle im Nu weg"),
            // Fernkampf
            new Offer("arrows", Cat.RANGED, Material.ARROW, 6, GOLD, 2, "Pfeile", ""),
            new Offer("bow", Cat.RANGED, Material.BOW, 1, GOLD, 12, "Bogen", ""),
            new Offer("bow_power", Cat.RANGED, Material.BOW, 1, GOLD, 20, "Bogen (Stärke I)", ""),
            new Offer("bow_punch", Cat.RANGED, Material.BOW, 1, EM, 6, "Bogen (Stärke I, Schlag I)", ""),
            // Tränke
            new Offer("pot_speed", Cat.POTIONS, Material.POTION, 1, EM, 1, "Tempo-Trank", "Tempo II für 45 s"),
            new Offer("pot_jump", Cat.POTIONS, Material.POTION, 1, EM, 1, "Sprung-Trank", "Sprungkraft V für 45 s"),
            new Offer("pot_invis", Cat.POTIONS, Material.POTION, 1, EM, 2, "Unsichtbarkeits-Trank", "30 s – auch deine Rüstung ist weg"),
            // Extras
            new Offer("gapple", Cat.UTILITY, Material.GOLDEN_APPLE, 1, GOLD, 3, "Goldapfel", "Heilt und gibt Extraherzen"),
            new Offer("fireball", Cat.UTILITY, Material.FIRE_CHARGE, 1, IRON, 40, "Feuerball", "Rechtsklick – auch für Feuerball-Sprünge"),
            new Offer("tnt", Cat.UTILITY, Material.TNT, 1, GOLD, 4, "TNT", "Zündet sofort beim Setzen"),
            new Offer("pearl", Cat.UTILITY, Material.ENDER_PEARL, 1, EM, 4, "Enderperle", ""),
            new Offer("water", Cat.UTILITY, Material.WATER_BUCKET, 1, GOLD, 3, "Wassereimer", "Bremst Stürze und Gegner"),
            new Offer("sponge", Cat.UTILITY, Material.SPONGE, 4, GOLD, 3, "Schwamm", "Saugt Wasser auf"),
            new Offer("egg", Cat.UTILITY, Material.EGG, 1, EM, 1, "Brücken-Ei", "Werfen – baut eine Brücke hinter sich"),
            new Offer("tower", Cat.UTILITY, Material.CHEST, 1, IRON, 24, "Turm-Kit", "Rechtsklick auf Boden – sofort ein Turm"),
            new Offer("golem", Cat.UTILITY, Material.IRON_GOLEM_SPAWN_EGG, 1, IRON, 120, "Eisenwächter", "Verteidigt 2 Minuten deine Basis"),
            new Offer("silverfish", Cat.UTILITY, Material.SNOWBALL, 1, IRON, 24, "Silberfisch-Ball", "Werfen – ein Silberfisch greift an"),
            new Offer("milk", Cat.UTILITY, Material.MILK_BUCKET, 1, GOLD, 4, "Schutzmilch", "30 s lang lösen Fallen nichts aus")
    );

    private static final String[] QUICK = {"wool", "stone_sword", "armor1", "pick", "bow", "pot_speed", "tnt",
            "clay", "iron_sword", "armor2", "axe", "arrows", "pot_invis", "water",
            "glass", "gapple", "fireball", "pearl", "ladder", "egg", "tower"};

    static Offer offer(String id) {
        for (Offer o : OFFERS) if (o.id().equals(id)) return o;
        throw new IllegalArgumentException(id);
    }

    static String curName(Material m) {
        return m == IRON ? "<white>Eisen" : m == GOLD ? "<gold>Gold" : m == DIA ? "<aqua>Diamant" : "<green>Smaragd";
    }

    static int count(Player p, Material m) {
        int have = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) have += it.getAmount();
        return have;
    }

    /** Aktueller Preis/Icon für stufenweise Angebote. null = bereits maximal. */
    private Offer resolve(Player p, Offer o) {
        PState s = bw.ps(p);
        if (o.id().equals("pick") || o.id().equals("axe")) {
            boolean pick = o.id().equals("pick");
            int tier = pick ? s.pick : s.axe;
            if (tier >= 4) return null;
            Material[] mats = pick ? PICKS : AXES;
            Material[] cur = {IRON, IRON, GOLD, GOLD};
            int[] price = {10, 10, 3, 6};
            String[] names = pick ? new String[]{"Holzspitzhacke", "Eisenspitzhacke", "Goldspitzhacke", "Diamantspitzhacke"}
                    : new String[]{"Holzaxt", "Steinaxt", "Eisenaxt", "Diamantaxt"};
            return new Offer(o.id(), o.cat(), mats[tier + 1], 1, cur[tier], price[tier], names[tier] + " <gray>(Stufe " + (tier + 1) + "/4)", o.desc());
        }
        return o;
    }

    // ------------------------------------------------------------------ Item-Shop

    void openShop(Player p, int catIdx) {
        Cat cat = Cat.values()[catIdx];
        BTeam t = bw.teamOf.get(p.getUniqueId());
        Gui g = new Gui(6, Msg.mm("<dark_gray>Item-Shop – " + cat.label)) {};
        for (int i = 0; i < Cat.values().length; i++) {
            Cat c = Cat.values()[i];
            int idx = i;
            g.set(i, Items.of(c.icon, (c == cat ? "<green><b>" : "<white>") + c.label, c == cat ? "<green>ausgewählt" : "<yellow>Klick zum Öffnen"),
                    e -> openShop(p, idx));
            g.set(9 + i, Items.of(c == cat ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        g.set(8, Items.of(Material.DIAMOND, "<aqua>Team-Verbesserungen", "Mit Diamanten kaufen"), e -> openUpgrades(p));
        g.set(17, Items.of(Material.GRAY_STAINED_GLASS_PANE, " "));
        List<Offer> list = new ArrayList<>();
        if (cat == Cat.QUICK) for (String id : QUICK) list.add(offer(id));
        else for (Offer o : OFFERS) if (o.cat() == cat) list.add(o);
        int[] slots = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        for (int i = 0; i < list.size() && i < slots.length; i++) {
            Offer base = list.get(i);
            Offer o = resolve(p, base);
            if (o == null) {
                g.set(slots[i], Items.of(base.icon() == Material.WOODEN_PICKAXE ? Material.DIAMOND_PICKAXE : Material.DIAMOND_AXE,
                        "<green><b>" + base.name() + "</b>", "<green>Höchste Stufe erreicht"));
                continue;
            }
            g.set(slots[i], icon(p, t, o), e -> {
                buy(p, base, e.isShiftClick());
                openShop(p, catIdx);
            });
        }
        g.fill(Items.filler());
        g.open(p);
    }

    private ItemStack icon(Player p, BTeam t, Offer o) {
        Material show = switch (o.id()) {
            case "wool" -> t.color.wool;
            case "clay" -> t.color.terracotta;
            case "glass" -> t.color.glass;
            default -> o.icon();
        };
        int have = count(p, o.cur());
        boolean owned = ownedAlready(p, o);
        List<String> lore = new ArrayList<>();
        if (!o.desc().isEmpty()) lore.add(o.desc());
        lore.add(" ");
        lore.add("Preis: " + o.price() + " " + curName(o.cur()));
        lore.add(owned ? "<green>Hast du schon" : have >= o.price() ? "<yellow>Klick = kaufen" + (stackable(o) ? " <gray>(Shift = 5x)" : "") : "<red>Zu wenig " + curName(o.cur()) + " <gray>(" + have + ")");
        ItemStack it = Items.of(show, o.amount(), (have >= o.price() && !owned ? "<green>" : "<red>") + "<b>" + o.name() + "</b>", lore.toArray(new String[0]));
        if (o.cur() == EM || o.id().startsWith("bow_")) Items.glow(it);
        if (show == Material.POTION) it.editMeta(m -> { if (m instanceof PotionMeta pm) pm.setColor(potionColor(o.id())); });
        return it;
    }

    private static boolean stackable(Offer o) {
        return o.cat() == Cat.BLOCKS || o.id().equals("arrows") || o.id().equals("gapple") || o.id().equals("fireball") || o.id().equals("tnt");
    }

    private boolean ownedAlready(Player p, Offer o) {
        PState s = bw.ps(p);
        return switch (o.id()) {
            case "armor1" -> s.armor >= 1;
            case "armor2" -> s.armor >= 2;
            case "armor3" -> s.armor >= 3;
            case "shears" -> s.shears;
            default -> false;
        };
    }

    private static Color potionColor(String id) {
        return switch (id) {
            case "pot_speed" -> Color.fromRGB(0x7CAFC6);
            case "pot_jump" -> Color.fromRGB(0x22FF4C);
            default -> Color.fromRGB(0xA8A8C0);
        };
    }

    void buy(Player p, Offer base, boolean multi) {
        if (!bw.inGame(p)) return;
        int times = multi && stackable(base) ? 5 : 1;
        for (int n = 0; n < times; n++) if (!buyOnce(p, base, n == 0)) break;
    }

    private boolean buyOnce(Player p, Offer base, boolean loud) {
        Offer o = resolve(p, base);
        if (o == null) return false;
        if (ownedAlready(p, o)) { if (loud) Msg.send(p, "<yellow>Die hast du schon (oder besser)."); return false; }
        if (base.id().startsWith("armor") && bw.ps(p).armor >= base.id().charAt(5) - '0') return false;
        int have = count(p, o.cur());
        if (have < o.price()) {
            if (loud) {
                Msg.send(p, "<red>Du brauchst " + o.price() + " " + curName(o.cur()) + "<red> (du hast " + have + ").");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }
            return false;
        }
        p.getInventory().removeItem(new ItemStack(o.cur(), o.price()));
        BTeam t = bw.teamOf.get(p.getUniqueId());
        PState s = bw.ps(p);
        switch (base.id()) {
            case "wool" -> give(p, new ItemStack(t.color.wool, o.amount()));
            case "clay" -> give(p, new ItemStack(t.color.terracotta, o.amount()));
            case "glass" -> give(p, new ItemStack(t.color.glass, o.amount()));
            case "stone_sword", "iron_sword", "diamond_sword" -> {
                removeTag(p, T_SWORD, Material.WOODEN_SWORD);
                give(p, tagged(unbreakable(o.icon()), T_SWORD));
            }
            case "kb_stick" -> {
                ItemStack st = new ItemStack(Material.STICK);
                st.editMeta(m -> { m.addEnchant(Enchantment.KNOCKBACK, 1, true); m.displayName(Msg.item("<gold>Rückstoß-Stock")); });
                give(p, st);
            }
            case "armor1", "armor2", "armor3" -> {
                s.armor = base.id().charAt(5) - '0';
                bw.armor(p);
            }
            case "pick" -> {
                s.pick++;
                removeTag(p, T_PICK, null);
                give(p, pickaxe(s.pick));
            }
            case "axe" -> {
                s.axe++;
                removeTag(p, T_AXE, null);
                give(p, axe(s.axe));
            }
            case "shears" -> {
                s.shears = true;
                give(p, tagged(unbreakable(Material.SHEARS), T_SHEARS));
            }
            case "bow" -> give(p, new ItemStack(Material.BOW));
            case "bow_power", "bow_punch" -> {
                ItemStack bow = new ItemStack(Material.BOW);
                bow.editMeta(m -> {
                    m.addEnchant(Enchantment.POWER, 1, true);
                    if (base.id().equals("bow_punch")) m.addEnchant(Enchantment.PUNCH, 1, true);
                });
                give(p, bow);
            }
            case "pot_speed" -> give(p, potion("Tempo-Trank", PotionEffectType.SPEED, 45, 1, potionColor("pot_speed")));
            case "pot_jump" -> give(p, potion("Sprung-Trank", PotionEffectType.JUMP_BOOST, 45, 4, potionColor("pot_jump")));
            case "pot_invis" -> give(p, potion("Unsichtbarkeits-Trank", PotionEffectType.INVISIBILITY, 30, 0, potionColor("pot_invis")));
            case "tower" -> give(p, Items.tagged(Items.of(Material.CHEST, "<" + t.color.mm + "><b>Turm-Kit</b>", "Rechtsklick auf den Boden"), "bw_tower"));
            case "golem" -> give(p, Items.tagged(Items.of(Material.IRON_GOLEM_SPAWN_EGG, "<white><b>Eisenwächter</b>", "Rechtsklick auf den Boden", "Kämpft 2 Minuten für dein Team"), "bw_golem"));
            case "silverfish" -> give(p, Items.of(Material.SNOWBALL, "<white><b>Silberfisch-Ball</b>", "Werfen – ein Silberfisch greift an"));
            case "egg" -> give(p, Items.of(Material.EGG, "<" + t.color.mm + "><b>Brücken-Ei</b>", "Werfen – baut eine Brücke"));
            case "milk" -> give(p, Items.of(Material.MILK_BUCKET, "<white><b>Schutzmilch</b>", "30 s Schutz vor Fallen"));
            default -> give(p, new ItemStack(o.icon(), o.amount()));
        }
        bw.enforceGear(p);
        if (loud) {
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
            p.sendActionBar(Msg.mm("<green>Gekauft: <white>" + o.name()));
        }
        return true;
    }

    private static ItemStack potion(String name, PotionEffectType type, int sec, int amp, Color c) {
        ItemStack it = new ItemStack(Material.POTION);
        it.editMeta(m -> {
            if (m instanceof PotionMeta pm) {
                pm.addCustomEffect(new PotionEffect(type, sec * 20, amp), true);
                pm.setColor(c);
            }
            m.displayName(Msg.item("<white>" + name));
        });
        return it;
    }

    private static void give(Player p, ItemStack it) {
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    private static void removeTag(Player p, String tag, Material alsoType) {
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length; i++) {
            if (c[i] == null) continue;
            if (tag.equals(Items.tag(c[i])) && (alsoType == null || c[i].getType() == alsoType)) p.getInventory().setItem(i, null);
        }
    }

    // ------------------------------------------------------------------ Team-Verbesserungen

    private int[] costs(String id) {
        boolean big = bw.mode.big();
        return switch (id) {
            case "sharp" -> big ? new int[]{8} : new int[]{4};
            case "prot" -> big ? new int[]{5, 10, 20, 30} : new int[]{2, 4, 8, 16};
            case "haste" -> big ? new int[]{4, 6} : new int[]{2, 4};
            case "forge" -> big ? new int[]{4, 8, 12, 16} : new int[]{2, 4, 6, 8};
            case "heal" -> big ? new int[]{3} : new int[]{1};
            default -> new int[0];
        };
    }

    private int level(BTeam t, String id) {
        return switch (id) {
            case "sharp" -> t.sharp;
            case "prot" -> t.prot;
            case "haste" -> t.haste;
            case "forge" -> t.forge;
            case "heal" -> t.heal ? 1 : 0;
            default -> 0;
        };
    }

    void openUpgrades(Player p) {
        BTeam t = bw.teamOf.get(p.getUniqueId());
        if (t == null) return;
        Gui g = new Gui(6, Msg.mm("<dark_gray>Team-Verbesserungen")) {};
        upgrade(g, p, t, 10, "sharp", Material.IRON_SWORD, "Scharfe Klingen", new String[]{"Schärfe I auf allen Schwertern"});
        upgrade(g, p, t, 11, "prot", Material.IRON_CHESTPLATE, "Verstärkte Rüstung", new String[]{"Schutz I", "Schutz II", "Schutz III", "Schutz IV"});
        upgrade(g, p, t, 12, "haste", Material.GOLDEN_PICKAXE, "Flinke Hände", new String[]{"Eile I", "Eile II"});
        upgrade(g, p, t, 13, "forge", Material.FURNACE, "Schmiede", new String[]{"+50 % Eisen & Gold", "+100 % Eisen & Gold", "Smaragde in der Basis", "+200 % Eisen & Gold"});
        upgrade(g, p, t, 14, "heal", Material.BEACON, "Heilquelle", new String[]{"Regeneration in deiner Basis"});
        // Fallen
        int trapCost = t.traps.size() >= 3 ? -1 : 1 << t.traps.size();
        int i = 0;
        for (Trap tr : Trap.values()) {
            int slot = 28 + i++;
            int have = count(p, DIA);
            String costLine = trapCost < 0 ? "<red>Warteschlange voll (3)" : "Preis: " + trapCost + " <aqua>Diamant" + (have >= trapCost ? " <yellow>Klick" : " <red>(du hast " + have + ")");
            g.set(slot, Items.of(tr.icon, "<yellow><b>" + tr.label + "</b>", tr.desc, "Löst aus, wenn ein Gegner", "deine Basis betritt.", " ", costLine), e -> {
                if (!bw.inGame(p)) return;
                if (t.traps.size() >= 3) { Msg.send(p, "<red>Es sind schon 3 Fallen in der Warteschlange."); return; }
                int c = 1 << t.traps.size();
                if (count(p, DIA) < c) { Msg.send(p, "<red>Du brauchst " + c + " Diamanten."); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
                p.getInventory().removeItem(new ItemStack(DIA, c));
                t.traps.add(tr);
                teamMsg(t, "<white>" + p.getName() + "</white> <gray>hat eine <yellow>" + tr.label + "</yellow> gekauft.");
                openUpgrades(p);
            });
        }
        g.set(27, Items.of(Material.STRING, "<gray><b>Fallen</b>", "Nacheinander ausgelöst.", "Preis steigt: 1 → 2 → 4 Diamanten"));
        int qi = 0;
        for (Trap tr : t.traps) g.set(39 + qi++, Items.of(tr.icon, "<yellow>Falle #" + qi + ": " + tr.label));
        for (; qi < 3; qi++) g.set(39 + qi, Items.of(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>Falle #" + (qi + 1) + ": leer"));
        g.set(49, Items.of(Material.ARROW, "<white>Zurück zum Item-Shop"), e -> openShop(p, 0));
        g.fill(Items.filler());
        g.open(p);
    }

    private void upgrade(Gui g, Player p, BTeam t, int slot, String id, Material icon, String name, String[] tiers) {
        int lvl = level(t, id);
        int[] c = costs(id);
        List<String> lore = new ArrayList<>();
        for (int i = 0; i < tiers.length; i++)
            lore.add((i < lvl ? "<green>✔ " : "<gray>○ ") + tiers[i] + (i < lvl ? "" : " <dark_gray>– <aqua>" + c[i] + " Diamant"));
        lore.add(" ");
        boolean max = lvl >= tiers.length;
        int have = count(p, DIA);
        lore.add(max ? "<green>Komplett freigeschaltet" : have >= c[lvl] ? "<yellow>Klick = Stufe " + (lvl + 1) + " kaufen" : "<red>Zu wenig Diamanten <gray>(" + have + "/" + c[lvl] + ")");
        ItemStack it = Items.of(icon, Math.max(1, lvl), (max ? "<green>" : "<aqua>") + "<b>" + name + "</b>", lore.toArray(new String[0]));
        if (lvl > 0) Items.glow(it);
        g.set(slot, it, e -> {
            if (!bw.inGame(p) || level(t, id) >= tiers.length) return;
            int cost = costs(id)[level(t, id)];
            if (count(p, DIA) < cost) { Msg.send(p, "<red>Du brauchst " + cost + " Diamanten."); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
            p.getInventory().removeItem(new ItemStack(DIA, cost));
            switch (id) {
                case "sharp" -> t.sharp = 1;
                case "prot" -> t.prot++;
                case "haste" -> t.haste++;
                case "forge" -> t.forge++;
                case "heal" -> t.heal = true;
                default -> {}
            }
            teamMsg(t, "<white>" + p.getName() + "</white> <gray>hat <aqua>" + name + " " + roman(level(t, id)) + "</aqua> gekauft!");
            for (UUID m : t.members) {
                Player mp = org.bukkit.Bukkit.getPlayer(m);
                if (mp != null && bw.inGame(mp)) bw.enforceGear(mp);
            }
            openUpgrades(p);
        });
    }

    private void teamMsg(BTeam t, String mini) {
        for (UUID id : t.members) {
            Player p = org.bukkit.Bukkit.getPlayer(id);
            if (p == null) continue;
            Msg.send(p, "<aqua>[Team]</aqua> " + mini);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.8f);
        }
    }
}
