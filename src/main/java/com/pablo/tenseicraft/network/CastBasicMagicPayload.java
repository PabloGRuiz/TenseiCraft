package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.MagicSpellProjectileEntity;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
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
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * C2S: Lanza un proyectil mágico básico al agacharse con ambas manos vacías y hacer clic derecho.
 * Requisitos: 15+ de Espíritu y 50 puntos de Maná.
 * Daño: 5 + poder mágico del jugador (escalado por Espíritu y Spell Power).
 * También completa la prueba de iniciación de los Magos de la Corte si se ejecuta a <= 15 bloques del Hechicero Anciano.
 */
public record CastBasicMagicPayload() implements CustomPacketPayload {

    public static final float MANA_COST = 50.0F;
    public static final int REQUIRED_SPIRIT = 15;
    public static final double EXAMINER_RANGE = 15.0D;

    public static final Type<CastBasicMagicPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "cast_basic_magic"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CastBasicMagicPayload> STREAM_CODEC =
            StreamCodec.unit(new CastBasicMagicPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CastBasicMagicPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!player.isCrouching()) return;
            if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return;

            ServerLevel level = player.serverLevel();
            long now = level.getGameTime();
            long cooldownUntil = player.getPersistentData().getLong("RpgBasicMagicCooldown");
            if (now < cooldownUntil) return;

            PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpgData == null) return;

            if (com.pablo.tenseicraft.magic.PowerLock.isLocked(player)) {
                com.pablo.tenseicraft.magic.PowerLock.deny(player);
                return;
            }
            int spirit = rpgData.getTotalStatPoints(player, StatType.SPIRIT);
            if (spirit < REQUIRED_SPIRIT) {
                player.displayClientMessage(Component.translatable("tenseicraft.magic.basic_bolt.need_spirit", REQUIRED_SPIRIT, spirit), true);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 1.1F);
                return;
            }

            // Consumir 50 de maná (x2 si el Grimorio Personal está activo)
            float actualManaCost = rpgData.isGrimoireSummoned() ? (MANA_COST * 2.0F) : MANA_COST;
            if (!player.isCreative()) {
                boolean consumed = IronsSpellsCompat.isLoaded()
                        ? IronsSpellsCompat.consumeIronsMana(player, actualManaCost)
                        : rpgData.consumeMana(player, MANA_COST);
                if (!consumed) {
                    player.displayClientMessage(Component.translatable("tenseicraft.magic.basic_bolt.need_mana", (int) actualManaCost), true);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 0.95F);
                    return;
                }
            }

            player.getPersistentData().putLong("RpgBasicMagicCooldown", now + 12L);

            // Daño: 5 + poder mágico (Espíritu y Daño * Spell Power de Iron's Spellbooks)
            double spellPowerAttr = 1.0D;
            if (IronsSpellsCompat.isLoaded() && player.getAttributes().hasAttribute(AttributeRegistry.SPELL_POWER)) {
                spellPowerAttr = Math.max(0.5D, player.getAttributeValue(AttributeRegistry.SPELL_POWER));
            }
            float magicPower = (float) (com.pablo.tenseicraft.data.AdaptiveDamage.offense(rpgData, player, StatType.SPIRIT) * 0.55D * spellPowerAttr);
            float totalDamage = 5.0F + magicPower;

            String elem = rpgData.getSoulBladeElement() != null ? rpgData.getSoulBladeElement() : "arcana";
            MagicSpellProjectileEntity bolt = new MagicSpellProjectileEntity(
                    level, player, MagicSpellProjectileEntity.SpellType.BASIC_ARCANE_BOLT, elem, totalDamage);
            bolt.setPos(player.getX(), player.getEyeY() - 0.15D, player.getZ());
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.9F, 0.4F);
            level.addFreshEntity(bolt);

            player.swing(InteractionHand.MAIN_HAND, true);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.85F, 1.4F);
            level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getEyeY() - 0.2D, player.getZ(),
                    14, 0.3D, 0.3D, 0.3D, 0.1D);
            SpawnLodestoneVfxPayload.send(level, SpawnLodestoneVfxPayload.TYPE_RING_BURST,
                    player.getX(), player.getEyeY() - 0.2D, player.getZ(),
                    0.0D, 0.0D, 0.0D, 0x4CC9F0, 0.6F, 10);

            // Prueba de iniciación de los Magos de la Corte (dentro de 15 bloques del Hechicero Anciano)
            com.pablo.tenseicraft.court.CourtProgress.tryPassInitiation(player);
        });
    }
}
