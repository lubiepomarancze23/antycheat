package pl.antycheat;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

public class MoveListener implements Listener {
    private final AntyCheat plugin;

    MoveListener(AntyCheat plugin) { this.plugin = plugin; }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e instanceof PlayerTeleportEvent) return;
        Player p = e.getPlayer();
        PlayerData d = plugin.data(p);
        Location from = e.getFrom(), to = e.getTo();
        double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        double h = Math.hypot(dx, dz);
        if (h == 0 && dy == 0) return; // sam obrot glowa

        // zamrozony: moze tylko sie obracac i spadac
        if (System.currentTimeMillis() < d.frozenUntil) {
            if (h > 0 || dy > 0) {
                Location hold = new Location(from.getWorld(), from.getX(), Math.min(from.getY(), to.getY()),
                        from.getZ(), to.getYaw(), to.getPitch());
                d.setbackTarget = hold;
                e.setTo(hold);
            }
            return;
        }

        if (exempt(p)) {
            d.resetMovement();
            d.safe = to.clone();
            return;
        }
        boolean ground = nearGround(p, to);
        if (System.currentTimeMillis() < d.graceUntil) {
            d.resetMovement();
            if (ground) d.safe = to.clone();
            return;
        }
        if (d.safe == null || d.safe.getWorld() != to.getWorld()) d.safe = from.clone();

        Block below = to.clone().subtract(0, 0.6, 0).getBlock();
        if (below.getType() == Material.SLIME_BLOCK || Tag.BEDS.isTagged(below.getType())) {
            d.grace(1500); // odbicia
            return;
        }

        boolean setback = false;
        Location down = null;

        // --- SPEED ---
        if (plugin.active(p, Check.SPEED)) {
            double attr = value(p, Attribute.MOVEMENT_SPEED, 0.1);
            double factor = Math.max(1.0, attr / 0.13);
            Material under = to.clone().subtract(0, 1.2, 0).getBlock().getType();
            if (Tag.ICE.isTagged(below.getType()) || Tag.ICE.isTagged(under)) factor *= 2.0;
            d.avgSpeed = d.avgSpeed * 0.9 + h * 0.1;
            if (h > 0.66 * factor || d.avgSpeed > 0.45 * factor) d.speedBuffer += 4;
            else d.speedBuffer = Math.max(0, d.speedBuffer - 1);
            if (d.speedBuffer > 20) {
                plugin.flag(p, Check.SPEED, String.format("%.2f/tick", h));
                d.speedBuffer = 12;
                d.frozenUntil = System.currentTimeMillis() + 1000;
                setback = true;
            }
        }

        // --- FLY ---
        if (ground) {
            d.airTicks = 0;
            d.flyBuffer = 0;
            d.gravBuffer = 0;
        } else {
            d.airTicks++;
            if (plugin.active(p, Check.FLY)) {
                double rise = to.getY() - d.safe.getY();
                int jump = level(p, PotionEffectType.JUMP_BOOST);
                boolean tooHigh = dy > 0 && d.airTicks > 5 && rise > 1.4 + jump;
                boolean hover = d.airTicks > 12 + 3 * jump && dy > -0.2
                        && !p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
                if (tooHigh || hover) d.flyBuffer++;
                else d.flyBuffer = Math.max(0, d.flyBuffer - 1);
                // spadanie musi przyspieszac jak w grze (grawitacja)
                boolean noGravity = d.airTicks > 3 && dy > (d.lastDy - 0.08) * 0.98 + 0.03
                        && !p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
                if (noGravity) d.gravBuffer++;
                else d.gravBuffer = Math.max(0, d.gravBuffer - 1);
                if (d.flyBuffer > 3 || d.gravBuffer > 4) {
                    d.gravBuffer = 0;
                    plugin.flag(p, Check.FLY, "w powietrzu " + d.airTicks + " tickow");
                    d.flyBuffer = 0;
                    d.frozenUntil = System.currentTimeMillis() + 5000;
                    down = groundBelow(to);
                    setback = true;
                }
            }
        }

        d.lastDy = dy;

        // --- NOFALL ---
        if (!ground && dy < 0) {
            d.fallDistance -= dy;
        } else if (ground && d.fallDistance > 0) {
            checkFall(p, d, d.fallDistance, to);
            d.fallDistance = 0;
        }

        // --- JESUS ---
        if (plugin.active(p, Check.JESUS)) {
            boolean onWater = !ground && Math.abs(dy) < 0.05 && h > 0.05
                    && to.getBlock().getType().isAir()
                    && to.clone().subtract(0, 0.15, 0).getBlock().getType() == Material.WATER;
            d.jesusBuffer = onWater ? d.jesusBuffer + 1 : 0;
            if (d.jesusBuffer > 8) {
                plugin.flag(p, Check.JESUS, "chodzenie po wodzie");
                d.jesusBuffer = 0;
                setback = true;
            }
        }

        if (setback) {
            Location back = down != null ? down : d.safe.clone();
            p.setFallDistance(0);
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            d.setbackTarget = back;
            d.fallDistance = 0;
            d.airTicks = 0;
            e.setTo(back);
        } else if (ground && d.speedBuffer == 0) {
            d.safe = to.clone();
        }
    }

    // ziemia prosto pod graczem, null jesli pod nim jest pustka
    private Location groundBelow(Location from) {
        var hit = from.getWorld().rayTraceBlocks(from, new org.bukkit.util.Vector(0, -1, 0), 320,
                FluidCollisionMode.ALWAYS, true);
        if (hit == null) return null;
        Location l = from.clone();
        l.setY(hit.getHitPosition().getY());
        return l;
    }

    private void checkFall(Player p, PlayerData d, double fall, Location land) {
        if (!plugin.active(p, Check.NOFALL)) return;
        double safeFall = value(p, Attribute.SAFE_FALL_DISTANCE, 3.0);
        if (fall <= safeFall + 1.5) return;
        Material feet = land.getBlock().getType();
        Material under = land.clone().subtract(0, 0.6, 0).getBlock().getType();
        if (feet == Material.WATER || feet == Material.COBWEB || feet == Material.POWDER_SNOW
                || under == Material.POWDER_SNOW || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)) return;
        long landedAt = System.currentTimeMillis();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.isDead() || p.isInWater()) return;
            if (System.currentTimeMillis() < d.graceUntil) return;
            if (d.lastFallDamage >= landedAt - 1000) return; // serwer zadal obrazenia
            plugin.flag(p, Check.NOFALL, String.format("upadek %.1f", fall));
            p.damage(fall - safeFall, DamageSource.builder(DamageType.FALL).build());
        }, 10L);
    }

    private boolean exempt(Player p) {
        GameMode gm = p.getGameMode();
        return gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR || p.getAllowFlight()
                || p.isGliding() || p.isRiptiding() || p.isSwimming() || p.isInsideVehicle()
                || p.isClimbing() || p.isInWater() || p.isInLava() || p.isDead()
                || p.hasPotionEffect(PotionEffectType.LEVITATION)
                || inSpecialBlock(p);
    }

    private boolean inSpecialBlock(Player p) {
        Block b = p.getLocation().getBlock();
        for (Block x : new Block[]{b, b.getRelative(0, 1, 0)}) {
            Material m = x.getType();
            if (Tag.CLIMBABLE.isTagged(m) || m == Material.COBWEB || m == Material.POWDER_SNOW
                    || m == Material.HONEY_BLOCK || m == Material.BUBBLE_COLUMN) return true;
        }
        return false;
    }

    // liczone po stronie serwera, nie ufamy p.isOnGround()
    private boolean nearGround(Player p, Location loc) {
        World w = loc.getWorld();
        for (double x = -0.35; x <= 0.35; x += 0.35) {
            for (double z = -0.35; z <= 0.35; z += 0.35) {
                for (double y : new double[]{0.0, -0.6}) {
                    if (!w.getBlockAt(loc.clone().add(x, y, z)).isPassable()) return true;
                }
                // ploty i mury maja 1.5 bloku wysokosci
                Material low = w.getBlockAt(loc.clone().add(x, -1.2, z)).getType();
                if (Tag.FENCES.isTagged(low) || Tag.WALLS.isTagged(low)
                        || Tag.FENCE_GATES.isTagged(low)) return true;
            }
        }
        BoundingBox box = BoundingBox.of(loc.clone().subtract(0, 0.5, 0), 0.8, 0.8, 0.8);
        return !w.getNearbyEntities(box, en -> en != p && (en instanceof Boat || en instanceof Shulker)).isEmpty();
    }

    private static double value(Player p, Attribute a, double def) {
        AttributeInstance i = p.getAttribute(a);
        return i == null ? def : i.getValue();
    }

    private static int level(Player p, PotionEffectType type) {
        PotionEffect ef = p.getPotionEffect(type);
        return ef == null ? 0 : ef.getAmplifier() + 1;
    }

    // ---- wyjatki, zeby nie karac niewinnych ----

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            plugin.data(p).lastFallDamage = System.currentTimeMillis();
        } else if (e instanceof EntityDamageByEntityEvent
                || e.getCause().name().contains("EXPLOSION")) {
            plugin.data(p).grace(1200);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent e) {
        double len = e.getVelocity().length();
        if (len > 0.1) plugin.data(e.getPlayer()).grace((long) Math.min(4000, 800 + len * 800));
    }

    @EventHandler
    public void onWind(ProjectileHitEvent e) {
        if (e.getEntity() instanceof AbstractWindCharge) {
            e.getEntity().getLocation().getNearbyPlayers(6).forEach(p -> plugin.data(p).grace(3000));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        PlayerData d = plugin.data(e.getPlayer());
        Location t = d.setbackTarget;
        d.setbackTarget = null;
        if (t != null && t.getWorld() == e.getTo().getWorld() && t.distanceSquared(e.getTo()) < 0.01) return;
        d.safe = e.getTo().clone();
        d.frozenUntil = 0;
        d.history.clear();
        d.grace(2000);
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) { plugin.data(e.getPlayer()).grace(4000); }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) {
        PlayerData d = plugin.data(e.getPlayer());
        d.safe = null;
        d.frozenUntil = 0;
        d.grace(3000);
    }
    @EventHandler public void onMode(PlayerGameModeChangeEvent e) { plugin.data(e.getPlayer()).grace(3000); }
    @EventHandler public void onRiptide(PlayerRiptideEvent e) { plugin.data(e.getPlayer()).grace(4000); }
    @EventHandler public void onGlide(EntityToggleGlideEvent e) {
        if (e.getEntity() instanceof Player p) plugin.data(p).grace(2500);
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { plugin.remove(e.getPlayer()); }
}
