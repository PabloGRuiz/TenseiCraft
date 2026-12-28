package com.pablo.tenseicraft.events;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.story.MainStoryEvents;
import com.pablo.tenseicraft.world.dimension.AbyssPortalBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Gracia Divina del Portal del Abismo:
 * Tras conversar con su Dios en el ascenso a Rango A (Acto 3), el jugador puede construir
 * un marco de Obsidiana Llorosa y rezarle a su Dios (agachado + clic derecho en el marco)
 * para que abra el Portal del Abismo sin necesidad de pertenecer a una facción.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AbyssPrayerPortalEvents {

    private AbyssPrayerPortalEvents() {}

    @SubscribeEvent
    public static void onRightClickCryingObsidian(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isShiftKeyDown()) return;

        ServerLevel level = player.serverLevel();
        BlockPos pos = event.getPos();
        if (!level.getBlockState(pos).is(Blocks.CRYING_OBSIDIAN)) return;

        if (!MainStoryEvents.canPrayOpenAbyssPortal(player)) return;

        if (AbyssPortalBlock.attemptPortalIgnition(level, pos, 3)) {
            level.playSound(null, pos, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.85F, 1.1F);
            level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7F, 1.25F);
            level.sendParticles(ParticleTypes.END_ROD,
                    pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                    30, 0.8, 1.0, 0.8, 0.06);
            level.sendParticles(ParticleTypes.PORTAL,
                    pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                    35, 0.8, 1.0, 0.8, 0.12);
            player.sendSystemMessage(Component.translatable("tenseicraft.abyss_prayer.opened")
                    .withStyle(ChatFormatting.GOLD));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
