package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.superform.SuperForm;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /&lt;root&gt; test aureon ... — atajos del Capítulo 3: Forma Super, ejército de Aureon e historia. */
final class AureonTestCommands {

    private AureonTestCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("aureon")
                .then(Commands.literal("super").executes(ctx -> superForm(ctx.getSource().getPlayerOrException())));
    }

    /** Desbloquea la forma y llena su energía. */
    private static int superForm(ServerPlayer player) {
        SuperForm.unlock(player);
        var data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        data.setSuperEnergy(SuperForm.MAX_ENERGY);
        SuperForm.syncEnergy(player, data);
        return ok(player, "Forma Super desbloqueada con la energía llena (tecla Y por defecto).");
    }

    static int ok(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("✔ " + text).withStyle(ChatFormatting.GREEN));
        return 1;
    }

    static int fail(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED));
        return 0;
    }
}
