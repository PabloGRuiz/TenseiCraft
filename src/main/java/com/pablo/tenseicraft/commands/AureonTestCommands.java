package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.aureon.AureonWarriorEntity;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.ModEntities;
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
                .then(Commands.literal("soldier").executes(ctx -> spawn(ctx.getSource().getPlayerOrException(), AureonWarriorEntity.SOLDIER)))
                .then(Commands.literal("cleric").executes(ctx -> spawn(ctx.getSource().getPlayerOrException(), AureonWarriorEntity.CLERIC)))
                .then(Commands.literal("captain").executes(ctx -> spawn(ctx.getSource().getPlayerOrException(), AureonWarriorEntity.CAPTAIN)))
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

    /** Una tropa suelta frente al jugador, para probar su IA y el Halo sin la invasión. */
    private static int spawn(ServerPlayer player, int variant) {
        AureonWarriorEntity warrior = ModEntities.AUREON_WARRIOR.get().create(player.serverLevel());
        if (warrior == null) return fail(player, "No se pudo crear la tropa.");
        var look = player.getLookAngle();
        warrior.moveTo(player.getX() + look.x * 6.0D, player.getY(), player.getZ() + look.z * 6.0D, player.getYRot() + 180.0F, 0.0F);
        warrior.setVariant(variant);
        player.serverLevel().addFreshEntity(warrior);
        warrior.configure();
        return ok(player, "Tropa de Aureon creada.");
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
