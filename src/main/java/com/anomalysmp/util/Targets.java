package com.anomalysmp.util;

import com.anomalysmp.Settings;
import com.anomalysmp.trust.TrustManager;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Tameable;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Who an ability may hit. Allies are teammates on the main scoreboard. */
public final class Targets {

    private final Settings settings;
    private final TrustManager trust;

    public Targets(Settings settings, TrustManager trust) {
        this.settings = settings;
        this.trust = trust;
    }

    public boolean sameTeam(Player a, Entity b) {
        if (!(b instanceof Player pb)) return false;
        // allies = players the caster trusts (/trust) or teammates on the main scoreboard
        if (trust.trusts(a.getUniqueId(), pb.getUniqueId())) return true;
        if (Bukkit.getScoreboardManager() == null) return false;
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team ta = sb.getEntryTeam(a.getName());
        Team tb = sb.getEntryTeam(pb.getName());
        return ta != null && ta.equals(tb);
    }

    public boolean isEnemy(Player caster, Entity e) {
        if (e.equals(caster)) return false;
        if (!(e instanceof LivingEntity le) || !le.isValid() || le.isDead()) return false;
        if (le instanceof Player p) {
            GameMode gm = p.getGameMode();
            if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) return false;
            if (p.isInvulnerable()) return false;
            return !sameTeam(caster, p);
        }
        if (!settings.affectMobs()) return false;
        if (le instanceof Tameable t && t.isTamed()) return false;
        return le instanceof Monster || le instanceof Slime || le instanceof Ghast || le instanceof Phantom;
    }

    public Location body(Entity e) {
        return e.getLocation().add(0, e.getHeight() * 0.5, 0);
    }

    public List<LivingEntity> enemies(Player caster, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        World w = center.getWorld();
        if (w == null) return out;
        double r2 = radius * radius;
        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (isEnemy(caster, e) && body(e).distanceSquared(center) <= r2) {
                out.add((LivingEntity) e);
            }
        }
        return out;
    }

    public List<Player> allies(Player caster, Location center, double radius) {
        List<Player> out = new ArrayList<>();
        World w = center.getWorld();
        if (w == null) return out;
        double r2 = radius * radius;
        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (e instanceof Player p && !p.equals(caster) && p.isValid() && !p.isDead()
                    && sameTeam(caster, p) && body(p).distanceSquared(center) <= r2) {
                out.add(p);
            }
        }
        return out;
    }

    /** First enemy in the crosshair within range, or null (also null if terrain blocks the line). */
    public LivingEntity rayEnemy(Player caster, double range) {
        Location eye = caster.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult res = caster.getWorld().rayTraceEntities(eye, dir, range, 0.6, e -> isEnemy(caster, e));
        if (res == null || !(res.getHitEntity() instanceof LivingEntity le) || res.getHitPosition() == null) return null;
        RayTraceResult block = caster.getWorld().rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (block != null && block.getHitPosition() != null) {
            double blockDist = block.getHitPosition().distance(eye.toVector());
            double entDist = res.getHitPosition().distance(eye.toVector());
            if (blockDist < entDist) return null;
        }
        return le;
    }

    /** Where the caster is looking (block surface) or the end of the range. */
    public Location aimPoint(Player caster, double range) {
        Location eye = caster.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult r = caster.getWorld().rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (r != null && r.getHitPosition() != null) {
            Vector hit = r.getHitPosition().clone();
            if (r.getHitBlockFace() != null) {
                hit.add(r.getHitBlockFace().getDirection().multiply(0.05));
            }
            return hit.toLocation(caster.getWorld());
        }
        return eye.clone().add(dir.clone().multiply(range));
    }
}
