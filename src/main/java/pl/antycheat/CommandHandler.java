package pl.antycheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;

public class CommandHandler implements TabExecutor, Listener {
    private final AntyCheat plugin;

    CommandHandler(AntyCheat plugin) { this.plugin = plugin; }

    private static class Menu implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("antycheat.admin")) {
            s.sendMessage(Component.text("Brak uprawnien.", NamedTextColor.RED));
            return true;
        }
        if (a.length == 0 && s instanceof Player p) {
            Menu menu = new Menu();
            menu.inv = Bukkit.createInventory(menu, 18, Component.text("AntyCheat"));
            draw(menu.inv);
            p.openInventory(menu.inv);
        } else if (a.length == 0 || a[0].equalsIgnoreCase("list")) {
            for (Check c : Check.values()) status(s, c);
        } else if (a[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            s.sendMessage(Component.text("Przeladowano config.", NamedTextColor.GREEN));
        } else {
            Check c = Check.byId(a[0]);
            if (c != null && a.length == 2 && (a[1].equalsIgnoreCase("on") || a[1].equalsIgnoreCase("off"))) {
                plugin.set(c, a[1].equalsIgnoreCase("on"));
                status(s, c);
            } else {
                s.sendMessage(Component.text("Uzycie: /antycheat [list|reload|<opcja> on|off]", NamedTextColor.YELLOW));
            }
        }
        return true;
    }

    private void status(CommandSender s, Check c) {
        boolean on = plugin.enabled(c);
        s.sendMessage(Component.text(c.id() + ": " + (on ? "WLACZONE" : "WYLACZONE"),
                on ? NamedTextColor.GREEN : NamedTextColor.RED));
    }

    private void draw(Inventory inv) {
        for (Check c : Check.values()) {
            boolean on = plugin.enabled(c);
            ItemStack item = new ItemStack(on ? Material.LIME_WOOL : Material.RED_WOOL);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text(c.id() + (on ? " - ON" : " - OFF"),
                    on ? NamedTextColor.GREEN : NamedTextColor.RED));
            item.setItemMeta(meta);
            inv.setItem(c.ordinal(), item);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (!e.getWhoClicked().hasPermission("antycheat.admin") || slot < 0 || slot >= Check.values().length) return;
        Check c = Check.values()[slot];
        plugin.set(c, !plugin.enabled(c));
        draw(e.getInventory());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (Check c : Check.values()) out.add(c.id());
            out.add("list");
            out.add("reload");
        } else if (a.length == 2 && Check.byId(a[0]) != null) {
            out.add("on");
            out.add("off");
        }
        out.removeIf(x -> !x.startsWith(a[a.length - 1].toLowerCase(Locale.ROOT)));
        return out;
    }
}
