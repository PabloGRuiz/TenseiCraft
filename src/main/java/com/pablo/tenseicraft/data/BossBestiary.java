package com.pablo.tenseicraft.data;

import com.pablo.tenseicraft.entities.AliceBossEntity;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.CultistBossEntity;
import com.pablo.tenseicraft.entities.RedfoxBossEntity;
import com.pablo.tenseicraft.entities.ReimuBossEntity;
import com.pablo.tenseicraft.entities.RogueMageEntity;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.entities.UndeadAdventurerBossEntity;
import com.pablo.tenseicraft.entities.WindMasterBossEntity;
import com.pablo.tenseicraft.items.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Bestiario de Jefes: los jefes principales del mod, en orden de progresión. Lo usan el registro de derrotas
 * (servidor) y la pantalla de consulta (cliente). El bono de Tencs solo se paga la primera vez.
 */
public enum BossBestiary {

    WIND_MASTER("wind_master", e -> e instanceof WindMasterBossEntity, ThreatLevel.E, ThreatLevel.D, 150L,
            () -> List.of(ModItems.WIND_BELT.get())),
    UNDEAD_ADVENTURER("undead_adventurer", e -> e instanceof UndeadAdventurerBossEntity, ThreatLevel.B, null, 400L,
            () -> List.of(ModItems.UNDEAD_BELT.get())),
    ROGUE_MAGE("rogue_mage", e -> e instanceof RogueMageEntity, null, null, 250L,
            () -> List.of(ModItems.RESONANT_SOUL_CRYSTAL.get())),
    ALICE("alice", e -> e instanceof AliceBossEntity, null, null, 600L,
            List::of),
    REDFOX("redfox", e -> e instanceof RedfoxBossEntity, null, null, 800L,
            () -> List.of(ModItems.SPIRITUAL_SWORD.get())),
    NOCTIS("noctis", e -> e instanceof com.pablo.tenseicraft.entities.EclipseBossEntity b && !b.isVesperion(),
            ThreatLevel.A, null, 700L, List::of),
    CULTIST("cultist", e -> e instanceof CultistBossEntity, ThreatLevel.HAZARD, null, 1000L,
            () -> List.of(ModItems.CULTIST_SPIRITUAL_SWORD.get(), ModItems.CULTIST_BLADE_SCROLL.get())),
    VESPERION("vesperion", e -> e instanceof com.pablo.tenseicraft.entities.EclipseBossEntity b && b.isVesperion(),
            ThreatLevel.HAZARD, null, 1200L, List::of),
    COLOSSAL_VOIDBORN("colossal_voidborn", e -> e instanceof ColossalVoidbornEntity, ThreatLevel.CALAMITY,
            ThreatLevel.DISASTER, 1500L,
            () -> List.of(ModItems.NIGHT_STALKER_RING.get(), ModItems.RADIANT_SOUL_GEM.get())),
    REIMU("reimu", e -> e instanceof ReimuBossEntity, ThreatLevel.CALAMITY, null, 2000L,
            List::of),
    LEO("leo", e -> e instanceof TrueHeroLeoEntity, ThreatLevel.CALAMITY, null, 3000L,
            () -> List.of(ModItems.ROYAL_TENC.get()));

    private final String id;
    private final Predicate<LivingEntity> matcher;
    /** Rango fijo del jefe; null si escala con el rango del jugador. */
    @Nullable
    private final ThreatLevel rank;
    /** Rango de la variante reforzada (Kaelen despertada, Colosal élite), si la hay. */
    @Nullable
    private final ThreatLevel empoweredRank;
    private final long firstDefeatTencs;
    private final Supplier<List<Item>> exclusiveDrops;

    BossBestiary(String id, Predicate<LivingEntity> matcher, @Nullable ThreatLevel rank,
                 @Nullable ThreatLevel empoweredRank, long firstDefeatTencs, Supplier<List<Item>> exclusiveDrops) {
        this.id = id;
        this.matcher = matcher;
        this.rank = rank;
        this.empoweredRank = empoweredRank;
        this.firstDefeatTencs = firstDefeatTencs;
        this.exclusiveDrops = exclusiveDrops;
    }

    /** Jefes que ya no se pueden enfrentar: solo se muestran a quien los venció en su día. */
    public boolean isRetired() {
        return this == ALICE;
    }

    public String getId() {
        return id;
    }

    public long getFirstDefeatTencs() {
        return firstDefeatTencs;
    }

    public Component getName() {
        return Component.translatable("tenseicraft.bestiary.boss." + id + ".name");
    }

    /** Descripción de las recompensas exclusivas, incluidas las que no son objetos (técnicas, pruebas). */
    public Component getDropsText() {
        return Component.translatable("tenseicraft.bestiary.boss." + id + ".drops");
    }

    public Component getRankText() {
        if (rank == null) return Component.translatable("tenseicraft.bestiary.rank_scaling");
        if (empoweredRank == null) return rank.getDisplayNameComponent();
        return Component.translatable("tenseicraft.bestiary.rank_range",
                rank.getDisplayNameComponent(), empoweredRank.getDisplayNameComponent());
    }

    public List<ItemStack> getDropIcons() {
        return exclusiveDrops.get().stream().map(ItemStack::new).toList();
    }

    @Nullable
    public static BossBestiary of(LivingEntity entity) {
        for (BossBestiary entry : values()) {
            if (entry.matcher.test(entity)) return entry;
        }
        return null;
    }
}
