package com.pablo.tenseicraft.magic.tomper;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.TomperBearEntity;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.party.PartyManager;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Hechizos de magia sanadora, soporte e invocación del Osito enseñados por Tomper
 * y canalizados a través del Grimorio del Carrete Vital.
 */
public final class TomperSpells {

    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, TenseiCraftMod.MOD_ID);

    private static final Set<String> SPELL_IDS = Set.of(
            TenseiCraftMod.MOD_ID + ":thread_mend",
            TenseiCraftMod.MOD_ID + ":silk_aegis",
            TenseiCraftMod.MOD_ID + ":summon_tomper_bear",
            TenseiCraftMod.MOD_ID + ":sewing_needles",
            TenseiCraftMod.MOD_ID + ":thousand_needle_storm");

    public static final DeferredHolder<AbstractSpell, AbstractSpell> THREAD_MEND =
            SPELLS.register("thread_mend", ThreadMendSpell::new);

    public static final DeferredHolder<AbstractSpell, AbstractSpell> SILK_AEGIS =
            SPELLS.register("silk_aegis", SilkAegisSpell::new);

    public static final DeferredHolder<AbstractSpell, AbstractSpell> SUMMON_TOMPER_BEAR =
            SPELLS.register("summon_tomper_bear", SummonTomperBearSpell::new);

    public static final DeferredHolder<AbstractSpell, AbstractSpell> SEWING_NEEDLES =
            SPELLS.register("sewing_needles", SewingNeedlesSpell::new);

    public static final DeferredHolder<AbstractSpell, AbstractSpell> THOUSAND_NEEDLE_STORM =
            SPELLS.register("thousand_needle_storm", ThousandNeedleStormSpell::new);

    private TomperSpells() {}

    public static boolean isTomperSpellId(@Nullable String spellId) {
        return spellId != null && SPELL_IDS.contains(spellId);
    }

    /** Crea un Grimorio del Carrete Vital pre-inscrito según la etapa completada (1..3). */
    public static ItemStack createGrimoireForStage(int stage) {
        ItemStack stack = new ItemStack(ModItems.TOMPER_GRIMOIRE.get());
        ISpellContainerMutable mutable = ISpellContainer.create(5, true, true).mutableCopy();
        if (stage >= 1) {
            mutable.addSpellAtIndex(THREAD_MEND.get(), 1, 0, false);
        }
        if (stage >= 2) {
            mutable.addSpellAtIndex(SILK_AEGIS.get(), 1, 1, false);
        }
        if (stage >= 3) {
            mutable.addSpellAtIndex(SUMMON_TOMPER_BEAR.get(), 1, 2, false);
        }
        ISpellContainer.set(stack, mutable.toImmutable());
        return stack;
    }

    /** Inscribe un hechizo de Tomper en un Grimorio del Carrete Vital existente si aún no lo tiene. */
    public static boolean inscribeIntoGrimoire(ItemStack bookStack, AbstractSpell spell, int level) {
        if (bookStack == null || bookStack.isEmpty() || !bookStack.is(ModItems.TOMPER_GRIMOIRE.get())) {
            return false;
        }
        ISpellContainer cur = ISpellContainer.get(bookStack);
        ISpellContainerMutable mutable = (cur != null ? cur : ISpellContainer.create(5, true, true)).mutableCopy();
        int freeSlot = -1;
        for (int i = 0; i < mutable.getMaxSpellCount(); i++) {
            SpellData data = mutable.getSpellAtIndex(i);
            if (data != null && data != SpellData.EMPTY && data.getSpell().equals(spell)) {
                return true; // Ya lo tiene
            }
            if ((data == null || data == SpellData.EMPTY) && freeSlot == -1) {
                freeSlot = i;
            }
        }
        if (freeSlot != -1) {
            mutable.addSpellAtIndex(spell, level, freeSlot, false);
            ISpellContainer.set(bookStack, mutable.toImmutable());
            return true;
        }
        return false;
    }

    private static List<LivingEntity> collectAlliesAndSelf(LivingEntity caster, double radius) {
        if (caster instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            return TomperBearEntity.collectAllFriendlyTargets(sl, sp, radius);
        }
        List<LivingEntity> list = new ArrayList<>();
        list.add(caster);
        return list;
    }

    // =========================================================================
    // 1. Costura Vital (Curación + purificación en área para uno mismo y aliados)
    // =========================================================================

    public static class ThreadMendSpell extends AbstractSpell {
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "thread_mend");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.UNCOMMON)
                .setSchoolResource(SchoolRegistry.HOLY_RESOURCE)
                .setMaxLevel(5)
                .setCooldownSeconds(8)
                .build();

        public ThreadMendSpell() {
            this.baseManaCost = 30;
            this.manaCostPerLevel = 6;
            this.baseSpellPower = 6;
            this.spellPowerPerLevel = 2;
            this.castTime = 0;
        }

        @Override
        public ResourceLocation getSpellResource() {
            return id;
        }

        @Override
        public DefaultConfig getDefaultConfig() {
            return config;
        }

        @Override
        public CastType getCastType() {
            return CastType.INSTANT;
        }

        @Override
        public Optional<SoundEvent> getCastStartSound() {
            return Optional.of(SoundEvents.AMETHYST_BLOCK_CHIME);
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
            if (level instanceof ServerLevel serverLevel) {
                float healAmount = 6.0F + spellLevel * 2.0F;
                LivingEntity focus = (caster instanceof ServerPlayer sp)
                        ? com.pablo.tenseicraft.skills.SendaEffects.getSelectedHealTarget(sp, 16.0D)
                        : null;
                List<LivingEntity> targets = new ArrayList<>(collectAlliesAndSelf(caster, 10.0D));
                if (focus != null && !targets.contains(focus)) {
                    targets.add(focus);
                }
                for (LivingEntity target : targets) {
                    // Si el jugador eligió un objetivo en la Party, recibe una curación prioritaria (+25%)
                    float amt = (focus != null && target == focus) ? healAmount * 1.25F : healAmount;
                    target.heal(amt);
                    target.removeEffect(MobEffects.POISON);
                    target.removeEffect(MobEffects.WITHER);
                    target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    target.removeEffect(MobEffects.WEAKNESS);
                    serverLevel.sendParticles(ParticleTypes.HEART,
                            target.getX(), target.getY() + target.getBbHeight() * 0.7D, target.getZ(),
                            6, 0.35D, 0.35D, 0.35D, 0.02D);
                    serverLevel.sendParticles(ParticleTypes.CHERRY_LEAVES,
                            target.getX(), target.getY() + 1.0D, target.getZ(),
                            8, 0.5D, 0.4D, 0.5D, 0.04D);
                }
                LivingEntity soundOrigin = focus != null ? focus : caster;
                serverLevel.playSound(null, soundOrigin.getX(), soundOrigin.getY(), soundOrigin.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.35F);
            }
            super.onCast(level, spellLevel, caster, castSource, playerMagicData);
        }
    }

    // =========================================================================
    // 2. Égida de Seda (Escudo de Absorción + Resistencia + pulso de Maná)
    // =========================================================================

    public static class SilkAegisSpell extends AbstractSpell {
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "silk_aegis");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.RARE)
                .setSchoolResource(SchoolRegistry.HOLY_RESOURCE)
                .setMaxLevel(5)
                .setCooldownSeconds(14)
                .build();

        public SilkAegisSpell() {
            this.baseManaCost = 40;
            this.manaCostPerLevel = 8;
            this.baseSpellPower = 4;
            this.spellPowerPerLevel = 2;
            this.castTime = 0;
        }

        @Override
        public ResourceLocation getSpellResource() {
            return id;
        }

        @Override
        public DefaultConfig getDefaultConfig() {
            return config;
        }

        @Override
        public CastType getCastType() {
            return CastType.INSTANT;
        }

        @Override
        public Optional<SoundEvent> getCastStartSound() {
            return Optional.of(SoundEvents.BEACON_ACTIVATE);
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
            if (level instanceof ServerLevel serverLevel) {
                int duration = 240 + spellLevel * 40;
                int absorbAmp = Math.min(2, (spellLevel - 1) / 2);
                LivingEntity focus = (caster instanceof ServerPlayer sp)
                        ? com.pablo.tenseicraft.skills.SendaEffects.getSelectedHealTarget(sp, 16.0D)
                        : null;
                List<LivingEntity> targets = new ArrayList<>(collectAlliesAndSelf(caster, 10.0D));
                if (focus != null && !targets.contains(focus)) {
                    targets.add(focus);
                }
                for (LivingEntity target : targets) {
                    int amp = (focus != null && target == focus) ? Math.min(3, absorbAmp + 1) : absorbAmp;
                    target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amp, false, true, true));
                    target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, 0, false, true, true));
                    if (target instanceof ServerPlayer allyPlayer && allyPlayer != caster) {
                        PlayerRpgData rpg = allyPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
                        rpg.addMana(allyPlayer, 20.0F + spellLevel * 5.0F);
                    }
                    serverLevel.sendParticles(ParticleTypes.END_ROD,
                            target.getX(), target.getY() + 1.0D, target.getZ(),
                            14, 0.45D, 0.55D, 0.45D, 0.04D);
                }
                serverLevel.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                        SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.7F, 1.5F);
            }
            super.onCast(level, spellLevel, caster, castSource, playerMagicData);
        }
    }

    // =========================================================================
    // 3. Invocar Compañero Peluche (Teddy, Michi, Canelita o Kermit; tope por Rango)
    // =========================================================================

    public static class SummonTomperBearSpell extends AbstractSpell {
        private static final int DURATION_TICKS = 20 * 180; // 3 minutos
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "summon_tomper_bear");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.EPIC)
                .setSchoolResource(SchoolRegistry.HOLY_RESOURCE)
                .setMaxLevel(3)
                .setCooldownSeconds(30) // 30s fijo (reducible por accesorios/equipo, no por afinidad)
                .build();

        public SummonTomperBearSpell() {
            this.baseManaCost = 50;
            this.manaCostPerLevel = 10;
            this.baseSpellPower = 5;
            this.spellPowerPerLevel = 2;
            this.castTime = 0;
        }

        private static int maxPlushiesForRank(ServerPlayer player) {
            PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null) return 1;
            return switch (rpg.getRank()) {
                case A -> 4;
                case B -> 3;
                case C -> 2;
                default -> 1;
            };
        }

        @Override
        public ResourceLocation getSpellResource() {
            return id;
        }

        @Override
        public DefaultConfig getDefaultConfig() {
            return config;
        }

        @Override
        public CastType getCastType() {
            return CastType.INSTANT;
        }

        @Override
        public Optional<SoundEvent> getCastStartSound() {
            return Optional.of(ModSounds.TOMPER_BEAR_CHEER.get());
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
            if (level instanceof ServerLevel serverLevel && caster instanceof ServerPlayer player) {
                AABB search = player.getBoundingBox().inflate(96.0D);
                List<TomperBearEntity> active = new ArrayList<>(serverLevel.getEntitiesOfClass(TomperBearEntity.class, search,
                        b -> b.isAlive() && b.isTame() && player.getUUID().equals(b.getOwnerUUID())));

                int maxCount = maxPlushiesForRank(player);
                java.util.Set<TomperBearEntity.PlushieKind> activeKinds = java.util.EnumSet.noneOf(TomperBearEntity.PlushieKind.class);
                for (TomperBearEntity b : active) {
                    activeKinds.add(b.getPlushieKind());
                }

                // Protector anti-repetidos: sortear entre los peluches que NO están activos actualmente
                List<TomperBearEntity.PlushieKind> pool = new ArrayList<>();
                for (TomperBearEntity.PlushieKind k : TomperBearEntity.PlushieKind.values()) {
                    if (!activeKinds.contains(k)) pool.add(k);
                }
                if (pool.isEmpty()) {
                    // Ya están los 4 activos: descartar el más antiguo y volver a sortear evitando repetir el último invocado
                    active.sort(java.util.Comparator.comparingLong(TomperBearEntity::getSummonedAtTick));
                    TomperBearEntity.PlushieKind newest = active.get(active.size() - 1).getPlushieKind();
                    for (TomperBearEntity.PlushieKind k : TomperBearEntity.PlushieKind.values()) {
                        if (k != newest) pool.add(k);
                    }
                }
                TomperBearEntity.PlushieKind chosen = pool.get(player.getRandom().nextInt(pool.size()));

                // Si ya alcanzó el tope de su rango, despedir al peluche más antiguo
                if (active.size() >= maxCount) {
                    active.sort(java.util.Comparator.comparingLong(TomperBearEntity::getSummonedAtTick));
                    while (active.size() >= maxCount) {
                        TomperBearEntity oldest = active.remove(0);
                        serverLevel.sendParticles(ParticleTypes.POOF,
                                oldest.getX(), oldest.getY() + 0.5D, oldest.getZ(),
                                10, 0.3D, 0.3D, 0.3D, 0.04D);
                        oldest.discard();
                    }
                }

                TomperBearEntity plushie = ModEntities.TOMPER_BEAR.get().create(serverLevel);
                if (plushie != null) {
                    double ox = (player.getRandom().nextDouble() - 0.5D) * 2.2D;
                    double oz = (player.getRandom().nextDouble() - 0.5D) * 2.2D;
                    plushie.moveTo(player.getX() + ox, player.getY(), player.getZ() + oz, player.getYRot(), 0.0F);
                    plushie.tame(player);
                    plushie.configurePlushie(chosen, DURATION_TICKS);
                    serverLevel.addFreshEntity(plushie);
                    serverLevel.sendParticles(ParticleTypes.GLOW,
                            plushie.getX(), plushie.getY() + 0.6D, plushie.getZ(),
                            18, 0.4D, 0.4D, 0.4D, 0.05D);
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("tenseicraft.tomper.plushie_summoned",
                                    net.minecraft.network.chat.Component.translatable(chosen.translationKey()),
                                    active.size() + 1, maxCount),
                            true);
                }
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.PLAYERS, 0.75F, 1.15F);
            }
            super.onCast(level, spellLevel, caster, castSource, playerMagicData);
        }
    }
    // =========================================================================
    // 4. Agujas de Costura (ofensivo: abanico de agujas que hieren y "cosen" al enemigo)
    // =========================================================================

    public static class SewingNeedlesSpell extends AbstractSpell {
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "sewing_needles");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.UNCOMMON)
                .setSchoolResource(SchoolRegistry.HOLY_RESOURCE)
                .setMaxLevel(5)
                .setCooldownSeconds(3)
                .build();

        public SewingNeedlesSpell() {
            this.baseManaCost = 18;
            this.manaCostPerLevel = 3;
            this.baseSpellPower = 5;
            this.spellPowerPerLevel = 1;
            this.castTime = 0;
        }

        @Override
        public ResourceLocation getSpellResource() {
            return id;
        }

        @Override
        public DefaultConfig getDefaultConfig() {
            return config;
        }

        @Override
        public CastType getCastType() {
            return CastType.INSTANT;
        }

        @Override
        public Optional<SoundEvent> getCastStartSound() {
            return Optional.of(SoundEvents.TRIDENT_THROW.value());
        }

        /** Agujas por lanzamiento: 3 en nivel 1, hasta 7 en nivel 5. */
        public static int needleCount(int spellLevel) {
            return 2 + spellLevel;
        }

        @Override
        public List<net.minecraft.network.chat.MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            return List.of(
                    net.minecraft.network.chat.Component.translatable("ui.irons_spellbooks.damage",
                            String.format(java.util.Locale.ROOT, "%.1f", getSpellPower(spellLevel, caster))),
                    net.minecraft.network.chat.Component.translatable("tenseicraft.spell.needles.count", needleCount(spellLevel)));
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
            if (level instanceof ServerLevel serverLevel) {
                int count = needleCount(spellLevel);
                float damage = getSpellPower(spellLevel, caster);
                float spread = 14.0F; // grados entre la primera y la última aguja
                for (int i = 0; i < count; i++) {
                    float yawOffset = count == 1 ? 0.0F : -spread / 2.0F + spread * i / (count - 1);
                    com.pablo.tenseicraft.entities.ThrownNeedleEntity needle =
                            new com.pablo.tenseicraft.entities.ThrownNeedleEntity(serverLevel, caster)
                                    .asSpell(this, damage, 60, false);
                    needle.shootFromRotation(caster, caster.getXRot(), caster.getYRot() + yawOffset, 0.0F, 2.5F, 0.4F);
                    serverLevel.addFreshEntity(needle);
                }
                serverLevel.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                        SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.8F, 1.5F);
                serverLevel.sendParticles(ParticleTypes.END_ROD,
                        caster.getX(), caster.getEyeY() - 0.2D, caster.getZ(), 6, 0.3D, 0.2D, 0.3D, 0.03D);
            }
            super.onCast(level, spellLevel, caster, castSource, playerMagicData);
        }
    }

    // =========================================================================
    // 5. Tormenta de Mil Agujas (ultimate: cientos de agujas durante unos segundos)
    // =========================================================================

    public static class ThousandNeedleStormSpell extends AbstractSpell {
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "thousand_needle_storm");
        private final DefaultConfig config = new DefaultConfig()
                .setMinRarity(SpellRarity.LEGENDARY)
                .setSchoolResource(SchoolRegistry.HOLY_RESOURCE)
                .setMaxLevel(3)
                .setCooldownSeconds(75)
                .build();

        /** Duración de la tormenta: 3 s en nivel 1, +0.5 s por nivel. */
        public static int durationTicks(int spellLevel) {
            return 60 + (spellLevel - 1) * 10;
        }

        public static final int NEEDLES_PER_TICK = 4;

        public ThousandNeedleStormSpell() {
            this.baseManaCost = 140;
            this.manaCostPerLevel = 30;
            this.baseSpellPower = 2;
            this.spellPowerPerLevel = 1;
            this.castTime = 0;
        }

        @Override
        public ResourceLocation getSpellResource() {
            return id;
        }

        @Override
        public DefaultConfig getDefaultConfig() {
            return config;
        }

        @Override
        public CastType getCastType() {
            return CastType.INSTANT;
        }

        @Override
        public Optional<SoundEvent> getCastStartSound() {
            return Optional.of(SoundEvents.BEACON_POWER_SELECT);
        }

        @Override
        public List<net.minecraft.network.chat.MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
            return List.of(
                    net.minecraft.network.chat.Component.translatable("tenseicraft.spell.needles.per_needle",
                            String.format(java.util.Locale.ROOT, "%.1f", getSpellPower(spellLevel, caster))),
                    net.minecraft.network.chat.Component.translatable("tenseicraft.spell.needles.count",
                            durationTicks(spellLevel) * NEEDLES_PER_TICK),
                    net.minecraft.network.chat.Component.translatable("ui.irons_spellbooks.duration",
                            String.format(java.util.Locale.ROOT, "%.1fs", durationTicks(spellLevel) / 20.0F)));
        }

        @Override
        public void onCast(Level level, int spellLevel, LivingEntity caster, CastSource castSource, MagicData playerMagicData) {
            if (level instanceof ServerLevel serverLevel) {
                NeedleStormManager.start(caster, serverLevel, this, getSpellPower(spellLevel, caster),
                        NEEDLES_PER_TICK, durationTicks(spellLevel));
            }
            super.onCast(level, spellLevel, caster, castSource, playerMagicData);
        }
    }
}
