package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.ModNetworking;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Comando de depuración de la Afinidad del Grimorio, gemelo de {@code /tc sword affinity}:
 * <ul>
 *     <li>{@code /tc grimoire affinity}: muestra la afinidad actual, el tope total y el del rango.</li>
 *     <li>{@code /tc grimoire affinity <valor>}: la fija.</li>
 *     <li>{@code /tc grimoire affinity add <valor>}: la suma (acepta negativos para restar).</li>
 * </ul>
 * Sirve para cualquier grimorio personal (Corte, Tomper, Rana, Antimagia): procesa los hitos y rehace el libro
 * invocado para que los hechizos y el tooltip queden al día. Brigadier fusiona este nodo con el resto de /tc.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class GrimoireCommand {

    private GrimoireCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), "tenseicraft");
        register(event.getDispatcher(), "tc");
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, String root) {
        dispatcher.register(Commands.literal(root)
                .then(Commands.literal("grimoire")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("affinity")
                                .executes(ctx -> showInfo(ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("value", IntegerArgumentType.integer(0, PlayerRpgData.ANTIMAGIC_AFFINITY_MAX))
                                        .executes(ctx -> apply(ctx.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(ctx, "value"), false)))
                                .then(Commands.literal("add")
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(
                                                        -PlayerRpgData.ANTIMAGIC_AFFINITY_MAX, PlayerRpgData.ANTIMAGIC_AFFINITY_MAX))
                                                .executes(ctx -> apply(ctx.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(ctx, "amount"), true)))))));
    }

    private static PlayerRpgData personalData(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || !data.hasPersonalGrimoire()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.grimoire.affinity.none"));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
            return null;
        }
        return data;
    }

    private static int showInfo(ServerPlayer player) {
        PlayerRpgData data = personalData(player);
        if (data == null) return 0;
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.grimoire.affinity.info",
                data.getGrimoireAffinity(), data.getGrimoireAffinityMax(), GrimoireAffinity.maxForRank(data)));
        return 1;
    }

    private static int apply(ServerPlayer player, int amount, boolean isAdd) {
        PlayerRpgData data = personalData(player);
        if (data == null) return 0;

        data.setGrimoireAffinity(isAdd ? data.getGrimoireAffinity() + amount : amount);
        boolean milestones = GrimoireAffinity.processMilestones(player, data);
        // Rehace el libro invocado aunque no haya hito nuevo (al bajar la afinidad, o para refrescar el tooltip)
        if (data.isGrimoireSummoned()) {
            Utils.setPlayerSpellbookStack(player, GrimoireElementHelper.buildGrimoireStack(player, data));
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        ModNetworking.syncToPlayer(player);

        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.grimoire.affinity.set",
                data.getGrimoireAffinity(), data.getGrimoireAffinityMax(), GrimoireAffinity.maxForRank(data)));
        if (!milestones) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        }
        return 1;
    }
}
