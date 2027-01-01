package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.aureon.AureonInvasionManager;
import com.pablo.tenseicraft.aureon.AureonWarriorEntity;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.story.Chapter3Story;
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
                .then(Commands.literal("start").executes(ctx -> invasion(ctx.getSource().getPlayerOrException(), false)))
                .then(Commands.literal("diego").executes(ctx -> invasion(ctx.getSource().getPlayerOrException(), true)))
                .then(Commands.literal("scene").executes(ctx -> scene(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("story").executes(ctx -> jump(ctx.getSource().getPlayerOrException(), Chapter3Story.ALTAIR_ID)))
                .then(Commands.literal("king").executes(ctx -> jump(ctx.getSource().getPlayerOrException(), Chapter3Story.CAPITAL_ID)))
                .then(Commands.literal("god").executes(ctx -> jump(ctx.getSource().getPlayerOrException(), Chapter3Story.LIMIT_ID)))
                .then(Commands.literal("trial").executes(ctx -> trial(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("rank_s").executes(ctx -> jump(ctx.getSource().getPlayerOrException(), Chapter3Story.RANK_S_ID)))
                .then(Commands.literal("spawnking").executes(ctx -> spawnKing(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource().getPlayerOrException())))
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

    private static int invasion(ServerPlayer player, boolean onlyDiego) {
        Chapter3Story.testJumpTo(player, onlyDiego ? Chapter3Story.COMMANDER_ID : Chapter3Story.ALTAIR_ID);
        return AureonInvasionManager.testStart(player, onlyDiego)
                ? ok(player, "Invasión de Aureon iniciada aquí mismo.")
                : fail(player, "No se pudo iniciar: ya hay una invasión, no estás en el Overworld o la dificultad es Pacífico.");
    }

    /** La cinemática de la derrota, para todos los que estén cerca. */
    private static int scene(ServerPlayer player) {
        Chapter3Story.testJumpTo(player, Chapter3Story.COMMANDER_ID);
        return AureonInvasionManager.testScene(player) ? 1
                : fail(player, "No se pudo iniciar: ya hay una invasión, no estás en el Overworld o la dificultad es Pacífico.");
    }

    private static int jump(ServerPlayer player, String questId) {
        Chapter3Story.testJumpTo(player, questId);
        return ok(player, "Historia en: " + questId);
    }

    /** Pasa directo a la prueba, olvidando la Forma Super para ver el despertar. */
    private static int trial(ServerPlayer player) {
        Chapter3Story.testJumpTo(player, Chapter3Story.TRIAL_ID);
        SuperForm.deactivate(player, false);
        player.getData(ModAttachments.PLAYER_RPG_DATA).setSuperFormUnlocked(false);
        return Chapter3Story.onPray(player) ? ok(player, "Prueba iniciada.") : fail(player, "No se pudo iniciar la prueba aquí.");
    }

    private static int spawnKing(ServerPlayer player) {
        var king = ModEntities.KING_NOVA.get().create(player.serverLevel());
        if (king == null) return fail(player, "No se pudo crear al rey.");
        king.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        player.serverLevel().addFreshEntity(king);
        return ok(player, "Rey creado (uno suelto, fuera del trono).");
    }

    private static int reset(ServerPlayer player) {
        AureonInvasionManager.testReset(player);
        SuperForm.deactivate(player, false);
        player.getData(ModAttachments.PLAYER_RPG_DATA).setSuperFormUnlocked(false);
        Chapter3Story.testJumpTo(player, Chapter3Story.ALTAIR_ID);
        return ok(player, "Capítulo 3 reiniciado: sin invasión, sin Forma Super y en la primera misión.");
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
