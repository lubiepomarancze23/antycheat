package pl.antycheat;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import java.util.ArrayList;
import java.util.List;

public class CombatListener implements Listener {
    private final AntyCheat plugin;

    CombatListener(AntyCheat plugin) { this.plugin = plugin; }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        if (!(e.getAttacked() instanceof LivingEntity target)) return;
        PlayerData d = plugin.data(p);
        if (System.currentTimeMillis() < d.frozenUntil) { // zamrozony nie moze tez bic
            e.setCancelled(true);
            return;
        }
        long now = System.currentTimeMillis();

        d.attacks.addLast(now);
        while (now - d.attacks.peekFirst() > 1000) d.attacks.removeFirst();
        if (plugin.active(p, Check.AUTOCLICKER) && d.attacks.size() > plugin.getConfig().getInt("max-cps")) {
            plugin.flag(p, Check.AUTOCLICKER, d.attacks.size() + " CPS");
            e.setCancelled(true);
        }

        Vector eye = p.getEyeLocation().toVector();
        BoundingBox b = target.getBoundingBox();
        // gracz widzi cel z opoznieniem, wiec sprawdzamy tez jego starsze pozycje
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(b);
        if (target instanceof Player t) {
            int ticks = Math.min(15, 5 + p.getPing() / 50);
            var it = plugin.data(t).history.descendingIterator();
            while (it.hasNext() && ticks-- > 0) boxes.add(it.next());
        }
        double dist = Double.MAX_VALUE;
        for (BoundingBox x : boxes) {
            dist = Math.min(dist, eye.distance(new Vector(
                    Math.clamp(eye.getX(), x.getMinX(), x.getMaxX()),
                    Math.clamp(eye.getY(), x.getMinY(), x.getMaxY()),
                    Math.clamp(eye.getZ(), x.getMinZ(), x.getMaxZ()))));
        }

        if (plugin.active(p, Check.REACH) && p.getGameMode() != GameMode.CREATIVE) {
            AttributeInstance range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
            double max = (range == null ? 3.0 : range.getValue()) + 0.35;
            if (dist > max) {
                plugin.flag(p, Check.REACH, String.format("%.2f bloku", dist));
                e.setCancelled(true);
            }
        }

        if (plugin.active(p, Check.KILLAURA)) {
            if (dist > 1.2) {
                Vector to = b.getCenter().subtract(eye);
                double angle = Math.toDegrees(p.getEyeLocation().getDirection().angle(to));
                if (angle > 70) {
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
        if (plugin.active(p, Check.HITBOX) && dist > 0.8) {
            double margin = target instanceof Player ? 0.08 : 0.4; // moby nie maja historii
            Vector look = p.getEyeLocation().getDirection();
            double length = dist + 3.0;
            boolean hit = boxes.stream()
                    .anyMatch(x -> x.clone().expand(margin).rayTrace(eye, look, length) != null);
            if (hit) {
                d.hitboxBuffer = Math.max(0, d.hitboxBuffer - 1);
            } else {
                e.setCancelled(true); // cios obok nie wchodzi od razu
                d.hitboxBuffer = Math.min(8, d.hitboxBuffer + 2);
                if (d.hitboxBuffer >= 4) plugin.flag(p, Check.HITBOX, "cios obok gracza (hitbox)");
            }
        }

        if (plugin.active(p, Check.WALL) && boxes.stream().noneMatch(x -> canSee(p, x))) {
            e.setCancelled(true);
            d.wallBuffer++;
            if (d.wallBuffer >= 2) plugin.flag(p, Check.WALL, "bicie przez sciane");
        } else {
            d.wallBuffer = 0;
        }

        d.lastTarget = target.getUniqueId();
        d.lastAttack = now;
    }

    // widac cel, jesli chociaz jeden punkt jego hitboxa nie jest zasloniety blokiem
    private boolean canSee(Player p, BoundingBox b) {
        Location eye = p.getEyeLocation();
        double[] xs = {b.getMinX() + 0.05, b.getCenterX(), b.getMaxX() - 0.05};
        double[] ys = {b.getMinY() + 0.1, b.getCenterY(), b.getMaxY() - 0.1};
        double[] zs = {b.getMinZ() + 0.05, b.getCenterZ(), b.getMaxZ() - 0.05};
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    Vector dir = new Vector(x, y, z).subtract(eye.toVector());
                    double len = dir.length();
                    if (len < 0.1) return true;
                    if (p.getWorld().rayTraceBlocks(eye, dir.normalize(), len,
                            FluidCollisionMode.NEVER, true) == null) return true;
                }
            }
        }
        return false;
    }
}
