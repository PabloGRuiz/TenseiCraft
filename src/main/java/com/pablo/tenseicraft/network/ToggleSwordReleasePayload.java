package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.entities.SwordSpiritEntity;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.PrimordialFuryEvents;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Paquete sin datos: su sola llegada es la señal. */
public record ToggleSwordReleasePayload() implements CustomPacketPayload {

    public static final Type<ToggleSwordReleasePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "toggle_sword_release"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleSwordReleasePayload> STREAM_CODEC =
            StreamCodec.unit(new ToggleSwordReleasePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ToggleSwordReleasePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.isSpectator() || player.isDeadOrDying()) {
                return;
            }

            ItemStack stack = findHeldSpiritualSword(player);
            if (stack == null || stack.isEmpty()) {
                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.must_hold"), true);
                return;
            }

            if (!SpiritualSwordItem.isSoulBound(stack)) {
                if (SpiritualSwordItem.isReadyToName(stack)) {
                    PacketDistributor.sendToPlayer(
                            player,
                            new OpenSwordNamingScreenPayload()
                    );
                    return;
                }
                player.displayClientMessage(
                        Component.translatable(
                                "tenseicraft.sword_release.not_soul_bound",
                                SpiritualSwordItem.getStoredXp(stack),
                                SpiritualSwordItem.XP_REQUIRED_TO_NAME
                        ),
                        true
                );
                return;
            }

            String ownerUuid = SpiritualSwordItem.getOwnerUUID(stack);
            if (!ownerUuid.isEmpty() && !ownerUuid.equals(player.getUUID().toString())) {
                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.wrong_owner", SpiritualSwordItem.getOwnerName(stack)), true);
                return;
            }

            PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);

            // 0. Camino de Furia Primordial (Destino Celestial: la espada no se libera; [Z] desata el Manto Celestial)
            if (rpgData != null && rpgData.hasPrimordialDestiny()) {
                if (rpgData.isPrimordialFuryTrained()) {
                    PrimordialFuryEvents.tryActivateFury(player);
                    return;
                }

                if (rpgData.isSwordRejectionTriggered()) {
                    if (!rpgData.isAliceSentToRedfox()) {
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.rejected_talk_alice"), true);
                    } else {
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.rejected_seek_redfox"), true);
                    }
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 0.8f);
                    return;
                }

                // Si llegó a 100 de afinidad y Alice le dio luz verde para la prueba -> ¡RECHAZO DE LA ESPADA!
                int affinity = SpiritualSwordItem.getAffinity(stack);
                if (affinity < 100) {
                    player.displayClientMessage(Component.translatable("tenseicraft.sword_release.affinity_too_low", affinity), true);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
                    return;
                }

                if (!SpiritualSwordItem.isTrialReady(stack)) {
                    player.displayClientMessage(Component.translatable("tenseicraft.sword_release.talk_alice_first"), true);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.8f, 1.2f);
                    return;
                }

                // ¡Evento de Rechazo del Destino Primordial!
                rpgData.setSwordRejectionTriggered(true);
                ModNetworking.syncToPlayer(player);

                ServerLevel sl = player.serverLevel();
                sl.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.5, 0.7, 0.5, 0.08);
                sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.6, 0.5, 0.6, 0.06);
                sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.5, 0.6, 0.5, 0.15);
                sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
                sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5f, 1.4f);

                player.sendSystemMessage(Component.empty());
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.rejection.line1"));
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.rejection.line2"));
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.rejection.line3"));
                player.sendSystemMessage(Component.empty());
                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.rejection.actionbar"), true);
                return;
            }

            // 1. Si la Primera Liberación YA está desbloqueada: Alternar estado activo / inactivo
            if (SpiritualSwordItem.isFirstReleaseUnlocked(stack)) {
                PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                boolean current = SpiritualSwordItem.isFirstRelease(stack);
                boolean next = !current;

                int aff = SpiritualSwordItem.getAffinity(stack);
                float progress = Math.min(1.0f, Math.max(0.0f, (aff - 100) / 100.0f));
                // Coste bestial de activación: 80 MP a afinidad 100, reduciéndose a 25 MP a afinidad 200
                float activationCost = 80.0f - (progress * 55.0f);

                if (next && data != null) {
                    float curMana = data.getCurrentMana(player);
                    if (curMana < activationCost) {
                        player.displayClientMessage(
                                Component.translatable("tenseicraft.sword_release.no_mana", (int) Math.ceil(activationCost), (int) curMana),
                                true
                        );
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.4f);
                        return;
                    }

                    data.consumeMana(player, activationCost);
                }

                SpiritualSwordItem.setFirstRelease(stack, next);
                SpiritualSwordItem.syncAwakenedSpell(stack);
                PacketDistributor.sendToPlayer(
                        player,
                        new io.redspace.ironsspellbooks.network.EquipmentChangedPacket()
                );

                if (data != null) {
                    data.setFirstReleaseUnlocked(true);
                    if (next) {
                        data.setLastReleasedManaCap(data.getCurrentMana(player));
                    } else {
                        data.setLastReleasedManaCap(-1.0f);
                    }
                }

                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);

                ServerLevel sl = player.serverLevel();
                if (next) {
                    if (SpiritualSwordItem.isSenbonzakura(stack)) {
                        SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY() + 0.05D, player.getZ(), 0xFF88CC, 2.2F, 34);
                        SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.15D, player.getZ(), 0xFF88CC, 5.5F, 20);
                        sl.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.0, player.getZ(), 80, 0.6, 0.8, 0.6, 0.15);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CHERRY_WOOD_BREAK, SoundSource.PLAYERS, 1.3f, 1.0f);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.4f, 1.2f);
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.senbonzakura.activated"), true);
                    } else {
                        SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.getBladeElement(stack);
                        int elemRgb = com.pablo.tenseicraft.init.ModParticles.getElementColorRgb(elem);
                        SpawnVfx3dPayload.sendPillar(sl, player.getX(), player.getY() + 0.05D, player.getZ(), elemRgb, 2.2F, 34);
                        SpawnVfx3dPayload.sendShockwave(sl, player.getX(), player.getY() + 0.15D, player.getZ(), elemRgb, 5.5F, 20);
                        SpiritualSwordItem.spawnHeldElementalAura(sl, player, elem);
                        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 35, 0.4, 0.5, 0.4, 0.15);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.0f, 1.2f);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.4f);
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.activated"), true);
                    }
                    ModAdvancements.award(player, ModAdvancements.FIRST_RELEASE);
                } else {
                    if (SpiritualSwordItem.isSenbonzakura(stack)) {
                        sl.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.4, 0.3, 0.05);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.senbonzakura.deactivated"), true);
                    } else {
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
                        player.displayClientMessage(Component.translatable("tenseicraft.sword_release.deactivated"), true);
                    }
                }
                return;
            }

            // 2. Si aún NO está desbloqueada: Comprobar requisitos para el Duelo contra el Espíritu
            int affinity = SpiritualSwordItem.getAffinity(stack);
            if (affinity < 100) {
                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.affinity_too_low", affinity), true);
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
                return;
            }

            if (!SpiritualSwordItem.isTrialReady(stack)) {
                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.talk_alice_first"), true);
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.8f, 1.2f);
                return;
            }

            // 3. Confirmación de combate de 10 segundos
            long gameTime = player.level().getGameTime();
            long confirmUntil = player.getPersistentData().getLong("SwordSpiritTrialConfirmUntil");

            if (gameTime > confirmUntil) {
                // Primer toque: solicitar confirmación
                player.getPersistentData().putLong("SwordSpiritTrialConfirmUntil", gameTime + 200L); // 10s

                player.sendSystemMessage(Component.empty());
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.trial.confirm_title"));
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.trial.confirm_prep"));
                player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.trial.confirm_prompt"));
                player.sendSystemMessage(Component.empty());

                player.displayClientMessage(Component.translatable("tenseicraft.sword_release.trial.confirm_actionbar"), true);
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.7f, 1.4f);
            } else {
                // Segundo toque dentro de 10 segundos: ¡Invocar al Espíritu de la Espada!
                player.getPersistentData().remove("SwordSpiritTrialConfirmUntil");

                ServerLevel sl = player.serverLevel();
                Vec3 look = player.getLookAngle().normalize();
                Vec3 spawnPos = player.position().add(look.scale(3.5));

                SwordSpiritEntity boss = ModEntities.SWORD_SPIRIT.get().create(sl);
                if (boss != null) {
                    boss.moveTo(spawnPos.x, player.getY(), spawnPos.z, player.getYRot() + 180.0F, 0.0F);
                    boss.setupFromSummoner(player, stack);
                    sl.addFreshEntity(boss);

                    sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spawnPos.x, player.getY() + 1.0, spawnPos.z, 1, 0, 0, 0, 0);
                    sl.sendParticles(ParticleTypes.PORTAL, spawnPos.x, player.getY() + 1.0, spawnPos.z, 60, 0.5, 0.8, 0.5, 0.2);
                    sl.playSound(null, spawnPos.x, player.getY(), spawnPos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 0.7f, 1.2f);
                    sl.playSound(null, spawnPos.x, player.getY(), spawnPos.z, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0f, 0.9f);

                    player.sendSystemMessage(Component.empty());
                    player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.trial.spawned_title"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.sword_release.trial.spawned_desc"));
                    player.sendSystemMessage(Component.empty());
                }
            }
        });
    }

    private static ItemStack findHeldSpiritualSword(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getOffhandItem();
        }
        return null;
    }
}

