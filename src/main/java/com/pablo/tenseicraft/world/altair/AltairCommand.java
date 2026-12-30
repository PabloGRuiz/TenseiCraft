package com.pablo.tenseicraft.world.altair;

import com.mojang.brigadier.CommandDispatcher;
import com.pablo.tenseicraft.TenseiCraftMod;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Set;

/**
 * Comandos de prueba: {@code /tenseicraft altair tp} y {@code /tenseicraft polaris tp} (OP nivel 2).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AltairCommand {

    private AltairCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("tenseicraft")
                        .then(Commands.literal("altair")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.literal("tp")
                                        .executes(ctx -> teleportToAltair(ctx.getSource()))))
                        .then(Commands.literal("polaris")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.literal("tp")
                                        .executes(ctx -> teleportToPolaris(ctx.getSource()))))
        );
    }

    private static int teleportToAltair(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("tenseicraft.command.altair.player_only"));
            return 0;
        }

        ServerLevel overworld = source.getServer().overworld();
        BlockPos plaza = AltairCity.getPlazaPos(overworld);
        if (plaza == null) {
            source.sendFailure(Component.translatable("tenseicraft.command.altair.not_available")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }

        // Cargar el chunk destino para garantizar terreno seguro antes del teletransporte
        overworld.getChunk(plaza.getX() >> 4, plaza.getZ() >> 4);
        player.teleportTo(overworld, plaza.getX() + 0.5D, plaza.getY() + 1.0D, plaza.getZ() + 0.5D, Set.of(), 0.0F, 0.0F);
        player.resetFallDistance();

        CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), AltairCity.ZONE_ID);
        String variant = zone != null ? zone.variant().biomeName() : "city_plains";
        source.sendSuccess(() -> Component.translatable("tenseicraft.command.altair.tp_success",
                plaza.getX(), plaza.getY(), plaza.getZ(), variant).withStyle(ChatFormatting.GOLD), true);
        return 1;
    }

    private static int teleportToPolaris(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.translatable("tenseicraft.command.altair.player_only"));
            return 0;
        }
        ServerLevel overworld = source.getServer().overworld();
        BlockPos plaza = PolarisCity.getPlazaPos(overworld);
        if (plaza == null) {
            source.sendFailure(Component.translatable("tenseicraft.command.polaris.not_available")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }
        overworld.getChunk(plaza.getX() >> 4, plaza.getZ() >> 4);
        player.teleportTo(overworld, plaza.getX() + 0.5D, plaza.getY() + 1.0D, plaza.getZ() + 0.5D, Set.of(), 0.0F, 0.0F);
        player.resetFallDistance();
        CityZones.CityZone zone = CityZones.getZone(overworld.getSeed(), PolarisCity.ZONE_ID);
        String variant = zone != null ? zone.variant().biomeName() : "city_plains";
        source.sendSuccess(() -> Component.translatable("tenseicraft.command.polaris.tp_success",
                plaza.getX(), plaza.getY(), plaza.getZ(), variant).withStyle(ChatFormatting.GOLD), true);
        return 1;
    }
}
