package pl.antycheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public class AntyCheat extends JavaPlugin {
    private final Map<UUID, PlayerData> players = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(new MoveListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockListener(this), this);
        CommandHandler cmd = new CommandHandler(this);
        getCommand("antycheat").setExecutor(cmd);
        getCommand("antycheat").setTabCompleter(cmd);
        getServer().getPluginManager().registerEvents(cmd, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = data(p);
                d.history.addLast(p.getBoundingBox());
                if (d.history.size() > 15) d.history.removeFirst();
            }
        }, 1L, 1L);
        // co 5 sekund punkty naruszen spadaja
        Bukkit.getScheduler().runTaskTimer(this,
                () -> players.values().forEach(d -> d.vl = Math.max(0, d.vl - 1)), 100L, 100L);
    }

    PlayerData data(Player p) {
        return players.computeIfAbsent(p.getUniqueId(), k -> new PlayerData());
    }

    void remove(Player p) { players.remove(p.getUniqueId()); }

    boolean enabled(Check c) { return getConfig().getBoolean("checks." + c.id()); }

    boolean active(Player p, Check c) {
        return enabled(c) && !p.hasPermission("antycheat.bypass");
    }

    void set(Check c, boolean value) {
        getConfig().set("checks." + c.id(), value);
        saveConfig();
    }

    void flag(Player p, Check c, String info) {
        PlayerData d = data(p);
        d.vl++;
        long now = System.currentTimeMillis();
        if (now - d.lastAlert > 1000) {
            d.lastAlert = now;
            Component msg = Component.text("[AntyCheat] ", NamedTextColor.RED)
                    .append(Component.text("Gracz " + p.getName() + " jest podejrzany o " + c.id(),
                            NamedTextColor.YELLOW))
                    .append(Component.text(" (" + info + ", punkty: " + (int) d.vl + ")",
                            NamedTextColor.GRAY));
            Bukkit.getOnlinePlayers().stream()
                    .filter(a -> a.hasPermission("antycheat.alerts"))
                    .forEach(a -> a.sendMessage(msg));
            getLogger().info(p.getName() + " " + c.id() + " " + info);
        }
        if (getConfig().getBoolean("kick.enabled") && d.vl >= getConfig().getInt("kick.violations")) {
            d.vl = 0;
            Bukkit.getScheduler().runTask(this, () -> p.kick(
                    Component.text("Wyrzucono za cheatowanie (" + c.id() + ")", NamedTextColor.RED)));
        }
    }
}
