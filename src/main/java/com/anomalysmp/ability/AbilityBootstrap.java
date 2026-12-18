package com.anomalysmp.ability;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.impl.ChronoAbilities;
import com.anomalysmp.ability.impl.GlacierAbilities;
import com.anomalysmp.ability.impl.NovaAbilities;
import com.anomalysmp.ability.impl.PhantasmAbilities;
import com.anomalysmp.ability.impl.PlagueAbilities;
import com.anomalysmp.ability.impl.SeraphAbilities;
import com.anomalysmp.ability.impl.SingularityAbilities;
import com.anomalysmp.ability.impl.TempestAbilities;
import com.anomalysmp.ability.impl.TerraAbilities;
import com.anomalysmp.ability.impl.TidalAbilities;
import com.anomalysmp.anomaly.AnomalyType;

/** Registers all 20 active abilities. */
public final class AbilityBootstrap {

    private AbilityBootstrap() {}

    public static AbilityHandles registerAll(AnomalySMP plugin, AbilityRegistry reg) {
        reg.register(AnomalyType.SINGULARITY, 1, new SingularityAbilities.EventHorizon(plugin));
        reg.register(AnomalyType.SINGULARITY, 2, new SingularityAbilities.BlackHoleCollapse(plugin));

        reg.register(AnomalyType.CHRONO, 1, new ChronoAbilities.HourglassField(plugin));
        reg.register(AnomalyType.CHRONO, 2, new ChronoAbilities.TemporalRewind(plugin));

        reg.register(AnomalyType.GLACIER, 1, new GlacierAbilities.FrostNova(plugin));
        reg.register(AnomalyType.GLACIER, 2, new GlacierAbilities.GlacialImpale(plugin));

        PlagueAbilities.Contagion contagion = new PlagueAbilities.Contagion(plugin);
        reg.register(AnomalyType.PLAGUE, 1, new PlagueAbilities.Miasma(plugin));
        reg.register(AnomalyType.PLAGUE, 2, contagion);

        PhantasmAbilities.WraithVeil veil = new PhantasmAbilities.WraithVeil(plugin);
        reg.register(AnomalyType.PHANTASM, 1, veil);
        reg.register(AnomalyType.PHANTASM, 2, new PhantasmAbilities.RiftStep(plugin));

        reg.register(AnomalyType.TERRA, 1, new TerraAbilities.BedrockFist(plugin));
        reg.register(AnomalyType.TERRA, 2, new TerraAbilities.CataclysmLeap(plugin));

        reg.register(AnomalyType.NOVA, 1, new NovaAbilities.SolarFlare(plugin));
        reg.register(AnomalyType.NOVA, 2, new NovaAbilities.MeteorShower(plugin));

        reg.register(AnomalyType.TIDAL, 1, new TidalAbilities.RiptideSurge(plugin));
        reg.register(AnomalyType.TIDAL, 2, new TidalAbilities.Tsunami(plugin));

        reg.register(AnomalyType.TEMPEST, 1, new TempestAbilities.Stormchain(plugin));
        reg.register(AnomalyType.TEMPEST, 2, new TempestAbilities.Cyclone(plugin));

        reg.register(AnomalyType.SERAPH, 1, new SeraphAbilities.RadiantRenewal(plugin));
        reg.register(AnomalyType.SERAPH, 2, new SeraphAbilities.BlossomSanctuary(plugin));

        return new AbilityHandles(veil, contagion);
    }
}
