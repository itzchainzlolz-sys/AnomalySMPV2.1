package com.anomalysmp.hud;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.Properties;

/**
 * Action-bar HUD: [Ability 1 cooldown] [anomaly icon] [Ability 2 cooldown].
 * With the resource pack installed (resource-pack.enabled) the icon is the anomaly's own texture and the
 * layout is pixel-centred. Without it a plain-text version with the same layout is shown.
 * Only the cooldowns of the two abilities are shown - there is no anomaly-wide cooldown.
 */
public final class HudManager {

    private static final Key HUD_FONT = Key.key("anomalysmp", "hud");
    private static final Key SPACE_FONT = Key.key("anomalysmp", "space");
    private static final int BLOCK_WIDTH = 64;
    private static final int GAP = 4;
    private static final int SPACE_ADVANCE = 4;
    private static final char[] SPACER_CHARS = {'\uE201', '\uE202', '\uE204', '\uE208', '\uE210', '\uE220', '\uE240', '\uE280'};
    private static final TextColor READY = NamedTextColor.GREEN;
    private static final TextColor COOLING = NamedTextColor.RED;

    private final AnomalySMP plugin;
    private final Properties widths = new Properties();

    public HudManager(AnomalySMP plugin) {
        this.plugin = plugin;
        try (InputStream in = plugin.getResource("hud_widths.properties")) {
            if (in != null) widths.load(in);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not read hud_widths.properties: " + ex.getMessage());
        }
        plugin.ownership().addChangeListener(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) refresh(p);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 20L, plugin.settings().hudIntervalTicks());
    }

    private void update() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.ownership().has(p.getUniqueId())) show(p);
        }
    }

    /** Immediately redraw (anomaly acquired/changed) or clear (no anomaly). */
    public void refresh(Player p) {
        if (plugin.ownership().has(p.getUniqueId())) {
            show(p);
        } else {
            p.sendActionBar(Component.empty());
        }
    }

    private void show(Player p) {
        Optional<AnomalyStamp> st = plugin.ownership().get(p.getUniqueId());
        if (st.isEmpty()) return;
        AnomalyStamp s = st.get();
        long left1 = plugin.cooldowns().remainingMillis(s.serial(), 1);
        long left2 = plugin.cooldowns().remainingMillis(s.serial(), 2);
        p.sendActionBar(plugin.settings().useCustomModels() ? packHud(s, left1, left2) : textHud(s, left1, left2));
    }

    // ------------------------------------------------------------ plain text fallback

    private Component textHud(AnomalyStamp s, long left1, long left2) {
        AnomalyType t = s.type();
        String name = t.displayName().toUpperCase() + (s.variant() == Variant.EXCLUSIVE ? " ★" : "");
        return Component.empty()
                .append(Component.text("1 ", NamedTextColor.GRAY))
                .append(status(left1))
                .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                .append(Component.text(name, t.color()))
                .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                .append(status(left2))
                .append(Component.text(" 2", NamedTextColor.GRAY));
    }

    private Component status(long leftMillis) {
        return leftMillis <= 0
                ? Component.text("READY", READY)
                : Component.text(Msg.duration(leftMillis), COOLING);
    }

    // ------------------------------------------------------------ resource-pack layout

    private Component packHud(AnomalyStamp s, long left1, long left2) {
        String left = "1 " + statusText(left1);
        String right = statusText(right2(left2)) + " 2";
        int leftWidth = textWidth(left);
        int rightWidth = textWidth(right);

        char iconChar = (char) ((s.variant() == Variant.EXCLUSIVE ? 0xE110 : 0xE100) + s.type().ordinal());
        Component icon = Component.text(String.valueOf(iconChar)).font(HUD_FONT).color(NamedTextColor.WHITE);

        return Component.empty()
                .append(spacer(Math.max(0, BLOCK_WIDTH - leftWidth)))
                .append(glyphs(left, left1 <= 0 ? READY : COOLING, true))
                .append(spacer(GAP))
                .append(icon)
                .append(spacer(GAP))
                .append(glyphs(right, left2 <= 0 ? READY : COOLING, false))
                .append(spacer(Math.max(0, BLOCK_WIDTH - rightWidth)));
    }

    private static long right2(long v) {
        return v;
    }

    private static String statusText(long leftMillis) {
        return leftMillis <= 0 ? "READY" : Msg.duration(leftMillis);
    }

    /** Draws text with the custom font; the single ability-number label is grey, the status is coloured. */
    private Component glyphs(String text, TextColor statusColor, boolean labelFirst) {
        Component out = Component.empty();
        String[] words = text.split(" ", -1);
        for (int i = 0; i < words.length; i++) {
            if (i > 0) out = out.append(spacer(SPACE_ADVANCE));
            String w = words[i];
            if (w.isEmpty()) continue;
            boolean isLabel = w.length() == 1 && (w.equals("1") || w.equals("2"))
                    && ((labelFirst && i == 0) || (!labelFirst && i == words.length - 1));
            out = out.append(Component.text(w).font(HUD_FONT).color(isLabel ? NamedTextColor.GRAY : statusColor));
        }
        return out;
    }

    private int textWidth(String text) {
        int w = 0;
        for (char c : text.toCharArray()) {
            if (c == ' ') {
                w += SPACE_ADVANCE;
            } else {
                w += Integer.parseInt(widths.getProperty(String.valueOf((int) c), "6"));
            }
        }
        return w;
    }

    /** Exact horizontal padding using the pack's space font (binary decomposition of the pixel count). */
    private Component spacer(int pixels) {
        if (pixels <= 0) return Component.empty();
        StringBuilder sb = new StringBuilder();
        for (int bit = 7; bit >= 0; bit--) {
            if ((pixels & (1 << bit)) != 0) sb.append(SPACER_CHARS[bit]);
        }
        return Component.text(sb.toString()).font(SPACE_FONT);
    }
}
