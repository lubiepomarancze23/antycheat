package pl.antycheat;

import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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
        long now = System.currentTimeMillis();
        if (now < d.frozenUntil || now < d.placeLockUntil) {
            e.setCancelled(true);
            return;
        }
        int rate = perSecond(d.places);
        Block placed = e.getBlockPlaced();
        boolean underFeet = placed.getY() < p.getLocation().getY() - 0.5;
        Block against = e.getBlockAgainst();
        BlockFace face = against.getFace(placed); // ktora sciane kliknal
        boolean bridging = underFeet && face != null && face.getModY() == 0;
        int bridgeRate = bridging ? perSecond(d.bridge) : 0;
        String reason = null;
        boolean overGap = placed.getRelative(BlockFace.DOWN).isPassable();
        if (bridging && p.isSprinting()) reason = "budowanie w sprincie";
        else if (bridging && overGap && !p.isSneaking()
                && plugin.getConfig().getBoolean("bridge-require-sneak")) reason = "most bez kucania";
        else if (bridging && p.getLocation().getPitch() < 60) reason = "most bez patrzenia w dol";
        else if (bridgeRate > 5) reason = "za szybki most (" + bridgeRate + "/s)";
        else if (face != null && !faceVisible(p, against, face)) reason = "klika niewidoczna sciane bloku";
        else if (rate > 12) reason = rate + " blokow na sekunde";
        else if (!looksAt(p, against, 0.1)) reason = "stawia bez patrzenia";
        else if (underFeet && p.getLocation().getPitch() < 45) reason = "budowanie pod soba bez patrzenia w dol";

        if (reason == null) {
            d.scaffoldBuffer = Math.max(0, d.scaffoldBuffer - 1);
            return;
        }
        e.setCancelled(true);
        d.scaffoldBuffer = Math.min(8, d.scaffoldBuffer + 2);
        if (d.scaffoldBuffer >= 4) { // druga wpadka z rzedu
            plugin.flag(p, Check.SCAFFOLD, reason);
            d.placeLockUntil = now + 8000; // 8 s bez stawiania blokow
            d.frozenUntil = now + 3000;
        }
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

    // sciane widac tylko, gdy oczy sa po jej zewnetrznej stronie
    private boolean faceVisible(Player p, Block b, BlockFace face) {
        var eye = p.getEyeLocation();
        return switch (face) {
            case NORTH -> eye.getZ() < b.getZ() + 0.03;
            case SOUTH -> eye.getZ() > b.getZ() + 0.97;
            case WEST -> eye.getX() < b.getX() + 0.03;
            case EAST -> eye.getX() > b.getX() + 0.97;
            case UP -> eye.getY() > b.getY() + 0.45; // polbloki sa nizsze
            default -> true;
        };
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
