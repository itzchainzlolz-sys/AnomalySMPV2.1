package com.anomalysmp.util;

import com.anomalysmp.Settings;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.util.Vector;

import java.util.function.Consumer;

/** Particle / sound helpers. Every particle count goes through n() so performance.particle-multiplier applies. */
public final class Fx {

    private final Settings settings;

    public Fx(Settings settings) {
        this.settings = settings;
    }

    public int n(int base) {
        return Math.max(1, (int) Math.round(base * settings.particleMultiplier()));
    }

    /** Sounds are given by vanilla key (e.g. "block.beacon.activate"); unknown keys are silently ignored by clients. */
    public void sound(Location l, String key, float volume, float pitch) {
        World w = l.getWorld();
        if (w == null) return;
        w.playSound(l, key, SoundCategory.PLAYERS, volume, pitch);
    }

    public void particle(Location l, Particle p, int count, double dx, double dy, double dz, double speed) {
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(p, l, n(count), dx, dy, dz, speed);
    }

    public <T> void particle(Location l, Particle p, int count, double dx, double dy, double dz, double speed, T data) {
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(p, l, n(count), dx, dy, dz, speed, data);
    }

    public void dust(Location l, Color c, float size, int count, double spread) {
        particle(l, Particle.DUST, count, spread, spread, spread, 0, new Particle.DustOptions(c, size));
    }

    /** Exactly one dust particle, unscaled (callers scale their own loops). */
    public void dustPoint(Location l, Color c, float size) {
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size));
    }

    /** count = 0 makes the offsets act as a direction vector, scaled by speed. */
    public void directional(Location l, Particle p, Vector dir, double speed) {
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(p, l, 0, dir.getX(), dir.getY(), dir.getZ(), speed);
    }

    public void ring(Location center, double radius, int points, double yOffset, double phase, Consumer<Location> each) {
        World w = center.getWorld();
        int pts = n(points);
        for (int i = 0; i < pts; i++) {
            double a = phase + (Math.PI * 2 * i) / pts;
            each.accept(new Location(w, center.getX() + Math.cos(a) * radius,
                    center.getY() + yOffset, center.getZ() + Math.sin(a) * radius));
        }
    }

    public void dustRing(Location center, double radius, int points, double yOffset, Color color, float size) {
        ring(center, radius, points, yOffset, 0, p -> dustPoint(p, color, size));
    }

    public void sphere(Location center, double radius, int points, Consumer<Location> each) {
        World w = center.getWorld();
        int pts = n(points);
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < pts; i++) {
            double y = 1 - (2.0 * i + 1) / pts;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double a = golden * i;
            each.accept(new Location(w, center.getX() + Math.cos(a) * r * radius,
                    center.getY() + y * radius, center.getZ() + Math.sin(a) * r * radius));
        }
    }

    public void line(Location a, Location b, double step, Consumer<Location> each) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 1.0E-6) return;
        d.multiply(1.0 / len);
        for (double s = 0; s <= len; s += step) {
            each.accept(a.clone().add(d.clone().multiply(s)));
        }
    }
}
