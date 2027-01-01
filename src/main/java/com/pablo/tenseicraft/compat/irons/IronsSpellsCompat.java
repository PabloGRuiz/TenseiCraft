package com.pablo.tenseicraft.compat.irons;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.events.MagicAdvancementEvents;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.AntiMagicBlade;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSchool;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import io.redspace.ironsspellbooks.api.events.InscribeSpellEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.gui.inscription_table.InscriptionTableMenu;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class IronsSpellsCompat {

    private static final ResourceLocation MOD_SPIRIT_MAX_MANA =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_spirit_max_mana");
    private static final ResourceLocation MOD_SPIRIT_MANA_REGEN =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_spirit_mana_regen");
    private static final ResourceLocation MOD_MASTERY_MAX_MANA =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mastery_max_mana");
    private static final ResourceLocation MOD_MASTERY_MANA_REGEN =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mastery_mana_regen");
    private static final ResourceLocation MOD_DOMINION_MAX_MANA =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "dominion_max_mana");
    private static final ResourceLocation MOD_DOMINION_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "dominion_spell_power");
    private static final ResourceLocation MOD_SPIRIT_GENERAL_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_spirit_general_spell_power");
    private static final ResourceLocation MOD_DEX_CAST_TIME_REDUCTION =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dex_cast_time_reduction");
    private static final ResourceLocation MOD_DEX_COOLDOWN_REDUCTION =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "stat_dex_cooldown_reduction");
    private static final ResourceLocation MOD_SOUL_DENSITY_IRONS_SPELL_PENALTY =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "soul_density_irons_spell_penalty");
    private static final ResourceLocation MOD_BOSS_RANK_A_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "boss_rank_a_spell_power");
    private static final ResourceLocation MOD_MANA_ZONE_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "mana_zone_spell_power");
    private static final ResourceLocation MOD_GRIMOIRE_ACTIVE_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "grimoire_active_spell_power");
    private static final ResourceLocation MOD_GRIMOIRE_ACTIVE_COOLDOWN =
            ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "grimoire_active_cooldown_reduction");

    public static void boostBossSpellPower(LivingEntity entity, double bonusSpellPower) {
        if (!isLoaded() || entity == null || entity.level().isClientSide() || bonusSpellPower <= 0.0) return;
        try {
            AttributeInstance inst = entity.getAttribute(AttributeRegistry.SPELL_POWER);
            if (inst == null) return;
            AttributeModifier existing = inst.getModifier(MOD_BOSS_RANK_A_SPELL_POWER);
            if (existing != null) {
                if (Math.abs(existing.amount() - bonusSpellPower) < 0.0001) return;
                inst.removeModifier(MOD_BOSS_RANK_A_SPELL_POWER);
            }
            inst.addTransientModifier(new AttributeModifier(
                    MOD_BOSS_RANK_A_SPELL_POWER, bonusSpellPower, AttributeModifier.Operation.ADD_VALUE));
        } catch (Throwable ignored) {
        }
    }

    private static Boolean ironsLoaded = null;

    private static boolean isSpiritualSwordExclusiveSpell(String spellId) {
        if (spellId == null) return false;
        return spellId.equals(SpiritualSpells.SPIRITUAL_RESONANCE.get().getSpellId())
                || spellId.equals(SpiritualSpells.SPIRITUAL_SLASH.get().getSpellId())
                || spellId.equals(SpiritualSpells.SOUL_VORTEX.get().getSpellId())
                || spellId.equals(SpiritualSpells.SHADOW_STEP.get().getSpellId())
                || spellId.equals(SpiritualSpells.SPIRITUAL_OVERDRIVE.get().getSpellId())
                || spellId.equals(SpiritualSpells.CELESTIAL_PIERCER.get().getSpellId())
                || spellId.equals(SpiritualSpells.DIMENSIONAL_JUDGEMENT.get().getSpellId())
                || spellId.equals(SpiritualSpells.SPIRIT_DOMINION.get().getSpellId())
                || spellId.equals(SpiritualSpells.THOUSAND_BLADES.get().getSpellId())
                || spellId.equals(SpiritualSpells.SENBONZAKURA_CHIRE.get().getSpellId())
                || spellId.equals(SpiritualSpells.SENBONZAKURA_VORTEX.get().getSpellId())
                || spellId.equals(SpiritualSpells.SPIRITUAL_BEAM.get().getSpellId())
                || spellId.equals(SpiritualSpells.CRIMSON_BREATH_DANCE.get().getSpellId())
                || spellId.equals(SpiritualSpells.MIRROR_STANCE.get().getSpellId())
                || spellId.equals(SpiritualSpells.BLADE_SANCTUARY.get().getSpellId())
                || spellId.equals(SpiritualSpells.FLASH_IAIDO.get().getSpellId())
                || spellId.equals(SpiritualSpells.BLADE_TEMPEST.get().getSpellId());
    }

    public static boolean isLoaded() {
        if (ironsLoaded == null) {
            ironsLoaded = ModList.get().isLoaded("irons_spellbooks");
        }
        return ironsLoaded;
    }

    public static void init() {
        if (isLoaded()) {
            TenseiCraftMod.LOGGER.info("TenseiCraft: Detectado Iron's Spells 'n Spellbooks. Registrando enlace de Afinidad Mágica y Maná...");
            NeoForge.EVENT_BUS.register(new IronsSpellsEvents());
            NeoForge.EVENT_BUS.register(new PartyHealSpellsCompat());
        }
    }

    public static float getIronsMana(Player player) {
        if (!isLoaded() || player == null) return -1.0f;
        try {
            if (player.level().isClientSide()) {
                return IronsSpellsClientCompat.getClientMana();
            } else {
                MagicData magicData = MagicData.getPlayerMagicData(player);
                return magicData != null ? magicData.getMana() : -1.0f;
            }
        } catch (Throwable t) {
            return -1.0f;
        }
    }

    public static float getIronsMaxMana(Player player) {
        if (!isLoaded() || player == null) return -1.0f;
        try {
            if (player.level().isClientSide()) {
                return IronsSpellsClientCompat.getClientMaxMana(player);
            } else {
                if (player.getAttributes().hasAttribute(AttributeRegistry.MAX_MANA)) {
                    return (float) player.getAttributeValue(AttributeRegistry.MAX_MANA);
                }
            }
        } catch (Throwable t) {
        }
        return -1.0f;
    }

    public static boolean consumeIronsMana(Player player, float amount) {
        if (!isLoaded() || player == null || player.level().isClientSide()) return false;
        try {
            MagicData magicData = MagicData.getPlayerMagicData(player);
            if (magicData != null && magicData.getMana() >= amount) {
                magicData.addMana(-amount);
                if (player instanceof ServerPlayer sp) {
                    PacketDistributor.sendToPlayer(sp, new SyncManaPacket(magicData));
                }
                return true;
            }
        } catch (Throwable t) {
        }
        return false;
    }

    public static void setIronsMana(Player player, float mana) {
        if (!isLoaded() || player == null || player.level().isClientSide()) return;
        try {
            MagicData magicData = MagicData.getPlayerMagicData(player);
            if (magicData != null) {
                magicData.setMana(mana);
                if (player instanceof ServerPlayer sp) {
                    PacketDistributor.sendToPlayer(sp, new SyncManaPacket(magicData));
                }
            }
        } catch (Throwable t) {
        }
    }

    /** Bonos porcentuales de Maestría sobre el maná máximo y su regeneración (multiplicativos sobre el total). */
    public static void applyMasteryModifiers(Player player, double maxManaBonus, double regenBonus) {
        if (!isLoaded() || player == null || player.level().isClientSide()) return;
        try {
            applyModifier(player, AttributeRegistry.MAX_MANA, MOD_MASTERY_MAX_MANA, maxManaBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyModifier(player, AttributeRegistry.MANA_REGEN, MOD_MASTERY_MANA_REGEN, regenBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.debug("TenseiCraft: no se pudieron aplicar los modificadores de Maestría", t);
        }
    }

    /** Dominio: +1 % de maná máximo y de Poder Mágico (ISB) por punto sobre 100. */
    public static void applyDominionModifiers(Player player, double dominionBonus) {
        if (!isLoaded() || player == null || player.level().isClientSide()) return;
        try {
            applyModifier(player, AttributeRegistry.MAX_MANA, MOD_DOMINION_MAX_MANA, dominionBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyModifier(player, AttributeRegistry.SPELL_POWER, MOD_DOMINION_SPELL_POWER, dominionBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.debug("TenseiCraft: no se pudieron aplicar los modificadores de Dominio", t);
        }
    }

    public static void applySpiritModifiers(Player player, int spirit, int channelTier, boolean spiritSurge) {
        double fallbackSpellPower = Math.max(0.0, (spirit - 5) * 0.020);
        applySpiritModifiers(player, spirit, channelTier, spiritSurge, fallbackSpellPower, 0.0, 0.0);
    }

    public static void applySpiritModifiers(Player player, int spirit, int channelTier, boolean spiritSurge,
                                            double magicSpellPowerBonus, double castTimeReduction, double cooldownReduction) {
        if (!isLoaded() || player == null || player.level().isClientSide()) return;
        try {
            AttributeInstance maxManaInst = player.getAttribute(AttributeRegistry.MAX_MANA);
            if (maxManaInst != null && Math.abs(maxManaInst.getBaseValue() - 100.0) > 0.01) {
                maxManaInst.setBaseValue(100.0);
            }
            // En Espíritu = 5 y Tier = 1, el maná base estándar es 100 (0 de bono). +/- 10 PM por punto respecto a 5.
            double bonusMax = Math.max(-80.0, ((spirit - 5) * 10.0) + ((channelTier - 1) * 25.0));
            double bonusRegen = Math.max(0.0, (spirit - 5) * 0.05);
            if (spiritSurge) {
                bonusRegen = (bonusRegen + 0.25) * 2.0;
            }
            if (PlayerRpgData.isHoldingReleasedSpiritualSword(player)) {
                // Durante la Primera Liberación activa: el maná NO se regenera pasivamente (multiplicador total -1.0 anula el 100% del maná regen)
                applyModifier(player, AttributeRegistry.MANA_REGEN, MOD_SPIRIT_MANA_REGEN, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            } else {
                applyModifier(player, AttributeRegistry.MANA_REGEN, MOD_SPIRIT_MANA_REGEN, bonusRegen, AttributeModifier.Operation.ADD_VALUE);
            }

            applyModifier(player, AttributeRegistry.MAX_MANA, MOD_SPIRIT_MAX_MANA, bonusMax, AttributeModifier.Operation.ADD_VALUE);

            // Poder Mágico general en Iron's Spells escalado por relación Espíritu + Destreza
            applyModifier(player, AttributeRegistry.SPELL_POWER, MOD_SPIRIT_GENERAL_SPELL_POWER, magicSpellPowerBonus, AttributeModifier.Operation.ADD_VALUE);
            applyModifier(player, AttributeRegistry.CAST_TIME_REDUCTION, MOD_DEX_CAST_TIME_REDUCTION, castTimeReduction, AttributeModifier.Operation.ADD_VALUE);
            applyModifier(player, AttributeRegistry.COOLDOWN_REDUCTION, MOD_DEX_COOLDOWN_REDUCTION, cooldownReduction, AttributeModifier.Operation.ADD_VALUE);

            PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
            double soulPenalty = (rpgData != null) ? (rpgData.getTechniqueEffectivenessMultiplier() - 1.0) : 0.0;
            applyModifier(player, AttributeRegistry.SPELL_POWER, MOD_SOUL_DENSITY_IRONS_SPELL_PENALTY, soulPenalty, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

            boolean manaZoneActive = rpgData != null && rpgData.isManaZoneActive(player.level().getGameTime());
            applyModifier(player, AttributeRegistry.SPELL_POWER, MOD_MANA_ZONE_SPELL_POWER, manaZoneActive ? com.pablo.tenseicraft.skills.FactionEffects.manaZonePower(rpgData) : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

            // Grimorio Personal activo (costo x2 de maná): Poder Mágico x2.25 -> x2.75 y
            // reducción de enfriamiento 20% -> 35%, ambos escalando con la Afinidad del Grimorio (0..1000)
            boolean grimoireActive = rpgData != null && rpgData.isGrimoireSummoned();
            double affinityFrac = rpgData != null
                    ? Math.min(1.0, rpgData.getGrimoireAffinity() / (double) PlayerRpgData.GRIMOIRE_AFFINITY_MAX) : 0.0;
            double grimoirePower = grimoireActive ? 1.25 + 0.50 * affinityFrac : 0.0;
            double grimoireCdr = grimoireActive ? 0.20 + 0.15 * affinityFrac : 0.0;
            applyModifier(player, AttributeRegistry.SPELL_POWER, MOD_GRIMOIRE_ACTIVE_SPELL_POWER, grimoirePower, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyModifier(player, AttributeRegistry.COOLDOWN_REDUCTION, MOD_GRIMOIRE_ACTIVE_COOLDOWN, grimoireCdr, AttributeModifier.Operation.ADD_VALUE);
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.error("Error aplicando modificadores de espíritu para Iron's Spells: ", t);
        }
    }

    private static void applyModifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double value, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        AttributeModifier existing = instance.getModifier(id);
        if (existing != null) {
            if (Math.abs(existing.amount() - value) < 0.0001 && existing.operation() == op) {
                return; // Ya está configurado con este valor exacto; evita churn de atributos
            }
            instance.removeModifier(id);
        }
        if (Math.abs(value) > 0.0001) {
            AttributeModifier modifier = new AttributeModifier(id, value, op);
            instance.addTransientModifier(modifier);
        }
    }

    public static void ensureSpiritualSpellbookUnlocked(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(ModItems.SPIRITUAL_SPELLBOOK.get())) return;
        io.redspace.ironsspellbooks.api.spells.ISpellContainer container = io.redspace.ironsspellbooks.api.spells.ISpellContainer.get(stack);
        if (container == null) return;

        boolean hasLocked = false;
        for (io.redspace.ironsspellbooks.api.spells.SpellSlot slot : container.getAllSpells()) {
            if (slot != null && slot.isLocked()) {
                hasLocked = true;
                break;
            }
        }

        if (hasLocked) {
            io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable mutable = container.mutableCopy();
            for (int i = 0; i < container.getMaxSpellCount(); i++) {
                io.redspace.ironsspellbooks.api.spells.SpellData data = container.getSpellAtIndex(i);
                if (data != null && data != io.redspace.ironsspellbooks.api.spells.SpellData.EMPTY && data.isLocked()) {
                    mutable.removeSpellAtIndex(i);
                    mutable.addSpellAtIndex(data.getSpell(), data.getLevel(), i, false);
                }
            }
            io.redspace.ironsspellbooks.api.spells.ISpellContainer.set(stack, mutable.toImmutable());
        }
    }

    public static class IronsSpellsEvents {
        @SubscribeEvent
        public void onCurioCanEquip(top.theillusivec4.curios.api.event.CurioCanEquipEvent event) {
            if (!(event.getEntity() instanceof Player player)) return;
            ItemStack stack = event.getStack();
            if (!(stack.getItem() instanceof io.redspace.ironsspellbooks.item.SpellBook)) return;

            if (!com.pablo.tenseicraft.magic.GrimoireElementHelper.isPersonalGrimoireStack(stack)) {
                event.setEquipResult(TriState.FALSE);
                if (!player.level().isClientSide()) {
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.common_grimoires_sealed"),
                            true
                    );
                }
                return;
            }

            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null || !data.hasPersonalGrimoire() || !data.isGrimoireSummoned()) {
                event.setEquipResult(TriState.FALSE);
            } else {
                event.setEquipResult(TriState.TRUE);
            }
        }

        @SubscribeEvent
        public void onCurioCanUnequip(top.theillusivec4.curios.api.event.CurioCanUnequipEvent event) {
            if (!(event.getEntity() instanceof Player player)) return;
            if (!event.getStack().is(ModItems.COURT_GRIMOIRE.get())) return;
            // Permitir colocar/retirar el Grimorio Personal temporalmente mientras la Mesa de Inscripción está abierta
            if (player.containerMenu instanceof InscriptionTableMenu) {
                event.setUnequipResult(TriState.TRUE);
                return;
            }
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.isGrimoireSummoned()) {
                event.setUnequipResult(TriState.FALSE);
            }
        }

        @SubscribeEvent
        public void onSpellPreCast(SpellPreCastEvent event) {
            Player player = event.getEntity();
            if (player == null) return;

            // Silenciado por la Quiebraeclipse: ni magia ni técnicas durante unos segundos
            if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(player)) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("tenseicraft.antimagic.silenced_self")
                        .withStyle(ChatFormatting.DARK_GRAY), true);
                return;
            }
            // Técnicas sagradas de la Forma Super: para cualquier clase o facción, pero solo durante la forma
            if (com.pablo.tenseicraft.superform.SuperFormSpells.isSuperSpellId(event.getSpellId())) {
                if (!com.pablo.tenseicraft.superform.SuperForm.isActive(player)) event.setCanceled(true);
                return;
            }
            // La Forma Super no se acumula con la Resonancia ni con la Zona de Maná
            if (("tenseicraft:spiritual_resonance".equals(event.getSpellId()) || "tenseicraft:mana_zone".equals(event.getSpellId()))
                    && com.pablo.tenseicraft.superform.SuperForm.blocksOtherForms(player)) {
                event.setCanceled(true);
                return;
            }
            // Técnicas de la Espada Antimagia: no son magia, se ejecutan por su propio camino
            com.pablo.tenseicraft.magic.AntiMagicAbility ability =
                    com.pablo.tenseicraft.magic.AntiMagicAbility.bySpellId(event.getSpellId());
            if (ability != null) {
                event.setCanceled(true);
                if (player instanceof ServerPlayer sp) {
                    com.pablo.tenseicraft.magic.AntiMagicAbilities.tryCast(sp, ability);
                }
                return;
            }

            // Alma Irregular con poco Espíritu: ningún poder responde salvo las espadas Antimagia
            if (com.pablo.tenseicraft.magic.PowerLock.isLocked(player)
                    && AntiMagicBlade.bySpellId(event.getSpellId()) == null) {
                event.setCanceled(true);
                com.pablo.tenseicraft.magic.PowerLock.deny(player);
                return;
            }

            // Habilidades de Senda: poder propio del ser de otro mundo, no requieren Afinidad Mágica ni Grimorio
            String spellId = event.getSpellId();
            if (spellId != null && (spellId.startsWith("tenseicraft:senda_") || spellId.startsWith("tenseicraft:unique_"))) return;
            // Invocación Sombría (Elemento Extra: Sombra): tampoco necesita grimorio y vale para cualquier facción
            if (com.pablo.tenseicraft.magic.shadow.ShadowSummonSpells.isShadowSpellId(spellId)) return;
            // Magia sanadora y soporte de Tomper (Grimorio del Carrete Vital)
            if (com.pablo.tenseicraft.magic.tomper.TomperSpells.isTomperSpellId(spellId)) return;

            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            boolean hasSpecialGrimoire = com.pablo.tenseicraft.magic.SpecialGrimoireHelper.isWearingSpecialGrimoire(player);
            boolean hasMagicOrGrimoire = hasSpecialGrimoire || (data != null && (data.hasSkill(MagicAdvancementEvents.SKILL_ID) || data.hasPersonalGrimoire()));
            if (!hasMagicOrGrimoire) {
                event.setCanceled(true);
                player.displayClientMessage(
                        Component.translatable("tenseicraft.irons.need_magic_or_grimoire")
                                .withStyle(ChatFormatting.RED),
                        true
                );
                player.level().playSound(
                        null,
                        player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ENCHANTMENT_TABLE_USE,
                        SoundSource.PLAYERS,
                        1.0f,
                        0.6f
                );
                return;
            }

            io.redspace.ironsspellbooks.api.spells.SchoolType spellSchool = event.getSchoolType();
            io.redspace.ironsspellbooks.api.spells.SchoolType spiritualSchool = SpiritualSchool.SPIRITUAL.get();
            // Camino Antimagia: su cuerpo no puede canalizar magia; sus páginas solo sacan espadas del grimorio
            AntiMagicBlade blade = AntiMagicBlade.bySpellId(event.getSpellId());
            if (blade != null) {
                boolean fromGrimoire = event.getCastSource() == io.redspace.ironsspellbooks.api.spells.CastSource.SPELLBOOK
                        && data.isGrimoireSummoned();
                if (!fromGrimoire || !blade.isUnlocked(data)) {
                    event.setCanceled(true);
                    player.displayClientMessage(Component.translatable("tenseicraft.antimagic.draw.locked")
                            .withStyle(ChatFormatting.DARK_GRAY), true);
                } else if (AntiMagicBlade.of(player.getMainHandItem()) == blade) {
                    event.setCanceled(true);
                    player.displayClientMessage(Component.translatable("tenseicraft.antimagic.draw.already")
                            .withStyle(ChatFormatting.GRAY), true);
                }
                return;
            }
            if (data.isAntiMagicMage()) {
                event.setCanceled(true);
                player.displayClientMessage(
                        Component.translatable("tenseicraft.antimagic.cannot_cast").withStyle(ChatFormatting.DARK_GRAY),
                        true
                );
                return;
            }

            boolean isUniversal = GrimoireElementHelper.isUniversalGrimoireSpellId(event.getSpellId());
            boolean isManaZone = GrimoireElementHelper.isManaZoneSpellId(event.getSpellId());

            // Llave del Umbral: solo para quien defendió Ciudad Vega de la gran brecha
            if (GrimoireElementHelper.isThresholdKeySpellId(event.getSpellId())
                    && !data.getUnlockedGrimoireSpells().containsKey(event.getSpellId())) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("tenseicraft.spell.threshold_key.locked")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }

            // Supernova de Astralis: solo para quien derrotó a Vesperion
            if (GrimoireElementHelper.isSupernovaSpellId(event.getSpellId())
                    && !data.getUnlockedGrimoireSpells().containsKey(event.getSpellId())) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("tenseicraft.spell.supernova_of_astralis.locked")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }

            // Ultimate del Grimorio: requiere 1000 de Afinidad del Grimorio
            if (com.pablo.tenseicraft.magic.GrimoireAffinity.isUltimateSpellId(event.getSpellId())
                    && !com.pablo.tenseicraft.magic.GrimoireAffinity.hasUltimate(data)) {
                event.setCanceled(true);
                player.displayClientMessage(
                        Component.translatable("tenseicraft.spell.grimoire_supreme_judgement.locked",
                                data.getGrimoireAffinity(), com.pablo.tenseicraft.magic.GrimoireAffinity.ULTIMATE)
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }

            if (isManaZone && !data.hasManaZoneUnlocked()) {
                event.setCanceled(true);
                player.displayClientMessage(
                        Component.translatable("tenseicraft.spell.mana_zone.locked").withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }

            // Bloquear lanzamiento desde Grimorios comunes / Grimorio del Segador o sin Grimorio Personal invocado [X]
            if (event.getCastSource() == io.redspace.ironsspellbooks.api.spells.CastSource.SPELLBOOK) {
                ItemStack equippedBook = io.redspace.ironsspellbooks.api.util.Utils.getPlayerSpellbookStack(player);
                if (!com.pablo.tenseicraft.magic.GrimoireElementHelper.isPersonalGrimoireStack(equippedBook) || !data.isGrimoireSummoned()) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.summon_personal_grimoire"),
                            true
                    );
                    return;
                }
                if (spellSchool == spiritualSchool && !isUniversal) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.spiritual_tech_sword_only"),
                            true
                    );
                    return;
                }
            }

            // Restricción elemental estricta: en magia de ISB/Grimorio solo puedes lanzar hechizos de tu Elemento Espiritual
            if (spellSchool != null && spellSchool != spiritualSchool && !isUniversal) {
                SpiritualSwordItem.BladeElement playerElement =
                        GrimoireElementHelper.resolvePlayerElement(player, data);
                if (!GrimoireElementHelper.isSchoolAllowed(playerElement, spellSchool)) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.wrong_element"),
                            true
                    );
                    return;
                }
            }

            // Grimorio Personal activo: consumo x2 de Maná en hechizos y habilidades (contrapeso del x2 Poder Mágico)
            if (!player.level().isClientSide() && !player.isCreative() && data != null && data.isGrimoireSummoned()) {
                io.redspace.ironsspellbooks.api.spells.AbstractSpell castSpell =
                        io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(event.getSpellId());
                int baseSpellCost = (castSpell != null) ? castSpell.getManaCost(event.getSpellLevel()) : 0;
                if (baseSpellCost > 0) {
                    MagicData magicData = MagicData.getPlayerMagicData(player);
                    if (magicData != null) {
                        float doubledRequired = baseSpellCost * 2.0f;
                        if (magicData.getMana() < doubledRequired) {
                            event.setCanceled(true);
                            player.displayClientMessage(
                                    Component.translatable("tenseicraft.irons.grimoire_double_mana_insufficient", (int) Math.ceil(doubledRequired)),
                                    true
                            );
                            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.3f);
                            return;
                        }
                        // Consumimos el +100% adicional (el 100% base lo consume ISB al lanzar)
                        consumeIronsMana(player, baseSpellCost);
                    }
                }
            }

            if (data.isDenseSoul()) {
                boolean isSwordCast = event.getCastSource() == io.redspace.ironsspellbooks.api.spells.CastSource.SWORD
                        || isSpiritualSwordExclusiveSpell(event.getSpellId());
                if (isSwordCast) {
                    event.setCanceled(true);
                    if (!player.level().isClientSide()) {
                        String key = SpiritualSpells.SPIRITUAL_RESONANCE.get().getSpellId().equals(event.getSpellId())
                                ? "tenseicraft.irons.dense_soul_no_resonance"
                                : "tenseicraft.irons.dense_soul_no_sword_abilities";
                        player.displayClientMessage(Component.translatable(key), true);
                        player.level().playSound(
                                null,
                                player.getX(), player.getY(), player.getZ(),
                                SoundEvents.FIRE_EXTINGUISH,
                                SoundSource.PLAYERS,
                                0.8f,
                                1.2f
                        );
                    }
                    return;
                }

                if (!player.level().isClientSide()) {
                    io.redspace.ironsspellbooks.api.spells.AbstractSpell spell =
                            io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(event.getSpellId());
                    int baseCost = (spell != null) ? spell.getManaCost(event.getSpellLevel()) : 0;
                    float mult = data.getSkillManaCostMultiplier();
                    float extraCost = baseCost * Math.max(0.0f, mult - 1.0f);
                    MagicData magicData = MagicData.getPlayerMagicData(player);

                    if (baseCost > 0 && extraCost > 0.0f && magicData != null) {
                        float requiredTotal = baseCost + extraCost;
                        if (magicData.getMana() < requiredTotal) {
                            event.setCanceled(true);
                            player.displayClientMessage(
                                    Component.translatable("tenseicraft.irons.dense_soul_insufficient_mana",
                                            (int) Math.ceil(requiredTotal)),
                                    true
                            );
                            player.level().playSound(
                                    null,
                                    player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.FIRE_EXTINGUISH,
                                    SoundSource.PLAYERS,
                                    0.8f,
                                    1.4f
                            );
                            return;
                        }
                        consumeIronsMana(player, extraCost);
                    }

                    float failChance = data.getTechniqueFailChance();
                    if (failChance > 0.0f && player.getRandom().nextFloat() < failChance) {
                        if (baseCost > 0) {
                            consumeIronsMana(player, baseCost);
                        }
                        event.setCanceled(true);
                        if (player.level() instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.LARGE_SMOKE,
                                    player.getX(), player.getY() + 1.1, player.getZ(), 12, 0.3, 0.4, 0.3, 0.04);
                            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                    player.getX(), player.getY() + 1.1, player.getZ(), 15, 0.35, 0.45, 0.35, 0.12);
                        }
                        player.level().playSound(
                                null,
                                player.getX(), player.getY(), player.getZ(),
                                SoundEvents.FIRE_EXTINGUISH,
                                SoundSource.PLAYERS,
                                0.9f,
                                0.85f
                        );
                        player.displayClientMessage(
                                Component.translatable("tenseicraft.irons.dense_soul_spell_failed"),
                                true
                        );
                    }
                }
            }
        }

        @SubscribeEvent
        public void onContainerOpen(PlayerContainerEvent.Open event) {
            Player player = event.getEntity();
            if (player == null || player.level().isClientSide()) return;
            if (event.getContainer() instanceof InscriptionTableMenu menu) {
                ensureSpiritualSpellbookUnlocked(menu.getSpellBookSlot().getItem());
                for (ItemStack item : player.getInventory().items) {
                    ensureSpiritualSpellbookUnlocked(item);
                }
            }
        }

        @SubscribeEvent
        public void onContainerClose(PlayerContainerEvent.Close event) {
            Player player = event.getEntity();
            if (!(player instanceof ServerPlayer serverPlayer)) return;
            if (event.getContainer() instanceof InscriptionTableMenu) {
                PlayerRpgData data = serverPlayer.getData(ModAttachments.PLAYER_RPG_DATA);
                if (data != null && data.hasCourtGrimoire() && data.isGrimoireSummoned()) {
                    // Si el jugador dejó el Grimorio Personal en su inventario al cerrar la mesa, re-sincronizar hechizos y re-equipar
                    for (int i = 0; i < serverPlayer.getInventory().items.size(); i++) {
                        ItemStack stack = serverPlayer.getInventory().items.get(i);
                        if (stack.is(ModItems.COURT_GRIMOIRE.get())) {
                            syncInscribedSpellsToData(serverPlayer, data, stack);
                            serverPlayer.getInventory().items.set(i, ItemStack.EMPTY);
                            GrimoireElementHelper.equipPersonalGrimoire(serverPlayer, data);
                            break;
                        }
                    }
                }
            }
        }

        private static void syncInscribedSpellsToData(ServerPlayer player, PlayerRpgData data, ItemStack bookStack) {
            io.redspace.ironsspellbooks.api.spells.ISpellContainer container = io.redspace.ironsspellbooks.api.spells.ISpellContainer.get(bookStack);
            if (container == null) return;
            SpiritualSwordItem.BladeElement playerElem =
                    GrimoireElementHelper.resolvePlayerElement(player, data);
            boolean changed = false;
            for (io.redspace.ironsspellbooks.api.spells.SpellSlot slot : container.getAllSpells()) {
                if (slot == null || slot.getSpell() == null) continue;
                var spell = slot.getSpell();
                boolean allowed = GrimoireElementHelper.isSchoolAllowed(playerElem, spell.getSchoolType())
                        || GrimoireElementHelper.isUniversalGrimoireSpellId(spell.getSpellId());
                if (allowed) {
                    data.unlockGrimoireSpell(spell.getSpellId(), Math.max(1, slot.getLevel()));
                    changed = true;
                }
            }
            if (changed) {
                ModNetworking.syncToPlayer(player);
            }
        }

        @SubscribeEvent
        public void onInscribeSpell(InscribeSpellEvent event) {
            Player player = event.getEntity();
            if (player == null || event.getSpellData() == null || event.getSpellData().getSpell() == null) return;

            if (player.containerMenu instanceof InscriptionTableMenu menu) {
                ItemStack bookSlotItem = menu.getSpellBookSlot().getItem();

                // 1. La Espada Espiritual sigue bloqueada en la Mesa de Inscripción
                if (bookSlotItem.is(ModItems.SPIRITUAL_SWORD.get())) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.inscribe_sword_blocked")
                                    .withStyle(ChatFormatting.RED),
                            true
                    );
                    player.level().playSound(
                            null,
                            player.getX(), player.getY(), player.getZ(),
                            SoundEvents.SHIELD_BLOCK,
                            SoundSource.PLAYERS,
                            1.0f,
                            0.8f
                    );
                    return;
                }

                // 2. Grimorio Personal (COURT_GRIMOIRE): PERMITIR inscribir hechizos de tu Elemento Espiritual
                if (bookSlotItem.is(ModItems.COURT_GRIMOIRE.get())) {
                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    SpiritualSwordItem.BladeElement playerElement =
                            GrimoireElementHelper.resolvePlayerElement(player, data);
                    io.redspace.ironsspellbooks.api.spells.AbstractSpell spell = event.getSpellData().getSpell();
                    boolean isUniversal = GrimoireElementHelper.isUniversalGrimoireSpellId(spell.getSpellId());
                    boolean matchesElement = GrimoireElementHelper.isSchoolAllowed(playerElement, spell.getSchoolType());

                    if (!matchesElement && !isUniversal) {
                        event.setCanceled(true);
                        player.displayClientMessage(
                                Component.translatable("tenseicraft.irons.inscribe_wrong_element")
                                        .withStyle(ChatFormatting.RED),
                                true
                        );
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9f, 0.9f);
                        return;
                    }

                    // Persistir el hechizo inscrito en PlayerRpgData para que no se pierda al ocultar/invocar el Grimorio con [X]
                    if (!player.level().isClientSide() && player instanceof ServerPlayer sp && data != null) {
                        data.unlockGrimoireSpell(spell.getSpellId(), Math.max(1, event.getSpellData().getLevel()));
                        ModNetworking.syncToPlayer(sp);
                        sp.displayClientMessage(Component.translatable("tenseicraft.irons.inscribe_grimoire_success",
                                Component.translatable(spell.getComponentId())), true);
                    }
                    return;
                }

                // 3. Otros grimorios comunes siguen bloqueados
                if (bookSlotItem.getItem() instanceof io.redspace.ironsspellbooks.item.SpellBook) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                            Component.translatable("tenseicraft.irons.inscribe_grimoire_blocked")
                                    .withStyle(ChatFormatting.RED),
                            true
                    );
                    player.level().playSound(
                            null,
                            player.getX(), player.getY(), player.getZ(),
                            SoundEvents.SHIELD_BLOCK,
                            SoundSource.PLAYERS,
                            1.0f,
                            0.8f
                    );
                    return;
                }
            }
        }
    }
}
