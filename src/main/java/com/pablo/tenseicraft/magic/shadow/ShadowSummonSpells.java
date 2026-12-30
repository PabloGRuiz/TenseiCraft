package com.pablo.tenseicraft.magic.shadow;

import com.pablo.tenseicraft.magic.SpecialGrimoireHelper;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ExtraElement;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.ShadowSummonEntity;
import com.pablo.tenseicraft.entities.ShadowSummonEntity.SummonKind;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Magia de Invocación Sombría (Elemento Extra: Sombra). Cuatro hechizos de Iron's que entran en la rueda sin
 * grimorio, como las activas de Senda, y se desbloquean por rango:
 * <ul>
 *     <li>{@code tenseicraft:shadow_pack} Jauría Sombría (2 Lobos) desde el inicio</li>
 *     <li>{@code tenseicraft:shadow_swarm} Enjambre del Vacío (2-3 Sanguijuelas) en Rango C</li>
 *     <li>{@code tenseicraft:shadow_sentinel} Centinela Sombrío en Rango B</li>
 *     <li>{@code tenseicraft:shadow_toad} Sapo Abismal en Rango A</li>
 * </ul>
 * Tope de invocaciones a la vez: 2 (3 desde Rango B). Si se supera, se disuelven las más antiguas.
 * Duración: 40 s + hasta 7,5 s por rango + hasta 7,5 s por Espíritu (máximo 55 s).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class ShadowSummonSpells {

    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, TenseiCraftMod.MOD_ID);

    private static final String SLOT = "tenseicraft_shadow";
    /** Ids exactos: ojo, existen otros hechizos "shadow_" del grimorio (shadow_step, shadow_embrace). */
    private static final java.util.Set<String> SPELL_IDS = java.util.Set.of(
            TenseiCraftMod.MOD_ID + ":shadow_pack", TenseiCraftMod.MOD_ID + ":shadow_swarm",
            TenseiCraftMod.MOD_ID + ":shadow_sentinel", TenseiCraftMod.MOD_ID + ":shadow_toad");

    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHADOW_PACK = SPELLS.register("shadow_pack",
            () -> new ShadowSummonSpell("shadow_pack", AdventurerRank.F, SummonKind.WOLF, 40, 45));
    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHADOW_SWARM = SPELLS.register("shadow_swarm",
            () -> new ShadowSummonSpell("shadow_swarm", AdventurerRank.C, SummonKind.LEECH, 45, 50));
    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHADOW_SENTINEL = SPELLS.register("shadow_sentinel",
            () -> new ShadowSummonSpell("shadow_sentinel", AdventurerRank.B, SummonKind.SENTINEL, 55, 60));
    public static final DeferredHolder<AbstractSpell, AbstractSpell> SHADOW_TOAD = SPELLS.register("shadow_toad",
            () -> new ShadowSummonSpell("shadow_toad", AdventurerRank.A, SummonKind.TOAD, 70, 75));

    public static final int BASE_DURATION_TICKS = 800;   // 40 s
    public static final int MAX_DURATION_TICKS = 1100;   // 55 s

    private ShadowSummonSpells() {}

    private static List<DeferredHolder<AbstractSpell, AbstractSpell>> all() {
        return List.of(SHADOW_PACK, SHADOW_SWARM, SHADOW_SENTINEL, SHADOW_TOAD);
    }

    /** ¿Es uno de los hechizos de Invocación Sombría? (lo usa el filtro de Iron's para no pedir grimorio). */
    public static boolean isShadowSpellId(@Nullable String spellId) {
        return spellId != null && SPELL_IDS.contains(spellId);
    }

    /** Hechizos sombríos que el jugador ya puede usar (sin filtrar el selector; para el Selector de Poderes). */
    public static List<AbstractSpell> collectUnlockedShadowSpells(@Nullable PlayerRpgData data) {
        List<AbstractSpell> list = new ArrayList<>();
        if (data == null || !data.hasExtraElement(ExtraElement.SHADOW)) return list;
        for (DeferredHolder<AbstractSpell, AbstractSpell> h : all()) {
            if (h.get() instanceof ShadowSummonSpell s && s.isUnlockedFor(data)) list.add(s);
        }
        return list;
    }

    static boolean isFrogPath(PlayerRpgData d) {
        return d != null && SpecialGrimoireHelper.PATH_FROG.equals(d.getSpecialGrimoirePath());
    }

    /** Tope de invocaciones activas a la vez. */
    public static int maxActiveSummons(PlayerRpgData data) {
        return data != null && data.getRank().getIndex() >= AdventurerRank.B.getIndex() ? 3 : 2;
    }

    /** Duración de cada invocación según rango y Espíritu del dueño. */
    public static int summonDurationTicks(ServerPlayer p, PlayerRpgData data) {
        int rankBonus = Math.min(150, data.getRank().getIndex() * 30);
        int spirit = Math.max(0, data.getTotalStatPoints(p, StatType.SPIRIT));
        int spiritBonus = Math.min(150, spirit * 3);
        return Math.min(MAX_DURATION_TICKS, BASE_DURATION_TICKS + rankBonus + spiritBonus);
    }

    /** Invocaciones vivas del jugador en su nivel, de la más antigua a la más nueva. */
    public static List<ShadowSummonEntity> activeSummons(ServerPlayer p) {
        List<ShadowSummonEntity> list = new ArrayList<>(p.serverLevel().getEntitiesOfClass(ShadowSummonEntity.class,
                p.getBoundingBox().inflate(64.0D), s -> s.isAlive() && p.getUUID().equals(s.getOwnerUUID())));
        list.sort(Comparator.comparingInt(s -> -s.tickCount));
        return list;
    }

    /** Disuelve todas las invocaciones del jugador (al morir, cambiar de dimensión...). */
    public static void dissolveAll(ServerPlayer p) {
        for (ShadowSummonEntity s : activeSummons(p)) s.dissolve();
    }

    /** Mete los hechizos sombríos desbloqueados en la rueda de Iron's (respetando el Selector de Poderes). */
    @SubscribeEvent
    public static void onSelection(SpellSelectionManager.SpellSelectionEvent event) {
        Player p = event.getEntity();
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        if (d == null || !d.hasExtraElement(ExtraElement.SHADOW)) return;
        // Camino de la Rana: las invocaciones viven en el Grimorio Estelar (se usan con el libro invocado [X])
        if (isFrogPath(d)) return;
        int idx = 0;
        for (AbstractSpell spell : collectUnlockedShadowSpells(d)) {
            if (d.isWheelSpellDisabled(spell.getSpellId())) continue;
            event.addSelectionOption(new SpellData(spell, 1), SLOT, idx++);
        }
    }

    // ================================================================== hechizo

    static final class ShadowSummonSpell extends AbstractSpell {
        private final ResourceLocation id;
        private final DefaultConfig config;
        private final AdventurerRank requiredRank;
        private final SummonKind kind;

        ShadowSummonSpell(String path, AdventurerRank requiredRank, SummonKind kind, int mana, double cooldownSeconds) {
            this.id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, path);
            this.requiredRank = requiredRank;
            this.kind = kind;
            this.config = new DefaultConfig()
                    .setMinRarity(SpellRarity.RARE)
                    .setSchoolResource(SchoolRegistry.ENDER_RESOURCE)
                    .setMaxLevel(1)
                    .setCooldownSeconds(cooldownSeconds)
                    .build();
            this.baseManaCost = mana;
            this.manaCostPerLevel = 0;
            this.baseSpellPower = 1;
            this.spellPowerPerLevel = 0;
            this.castTime = 0;
        }

        boolean isUnlockedFor(PlayerRpgData d) {
            if (!d.hasExtraElement(ExtraElement.SHADOW)) return false;
            if (isFrogPath(d)) {
                // Portadores del Grimorio Estelar: las páginas se abren con la Afinidad del Grimorio
                return d.getGrimoireAffinity() >= Math.max(0, SpecialGrimoireHelper.frogAffinityFor(getSpellId()));
            }
            return d.getRank().getIndex() >= requiredRank.getIndex();
        }

        @Override public ResourceLocation getSpellResource() { return id; }
        @Override public DefaultConfig getDefaultConfig() { return config; }
        @Override public CastType getCastType() { return CastType.INSTANT; }
        @Override public boolean allowLooting() { return false; }
        @Override public boolean allowCrafting() { return false; }

        @Override
        public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
            if (entity instanceof ServerPlayer p) {
                PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
                if (d == null || !d.hasExtraElement(ExtraElement.SHADOW)) {
                    fail(p, "tenseicraft.shadow.fail.no_element");
                    return false;
                }
                if (!isUnlockedFor(d)) {
                    if (isFrogPath(d)) {
                        p.displayClientMessage(Component.translatable("tenseicraft.shadow.fail.affinity",
                                SpecialGrimoireHelper.frogAffinityFor(getSpellId()), d.getGrimoireAffinity())
                                .withStyle(ChatFormatting.RED), true);
                    } else {
                        p.displayClientMessage(Component.translatable("tenseicraft.shadow.fail.rank",
                                Component.literal(requiredRank.getName())).withStyle(ChatFormatting.RED), true);
                    }
                    return false;
                }
            }
            return super.checkPreCastConditions(level, spellLevel, entity, magicData);
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource source, MagicData magicData) {
            if (caster instanceof ServerPlayer p) summon(p);
            super.onCast(level, spellLevel, caster, source, magicData);
        }

        private int count(PlayerRpgData d) {
            return switch (kind) {
                case WOLF -> 2;
                case LEECH -> d.getRank().getIndex() >= AdventurerRank.B.getIndex() ? 3 : 2;
                case SENTINEL, TOAD -> 1;
            };
        }

        private void summon(ServerPlayer p) {
            PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
            if (d == null) return;
            ServerLevel sl = p.serverLevel();
            int cap = maxActiveSummons(d);
            int n = Math.min(count(d), cap);

            // Hacer sitio: las más antiguas se disuelven primero
            List<ShadowSummonEntity> current = activeSummons(p);
            int overflow = current.size() + n - cap;
            for (int i = 0; i < overflow && i < current.size(); i++) current.get(i).dissolve();

            int duration = summonDurationTicks(p, d);
            Vec3 look = p.getLookAngle().multiply(1, 0, 1);
            if (look.lengthSqr() < 1.0E-4D) look = new Vec3(0, 0, 1);
            look = look.normalize();
            Vec3 side = new Vec3(-look.z, 0, look.x);
            int spawned = 0;
            for (int i = 0; i < n; i++) {
                double offset = n == 1 ? 0.0D : (i - (n - 1) / 2.0D) * 1.8D;
                Vec3 pos = p.position().add(look.scale(2.0D)).add(side.scale(offset));
                BlockPos bp = BlockPos.containing(pos);
                if (!sl.getBlockState(bp).getCollisionShape(sl, bp).isEmpty()) pos = p.position();
                ShadowSummonEntity s = ModEntities.SHADOW_SUMMON.get().create(sl);
                if (s == null) continue;
                s.moveTo(pos.x, pos.y, pos.z, p.getYRot(), 0.0F);
                s.configure(p, kind, duration);
                if (sl.addFreshEntity(s)) {
                    spawned++;
                    sl.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y + 0.5D, pos.z, 20, 0.4D, 0.5D, 0.4D, 0.05D);
                    sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 0.6D, pos.z, 14, 0.3D, 0.5D, 0.3D, 0.05D);
                }
            }
            if (spawned > 0) {
                sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 0.9F, 0.6F);
                sl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 0.35F, 1.6F);
            }
        }

        private static void fail(ServerPlayer p, String key) {
            p.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
        }

        @Override
        public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            return List.of(Component.translatable("spell." + id.getNamespace() + "." + id.getPath() + ".info")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
