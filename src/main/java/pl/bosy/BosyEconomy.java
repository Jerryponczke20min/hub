package pl.bosy;

import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.ObjLongConsumer;
import java.util.function.ToLongFunction;

/** Udostępnia forsę z BosyBoard (w groszach) innym pluginom przez Vault. */
@SuppressWarnings("deprecation")
final class BosyEconomy extends AbstractEconomy {
    private static final long MAX = 100_000_000_000_000L; // tyle samo co w BosyBoard

    private final ToLongFunction<UUID> get;
    private final ObjLongConsumer<UUID> set;

    private BosyEconomy(ToLongFunction<UUID> get, ObjLongConsumer<UUID> set) {
        this.get = get;
        this.set = set;
    }

    static void register(JavaPlugin plugin, ToLongFunction<UUID> get, ObjLongConsumer<UUID> set) {
        Bukkit.getServicesManager().register(Economy.class, new BosyEconomy(get, set), plugin, ServicePriority.Highest);
    }

    private EconomyResponse change(OfflinePlayer p, double amount, boolean add) {
        long old = get.applyAsLong(p.getUniqueId());
        long cents = Math.round(amount * 100);
        String error = null;
        if (!(amount >= 0) || cents > MAX) error = "Zła kwota";
        else if (!add && old < cents) error = "Za mało forsy";
        else if (add && old + cents > MAX) error = "Przekroczony limit";
        if (error != null) return new EconomyResponse(0, old / 100.0, ResponseType.FAILURE, error);
        long now = add ? old + cents : old - cents;
        set.accept(p.getUniqueId(), now);
        return new EconomyResponse(amount, now / 100.0, ResponseType.SUCCESS, null);
    }

    @Override public boolean hasAccount(OfflinePlayer p) { return true; }
    @Override public double getBalance(OfflinePlayer p) { return get.applyAsLong(p.getUniqueId()) / 100.0; }
    @Override public boolean has(OfflinePlayer p, double a) { return get.applyAsLong(p.getUniqueId()) >= Math.round(a * 100); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer p, double a) { return change(p, a, false); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer p, double a) { return change(p, a, true); }

    // wersje po nicku (dla starszych pluginów)
    @Override public boolean hasAccount(String n) { return true; }
    @Override public boolean hasAccount(String n, String w) { return true; }
    @Override public double getBalance(String n) { return getBalance(Bukkit.getOfflinePlayer(n)); }
    @Override public double getBalance(String n, String w) { return getBalance(n); }
    @Override public boolean has(String n, double a) { return has(Bukkit.getOfflinePlayer(n), a); }
    @Override public boolean has(String n, String w, double a) { return has(n, a); }
    @Override public EconomyResponse withdrawPlayer(String n, double a) { return change(Bukkit.getOfflinePlayer(n), a, false); }
    @Override public EconomyResponse withdrawPlayer(String n, String w, double a) { return withdrawPlayer(n, a); }
    @Override public EconomyResponse depositPlayer(String n, double a) { return change(Bukkit.getOfflinePlayer(n), a, true); }
    @Override public EconomyResponse depositPlayer(String n, String w, double a) { return depositPlayer(n, a); }
    @Override public boolean createPlayerAccount(String n) { return true; }
    @Override public boolean createPlayerAccount(String n, String w) { return true; }

    @Override public boolean isEnabled() { return true; }
    @Override public String getName() { return "BosyBoard"; }
    @Override public int fractionalDigits() { return 2; }
    @Override public String format(double a) { return String.format(Locale.US, "%.2f$", a); }
    @Override public String currencyNamePlural() { return "$"; }
    @Override public String currencyNameSingular() { return "$"; }

    // banków nie ma
    private static EconomyResponse noBank() {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Brak banków");
    }
    @Override public boolean hasBankSupport() { return false; }
    @Override public EconomyResponse createBank(String n, String p) { return noBank(); }
    @Override public EconomyResponse deleteBank(String n) { return noBank(); }
    @Override public EconomyResponse bankBalance(String n) { return noBank(); }
    @Override public EconomyResponse bankHas(String n, double a) { return noBank(); }
    @Override public EconomyResponse bankWithdraw(String n, double a) { return noBank(); }
    @Override public EconomyResponse bankDeposit(String n, double a) { return noBank(); }
    @Override public EconomyResponse isBankOwner(String n, String p) { return noBank(); }
    @Override public EconomyResponse isBankMember(String n, String p) { return noBank(); }
    @Override public List<String> getBanks() { return List.of(); }
}
