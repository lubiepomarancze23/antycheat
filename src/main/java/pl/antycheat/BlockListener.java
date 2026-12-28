package pl.antycheat;

import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.util.BoundingBox;
import java.util.ArrayDeque;

public class BlockListener implements Listener {
    private final AntyCheat plugin;

    BlockListener(AntyCheat plugin) { this.plugin = plugin; }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!plugin.active(p, Check.SCAFFOLD) || p.getGameMode() == GameMode.CREATIVE) return;
        PlayerData d = plugin.data(p);
        if (System.currentTimeMillis() < d.frozenUntil) {
            e.setCancelled(true);
            return;
        }
        int rate = perSecond(d.places);
        Block placed = e.getBlockPlaced();
        boolean underFeet = placed.getY() < p.getLocation().getY() - 0.5;
        String reason = null;
        if (rate > 14) reason = rate + " blokow na sekunde";
        else if (!looksAt(p, e.getBlockAgainst(), 0.2) && !looksAt(p, placed, 0.2)) reason = "stawia bez patrzenia";
        else if (underFeet && p.getLocation().getPitch() < 30) reason = "budowanie pod soba bez patrzenia w dol";

        if (reason == null) {
            d.scaffoldBuffer = Math.max(0, d.scaffoldBuffer - 1);
            return;
        }
        e.setCancelled(true);
        d.scaffoldBuffer = Math.min(8, d.scaffoldBuffer + 2);
        if (d.scaffoldBuffer >= 4) plugin.flag(p, Check.SCAFFOLD, reason);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!plugin.active(p, Check.NUKER) || p.getGameMode() == GameMode.CREATIVE) return;
        PlayerData d = plugin.data(p);
        if (System.currentTimeMillis() < d.frozenUntil) {
            e.setCancelled(true);
            return;
        }
        int rate = perSecond(d.breaks);
        AttributeInstance range = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double max = (range == null ? 4.5 : range.getValue()) + 1.5;
        String reason = null;
        if (rate > 30) reason = rate + " blokow na sekunde";
        else if (p.getEyeLocation().distance(e.getBlock().getLocation().add(0.5, 0.5, 0.5)) > max) reason = "za daleko";
        else if (!looksAt(p, e.getBlock(), 0.35)) reason = "kopie bez patrzenia";

        if (reason == null) {
            d.nukerBuffer = Math.max(0, d.nukerBuffer - 1);
            return;
        }
        e.setCancelled(true);
        d.nukerBuffer = Math.min(8, d.nukerBuffer + 2);
        if (d.nukerBuffer >= 4) plugin.flag(p, Check.NUKER, reason);
    }

    private int perSecond(ArrayDeque<Long> times) {
        long now = System.currentTimeMillis();
        times.addLast(now);
        while (now - times.peekFirst() > 1000) times.removeFirst();
        return times.size();
    }

    private boolean looksAt(Player p, Block b, double margin) {
        return BoundingBox.of(b).expand(margin).rayTrace(p.getEyeLocation().toVector(),
                p.getEyeLocation().getDirection(), 8.0) != null;
    }
}
