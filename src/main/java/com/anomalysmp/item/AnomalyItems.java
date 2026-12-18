package com.anomalysmp.item;

import com.anomalysmp.Settings;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Creates and reads physical anomaly items.
 *
 * Anti-spoofing: every item carries an HMAC signature made with a server-only secret.
 * Items whose tags don't verify (e.g. NBT forged in creative) are rejected.
 * Anti-duplication: every item carries a serial; only one copy of a serial can be active at once
 * (enforced by OwnershipManager).
 */
public final class AnomalyItems {

    public static final Material BASE_MATERIAL = Material.FIREWORK_STAR;
    public static final String MODEL_NAMESPACE = "anomalysmp";

    private final Settings settings;
    private final byte[] secret;
    private final NamespacedKey typeKey;
    private final NamespacedKey variantKey;
    private final NamespacedKey serialKey;
    private final NamespacedKey sigKey;

    public AnomalyItems(JavaPlugin plugin, Settings settings, byte[] secret) {
        this.settings = settings;
        this.secret = secret;
        this.typeKey = new NamespacedKey(plugin, "anomaly_type");
        this.variantKey = new NamespacedKey(plugin, "anomaly_variant");
        this.serialKey = new NamespacedKey(plugin, "anomaly_serial");
        this.sigKey = new NamespacedKey(plugin, "anomaly_sig");
    }

    public static String newSerial() {
        return UUID.randomUUID().toString();
    }

    public AnomalyStamp newStamp(AnomalyType type, Variant variant) {
        return new AnomalyStamp(type, variant, newSerial());
    }

    public ItemStack create(AnomalyStamp stamp) {
        AnomalyType type = stamp.type();
        boolean exclusive = stamp.variant() == Variant.EXCLUSIVE;

        ItemStack item = new ItemStack(BASE_MATERIAL);
        ItemMeta meta = item.getItemMeta();

        Component name = Component.text(type.displayName() + " Anomaly", type.color(), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
        if (exclusive) {
            name = name.append(Component.text(" ★", NamedTextColor.GOLD));
        }
        meta.displayName(name);

        List<Component> lore = new ArrayList<>();
        lore.add(line(exclusive ? "★ Exclusive" : "Regular", exclusive ? NamedTextColor.GOLD : NamedTextColor.GRAY));
        lore.add(Component.empty());
        lore.add(line("Abilities", NamedTextColor.WHITE));
        lore.add(line(" /ability 1 — " + type.abilityName(1), type.color()));
        lore.add(line(" /ability 2 — " + type.abilityName(2), type.color()));
        lore.add(Component.empty());
        lore.add(line("Passives", NamedTextColor.WHITE));
        for (String p : type.passives()) {
            lore.add(line(" • " + p, NamedTextColor.GRAY));
        }
        lore.add(Component.empty());
        lore.add(line("Right-click to consume.", NamedTextColor.YELLOW));
        meta.lore(lore);

        meta.setMaxStackSize(1);
        if (exclusive) {
            meta.setEnchantmentGlintOverride(true);
        }
        applyModel(meta, type, stamp.variant());

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, type.id());
        pdc.set(variantKey, PersistentDataType.STRING, stamp.variant().id());
        pdc.set(serialKey, PersistentDataType.STRING, stamp.serial());
        pdc.set(sigKey, PersistentDataType.STRING, sign(stamp));

        item.setItemMeta(meta);
        return item;
    }

    /**
     * A display-only copy for menus. It carries NO anomaly tags or signature, so it can never be consumed,
     * claimed or mistaken for a real anomaly even if it somehow leaked out of a menu.
     */
    public ItemStack createIcon(AnomalyType type, Variant variant, List<Component> lore) {
        ItemStack item = new ItemStack(BASE_MATERIAL);
        ItemMeta meta = item.getItemMeta();
        boolean exclusive = variant == Variant.EXCLUSIVE;
        meta.displayName(Component.text(type.displayName() + " Anomaly", type.color(), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.setMaxStackSize(1);
        if (exclusive) meta.setEnchantmentGlintOverride(true);
        applyModel(meta, type, variant);
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Texture hooks for resource packs. Every anomaly item carries BOTH:
     *  - an item_model id:        anomalysmp:<anomaly>  /  anomalysmp:<anomaly>_exclusive   (only while resource-pack.enabled)
     *  - a Custom Model Data id:  1001-1009 regular, 2001-2009 exclusive (configurable, always set)
     */
    private void applyModel(ItemMeta meta, AnomalyType type, Variant variant) {
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setFloats(List.of((float) settings.customModelData(type, variant)));
        meta.setCustomModelDataComponent(cmd);
        if (settings.useCustomModels()) {
            meta.setItemModel(new NamespacedKey(MODEL_NAMESPACE, Settings.modelPath(type, variant)));
        }
    }

    /** True if the stack carries anomaly tags at all, valid or forged. */
    public boolean isTagged(ItemStack item) {
        if (item == null || item.getType() != BASE_MATERIAL || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(typeKey, PersistentDataType.STRING);
    }

    /** Reads a verified stamp. Empty if untagged OR if the signature does not verify. */
    public Optional<AnomalyStamp> read(ItemStack item) {
        if (!isTagged(item)) return Optional.empty();
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();

        AnomalyType type = AnomalyType.fromId(pdc.get(typeKey, PersistentDataType.STRING));
        Variant variant = Variant.fromId(pdc.get(variantKey, PersistentDataType.STRING));
        String serial = pdc.get(serialKey, PersistentDataType.STRING);
        String sig = pdc.get(sigKey, PersistentDataType.STRING);
        if (type == null || variant == null || serial == null || sig == null) return Optional.empty();

        try {
            UUID.fromString(serial);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }

        AnomalyStamp stamp = new AnomalyStamp(type, variant, serial);
        boolean valid = MessageDigest.isEqual(
                sign(stamp).getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
        return valid ? Optional.of(stamp) : Optional.empty();
    }

    /** Makes a dropped anomaly item indestructible, persistent and easy to spot. */
    public void protect(Item entity) {
        entity.setInvulnerable(true);
        entity.setUnlimitedLifetime(true);
        entity.setGlowing(true);
    }

    private String sign(AnomalyStamp s) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] out = mac.doFinal((s.type().id() + "|" + s.variant().id() + "|" + s.serial())
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(out, 0, 16);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 unavailable", ex);
        }
    }

    private static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
