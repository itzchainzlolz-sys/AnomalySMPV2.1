package com.anomalysmp;

import com.anomalysmp.ability.AbilityBootstrap;
import com.anomalysmp.ability.AbilityHandles;
import com.anomalysmp.ability.AbilityRegistry;
import com.anomalysmp.ability.AbilityUser;
import com.anomalysmp.ability.RewindTracker;
import com.anomalysmp.challenge.ChallengeListener;
import com.anomalysmp.challenge.ChallengeManager;
import com.anomalysmp.combat.CombatTracker;
import com.anomalysmp.command.AbilityCommand;
import com.anomalysmp.command.AnomalyAdminCommand;
import com.anomalysmp.command.AnomalyCommand;
import com.anomalysmp.cooldown.CooldownManager;
import com.anomalysmp.custom.VoidfallMace;
import com.anomalysmp.data.DataStore;
import com.anomalysmp.forge.ForgeItems;
import com.anomalysmp.forge.ForgeListener;
import com.anomalysmp.forge.ForgeManager;
import com.anomalysmp.forge.ForgeMenu;
import com.anomalysmp.forge.ForgeMenuManager;
import com.anomalysmp.hud.HudManager;
import com.anomalysmp.item.AnomalyItems;
import com.anomalysmp.keybind.KeybindCommand;
import com.anomalysmp.keybind.KeybindManager;
import com.anomalysmp.listener.AbilityHooks;
import com.anomalysmp.listener.AnomalyItemListener;
import com.anomalysmp.listener.DeathListener;
import com.anomalysmp.listener.ItemRecoveryListener;
import com.anomalysmp.listener.JoinListener;
import com.anomalysmp.weapon.WeaponCooldownCommand;
import com.anomalysmp.weapon.WeaponCooldownManager;
import com.anomalysmp.ownership.OwnershipManager;
import com.anomalysmp.passive.PassiveManager;
import com.anomalysmp.sound.KillSoundListener;
import com.anomalysmp.ritual.Announcer;
import com.anomalysmp.ritual.RitualManager;
import com.anomalysmp.trust.TrustCommand;
import com.anomalysmp.trust.TrustManager;
import com.anomalysmp.util.CrowdControl;
import com.anomalysmp.util.Damage;
import com.anomalysmp.util.Displays;
import com.anomalysmp.util.Fx;
import com.anomalysmp.util.NoFall;
import com.anomalysmp.util.Targets;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

public final class AnomalySMP extends JavaPlugin {

    private Settings settings;
    private DataStore store;
    private AnomalyItems items;
    private OwnershipManager ownership;
    private CooldownManager cooldowns;
    private CombatTracker combat;
    private AbilityRegistry abilities;
    private Fx fx;
    private Targets targets;
    private Damage damage;
    private CrowdControl cc;
    private Displays displays;
    private NoFall noFall;
    private RewindTracker rewind;
    private ForgeItems forgeItems;
    private ForgeManager forges;
    private ForgeMenuManager menus;
    private Announcer announcer;
    private RitualManager rituals;
    private ChallengeManager challenges;
    private PassiveManager passives;
    private HudManager hud;
    private TrustManager trust;
    private VoidfallMace voidfall;
    private AbilityUser abilityUser;
    private KeybindManager keybinds;
    private WeaponCooldownManager weapons;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = new Settings(this);

        store = new DataStore(this);
        store.load();

        items = new AnomalyItems(this, settings, store.secret());
        ownership = new OwnershipManager(store);
        cooldowns = new CooldownManager(store, settings);
        combat = new CombatTracker(settings);

        fx = new Fx(settings);
        trust = new TrustManager(this);
        trust.load();
        targets = new Targets(settings, trust);
        damage = new Damage(combat);
        cc = new CrowdControl(this, settings);
        displays = new Displays(this);
        noFall = new NoFall();
        rewind = new RewindTracker(this, ownership);

        abilities = new AbilityRegistry();
        abilityUser = new AbilityUser(this);
        AbilityHandles handles = AbilityBootstrap.registerAll(this, abilities);

        forgeItems = new ForgeItems(this);
        forges = new ForgeManager(this);
        forges.load();
        menus = new ForgeMenuManager(this);
        announcer = new Announcer();
        rituals = new RitualManager(this, announcer);
        rituals.load();
        challenges = new ChallengeManager(this);
        challenges.loadDefinitions();
        challenges.load();

        passives = new PassiveManager(this);
        hud = new HudManager(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(combat, this);
        pm.registerEvents(cc, this);
        pm.registerEvents(rewind, this);
        pm.registerEvents(new AnomalyItemListener(this, settings, items, ownership), this);
        pm.registerEvents(new DeathListener(settings, items, ownership), this);
        pm.registerEvents(new AbilityHooks(this, handles), this);
        pm.registerEvents(passives, this);
        pm.registerEvents(new ForgeListener(this), this);
        pm.registerEvents(rituals, this);
        pm.registerEvents(new ChallengeListener(this, challenges), this);
        pm.registerEvents(new ItemRecoveryListener(this), this);
        pm.registerEvents(new JoinListener(this), this);
        pm.registerEvents(new KillSoundListener(this), this);
        keybinds = new KeybindManager(this);
        keybinds.load();
        pm.registerEvents(keybinds, this);
        voidfall = new VoidfallMace(this);
        pm.registerEvents(voidfall, this);
        weapons = new WeaponCooldownManager(this);
        pm.registerEvents(weapons, this);

        register("ability", new AbilityCommand(this));
        register("keybind", new KeybindCommand(this));
        register("anomaly", new AnomalyCommand(this));
        register("anomalyadmin", new AnomalyAdminCommand(this));
        register("macecooldown", new WeaponCooldownCommand(weapons, WeaponCooldownManager.Weapon.MACE));
        register("spearcooldown", new WeaponCooldownCommand(weapons, WeaponCooldownManager.Weapon.SPEAR));
        register("trust", new TrustCommand(this, false));
        register("untrust", new TrustCommand(this, true));

        rituals.startTasks();
        // Forge visuals self-heal (entities missing after chunk reload, accidental removal, ...).
        getServer().getScheduler().runTaskLater(this, forges::ensureAll, 20L);
        getServer().getScheduler().runTaskTimer(this, forges::ensureAll, 200L, 100L);
        // Periodic save, only what changed.
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (store.isDirty()) store.save();
            if (rituals.isDirty()) rituals.save();
            if (challenges.isDirty()) challenges.save();
        }, 1200L, 1200L);

        getLogger().info("AnomalySMP enabled.");
    }

    @Override
    public void onDisable() {
        // Give back anything players still have in an open Forge grid.
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof ForgeMenu) {
                p.closeInventory();
            }
        }
        if (passives != null) passives.shutdown();
        if (rituals != null) rituals.shutdown();
        if (forges != null) forges.save();
        if (challenges != null) challenges.save();
        if (store != null) store.save();
    }

    private <T extends CommandExecutor> void register(String name, T executor) {
        PluginCommand cmd = Objects.requireNonNull(getCommand(name), "Missing command in plugin.yml: " + name);
        cmd.setExecutor(executor);
        if (executor instanceof TabCompleter tc) cmd.setTabCompleter(tc);
    }

    public Settings settings() { return settings; }
    public DataStore store() { return store; }
    public AnomalyItems items() { return items; }
    public OwnershipManager ownership() { return ownership; }
    public CooldownManager cooldowns() { return cooldowns; }
    public CombatTracker combat() { return combat; }
    public AbilityRegistry abilities() { return abilities; }
    public Fx fx() { return fx; }
    public Targets targets() { return targets; }
    public Damage damage() { return damage; }
    public CrowdControl cc() { return cc; }
    public Displays displays() { return displays; }
    public NoFall noFall() { return noFall; }
    public RewindTracker rewind() { return rewind; }
    public ForgeItems forgeItems() { return forgeItems; }
    public ForgeManager forges() { return forges; }
    public ForgeMenuManager menus() { return menus; }
    public Announcer announcer() { return announcer; }
    public RitualManager rituals() { return rituals; }
    public ChallengeManager challenges() { return challenges; }
    public PassiveManager passives() { return passives; }
    public HudManager hud() { return hud; }
    public TrustManager trust() { return trust; }
    public VoidfallMace voidfall() { return voidfall; }
    public AbilityUser abilityUser() { return abilityUser; }
    public KeybindManager keybinds() { return keybinds; }
    public WeaponCooldownManager weapons() { return weapons; }
}
