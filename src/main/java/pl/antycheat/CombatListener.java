package pl.antycheat;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

public class CombatListener implements Listener {
    private final AntyCheat plugin;

    CombatListener(AntyCheat plugin) { this.plugin = plugin; }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        if (!(e.getAttacked() instanceof LivingEntity target)) return;
        PlayerData d = plugin.data(p);
        long now = System.currentTimeMillis();

        d.attacks.addLast(now);
        while (now - d.attacks.peekFirst() > 1000) d.attacks.removeFirst();
        if (plugin.active(p, Check.AUTOCLICKER) && d.attacks.size() > plugin.getConfig().getInt("max-cps")) {
            plugin.flag(p, Check.AUTOCLICKER, d.attacks.size() + " CPS");
            e.setCancelled(true);
        }

        Vector eye = p.getEyeLocation().toVector();
        BoundingBox b = target.getBoundingBox();
        Vector closest = new Vector(
                Math.clamp(eye.getX(), b.getMinX(), b.getMaxX()),
                Math.clamp(eye.getY(), b.getMinY(), b.getMaxY()),
                Math.clamp(eye.getZ(), b.getMinZ(), b.getMaxZ()));
        double dist = eye.distance(closest);

        if (plugin.active(p, Check.REACH) && p.getGameMode() != GameMode.CREATIVE) {
            AttributeInstance range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
            double max = (range == null ? 3.0 : range.getValue()) + 0.5
                    + Math.min(0.8, p.getPing() / 250.0);
            if (dist > max) {
                plugin.flag(p, Check.REACH, String.format("%.2f bloku", dist));
                e.setCancelled(true);
            }
        }

        if (plugin.active(p, Check.KILLAURA)) {
            if (dist > 1.2) {
                Vector to = b.getCenter().subtract(eye);
                double angle = Math.toDegrees(p.getEyeLocation().getDirection().angle(to));
                if (angle > 80) {
                    d.angleBuffer += 2;
                    if (d.angleBuffer >= 4) {
                        plugin.flag(p, Check.KILLAURA, "kat " + (int) angle);
                        e.setCancelled(true);
                    }
                } else d.angleBuffer = Math.max(0, d.angleBuffer - 1);
            }
            if (d.lastTarget != null && !d.lastTarget.equals(target.getUniqueId()) && now - d.lastAttack < 45) {
                plugin.flag(p, Check.KILLAURA, "wiele celow naraz");
                e.setCancelled(true);
            }
        }
        d.lastTarget = target.getUniqueId();
        d.lastAttack = now;
    }
}
