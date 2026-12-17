package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.ShadowCloneEntity;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.magic.spiritual.spells.SummonLesserSoulSpell;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.network.casting.OnCastStartedPacket;
import io.redspace.ironsspellbooks.network.casting.OnClientCastPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Locale;

public record CastSpellPayload(String spellId) implements CustomPacketPayload {

    public static final Type<CastSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "cast_spell"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CastSpellPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    CastSpellPayload::spellId,
                    CastSpellPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CastSpellPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null) {
                return;
            }

            SpiritualTechnique tech = SpiritualTechnique.byId(payload.spellId());
            if (tech == null) {
                return;
            }

            if (!data.hasSkill(tech.getId())) {
                player.displayClientMessage(
                        Component.translatable("tenseicraft.spell.cast.not_learned"),
                        true
                );
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.6f);
                return;
            }

            // Cooldown check
            long currentTick = player.level().getGameTime();
            if (data.isSkillOnCooldown(tech.getId(), currentTick)) {
                long remainingTicks = data.getSkillCooldownRemainingTicks(tech.getId(), currentTick);
                float remainingSec = remainingTicks / 20.0f;
                player.displayClientMessage(
                        Component.translatable(
                                "tenseicraft.spell.cast.cooldown",
                                tech.getDisplayNameComponent(),
                                String.format(Locale.ROOT, "%.1f", remainingSec)
                        ),
                        true
                );
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.2f);
                return;
            }

            switch (tech) {
                case PHYSICAL_BOOST -> executePhysicalBoost(player, data, tech);
                case LOW_HEALING -> executeLowHealing(player, data, tech);
                case LOW_PARALIZE -> executeLowParalize(player, data, tech);
                case LOW_PURIFICATION -> executeLowPurification(player, data, tech);
                case ELEMENTAL_BALL -> executeElementalBall(player, data, tech);
                case MAGIC_AFFINITY -> executeChannelMagic(player, data, tech);
                case SUMMON_LESSER_SOUL -> executeSummonLesserSoul(player, data, tech);
                case FAST_HEALING -> executeFastHealing(player, data, tech);
                case SUMMON_SHADOW_CLONE -> executeSummonShadowClone(player, data, tech);
                case CONNECT_REALITIES -> executeConnectRealities(player, data, tech);
                case OPPRESSIVE_AURA -> executeOppressiveAura(player, data, tech);
                case HAKUREI -> executeHakurei(player, data, tech);
            }
        });
    }

    private static boolean consumeManaOrFree(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech, float customCost) {
        if (PlayerRpgData.isHoldingReleasedSpiritualSword(player)) {
            // Primera Liberación Activa: ¡Hechizos sin coste alguno de maná!
            player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.3, 0.4, 0.3, 0.1);
            return true;
        }

        float baseCost = customCost > 0 ? customCost : tech.getManaCost();
        boolean isBondingCost = Math.abs(customCost - 200.0f) < 0.01f;
        float manaCost = isBondingCost ? baseCost : (baseCost * data.getSkillManaCostMultiplier());
        if (!data.consumeMana(player, manaCost)) {
            player.displayClientMessage(
                    Component.translatable(
                            "tenseicraft.spell.cast.no_mana",
                            (int) Math.ceil(manaCost),
                            (int) data.getCurrentMana(player),
                            (int) data.getMaxMana(player)
                    ),
                    true
            );
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.4f);
            return false;
        }
        ModNetworking.syncMana(player);
        return true;
    }

    private static boolean consumeManaOrFree(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        return consumeManaOrFree(player, data, tech, -1.0f);
    }

    private static boolean checkSoulControlFailure(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        float failChance = data.getTechniqueFailChance();
        if (failChance <= 0.0f || player.getRandom().nextFloat() >= failChance) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.9f, 0.85f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.1, player.getZ(), 12, 0.3, 0.4, 0.3, 0.04);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.1, player.getZ(), 15, 0.35, 0.45, 0.35, 0.12);

        int halfCd = Math.max(20, data.getTechniqueCooldownTicks(player, tech) / 2);
        data.setSkillCooldown(tech.getId(), player.level().getGameTime(), halfCd);
        ModNetworking.syncToPlayer(player);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.soul_control_fail"),
                true
        );
        return true;
    }

    private static void applyTechniqueCooldown(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        int cd = data.getTechniqueCooldownTicks(player, tech);
        data.setSkillCooldown(tech.getId(), player.level().getGameTime(), cd);
        ModNetworking.syncToPlayer(player);
    }

    private static void broadcastIncantation(ServerPlayer player, String latinChant, Component spellDisplayName, ChatFormatting color) {
        Component chantMsg = Component.literal("§8[✦] ")
                .append(Component.literal("<").withStyle(ChatFormatting.GRAY))
                .append(player.getDisplayName())
                .append(Component.literal(">: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(latinChant + " ").withStyle(color, ChatFormatting.BOLD))
                .append(Component.literal("— [").withStyle(ChatFormatting.GOLD))
                .append(spellDisplayName.copy().withStyle(ChatFormatting.GOLD))
                .append(Component.literal("]").withStyle(ChatFormatting.GOLD));

        for (ServerPlayer nearby : player.serverLevel().players()) {
            if (nearby.distanceToSqr(player) <= 1024.0) {
                nearby.sendSystemMessage(chantMsg);
            }
        }
    }

    private static void triggerIronsSpellEffects(ServerPlayer player, PlayerRpgData data, AbstractSpell spell) {
        if (spell == null) return;
        int spirit = data.getTotalStatPoints(player, StatType.SPIRIT);
        int rawLevel = Math.max(1, Math.min(10, 1 + (spirit / 15)));
        int spellLevel = Math.max(1, Math.min(10, (int) Math.round(rawLevel * data.getTechniqueEffectivenessMultiplier())));

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new OnCastStartedPacket(player.getUUID(), spell.getSpellId(), spellLevel)
        );
        spell.castSpell(player.serverLevel(), spellLevel, player, CastSource.COMMAND, false);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new OnClientCastPacket(spell.getSpellId(), spellLevel, CastSource.COMMAND, null)
        );
    }

    // =========================================================================
    // 1. TÉCNICA ESPIRITUAL NRO. 1: PHYSICAL BOOST (1 - 2 - 3 | Coste: 75 MP)
    // =========================================================================
    private static void executePhysicalBoost(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.PHYSICAL_BOOST.get());
        SpawnVfx3dPayload.sendPillar(player.serverLevel(), player.getX(), player.getY() + 0.05D, player.getZ(), 0xFFCC44, 1.35F, 24);
        SpawnVfx3dPayload.sendCastSeal(player.serverLevel(), player.getX(), player.getEyeY() - 0.12D, player.getZ(), player.getYRot(), player.getXRot(), 0xFFCC44, 0.9F, 18);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.physical_boost"),
                true
        );
    }

    // =========================================================================
    // 2. TÉCNICA ESPIRITUAL NRO. 2: LOW HEALING (1 - 3 - 2 | Coste: 25 MP)
    // =========================================================================
    private static void executeLowHealing(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.LOW_HEALING.get());
        SpawnVfx3dPayload.sendHealAura(player.serverLevel(), player.getX(), player.getY() + 0.05D, player.getZ(), 0x55FF88, 1.35F, 30);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.low_healing"),
                true
        );
    }

    // =========================================================================
    // 3. TÉCNICA ESPIRITUAL NRO. 3: LOW PARALIZE (2 - 1 - 3 | Coste: 60 MP)
    // =========================================================================
    private static void executeLowParalize(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.LOW_PARALIZE.get());
        SpawnVfx3dPayload.sendCastSeal(player.serverLevel(), player.getX(), player.getEyeY() - 0.12D, player.getZ(), player.getYRot(), player.getXRot(), 0xFFEE44, 1.0F, 20);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.low_paralize"),
                true
        );
    }

    // =========================================================================
    // 4. TÉCNICA ESPIRITUAL NRO. 4: LOW PURIFICATION (3 - 2 - 1 | Coste: 20 MP)
    // =========================================================================
    private static void executeLowPurification(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.LOW_PURIFICATION.get());
        SpawnVfx3dPayload.sendHealAura(player.serverLevel(), player.getX(), player.getY() + 0.05D, player.getZ(), 0x99FFFF, 1.45F, 28);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.low_purification"),
                true
        );
    }

    // =========================================================================
    // 5. TÉCNICA ESPIRITUAL NRO. 5: ELEMENTAL BALL (3 - 1 - 2 | Coste: 25 MP)
    // =========================================================================
    private static void executeElementalBall(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);

        Component dynamicName = SpiritualTechnique.getDynamicElementalBallNameComponent(player);
        broadcastIncantation(player, tech.getChant(), dynamicName, tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.ELEMENTAL_BALL.get());
        SpawnVfx3dPayload.sendCastSeal(player.serverLevel(), player.getX(), player.getEyeY() - 0.12D, player.getZ(), player.getYRot(), player.getXRot(), getPlayerAuraColorRgb(player), 1.0F, 18);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.elemental_ball", dynamicName),
                true
        );
    }

    // =========================================================================
    // 6. TÉCNICA ESPIRITUAL NRO. 6: AFINIDAD MÁGICA (2 - 3 - 1 | Coste: 50 MP)
    // =========================================================================
    private static void executeChannelMagic(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            held = player.getItemInHand(InteractionHand.OFF_HAND);
        }

        boolean isBondingSword = (held.getItem() instanceof SpiritualSwordItem)
                && !SpiritualSwordItem.isSoulBound(held)
                && held.has(DataComponents.CUSTOM_NAME);

        if (isBondingSword && data.getCurrentMana(player) < 200.0f) {
            player.displayClientMessage(
                    Component.translatable("tenseicraft.spell.cast.soul_bond_no_mana", (int) data.getCurrentMana(player)),
                    true
            );
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.4f);
            return;
        }

        if (!consumeManaOrFree(player, data, tech, isBondingSword ? 200.0f : -1.0f)) return;
        if (!isBondingSword && checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);

        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        // Mastery progression
        boolean leveledUp = data.incrementChannelMagicUses();
        int tier = data.getChannelMagicTier();
        int uses = data.getChannelMagicUses();

        // Temporary boost of +5 Spirit for 15s (300 ticks) as requested
        data.activateSpiritSurge(player.level().getGameTime(), 300, 5);

        // Despertar del Aura estilo Dragon Ball por 5 segundos (100 ticks)
        data.activateAura(player.level().getGameTime(), 100);
        float auraStat = data.getAuraStat(player);
        int auraColor = getPlayerAuraColorRgb(player);

        // Sincronizar tanto al jugador como a todos los que lo observan
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new SyncEntityAuraPayload(player.getId(), 100L, auraStat, auraColor)
        );

        ModNetworking.syncToPlayer(player);

        triggerIronsSpellEffects(player, data, SpiritualSpells.MAGIC_AFFINITY.get());
        SpawnVfx3dPayload.sendPillar(player.serverLevel(), player.getX(), player.getY() + 0.05D, player.getZ(), auraColor, 1.85F, 34);
        SpawnVfx3dPayload.sendMagicCircle(player.serverLevel(), player.getX(), player.getY() + 0.08D, player.getZ(), player.getYRot(), 0.0F, auraColor, 2.4F, 36);

        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.6f);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.8f);

        player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.7, 0.4, 0.08);
        player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT,
                player.getX(), player.getY() + 1.0, player.getZ(), 35, 0.5, 0.8, 0.5, 0.18);

        // Soul bonding if holding virgin sword
        if (isBondingSword) {
            SpiritualSwordItem.bindSoulVassal(held, player);

            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.2f, 1.2f);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.2f, 1.0f);
            player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.5, 0.8, 0.5, 0.15);

            Component swordName = held.getHoverName();
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.spell.cast.soul_bond.title").withStyle(ChatFormatting.BOLD));
            player.sendSystemMessage(Component.translatable("tenseicraft.spell.cast.soul_bond.line1"));
            player.sendSystemMessage(Component.translatable("tenseicraft.spell.cast.soul_bond.line2", swordName));
            player.sendSystemMessage(Component.empty());
        }

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.channel_magic", uses),
                true
        );
    }

    private static int getPlayerAuraColorRgb(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            held = player.getOffhandItem();
        }
        if (held.getItem() instanceof SpiritualSwordItem) {
            SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.getBladeElement(held);
            return switch (elem) {
                case IGNIS -> 0xFF8811;   // Fuego naranja / dorado
                case FULGUR -> 0xFFEE22;  // Rayo amarillo
                case GLACIES -> 0x33DDFF; // Hielo celeste
                case UMBRA -> 0xAA22FF;   // Sombra violeta
                default -> 0x44AAFF;      // Azul espiritual
            };
        }
        return 0xFFD700; // Dorado clásico de Ki por defecto
    }

    // =========================================================================
    // 7. TÉCNICA ESPIRITUAL NRO. 7: CONVOCAR ALMA MENOR (1 - 3 - 1 | Coste: 50 MP)
    // =========================================================================
    private static void executeSummonLesserSoul(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        SummonLesserSoulSpell.spawnOrTeleportPelotita(player, player.serverLevel());

        if (SpiritualSpells.SUMMON_LESSER_SOUL != null) {
            triggerIronsSpellEffects(player, data, SpiritualSpells.SUMMON_LESSER_SOUL.get());
        }
    }

    // =========================================================================
    // 8. TÉCNICA ESPIRITUAL NRO. 10: FAST HEALING (3 - 2 - 1 - 2 | Coste: 80 MP)
    // =========================================================================
    private static void executeFastHealing(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        // Auto-target lowest % HP ally / party member within 24m (includes player)
        List<LivingEntity> allies = PartyManager.getAllies(player, 24.0);
        LivingEntity target = null;
        float lowestPct = 1.0f;

        for (LivingEntity ally : allies) {
            if (!ally.isAlive()) continue;
            float maxHp = ally.getMaxHealth();
            float currentHp = ally.getHealth();
            if (currentHp >= maxHp) continue;

            float pct = currentHp / maxHp;
            if (pct < lowestPct) {
                lowestPct = pct;
                target = ally;
            }
        }

        if (target == null) {
            player.displayClientMessage(Component.translatable("tenseicraft.spell.cast.fast_healing.no_target"), true);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.8f);
            return;
        }

        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);

        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        int spirit = data.getTotalStatPoints(player, StatType.SPIRIT);
        float healAmount = (14.0f + (spirit * 0.8f)) * data.getTechniqueEffectivenessMultiplier();
        target.heal(healAmount);

        // Visual beam
        Vec3 start = player.getEyePosition();
        Vec3 end = target.getEyePosition();
        Vec3 diff = end.subtract(start);
        double distance = diff.length();
        int steps = Math.max(6, (int) (distance * 4));

        for (int i = 0; i <= steps; i++) {
            double progress = (double) i / steps;
            Vec3 point = start.add(diff.scale(progress));
            player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, point.x, point.y, point.z, 1, 0.04, 0.04, 0.04, 0.01);
            if (i % 2 == 0) {
                player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, point.x, point.y, point.z, 1, 0.02, 0.02, 0.02, 0.01);
            }
        }

        player.serverLevel().sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 20, 0.5, 0.5, 0.5, 0.1);
        player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 18, 0.4, 0.4, 0.4, 0.1);
        SpawnLodestoneVfxPayload.send(
                player.serverLevel(), SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL,
                start.x, start.y, start.z, end.x, end.y, end.z, 0x55FF88, 1.2f, 22);
        SpawnLodestoneVfxPayload.send(
                player.serverLevel(), SpawnLodestoneVfxPayload.TYPE_PILLAR_SURGE,
                target.getX(), target.getY() + 0.2, target.getZ(), 0, 0, 0, 0x55FF88, 1.4f, 24);
        SpawnVfx3dPayload.sendHealAura(player.serverLevel(), target.getX(), target.getY() + 0.05D, target.getZ(), 0x55FF88, 1.65F, 32);
        SpawnVfx3dPayload.sendCastSeal(player.serverLevel(), player.getX(), player.getEyeY() - 0.12D, player.getZ(), player.getYRot(), player.getXRot(), 0x55FF88, 1.0F, 20);

        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.2f);
        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.8f);

        Component targetName = target.getDisplayName();
        float currentHp = target.getHealth();
        float maxHp = target.getMaxHealth();
        int pctInt = Math.min(100, Math.round((currentHp / maxHp) * 100.0f));
        String healStr = String.format(Locale.ROOT, "%.1f", healAmount);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.fast_healing.success", targetName, healStr, (int) currentHp, (int) maxHp, pctInt),
                true
        );

        if (target instanceof ServerPlayer targetPlayer && targetPlayer != player) {
            targetPlayer.sendSystemMessage(
                    Component.translatable("tenseicraft.spell.cast.fast_healing.ally_received", player.getName(), healStr, (int) currentHp, (int) maxHp)
            );
        }
    }

    // =========================================================================
    // 20. TÉCNICA ESPIRITUAL NRO. 20: CONECTAR REALIDADES (Coste: 500 MP)
    // =========================================================================
    private static void executeConnectRealities(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        boolean exitingGensokyo = ModDimensions.isGensokyo(player.level());
        if (!exitingGensokyo && checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        ServerLevel level = player.serverLevel();
        Vec3 pos = player.position();

        // 1. Shockwave particles (expanding sphere / ring)
        level.sendParticles(ParticleTypes.SONIC_BOOM, pos.x, pos.y + 0.8, pos.z, 2, 0.2, 0.2, 0.2, 0.0);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1.0, pos.z, 80, 2.5, 1.2, 2.5, 0.2);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.8, pos.z, 40, 2.0, 0.5, 2.0, 0.1);
        level.sendParticles(ParticleTypes.DRAGON_BREATH, pos.x, pos.y + 0.5, pos.z, 50, 3.0, 0.8, 3.0, 0.05);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_EXPLOSION_BLAST,
                pos.x, pos.y + 0.5, pos.z, 0, 0, 0, 0xA833FF, 4.5f, 34);
        SpawnVfx3dPayload.sendShockwave(level, pos.x, pos.y + 0.15D, pos.z, 0xA833FF, 6.5F, 24);
        SpawnVfx3dPayload.sendDomainDome(level, pos.x, pos.y + 0.05D, pos.z, 0x8822EE, 5.5F, 36);

        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.2f, 1.6f);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0f, 0.9f);

        // 2. Combat knockback on nearby monsters (radius 6m)
        AABB waveBox = player.getBoundingBox().inflate(6.0);
        List<LivingEntity> enemies = level.getEntitiesOfClass(LivingEntity.class, waveBox,
                e -> e != player && e.isAlive() && !(e instanceof Player));
        for (LivingEntity e : enemies) {
            Vec3 delta = e.position().subtract(pos).normalize();
            e.setDeltaMovement(delta.x * 1.5, 0.45, delta.z * 1.5);
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        }

        // 3. Frame detection: check if there is an unlit Crying Obsidian portal frame nearby!
        boolean portalLit = AbyssPortalBlock.attemptPortalIgnition(level, player.blockPosition(), 6);

        if (portalLit) {
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1.4f, 0.7f);
            player.sendSystemMessage(Component.translatable("tenseicraft.spell.cast.connect_realities.portal_title"));
            player.sendSystemMessage(Component.translatable("tenseicraft.spell.cast.connect_realities.portal_desc"));
            player.displayClientMessage(Component.translatable("tenseicraft.spell.cast.connect_realities.portal_actionbar"), true);
        } else {
            player.displayClientMessage(Component.translatable("tenseicraft.spell.cast.connect_realities.shockwave"), true);
        }

        if (SpiritualSpells.CONNECT_REALITIES != null) {
            triggerIronsSpellEffects(player, data, SpiritualSpells.CONNECT_REALITIES.get());
        }
    }

    // =========================================================================
    // 10. TÉCNICA ESPIRITUAL NRO. 25: AURA OPRESIVA (1 - 2 - 1 - 3 | Coste: 120 MP)
    // =========================================================================
    private static void executeOppressiveAura(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        int durationTicks = 240; // 12 segundos
        data.activateOppressiveAura(player.level().getGameTime(), durationTicks);

        float auraStat = data.getAuraStat(player);
        float maxRadius = (float) Math.min(24.0, 6.0 + (auraStat * 0.10));
        int colorRgb = getPlayerAuraColorRgb(player);
        if (colorRgb == 0xFFD700) {
            colorRgb = 0xAA22FF; // Púrpura espiritual profundo por defecto para Aura Opresiva
        }

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new SyncOppressiveAuraPayload(player.getId(), (long) durationTicks, maxRadius, auraStat, colorRgb)
        );

        ModNetworking.syncToPlayer(player);

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.9f, 1.8f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 0.6f);

        // Ondas de presión en el suelo
        level.sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getY() + 0.2, player.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 0.5, player.getZ(), 60, 1.5, 0.3, 1.5, 0.15);
        SpawnLodestoneVfxPayload.send(
                level, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                player.getX(), player.getY() + 0.25, player.getZ(), 0, 0, 0, colorRgb, Math.min(4.0f, maxRadius * 0.25f), 32);
        SpawnVfx3dPayload.sendShockwave(level, player.getX(), player.getY() + 0.15D, player.getZ(), colorRgb, Math.min(7.5F, maxRadius * 0.45F), 24);
        SpawnVfx3dPayload.sendPillar(level, player.getX(), player.getY() + 0.05D, player.getZ(), colorRgb, 2.0F, 32);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.oppressive_aura", String.format(Locale.ROOT, "%.1f", maxRadius)),
                true
        );
    }

    // =========================================================================
    // 12. TÉCNICA ESPIRITUAL NRO. 15: INVOCAR CLON DE SOMBRA (2 - 3 - 2 - 1 | Coste: 120 MP)
    // =========================================================================
    private static void executeSummonShadowClone(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        ServerLevel level = player.serverLevel();
        // Limitar a un máximo de 3 clones activos por jugador
        List<ShadowCloneEntity> existing = level.getEntitiesOfClass(
                ShadowCloneEntity.class,
                player.getBoundingBox().inflate(96.0D),
                c -> c.isAlive() && !c.isHostileToPlayers() && player.getUUID().equals(c.getOwnerUuid())
        );
        while (existing.size() >= 3) {
            existing.remove(0).dissolveIntoShadow();
        }

        // Rango del clon: 1 rango inferior al del invocador (mínimo F)
        int playerRankIdx = data.getRank().getIndex();
        ThreatLevel[] threats = ThreatLevel.values();
        int cloneRankIdx = Math.max(0, Math.min(ThreatLevel.A.ordinal(), playerRankIdx - 1));
        ThreatLevel cloneRank = threats[cloneRankIdx];

        ShadowCloneEntity clone =
                ModEntities.SHADOW_CLONE.get().create(level);
        if (clone != null) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
            double sx = player.getX() + Math.cos(angle) * 2.2;
            double sz = player.getZ() + Math.sin(angle) * 2.2;
            clone.moveTo(sx, player.getY(), sz, player.getYRot(), 0.0F);
            clone.configureForSummoner(player, cloneRank, false, 900);
            level.addFreshEntity(clone);

            level.sendParticles(ParticleTypes.SQUID_INK, sx, player.getY() + 1.0, sz, 28, 0.4, 0.6, 0.4, 0.08);
            level.sendParticles(ParticleTypes.WITCH, sx, player.getY() + 1.0, sz, 18, 0.4, 0.5, 0.4, 0.05);
            SpawnVfx3dPayload.sendMagicCircle(level, sx, player.getY() + 0.08D, sz, player.getYRot(), 0.0F, 0x7722DD, 2.2F, 30);
            SpawnVfx3dPayload.sendPillar(level, sx, player.getY() + 0.05D, sz, 0x551199, 1.15F, 22);
            level.playSound(null, sx, player.getY(), sz, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 0.75F);
        }

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.summon_shadow_clone", cloneRank.getShortBadge()),
                true
        );
    }

    // =========================================================================
    // 11. TÉCNICA ESPIRITUAL NRO. 890: HA-KU-REI (3 - 1 - 3 - 1 | Coste: 90 MP)
    // =========================================================================
    private static void executeHakurei(ServerPlayer player, PlayerRpgData data, SpiritualTechnique tech) {
        if (!consumeManaOrFree(player, data, tech)) return;
        if (checkSoulControlFailure(player, data, tech)) return;
        applyTechniqueCooldown(player, data, tech);
        broadcastIncantation(player, tech.getChant(), tech.getDisplayNameComponent(), tech.getColor());

        triggerIronsSpellEffects(player, data, SpiritualSpells.HAKUREI.get());
        SpawnVfx3dPayload.sendCastSeal(player.serverLevel(), player.getX(), player.getEyeY() - 0.12D, player.getZ(), player.getYRot(), player.getXRot(), 0xFF3355, 1.3F, 24);
        SpawnVfx3dPayload.sendShockwave(player.serverLevel(), player.getX(), player.getY() + 0.15D, player.getZ(), 0xFF5577, 4.5F, 20);

        player.displayClientMessage(
                Component.translatable("tenseicraft.spell.cast.hakurei"),
                true
        );
    }
}
