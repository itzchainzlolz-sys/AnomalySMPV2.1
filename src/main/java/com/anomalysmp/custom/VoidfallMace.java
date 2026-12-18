package com.anomalysmp.custom;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * VOIDFALL - Maul of the Fallen Star. A custom mace with NO weapon cooldown (it is exempt from the mace/spear
 * cooldown system), one special ability and one passive.
 *
 *  Ability  Starlift (right-click): blast skyward, take no fall damage, and crash back down in a shockwave.
 *           (Hit someone on the way down for the vanilla mace smash too.)  Has its own short cooldown.
 *  Passive  Gravity Anchor: you take no fall damage while holding Voidfall.
 */
public final class VoidfallMace implements Listener {

    private static final Color VIOLET = Color.fromRGB(170, 90, 255);
    private static final Color DEEP = Color.fromRGB(40, 10, 80);
    private static final TextColor NAME_COLOR = TextColor.color(0xB05CFF);

    private final AnomalySMP plugin;
    private final NamespacedKey marker;
    private final Map<UUID, Long> cooldownEnd = new HashMap<>();

    public VoidfallMace(AnomalySMP plugin) {
        this.plugin = plugin;
        this.marker = new NamespacedKey(plugin, "voidfall");
    }

    // ------------------------------------------------------------ the item

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.MACE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Voidfall", NAME_COLOR, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                line("Maul of the Fallen Star", NamedTextColor.DARK_PURPLE),
                Component.empty(),
                line("Ability - Starlift (right-click)", NamedTextColor.GOLD),
                line("  Blast skyward, then crash down in a shockwave.", NamedTextColor.GRAY),
                line("Passive - Gravity Anchor", NamedTextColor.GOLD),
                line("  You take no fall damage while holding it.", NamedTextColor.GRAY),
                Component.empty(),
                line("No weapon cooldown.", NamedTextColor.GREEN)));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        meta.setEnchantmentGlintOverride(true);
        meta.setMaxStackSize(1);
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setFloats(List.of((float) plugin.settings().customModelDataVoidfall()));
        meta.setCustomModelDataComponent(cmd);
        if (plugin.settings().useCustomModels()) {
            meta.setItemModel(new NamespacedKey("anomalysmp", "voidfall"));
        }
        meta.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isVoidfall(ItemStack item) {
        if (item == null || item.getType() != Material.MACE || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(marker, PersistentDataType.BYTE);
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    // ------------------------------------------------------------ passive: Gravity Anchor

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && e.getEntity() instanceof Player p
                && isVoidfall(p.getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ ability: Starlift

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!isVoidfall(p.getInventory().getItemInMainHand())) return;
        // let people still open chests / doors with it in hand
        if (e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
        e.setCancelled(true);
        starlift(p);
    }

    private void starlift(Player p) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInsideVehicle() || p.isGliding()) return;
        long now = System.currentTimeMillis();
        Long end = cooldownEnd.get(p.getUniqueId());
        if (end != null && end > now) {
            Msg.sendErr(p, "Starlift is recharging (" + Msg.duration(end - now) + ").");
            return;
        }
        double seconds = plugin.settings().num("voidfall.starlift.cooldown-seconds", 12);
        cooldownEnd.put(p.getUniqueId(), now + (long) (seconds * 1000));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isVoidfall(p.getInventory().getItemInMainHand())) Msg.sendOk(p, "Voidfall's Starlift is ready.");
        }, (long) (seconds * 20));

        double lift = plugin.settings().num("voidfall.starlift.lift", 1.6);
        double forward = plugin.settings().num("voidfall.starlift.forward", 0.35);
        double radius = plugin.settings().num("voidfall.starlift.radius", 5.5);
        double dmg = plugin.settings().num("voidfall.starlift.damage", 6);
        double knock = plugin.settings().num("voidfall.starlift.knockback", 1.0);

        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() > 1.0E-6) dir.normalize().multiply(forward);
        p.setVelocity(new Vector(dir.getX(), lift, dir.getZ()));
        plugin.noFall().grant(p, 12000);

        Location l = p.getLocation();
        plugin.fx().particle(l, Particle.EXPLOSION, 2, 0.4, 0.1, 0.4, 0);
        plugin.fx().particle(l, Particle.REVERSE_PORTAL, 40, 0.5, 0.2, 0.5, 0.3);
        plugin.fx().sphere(l.clone().add(0, 0.2, 0), 1.6, 30, pt -> plugin.fx().dustPoint(pt, VIOLET, 1.5f));
        plugin.fx().sound(l, "item.mace.smash_air", 1.5f, 0.7f);
        plugin.fx().sound(l, "entity.ender_dragon.flap", 1.0f, 0.8f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (!p.isOnline() || p.isDead() || t > 140) {
                    cancel();
                    return;
                }
                Location at = p.getLocation().add(0, 0.5, 0);
                plugin.fx().dust(at, VIOLET, 1.6f, 3, 0.25);
                plugin.fx().dust(at, DEEP, 2.2f, 2, 0.2);
                plugin.fx().particle(at, Particle.END_ROD, 1, 0.15, 0.2, 0.15, 0.01);
                if (t >= 8 && p.isOnGround()) {
                    cancel();
                    slam(p, p.getLocation(), radius, dmg, knock);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void slam(Player p, Location at, double radius, double dmg, double knock) {
        plugin.fx().sound(at, "item.mace.smash_ground_heavy", 2.5f, 0.7f);
        plugin.fx().sound(at, "entity.generic.explode", 1.5f, 0.8f);
        plugin.fx().particle(at.clone().add(0, 0.4, 0), Particle.EXPLOSION, 2, 0.5, 0.2, 0.5, 0);
        plugin.fx().particle(at.clone().add(0, 0.4, 0), Particle.REVERSE_PORTAL, 60, 0.8, 0.3, 0.8, 0.5);
        for (LivingEntity e : plugin.targets().enemies(p, at.clone().add(0, 1, 0), radius)) {
            double d = e.getLocation().distance(at);
            double scale = 1.0 - Math.min(0.5, d / radius * 0.5);
            plugin.damage().hit(p, e, dmg * scale, false);
            Vector out = e.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (out.lengthSquared() < 1.0E-6) out = new Vector(1, 0, 0);
            e.setVelocity(out.normalize().multiply(knock * scale).setY(0.5));
        }
        new BukkitRunnable() {
            int s = 0;

            @Override
            public void run() {
                s++;
                double r = radius * s / 7.0;
                plugin.fx().ring(at, r, 60, 0.2, 0, pt -> plugin.fx().dustPoint(pt, s % 2 == 0 ? VIOLET : DEEP, 1.6f));
                plugin.fx().ring(at, r * 0.7, 40, 0.5, 0, pt -> plugin.fx().particle(pt, Particle.END_ROD, 1, 0.05, 0.2, 0.05, 0.02));
                if (s >= 7) cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
