package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Comando de emergencia (/overworld y /unstuck) disponible para cualquier jugador sin requerir OP.
 * Permite regresar al Overworld (cama/respawn, Ciudad Vega o spawn mundial) si quedaste atrapado
 * en el Espacio Astral, Entre Mundos u otra dimensión tras un crasheo o desconexión.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class EmergencyReturnCommand {

    private static final long COOLDOWN_MS = 30_000L;
    private static final Map<UUID, Long> LAST_USED = new ConcurrentHashMap<>();

    private EmergencyReturnCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("overworld")
                .requires(src -> src.getEntity() instanceof ServerPlayer)
                .executes(ctx -> returnToOverworld(ctx.getSource())));
        dispatcher.register(Commands.literal("unstuck")
                .requires(src -> src.getEntity() instanceof ServerPlayer)
                .executes(ctx -> returnToOverworld(ctx.getSource())));
    }

    private static int returnToOverworld(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return 0;
        }
        if (player.level().dimension() == Level.OVERWORLD) {
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.overworld.already")
                    .withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }

        long now = System.currentTimeMillis();
        long last = LAST_USED.getOrDefault(player.getUUID(), 0L);
        if (now - last < COOLDOWN_MS) {
            long secs = Math.max(1L, (COOLDOWN_MS - (now - last)) / 1000L);
            source.sendFailure(Component.translatable("tenseicraft.cmd.overworld.cooldown", secs));
            return 0;
        }

        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return 0;
        }

        BlockPos dest = null;
        if (player.getRespawnDimension() == Level.OVERWORLD && player.getRespawnPosition() != null) {
            dest = player.getRespawnPosition();
        }
        if (dest == null) {
            dest = CapitalCityManager.resolveVegaCenter(overworld);
        }
        if (dest == null) {
            dest = overworld.getSharedSpawnPos();
        }

        // Asegurar chunk cargado y altura segura sobre superficie
        overworld.getChunk(dest.getX() >> 4, dest.getZ() >> 4);
        int safeY = Math.max(overworld.getMinBuildHeight() + 4,
                overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dest.getX(), dest.getZ()));
        if (player.getRespawnDimension() == Level.OVERWORLD && player.getRespawnPosition() != null) {
            safeY = dest.getY();
        }

        LAST_USED.put(player.getUUID(), now);
        player.setNoGravity(false);
        player.fallDistance = 0.0F;
        player.teleportTo(overworld, dest.getX() + 0.5D, safeY + 0.5D, dest.getZ() + 0.5D, player.getYRot(), 0.0F);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.overworld.success")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
