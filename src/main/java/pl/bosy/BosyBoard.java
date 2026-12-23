package pl.bosy;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Pieniądze są trzymane w groszach (long), żeby nie gubić reszty. */
public final class BosyBoard extends JavaPlugin implements Listener {

    private static final long MAX = 100_000_000_000_000L; // bilion w groszach
    private static final long HOUR = 3_600_000L;

    private File file;
    private YamlConfiguration data;
    private NamespacedKey chequeKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        file = new File(getDataFolder(), "data.yml");
        data = new YamlConfiguration();
        if (file.exists()) {
            // uszkodzony plik zatrzymuje plugin, zamiast zostać nadpisany pustym
            try { data.load(file); }
            catch (Exception e) { throw new IllegalStateException("Nie można wczytać data.yml", e); }
        }
        chequeKey = new NamespacedKey(this, "czek");
        BosyEconomy.register(this, id -> balance(id, "forsa"), (id, v) -> setBalance(id, "forsa", v));
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(p -> {
            update(p);
            refreshCheques(p);
        }), 1L, 20L);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers())
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    // ---------- dane ----------

    private void save() {
        try { data.save(file); }
        catch (IOException e) { getLogger().severe("Nie można zapisać data.yml: " + e.getMessage()); }
    }

    private long balance(UUID id, String currency) { return data.getLong("players." + id + "." + currency); }

    private void setBalance(UUID id, String currency, long value) {
        data.set("players." + id + "." + currency, Math.max(0, Math.min(MAX, value)));
        save();
    }

    // ---------- scoreboard ----------

    @EventHandler public void onJoin(PlayerJoinEvent e) { update(e.getPlayer()); refreshCheques(e.getPlayer()); }

    private void update(Player p) {
        Scoreboard board = p.getScoreboard();
        Objective o = board.getObjective("bosy");
        if (o == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            Component title = Component.text().decorate(TextDecoration.BOLD)
                    .append(Component.text("✦ ", TextColor.color(0xA95CFF)))
                    .append(gradient(getConfig().getString("tytul", ""), 0xA95CFF, 0xFFAA1D))
                    .append(Component.text(" ✦", TextColor.color(0xFFAA1D))).build();
            o = board.registerNewObjective("bosy", Criteria.DUMMY, title);
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank()); // bez czerwonych cyferek
            p.setScoreboard(board);
        }
        UUID id = p.getUniqueId();
        long minutes = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200;
        List<Component> lines = List.of(
                Component.empty(),
                row("Nɪᴄᴋ", Component.text(p.getName(), NamedTextColor.WHITE)),
                row("Rᴀɴɢᴀ", legacy(data.getString("players." + id + ".ranga", "&7Gracz"))),
                row("Kʟᴀɴ", legacy(data.getString("players." + id + ".klan", "&7Brak"))),
                row("Fᴏʀsᴀ", Component.text(compact(balance(id, "forsa")) + "$", NamedTextColor.GREEN)),
                row("Vᴘʟɴ", Component.text(String.format(Locale.US, "%.2f zł", balance(id, "vpln") / 100.0), NamedTextColor.AQUA))
                        .color(NamedTextColor.AQUA),
                row("K/D", legacy("&c" + p.getStatistic(Statistic.PLAYER_KILLS) + " ⚔ &7/ &f"
                        + p.getStatistic(Statistic.DEATHS) + " ☠")),
                row("Czᴀs", Component.text(minutes / 60 + "h " + minutes % 60 + "m", NamedTextColor.YELLOW)),
                Component.text(" "),
                Component.text().append(Component.text("⚡ ", NamedTextColor.YELLOW))
                        .append(Component.text(getConfig().getString("stopka", ""), NamedTextColor.GREEN))
                        .append(Component.text(" ⚡", NamedTextColor.YELLOW)).build());
        for (int i = 0; i < lines.size(); i++) {
            Score score = o.getScore("linia" + i);
            score.setScore(lines.size() - i);
            score.customName(lines.get(i));
        }
    }

    private static Component row(String label, Component value) {
        return Component.text().append(Component.text("• " + label + ": ", NamedTextColor.WHITE)).append(value).build();
    }

    private static Component gradient(String s, int from, int to) {
        TextComponent.Builder b = Component.text();
        for (int i = 0; i < s.length(); i++)
            b.append(Component.text(String.valueOf(s.charAt(i)), TextColor.lerp(
                    s.length() < 2 ? 0 : (float) i / (s.length() - 1), TextColor.color(from), TextColor.color(to))));
        return b.build();
    }

    // ---------- komendy ----------

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("czek")) { createCheque(s, args); return true; }
        if ((name.equals("forsa") || name.equals("vpln")) && args.length == 0 && s instanceof Player p) {
            msg(s, "&7Masz: &a" + full(balance(p.getUniqueId(), name)) + (name.equals("forsa") ? "$" : " zł"));
            return true;
        }
        if (!s.hasPermission("bosy.admin")) { msg(s, "&cBrak uprawnień."); return true; }
        if (name.equals("ranga") || name.equals("klan")) {
            OfflinePlayer target = args.length < 2 ? null : find(args[0]);
            if (target == null) { msg(s, "&cUżycie: /" + name + " <gracz> <napis z kolorami &>"); return true; }
            data.set("players." + target.getUniqueId() + "." + name, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            save();
            msg(s, "&aUstawiono.");
            return true;
        }
        String action = args.length == 3 ? args[0].toLowerCase(Locale.ROOT) : "";
        OfflinePlayer target = args.length == 3 ? find(args[1]) : null;
        long amount = args.length == 3 ? parse(args[2]) : -1;
        if (!List.of("daj", "zabierz", "ustaw").contains(action) || target == null || amount < 0) {
            msg(s, "&cUżycie: /" + name + " <daj|zabierz|ustaw> <gracz> <kwota, np. 500, 10k, 2m>");
            return true;
        }
        long old = balance(target.getUniqueId(), name);
        setBalance(target.getUniqueId(), name, action.equals("daj") ? old + amount
                : action.equals("zabierz") ? old - amount : amount);
        msg(s, "&aGracz " + target.getName() + " ma teraz " + full(balance(target.getUniqueId(), name))
                + (name.equals("forsa") ? "$" : " zł"));
        return true;
    }

    private static OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] args) {
        String name = cmd.getName();
        if (name.equals("czek")) return args.length == 1 ? List.of("100", "1k", "10k") : List.of();
        if (!s.hasPermission("bosy.admin")) return List.of();
        if ((name.equals("forsa") || name.equals("vpln")) && args.length == 1)
            return List.of("daj", "zabierz", "ustaw").stream().filter(x -> x.startsWith(args[0])).toList();
        return null; // podpowiada graczy
    }

    // ---------- czeki ----------

    private void createCheque(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) { msg(s, "&cTylko w grze."); return; }
        long amount = args.length == 1 ? parse(args[0]) : -1;
        if (amount < 100) { msg(p, "&cUżycie: /czek <kwota, minimum 1$>"); return; }
        long money = balance(p.getUniqueId(), "forsa");
        if (money < amount) { msg(p, "&cMasz za mało forsy. Twój stan: " + full(money) + "$"); return; }
        if (p.getInventory().firstEmpty() < 0) { msg(p, "&cZrób miejsce w ekwipunku."); return; }
        String id = UUID.randomUUID().toString();
        data.set("czeki." + id + ".kwota", amount);
        data.set("czeki." + id + ".czas", System.currentTimeMillis());
        data.set("czeki." + id + ".autor", p.getName());
        setBalance(p.getUniqueId(), "forsa", money - amount); // zapisuje też czek
        ItemStack item = new ItemStack(Material.PAPER);
        describe(item, id);
        p.getInventory().addItem(item);
        msg(p, "&aStworzono czek na " + full(amount) + "$.");
        update(p);
    }

    /** 3% aktualnej wartości za każdą pełną godzinę od stworzenia. */
    private long value(String id) {
        long amount = data.getLong("czeki." + id + ".kwota");
        long hours = Math.max(0, (System.currentTimeMillis() - data.getLong("czeki." + id + ".czas")) / HOUR);
        return (long) (amount * Math.pow(0.97, hours));
    }

    private void describe(ItemStack item, String id) {
        ItemMeta m = item.getItemMeta();
        m.displayName(legacy("&a&lCzek " + full(value(id)) + "$"));
        m.lore(List.of(
                legacy("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬"),
                legacy("&7Wystawił: &f" + data.getString("czeki." + id + ".autor")),
                legacy("&7Kwota początkowa: &f" + full(data.getLong("czeki." + id + ".kwota")) + "$"),
                legacy("&7Obecna wartość: &a" + full(value(id)) + "$"),
                Component.empty(),
                legacy("&eWeź do ręki i kliknij PPM,"),
                legacy("&eaby wypłacić forsę na konto."),
                Component.empty(),
                legacy("&cCo godzinę czek traci 3% swojej wartości!"),
                legacy("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬")));
        m.getPersistentDataContainer().set(chequeKey, PersistentDataType.STRING, id);
        m.setItemModel(new NamespacedKey("bosy", "czek"));
        item.setItemMeta(m);
    }

    private String chequeId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(chequeKey, PersistentDataType.STRING);
    }

    private void refreshCheques(Player p) {
        ItemStack[] all = p.getInventory().getContents();
        for (int i = 0; i < all.length; i++) {
            String id = chequeId(all[i]);
            if (id == null || !data.contains("czeki." + id)) continue;
            ItemStack fresh = all[i].clone();
            describe(fresh, id);
            if (!fresh.equals(all[i])) p.getInventory().setItem(i, fresh);
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String id = chequeId(e.getItem());
        if (id == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        if (!data.contains("czeki." + id)) { // już wypłacony (np. skopiowany item)
            msg(p, "&cTen czek jest już nieważny.");
            return;
        }
        long value = value(id);
        data.set("czeki." + id, null);
        setBalance(p.getUniqueId(), "forsa", balance(p.getUniqueId(), "forsa") + value);
        ItemStack item = p.getInventory().getItem(hand);
        item.setAmount(item.getAmount() - 1);
        p.getInventory().setItem(hand, item);
        Component text = Component.text("Dodano " + full(value) + "$ na konto.", NamedTextColor.GREEN);
        p.showTitle(Title.title(Component.empty(), text));
        p.sendMessage(text);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        update(p);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix())
            if (chequeId(i) != null) { e.getInventory().setResult(null); return; }
    }

    // ---------- pomocnicze ----------

    /** "500", "10k", "2,5m" -> grosze; -1 gdy zapis jest zły. */
    private static long parse(String s) {
        String v = s.toLowerCase(Locale.ROOT).replace(',', '.');
        if (!v.matches("\\d{1,13}(\\.\\d{1,2})?[km]?")) return -1;
        int shift = v.endsWith("k") ? 5 : v.endsWith("m") ? 8 : 2;
        BigDecimal n = new BigDecimal(v.replaceAll("[km]", "")).movePointRight(shift);
        return n.compareTo(BigDecimal.valueOf(MAX)) > 0 ? -1 : n.longValue();
    }

    private static String full(long cents) {
        return BigDecimal.valueOf(cents, 2).stripTrailingZeros().toPlainString();
    }

    private static String compact(long cents) {
        BigDecimal v = BigDecimal.valueOf(cents, 2);
        String suffix = "";
        if (cents >= 100_000_000L) { v = v.movePointLeft(6); suffix = "m"; }
        else if (cents >= 100_000L) { v = v.movePointLeft(3); suffix = "k"; }
        return v.setScale(1, RoundingMode.DOWN).stripTrailingZeros().toPlainString() + suffix;
    }

    private static Component legacy(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static void msg(CommandSender s, String m) { s.sendMessage(legacy(m)); }
}
