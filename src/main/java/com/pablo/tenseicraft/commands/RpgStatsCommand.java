package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.AuraStatHelper;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.MasteryPerk;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.data.SoulDensity;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.events.AliceVisitingSpawner;
import com.pablo.tenseicraft.events.DivineHeraldManager;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.events.ReputationEvents;
import com.pablo.tenseicraft.events.TrueHeroLeoHuntEvents;
import com.pablo.tenseicraft.items.RoyalTencItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.magic.SpiritualTechnique;
import com.pablo.tenseicraft.mobs.BanditAmbushManager;
import com.pablo.tenseicraft.mobs.IrregularMobHandler;
import com.pablo.tenseicraft.mobs.VoidInvasionManager;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenSwordNamingScreenPayload;
import com.pablo.tenseicraft.network.SyncEntitySmokePayload;
import com.pablo.tenseicraft.network.SyncRpgDataPayload;
import com.pablo.tenseicraft.network.WalletActionPayload;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import com.pablo.tenseicraft.world.city.WantedPosterManager;
import com.pablo.tenseicraft.world.dimension.AbyssTeleportHelper;
import com.pablo.tenseicraft.world.dimension.ModDimensions;
import com.pablo.tenseicraft.world.trial.WarGodTrialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class RpgStatsCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), "tenseicraft");
        register(event.getDispatcher(), "tc");

        // Registrar atajos directos en el comando /locate de Minecraft para autocompletar la Casa del Gremio
        try {
            var locateNode = event.getDispatcher().getRoot().getChild("locate");
            if (locateNode != null) {
                locateNode.addChild(Commands.literal("guild")
                        .requires(s -> s.hasPermission(2))
                        .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                        .build());
                locateNode.addChild(Commands.literal("guild_house")
                        .requires(s -> s.hasPermission(2))
                        .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                        .build());
                locateNode.addChild(Commands.literal("gremio")
                        .requires(s -> s.hasPermission(2))
                        .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                        .build());

                var structNode = locateNode.getChild("structure");
                if (structNode != null) {
                    structNode.addChild(Commands.literal("guild")
                            .requires(s -> s.hasPermission(2))
                            .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                            .build());
                    structNode.addChild(Commands.literal("guild_house")
                            .requires(s -> s.hasPermission(2))
                            .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                            .build());
                    structNode.addChild(Commands.literal("gremio")
                            .requires(s -> s.hasPermission(2))
                            .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                            .build());
                }
            }
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.warn("Failed to inject /locate shortcuts: {}", t.getMessage());
        }
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, String rootCommand) {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal(rootCommand)
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return executeInfo(player);
                });

        // ==========================================
        // 1. CORE PLAYER ACTIONS (Root shortcuts)
        // ==========================================

        // /<root> info -> View stats sheet
        cmd.then(Commands.literal("info")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return executeInfo(player);
                }));

        // /<root> balance -> Informe en vivo de números de combate (balance Magos vs Segadores)
        cmd.then(Commands.literal("balance")
                .requires(src -> src.hasPermission(2))
                .executes(context -> BalanceReport.report(context.getSource().getPlayerOrException())));

        // /<root> test ... -> Atajos de prueba en solitario (refresh, density, stat, court, dummy)
        cmd.then(TestCommands.build());
        // Atajos directos de los comandos de prueba más usados: /<root> dummy [clear] y /<root> refresh
        cmd.then(TestCommands.dummyNode());
        cmd.then(TestCommands.refreshNode());

        // /<root> furia max -> Llena la barra de Furia Primordial al 100% para pruebas
        cmd.then(Commands.literal("furia")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("max")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                            if (data == null) return 0;
                            data.setPrimordialFuryCharge(100.0f);
                            ModNetworking.syncToPlayer(player);
                            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.3f);
                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.furia.max"));
                            return 1;
                        })));

        // /<root> voidinvasion [level 1..10] -> Desencadena una Invasión del Vacío de prueba
        cmd.then(Commands.literal("voidinvasion")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeVoidInvasion(context.getSource().getPlayerOrException(), 1))
                .then(Commands.argument("level", IntegerArgumentType.integer(1, 10))
                        .executes(context -> executeVoidInvasion(
                                context.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(context, "level")))));

        // /<root> choose <stat> -> Allocate one attribute point
        cmd.then(Commands.literal("choose")
                .then(Commands.argument("stat", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"fortaleza", "destreza", "espiritu", "suerte", "dano"}, b))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            String statName = StringArgumentType.getString(context, "stat");
                            return executeChoose(player, statName);
                        })));

        // /<root> freereset -> Gasta el reinicio gratis de puntos de las partidas anteriores al stat de Daño
        cmd.then(Commands.literal("freereset")
                .executes(context -> executeFreeStatReset(context.getSource().getPlayerOrException())));

        // /<root> mastery [mana|crit|regen] -> Ver o invertir puntos de Maestría
        // /<root> mastery add <puntos> [jugadores] -> (Admin) Otorgar puntos de Maestría
        cmd.then(Commands.literal("mastery")
                .executes(context -> executeMasteryInfo(context.getSource().getPlayerOrException()))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("points", IntegerArgumentType.integer(1, MasteryPerk.maxTotalPoints()))
                                .executes(context -> executeMasteryAdd(context.getSource(),
                                        List.of(context.getSource().getPlayerOrException()),
                                        IntegerArgumentType.getInteger(context, "points")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> executeMasteryAdd(context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                IntegerArgumentType.getInteger(context, "points"))))))
                .then(Commands.argument("perk", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(MasteryPerk.values()).map(MasteryPerk::getId), b))
                        .executes(context -> executeMasterySpend(context.getSource().getPlayerOrException(),
                                StringArgumentType.getString(context, "perk")))));

        // /<root> ascend -> Perform rank ascension check & promotion
        cmd.then(Commands.literal("ascend")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return executeAscend(player);
                }));

        // /<root> level <set|xp> <amount> -> Admin RPG Level & XP control
        cmd.then(Commands.literal("level")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("dominion")
                        .then(Commands.argument("value", IntegerArgumentType.integer(PlayerRpgData.DOMINION_BASE))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int value = IntegerArgumentType.getInteger(context, "value");
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        data.setDominion(value);
                                        ModAttributesHandler.updatePlayerAttributes(player);
                                        ModNetworking.syncToPlayer(player);
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.dominion.set", data.getDominion()));
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("affinity")
                        .then(Commands.argument("value", IntegerArgumentType.integer(0, PlayerRpgData.ANTIMAGIC_AFFINITY_MAX))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int value = IntegerArgumentType.getInteger(context, "value");
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        data.setGrimoireAffinity(value);
                                        com.pablo.tenseicraft.magic.GrimoireAffinity.processMilestones(player, data);
                                        ModNetworking.syncToPlayer(player);
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.affinity.set", data.getGrimoireAffinity()));
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("set")
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, PlayerRpgData.MAX_RPG_LEVEL))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int lvl = IntegerArgumentType.getInteger(context, "level");
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        data.setDivineBlessingUnlocked(true);
                                        if (data.getPatronGod() == null) {
                                            data.setPatronGodId(GreekGod.pickRandom(player.getRandom()).getId());
                                        }
                                        data.setRpgLevel(lvl);
                                        data.setRpgXp(0);
                                        ModAttributesHandler.updatePlayerAttributes(player);
                                        ModNetworking.syncToPlayer(player);
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.level.set", lvl, data.getPendingPointsCount()));
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("xp")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int xp = IntegerArgumentType.getInteger(context, "amount");
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        if (!data.hasDivineBlessingUnlocked()) {
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.level.no_blessing"));
                                            return 0;
                                        }
                                        data.addRpgXp(player, xp);
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.level.xp_added", xp, data.getRpgLevel(), data.getRpgXp(), data.getXpForNextLevel()));
                                    }
                                    return 1;
                                }))));

        // /<root> god <accept|decline|return|abandon|status> (Jugador) + <astral|set|reroll_birth|call|affinity> (Admin)
        cmd.then(Commands.literal("god")
                .then(Commands.literal("accept")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return DivineHeraldManager.acceptCall(player) ? 1 : 0;
                        }))
                .then(Commands.literal("decline")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return DivineHeraldManager.declineCall(player) ? 1 : 0;
                        }))
                .then(Commands.literal("return")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return DivineHeraldManager.returnFromCompletedErrand(player) ? 1 : 0;
                        }))
                .then(Commands.literal("abandon")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return DivineHeraldManager.abandonErrand(player) ? 1 : 0;
                        }))
                .then(Commands.literal("status")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            player.sendSystemMessage(DivineHeraldManager.getStatusSummaryComponent(player));
                            Component offering = com.pablo.tenseicraft.divine.DivineErrandManager.offeringStatus(player);
                            if (offering != null) player.sendSystemMessage(offering);
                            return 1;
                        }))
                .then(Commands.literal("duel")
                        .then(Commands.literal("accept").executes(context ->
                                com.pablo.tenseicraft.divine.DivineRivalryManager.accept(context.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("decline").executes(context ->
                                com.pablo.tenseicraft.divine.DivineRivalryManager.decline(context.getSource().getPlayerOrException()) ? 1 : 0)))
                .then(Commands.literal("call")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return DivineHeraldManager.triggerDivineCall(player, true) ? 1 : 0;
                        }))
                .then(Commands.literal("affinity")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, PlayerRpgData.MAX_DIVINE_AFFINITY))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            int val = IntegerArgumentType.getInteger(context, "amount");
                                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                            if (data == null) return 0;
                                            int prev = data.getDivineAffinity();
                                            data.setDivineAffinity(val);
                                            int next = data.getDivineAffinity();
                                            GreekGod god = data.getPatronGod();
                                            ModAttributesHandler.updatePlayerAttributes(player);
                                            ModNetworking.syncToPlayer(player);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.god.affinity.set", next, PlayerRpgData.MAX_DIVINE_AFFINITY, data.getPendingPointsCount()));
                                            DivineHeraldManager.notifyAffinityMilestones(player, god, prev, next);
                                            return 1;
                                        })))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(-200, 200))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            int delta = IntegerArgumentType.getInteger(context, "amount");
                                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                            if (data == null) return 0;
                                            int prev = data.getDivineAffinity();
                                            int next = data.addDivineAffinity(delta);
                                            GreekGod god = data.getPatronGod();
                                            ModAttributesHandler.updatePlayerAttributes(player);
                                            ModNetworking.syncToPlayer(player);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.god.affinity.add", prev, next, PlayerRpgData.MAX_DIVINE_AFFINITY, data.getPendingPointsCount()));
                                            DivineHeraldManager.notifyAffinityMilestones(player, god, prev, next);
                                            return 1;
                                        }))))
                .then(Commands.literal("astral")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            WarGodTrialManager.startTrial(player);
                            return 1;
                        }))
                .then(Commands.literal("reroll_birth")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                            if (data != null) {
                                data.setBirthStatsRolled(false);
                                data.rollBirthStatsIfNeeded(player.getRandom());
                                ModAttributesHandler.updatePlayerAttributes(player);
                                player.setHealth(player.getMaxHealth());
                                data.setCurrentMana(player, data.getMaxMana(player));
                                ModNetworking.syncToPlayer(player);
                                ModNetworking.syncMana(player);
                                player.sendSystemMessage(Component.translatable(
                                        "tenseicraft.cmd.god.reroll_birth",
                                        data.getPermanentPoints(StatType.FORTITUDE),
                                        data.getPermanentPoints(StatType.DEXTERITY),
                                        data.getPermanentPoints(StatType.SPIRIT),
                                        data.getPermanentPoints(StatType.LUCK),
                                        data.getPermanentPoints(StatType.DAMAGE)
                                ));
                            }
                            return 1;
                        }))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("god_name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"zeus", "hades", "poseidon", "ares", "athena", "apollo", "artemis", "hermes", "hephaestus", "aphrodite", "dionysus", "demeter"}, b))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(context, "god_name");
                                    GreekGod god = GreekGod.fromId(name);
                                    if (god == null) {
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.god.unknown"));
                                        return 0;
                                    }
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        data.setPatronGodId(god.getId());
                                        data.setDivineBlessingUnlocked(true);
                                        ModAttributesHandler.updatePlayerAttributes(player);
                                        ModNetworking.syncToPlayer(player);
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.god.set", god.getBadge()));
                                    }
                                    return 1;
                                }))));

        // /<root> faction <status|set|add> -> Consultar o ajustar relaciones con facciones
        cmd.then(Commands.literal("faction")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return executeFactionStatus(player);
                })
                .then(Commands.literal("status")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return executeFactionStatus(player);
                        }))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"guild", "reapers", "court", "heralds"}, b))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, PlayerRpgData.MAX_FACTION_STANDING))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            String fId = StringArgumentType.getString(context, "faction");
                                            int val = IntegerArgumentType.getInteger(context, "amount");
                                            FactionType f = FactionType.fromId(fId);
                                            if (f == null) {
                                                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.invalid"));
                                                return 0;
                                            }
                                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                            if (data == null) return 0;
                                            data.setFactionStanding(f, val);
                                            ModAttributesHandler.updatePlayerAttributes(player);
                                            ModNetworking.syncToPlayer(player);
                                            int now = data.getFactionStanding(f);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.updated",
                                                    f.getBadge(), now, f.getMaxStanding(), f.getRelationTitleComponent(now)));
                                            return 1;
                                        }))))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"guild", "reapers", "court", "heralds"}, b))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(-500, 500))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            String fId = StringArgumentType.getString(context, "faction");
                                            int delta = IntegerArgumentType.getInteger(context, "amount");
                                            FactionType f = FactionType.fromId(fId);
                                            if (f == null) {
                                                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.invalid"));
                                                return 0;
                                            }
                                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                            if (data == null) return 0;
                                            int now = data.addFactionStanding(f, delta);
                                            ModAttributesHandler.updatePlayerAttributes(player);
                                            ModNetworking.syncToPlayer(player);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.updated",
                                                    f.getBadge(), now, f.getMaxStanding(), f.getRelationTitleComponent(now)));
                                            return 1;
                                        })))));

        // /<root> city <info|spawn_npcs|tp> -> Gestión y pruebas experimentales de la Capital Real
        cmd.then(Commands.literal("city")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("info")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            ServerLevel ow = player.getServer().overworld();
                            int baseY = CapitalCityManager.resolveCapitalBaseY(ow);
                            BlockPos gate = CapitalCityManager.getSouthGateSpawnPos(ow, baseY);
                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.city.info",
                                    baseY, gate.getX(), gate.getY(), gate.getZ()));
                            return 1;
                        }))
                .then(Commands.literal("spawn_npcs")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            int spawned = CapitalCityManager.ensureCapitalNpcs(player.getServer().overworld(), true);
                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.city.spawn_npcs", spawned));
                            return 1;
                        }))
                .then(Commands.literal("tp")
                        .then(Commands.argument("district", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        new String[]{"gate", "center", "guild", "arcane", "artisan", "shadow"}, b))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    String target = StringArgumentType.getString(context, "district");
                                    if (!CapitalCityManager.teleportToDistrict(player, target)) {
                                        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.city.tp.invalid"));
                                        return 0;
                                    }
                                    player.sendSystemMessage(Component.translatable("tenseicraft.cmd.city.tp.success", target));
                                    return 1;
                                }))));

        // /<root> help -> Interactive command manual
        cmd.then(Commands.literal("help")
                .executes(context -> executeHelp(context.getSource())));

        // ==========================================
        // 2. STATS CATEGORY: /<root> stats <info|add|set|reset>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> statsNode = Commands.literal("stats")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return executeInfo(player);
                })
                .then(Commands.literal("info")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return executeInfo(player);
                        })
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return executeInfo(target);
                                })))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("stat", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"fortaleza", "destreza", "espiritu", "suerte"}, b))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            String statName = StringArgumentType.getString(context, "stat");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            return executeAddStats(context.getSource(), Collections.singleton(player), statName, amount);
                                        })
                                        .then(Commands.argument("targets", EntityArgument.players())
                                                .executes(context -> {
                                                    Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                                    String statName = StringArgumentType.getString(context, "stat");
                                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                                    return executeAddStats(context.getSource(), players, statName, amount);
                                                })))))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("stat", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"fortaleza", "destreza", "espiritu", "suerte"}, b))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                        .executes(context -> {
                                            ServerPlayer player = context.getSource().getPlayerOrException();
                                            String statName = StringArgumentType.getString(context, "stat");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            return executeSetStat(context.getSource(), Collections.singleton(player), statName, amount);
                                        })
                                        .then(Commands.argument("targets", EntityArgument.players())
                                                .executes(context -> {
                                                    Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                                    String statName = StringArgumentType.getString(context, "stat");
                                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                                    return executeSetStat(context.getSource(), players, statName, amount);
                                                })))))
                .then(Commands.literal("reset")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return executeReset(context.getSource(), Collections.singleton(player));
                        })
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(context -> {
                                    Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                    return executeReset(context.getSource(), players);
                                })));
        cmd.then(statsNode);

        // ==========================================
        // 3. POINTS CATEGORY: /<root> points <add|set|<amount>>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> pointsNode = Commands.literal("points")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("add")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                    return executeAddPoints(context.getSource(), Collections.singleton(player), amount);
                                })
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            return executeAddPoints(context.getSource(), players, amount);
                                        }))))
                .then(Commands.literal("set")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int amount = IntegerArgumentType.getInteger(context, "amount");
                                    return executeSetPoints(context.getSource(), Collections.singleton(player), amount);
                                })
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            return executeSetPoints(context.getSource(), players, amount);
                                        }))))
                // Direct shortcut: /<root> points <amount>
                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            int amount = IntegerArgumentType.getInteger(context, "amount");
                            return executeAddPoints(context.getSource(), Collections.singleton(player), amount);
                        }));
        cmd.then(pointsNode);

        // ==========================================
        // 4. SKILLS CATEGORY: /<root> skills <unlock|...>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> skillsNode = Commands.literal("skills")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("unlock")
                        .then(Commands.argument("skill", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"physical_boost", "low_healing", "low_paralize", "low_purification", "elemental_ball", "channel_magic", "fast_healing", "all"}, b))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    String skill = StringArgumentType.getString(context, "skill");
                                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        if ("all".equalsIgnoreCase(skill)) {
                                            for (SpiritualTechnique tech : SpiritualTechnique.values()) {
                                                data.unlockSkill(tech.getId());
                                            }
                                            data.unlockSkill("magic_affinity");
                                            ModNetworking.syncToPlayer(player);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.skills.unlock_all"));
                                        } else {
                                            data.unlockSkill(skill);
                                            data.unlockSkill("magic_affinity");
                                            ModNetworking.syncToPlayer(player);
                                            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.skills.unlock_one", skill));
                                        }
                                    }
                                    return 1;
                                })));
        cmd.then(skillsNode);

        // ==========================================
        // 5. RANK CATEGORY: /<root> rank <set|ascend|<rank>>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> rankNode = Commands.literal("rank")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("set")
                        .then(Commands.argument("rank", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"F", "E", "D", "C", "B", "A"}, b))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    String rankName = StringArgumentType.getString(context, "rank");
                                    return executeSetRank(context.getSource(), Collections.singleton(player), rankName);
                                })
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
                                            String rankName = StringArgumentType.getString(context, "rank");
                                            return executeSetRank(context.getSource(), players, rankName);
                                        }))))
                .then(Commands.literal("ascend")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return executeAscend(player);
                        }))
                // Direct shortcut: /<root> rank <F..A>
                .then(Commands.argument("rank", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"F", "E", "D", "C", "B", "A"}, b))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            String rankName = StringArgumentType.getString(context, "rank");
                            return executeSetRank(context.getSource(), Collections.singleton(player), rankName);
                        }));
        cmd.then(rankNode);

        // ==========================================
        // 6. REPUTATION CATEGORY: /<root> reputation <get|add|set>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> repNode = Commands.literal("reputation")
                .then(Commands.literal("get")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                            if (data != null) {
                                context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.reputation.get_self",
                                        data.getReputationTier().getDisplayName(), data.getReputationScore()), false);
                            }
                            return 1;
                        })
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.reputation.get_other",
                                                target.getName(), data.getReputationTier().getDisplayName(), data.getReputationScore()), false);
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(-100, 100))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int amt = IntegerArgumentType.getInteger(context, "amount");
                                    return executeAddReputation(context.getSource(), Collections.singleton(player), amt);
                                })
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            int amt = IntegerArgumentType.getInteger(context, "amount");
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            return executeAddReputation(context.getSource(), targets, amt);
                                        }))))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(-100, 100))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    int amt = IntegerArgumentType.getInteger(context, "amount");
                                    return executeSetReputation(context.getSource(), Collections.singleton(player), amt);
                                })
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> {
                                            int amt = IntegerArgumentType.getInteger(context, "amount");
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
                                            return executeSetReputation(context.getSource(), targets, amt);
                                        }))));
        cmd.then(repNode);

        // ==========================================
        // 6b. BOUNTY & WANTED POSTER CATEGORY: /<root> bounty <get|set|add> & /<root> wantedposter [player]
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> bountyNode = Commands.literal("bounty")
                .then(Commands.literal("get")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                            if (data != null) {
                                context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.bounty.get_self",
                                        WantedPosterItem.formatTencs(data.getBounty()),
                                        WantedPosterItem.formatTencs(data.getBounty() / RoyalTencItem.TENC_VALUE)), false);
                            }
                            return 1;
                        })
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.bounty.get_other",
                                                target.getName(),
                                                WantedPosterItem.formatTencs(data.getBounty()),
                                                WantedPosterItem.formatTencs(data.getBounty() / RoyalTencItem.TENC_VALUE)), false);
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(0L, 1_000_000_000L))
                                .executes(context -> executeSetBounty(context.getSource(),
                                        Collections.singleton(context.getSource().getPlayerOrException()),
                                        LongArgumentType.getLong(context, "amount")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> executeSetBounty(context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                LongArgumentType.getLong(context, "amount"))))))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L, 1_000_000_000L))
                                .executes(context -> executeAddBounty(context.getSource(),
                                        Collections.singleton(context.getSource().getPlayerOrException()),
                                        LongArgumentType.getLong(context, "amount")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> executeAddBounty(context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                LongArgumentType.getLong(context, "amount"))))));
        cmd.then(bountyNode);

        LiteralArgumentBuilder<CommandSourceStack> posterNode = Commands.literal("wantedposter")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeGiveWantedPoster(context.getSource().getPlayerOrException(),
                        context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> executeGiveWantedPoster(context.getSource().getPlayerOrException(),
                                EntityArgument.getPlayer(context, "target"))));
        cmd.then(posterNode);

        // ==========================================
        // 6c. VIRTUAL TENCS WALLET: /<root> tencs <get|set|add>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> tencsNode = Commands.literal("tencs")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                    if (data != null) {
                        context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.tencs.get_self",
                                WalletActionPayload.formatSignedBalance(data.getTencsBalance())), false);
                    }
                    return 1;
                })
                .then(Commands.literal("get")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
                            if (data != null) {
                                context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.tencs.get_self",
                                        WalletActionPayload.formatSignedBalance(data.getTencsBalance())), false);
                            }
                            return 1;
                        })
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
                                    if (data != null) {
                                        context.getSource().sendSuccess(() -> Component.translatable("tenseicraft.cmd.tencs.get_other",
                                                target.getName(),
                                                WalletActionPayload.formatSignedBalance(data.getTencsBalance())), false);
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(-1_000_000_000L, 1_000_000_000L))
                                .executes(context -> executeSetTencs(context.getSource(),
                                        Collections.singleton(context.getSource().getPlayerOrException()),
                                        LongArgumentType.getLong(context, "amount")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> executeSetTencs(context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                LongArgumentType.getLong(context, "amount"))))))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(-1_000_000_000L, 1_000_000_000L))
                                .executes(context -> executeAddTencs(context.getSource(),
                                        Collections.singleton(context.getSource().getPlayerOrException()),
                                        LongArgumentType.getLong(context, "amount")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(context -> executeAddTencs(context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                LongArgumentType.getLong(context, "amount"))))));
        cmd.then(tencsNode);

        // ==========================================
        // 7. SWORD CATEGORY: /<root> sword ...
        // ==========================================
        cmd.then(buildSwordSubcommand("sword"));

        // ==========================================
        // 8. WORLD / DEBUG CATEGORY: /<root> world <rift|alice|ambush|trial|irregular|kit>
        // ==========================================
        LiteralArgumentBuilder<CommandSourceStack> worldNode = Commands.literal("world")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("rift")
                        .executes(context -> executeToggleRift(context.getSource().getPlayerOrException()))
                        .then(Commands.literal("enter").executes(context -> {
                            AbyssTeleportHelper.enterAbyssRift(context.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(Commands.literal("exit").executes(context -> {
                            AbyssTeleportHelper.exitAbyssRift(context.getSource().getPlayerOrException());
                            return 1;
                        })))
                .then(Commands.literal("alice")
                        .executes(context -> executeAliceSpawn(context.getSource(), context.getSource().getPlayerOrException()))
                        .then(Commands.literal("spawn").executes(context -> executeAliceSpawn(context.getSource(), context.getSource().getPlayerOrException()))))
                .then(Commands.literal("ambush")
                        .executes(context -> executeAmbush(context.getSource(), context.getSource().getPlayerOrException(), false))
                        .then(Commands.literal("revenge")
                                .executes(context -> executeAmbush(context.getSource(), context.getSource().getPlayerOrException(), true))))
                .then(Commands.literal("irregular")
                        .executes(context -> executeIrregular(context.getSource(), context.getSource().getPlayerOrException())))
                .then(Commands.literal("kit")
                        .executes(context -> {
                            RpgKitCommand.giveRegularKit(context.getSource().getPlayerOrException());
                            return 1;
                        }))
                .then(Commands.literal("trial")
                        .then(Commands.literal("war")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    WarGodTrialManager.startTrial(player);
                                    return 1;
                                })))
                .then(Commands.literal("guild")
                        .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException())));
        cmd.then(worldNode);

        // ==========================================
        // 9. DIRECT SHORTCUTS (Convenience & Backwards Compatibility)
        // ==========================================
        cmd.then(Commands.literal("kit")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    RpgKitCommand.giveRegularKit(context.getSource().getPlayerOrException());
                    return 1;
                }));

        cmd.then(Commands.literal("reset")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeReset(context.getSource(), Collections.singleton(context.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(context -> executeReset(context.getSource(), EntityArgument.getPlayers(context, "targets")))));

        cmd.then(Commands.literal("affinity")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeSetAffinity(context.getSource().getPlayerOrException(), 100, false))
                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 200))
                        .executes(context -> executeSetAffinity(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "amount"), false)))
                .then(Commands.literal("add")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 200))
                                .executes(context -> executeSetAffinity(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "amount"), true)))));

        cmd.then(Commands.literal("rift")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeToggleRift(context.getSource().getPlayerOrException())));

        cmd.then(Commands.literal("alice")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeAliceSpawn(context.getSource(), context.getSource().getPlayerOrException())));

        cmd.then(Commands.literal("ambush")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeAmbush(context.getSource(), context.getSource().getPlayerOrException(), false))
                .then(Commands.literal("revenge")
                        .executes(context -> executeAmbush(context.getSource(), context.getSource().getPlayerOrException(), true))));

        cmd.then(Commands.literal("irregular")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeIrregular(context.getSource(), context.getSource().getPlayerOrException())));

        cmd.then(Commands.literal("locate")
                .requires(source -> source.hasPermission(2))
                .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))
                .then(Commands.literal("guild")
                        .executes(context -> executeLocateGuild(context.getSource(), context.getSource().getPlayerOrException()))));

        cmd.then(Commands.literal("aura")
                .executes(context -> executeAuraCheck(context.getSource(), null))
                .then(Commands.argument("target", EntityArgument.entity())
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> executeAuraCheck(context.getSource(), EntityArgument.getEntity(context, "target")))));

        cmd.then(Commands.literal("manto")
                .executes(context -> executeToggleCelestialMantle(context.getSource(), Collections.singleton(context.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> executeToggleCelestialMantle(context.getSource(), EntityArgument.getPlayers(context, "targets")))));

        cmd.then(Commands.literal("mantocelestial")
                .executes(context -> executeToggleCelestialMantle(context.getSource(), Collections.singleton(context.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> executeToggleCelestialMantle(context.getSource(), EntityArgument.getPlayers(context, "targets")))));

        cmd.then(Commands.literal("smoke")
                .executes(context -> executeToggleCelestialMantle(context.getSource(), Collections.singleton(context.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> executeToggleCelestialMantle(context.getSource(), EntityArgument.getPlayers(context, "targets")))));

        cmd.then(Commands.literal("quests")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reset")
                        .executes(context -> executeResetQuests(context.getSource(), Collections.singleton(context.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(context -> executeResetQuests(context.getSource(), EntityArgument.getPlayers(context, "targets"))))));

        cmd.then(Commands.literal("name_sword")
                .executes(context -> executeNameSword(context.getSource().getPlayerOrException())));

        cmd.then(buildSoulSubcommand("soul"));
        cmd.then(buildSoulSubcommand("alma"));

        dispatcher.register(cmd);
    }

    private static final List<String> SWORD_STYLE_SUGGESTIONS = List.of("duelist", "frenzy", "bulwark", "phantom", "duelista", "frenesi", "baluarte", "fantasma");
    private static final List<String> SWORD_ELEMENT_SUGGESTIONS = List.of("ignis", "fulgur", "glacies", "umbra", "lux", "natura", "sanguis", "arcana");
    private static final List<String> SWORD_RELEASE_SUGGESTIONS = List.of("slash", "vortex", "step", "overdrive", "corte", "vortice", "paso", "trance");
    private static final List<String> SWORD_RESONANCE_SUGGESTIONS = List.of("spirit", "fortitude", "dexterity", "luck", "espiritu", "fortaleza", "destreza", "suerte");

    private static LiteralArgumentBuilder<CommandSourceStack> buildSwordSubcommand(String literalName) {
        return Commands.literal(literalName)
                .requires(source -> source.hasPermission(2))
                // /rpg sword -> shows held or inventory sword info
                .executes(ctx -> executeSwordInfo(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("info")
                        .executes(ctx -> executeSwordInfo(ctx.getSource().getPlayerOrException())))
                // /rpg sword affinity [amount|add <amount>]
                .then(Commands.literal("affinity")
                        .executes(ctx -> executeSetAffinity(ctx.getSource().getPlayerOrException(), 100, false))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 200))
                                .executes(ctx -> executeSetAffinity(
                                        ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "amount"),
                                        false)))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 200))
                                        .executes(ctx -> executeSetAffinity(
                                                ctx.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(ctx, "amount"),
                                                true)))))
                // /rpg sword toggle -> toggle First Release active state
                .then(Commands.literal("toggle")
                        .executes(ctx -> executeToggleHeldSword(ctx.getSource().getPlayerOrException())))
                // /rpg sword first_release <bool>
                .then(Commands.literal("first_release")
                        .then(Commands.argument("active", BoolArgumentType.bool())
                                .executes(ctx -> executeToggleFirstRelease(
                                        ctx.getSource().getPlayerOrException(),
                                        BoolArgumentType.getBool(ctx, "active")))))
                // /rpg sword release <technique>
                .then(Commands.literal("release")
                        .then(Commands.argument("release", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_RELEASE_SUGGESTIONS, builder))
                                .executes(ctx -> executeReleaseSword(
                                        ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "release")))))
                // /rpg sword element <element>
                .then(Commands.literal("element")
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_ELEMENT_SUGGESTIONS, builder))
                                .executes(ctx -> executeImbueSword(
                                        ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "element")))))
                // /rpg sword style <style>
                .then(Commands.literal("style")
                        .then(Commands.argument("style", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_STYLE_SUGGESTIONS, builder))
                                .executes(ctx -> executeStyleSword(
                                        ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "style")))))
                // /rpg sword variant [1|2]
                .then(Commands.literal("variant")
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            int cur = SpiritualSwordItem.getBladeVariant(p.getMainHandItem());
                            return executeVariantSword(p, (cur == 0 ? 2 : 1));
                        })
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, 2))
                                .executes(ctx -> executeVariantSword(
                                        ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "number")))))
                // /rpg sword resonance <resonance>
                .then(Commands.literal("resonance")
                        .then(Commands.argument("resonance", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_RESONANCE_SUGGESTIONS, builder))
                                .executes(ctx -> executeResonanceSword(
                                        ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "resonance")))))
                // /rpg sword give <style> [element] [release] [resonance]
                .then(Commands.literal("give")
                        .then(Commands.argument("style", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_STYLE_SUGGESTIONS, builder))
                                .executes(ctx -> executeGiveSword(
                                        ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "style"),
                                        "ignis", "slash", "spirit"))
                                .then(Commands.argument("element", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_ELEMENT_SUGGESTIONS, builder))
                                        .executes(ctx -> executeGiveSword(
                                                ctx.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(ctx, "style"),
                                                StringArgumentType.getString(ctx, "element"),
                                                "slash", "spirit"))
                                        .then(Commands.argument("release", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_RELEASE_SUGGESTIONS, builder))
                                                .executes(ctx -> executeGiveSword(
                                                        ctx.getSource().getPlayerOrException(),
                                                        StringArgumentType.getString(ctx, "style"),
                                                        StringArgumentType.getString(ctx, "element"),
                                                        StringArgumentType.getString(ctx, "release"),
                                                        "spirit"))
                                                .then(Commands.argument("resonance", StringArgumentType.word())
                                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SWORD_RESONANCE_SUGGESTIONS, builder))
                                                        .executes(ctx -> executeGiveSword(
                                                                ctx.getSource().getPlayerOrException(),
                                                                StringArgumentType.getString(ctx, "style"),
                                                                StringArgumentType.getString(ctx, "element"),
                                                                StringArgumentType.getString(ctx, "release"),
                                                                StringArgumentType.getString(ctx, "resonance"))))))))
                // /rpg sword all
                .then(Commands.literal("all")
                        .executes(ctx -> executeGiveAllSwords(ctx.getSource().getPlayerOrException())))
                // /rpg sword reroll -> reset and reroll random soul traits for this world
                .then(Commands.literal("reroll")
                        .executes(ctx -> executeRerollSword(ctx.getSource().getPlayerOrException())));
    }

    private static int executeSwordInfo(ServerPlayer player) {
        ItemStack sword = findHeldOrInventorySpiritualSword(player);
        if (sword.isEmpty()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.none_held_or_inv"));
            return 0;
        }
        SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.getBladeStyle(sword);
        SpiritualSwordItem.BladeElement elem = SpiritualSwordItem.getBladeElement(sword);
        SpiritualSwordItem.BladeRelease rel = SpiritualSwordItem.getBladeRelease(sword);
        SpiritualSwordItem.BladeResonance res = SpiritualSwordItem.getBladeResonance(sword);
        int affinity = SpiritualSwordItem.getAffinity(sword);
        boolean released = SpiritualSwordItem.isFirstRelease(sword);
        boolean unlocked = SpiritualSwordItem.isFirstReleaseUnlocked(sword);

        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.name", sword.getHoverName()));
        Component affMax = affinity >= 100 ? Component.translatable("tenseicraft.cmd.sword.info.affinity_max") : Component.empty();
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.affinity", affinity, affMax));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.style",
                Component.translatable(style.getTranslationKey()).withStyle(style.getColor(), ChatFormatting.BOLD)));
        int variant = SpiritualSwordItem.getBladeVariant(sword);
        Component variantComp = Component.translatable(
                variant == 1 ? "tenseicraft.spiritual_sword.variant.alternative" : "tenseicraft.spiritual_sword.variant.classic")
                .withStyle(variant == 1 ? ChatFormatting.GOLD : ChatFormatting.AQUA);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.variant", variantComp));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.element",
                Component.translatable(elem.getTranslationKey()).withStyle(elem.getColor(), ChatFormatting.BOLD)));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.resonance",
                Component.translatable(res.getTranslationKey()).withStyle(res.getColor(), ChatFormatting.BOLD)));
        Component lockStatus = Component.translatable(unlocked ? "tenseicraft.cmd.sword.info.unlocked" : "tenseicraft.cmd.sword.info.locked");
        Component activeStatus = Component.translatable(released ? "tenseicraft.cmd.sword.info.active" : "tenseicraft.cmd.sword.info.inactive");
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.release",
                Component.translatable(rel.getTranslationKey()).withStyle(rel.getColor(), ChatFormatting.BOLD),
                lockStatus, activeStatus));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.info.footer"));
        return 1;
    }

    private static int executeToggleHeldSword(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        boolean current = SpiritualSwordItem.isFirstRelease(held);
        return executeToggleFirstRelease(player, !current);
    }

    private static int executeToggleRift(ServerPlayer player) {
        if (ModDimensions.isAbyssRift(player.level())) {
            AbyssTeleportHelper.exitAbyssRift(player);
        } else {
            AbyssTeleportHelper.enterAbyssRift(player);
        }
        return 1;
    }

    private static int executeAliceSpawn(CommandSourceStack source, ServerPlayer player) {
        boolean spawned = AliceVisitingSpawner.trySpawnAliceNearPlayer(player, true);
        if (spawned) {
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.alice.spawn_success"), true);
            return 1;
        } else {
            source.sendFailure(Component.translatable("tenseicraft.cmd.alice.spawn_fail"));
            return 0;
        }
    }

    private static int executeAmbush(CommandSourceStack source, ServerPlayer player, boolean isRevenge) {
        boolean started = BanditAmbushManager.triggerAmbush(player, isRevenge, isRevenge ? 5 : 0);
        if (started) {
            source.sendSuccess(() -> Component.translatable(isRevenge ? "tenseicraft.cmd.ambush.revenge_success" : "tenseicraft.cmd.ambush.normal_success"), true);
        }
        return started ? 1 : 0;
    }

    private static int executeGiveSword(ServerPlayer player, String styleStr, String elemStr, String releaseStr, String resonanceStr) {
        SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.BladeStyle.byId(styleStr);
        if (style == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_style"));
            return 0;
        }
        SpiritualSwordItem.BladeElement element = SpiritualSwordItem.BladeElement.byId(elemStr);
        if (element == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_element"));
            return 0;
        }
        SpiritualSwordItem.BladeRelease release = SpiritualSwordItem.BladeRelease.byId(releaseStr);
        if (release == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_release"));
            return 0;
        }
        SpiritualSwordItem.BladeResonance resonance = SpiritualSwordItem.BladeResonance.byId(resonanceStr);
        if (resonance == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_resonance"));
            return 0;
        }

        ItemStack sword = SpiritualSwordItem.createCustomSword(player, style, element, release, resonance);
        if (!player.getInventory().add(sword)) {
            player.drop(sword, false);
        }

        SpiritualSwordItem.spawnElementalImpactBurst(player.serverLevel(), player, element);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.give_success",
                sword.getHoverName(),
                Component.translatable(release.getTranslationKey()).withStyle(release.getColor(), ChatFormatting.BOLD)));
        return 1;
    }

    private static int executeToggleFirstRelease(ServerPlayer player, boolean active) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        SpiritualSwordItem.setFirstRelease(held, active);
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.2f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.first_release_state",
                Component.translatable(active ? "tenseicraft.cmd.state.enabled" : "tenseicraft.cmd.state.disabled")));
        return 1;
    }

    private static int executeReleaseSword(ServerPlayer player, String releaseStr) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        SpiritualSwordItem.BladeRelease release = SpiritualSwordItem.BladeRelease.byId(releaseStr);
        if (release == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_release"));
            return 0;
        }
        SpiritualSwordItem.setBladeRelease(held, release);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.setSoulBladeRelease(release.getId());
        }
        player.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9f, 1.4f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.release_changed",
                Component.translatable(release.getTranslationKey()).withStyle(release.getColor(), ChatFormatting.BOLD)));
        return 1;
    }

    private static int executeImbueSword(ServerPlayer player, String elemStr) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        SpiritualSwordItem.BladeElement element = SpiritualSwordItem.BladeElement.byId(elemStr);
        if (element == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_element"));
            return 0;
        }
        SpiritualSwordItem.setBladeElement(held, element);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.setSoulBladeElement(element.getId());
        }
        SpiritualSwordItem.spawnElementalImpactBurst(player.serverLevel(), player, element);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.element_changed",
                Component.translatable(element.getTranslationKey()).withStyle(element.getColor(), ChatFormatting.BOLD)));
        return 1;
    }

    private static int executeStyleSword(ServerPlayer player, String styleStr) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        SpiritualSwordItem.BladeStyle style = SpiritualSwordItem.BladeStyle.byId(styleStr);
        if (style == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_style"));
            return 0;
        }
        SpiritualSwordItem.setBladeStyle(held, style);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.setSoulBladeStyle(style.getId());
        }
        player.playNotifySound(SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.7f, 1.4f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.style_changed",
                Component.translatable(style.getTranslationKey()).withStyle(style.getColor(), ChatFormatting.BOLD)));
        return 1;
    }

    private static int executeVariantSword(ServerPlayer player, int variant) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        int safe = (variant == 2) ? 1 : 0;
        SpiritualSwordItem.setBladeVariant(held, safe);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.setSoulBladeVariant(safe);
        }
        player.playNotifySound(SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.8f, 1.4f);
        Component variantComp = Component.translatable(
                safe == 1 ? "tenseicraft.spiritual_sword.variant.alternative" : "tenseicraft.spiritual_sword.variant.classic")
                .withStyle(safe == 1 ? ChatFormatting.GOLD : ChatFormatting.AQUA);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.variant_changed", variantComp));
        return 1;
    }

    private static int executeResonanceSword(ServerPlayer player, String resStr) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.must_hold"));
            return 0;
        }
        SpiritualSwordItem.BladeResonance resonance = SpiritualSwordItem.BladeResonance.byId(resStr);
        if (resonance == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.invalid_resonance"));
            return 0;
        }
        SpiritualSwordItem.setBladeResonance(held, resonance);
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.setSoulBladeResonance(resonance.getId());
        }
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.3f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.resonance_changed",
                Component.translatable(resonance.getTranslationKey()).withStyle(resonance.getColor(), ChatFormatting.BOLD)));
        return 1;
    }

    private static int executeRerollSword(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SpiritualSwordItem)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.reroll_must_hold"));
            return 0;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data != null) {
            data.resetSoulBladeTraits();
        }
        SpiritualSwordItem.imprintSoulBlade(held, player);
        player.playNotifySound(SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.3f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.rerolled"));
        return 1;
    }

    private static int executeGiveAllSwords(ServerPlayer player) {
        // Variante 1 (Clásicas)
        ItemStack s1 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.DUELIST, SpiritualSwordItem.BladeElement.IGNIS,
                SpiritualSwordItem.BladeRelease.SLASH, SpiritualSwordItem.BladeResonance.SPIRIT, 0);
        ItemStack s2 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.FRENZY, SpiritualSwordItem.BladeElement.FULGUR,
                SpiritualSwordItem.BladeRelease.STEP, SpiritualSwordItem.BladeResonance.DEXTERITY, 0);
        ItemStack s3 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.BULWARK, SpiritualSwordItem.BladeElement.GLACIES,
                SpiritualSwordItem.BladeRelease.VORTEX, SpiritualSwordItem.BladeResonance.FORTITUDE, 0);
        ItemStack s4 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.PHANTOM, SpiritualSwordItem.BladeElement.UMBRA,
                SpiritualSwordItem.BladeRelease.OVERDRIVE, SpiritualSwordItem.BladeResonance.LUCK, 0);

        // Variante 2 (Alternativas)
        ItemStack s1_v2 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.DUELIST, SpiritualSwordItem.BladeElement.IGNIS,
                SpiritualSwordItem.BladeRelease.SLASH, SpiritualSwordItem.BladeResonance.SPIRIT, 1);
        ItemStack s2_v2 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.FRENZY, SpiritualSwordItem.BladeElement.FULGUR,
                SpiritualSwordItem.BladeRelease.STEP, SpiritualSwordItem.BladeResonance.DEXTERITY, 1);
        ItemStack s3_v2 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.BULWARK, SpiritualSwordItem.BladeElement.GLACIES,
                SpiritualSwordItem.BladeRelease.VORTEX, SpiritualSwordItem.BladeResonance.FORTITUDE, 1);
        ItemStack s4_v2 = SpiritualSwordItem.createCustomSword(player,
                SpiritualSwordItem.BladeStyle.PHANTOM, SpiritualSwordItem.BladeElement.UMBRA,
                SpiritualSwordItem.BladeRelease.OVERDRIVE, SpiritualSwordItem.BladeResonance.LUCK, 1);

        for (ItemStack stack : List.of(s1, s2, s3, s4, s1_v2, s2_v2, s3_v2, s4_v2)) {
            SpiritualSwordItem.setFirstRelease(stack, true);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }

        player.playNotifySound(SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 1.3f);
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.give_all"));
        return 1;
    }

    private static ItemStack findHeldOrInventorySpiritualSword(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof SpiritualSwordItem) {
            return player.getOffhandItem();
        }
        for (ItemStack item : player.getInventory().items) {
            if (item.getItem() instanceof SpiritualSwordItem) {
                return item;
            }
        }
        return ItemStack.EMPTY;
    }

    private static int executeNameSword(ServerPlayer player) {
        ItemStack unboundSword = ItemStack.EMPTY;
        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty() && main.getItem() instanceof SpiritualSwordItem && !SpiritualSwordItem.isSoulBound(main)) {
            unboundSword = main;
        } else {
            ItemStack off = player.getOffhandItem();
            if (!off.isEmpty() && off.getItem() instanceof SpiritualSwordItem && !SpiritualSwordItem.isSoulBound(off)) {
                unboundSword = off;
            } else {
                for (ItemStack item : player.getInventory().items) {
                    if (!item.isEmpty() && item.getItem() instanceof SpiritualSwordItem && !SpiritualSwordItem.isSoulBound(item)) {
                        unboundSword = item;
                        break;
                    }
                }
            }
        }

        if (unboundSword.isEmpty()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.spiritual_sword.name_cmd.no_sword")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }

        if (!SpiritualSwordItem.isReadyToName(unboundSword)) {
            int stored = SpiritualSwordItem.getAffinity(unboundSword);
            player.sendSystemMessage(Component.translatable(
                    "tenseicraft.spiritual_sword.name_cmd.not_ready",
                    stored, com.pablo.tenseicraft.story.ReaperInitiation.AFFINITY_TO_NAME)
                    .withStyle(ChatFormatting.YELLOW));
            return 0;
        }

        PacketDistributor.sendToPlayer(
                player, new OpenSwordNamingScreenPayload());
        return 1;
    }

    private static int executeSetAffinity(ServerPlayer player, int amount, boolean isAdd) {
        ItemStack sword = findHeldOrInventorySpiritualSword(player);
        if (sword.isEmpty()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.none"));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8f, 1.0f);
            return 0;
        }

        if (!SpiritualSwordItem.isSoulBound(sword)) {
            SpiritualSwordItem.bindSoulVassal(sword, player);
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.auto_bound"));
        }

        int current = SpiritualSwordItem.getAffinity(sword);
        int maxAffinity = SpiritualSwordItem.getMaxAffinity(sword);
        int newAffinity = isAdd ? Math.min(maxAffinity, Math.max(0, current + amount)) : Math.min(maxAffinity, Math.max(0, amount));
        SpiritualSwordItem.setAffinity(sword, newAffinity);
        SpiritualSwordItem.syncAwakenedSpell(sword);
        PacketDistributor.sendToPlayer(
                player,
                new io.redspace.ironsspellbooks.network.EquipmentChangedPacket()
        );

        if (newAffinity >= 200) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.mastered_title"));
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.mastered_desc"));
            player.sendSystemMessage(Component.empty());
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
        } else if (newAffinity >= 100 && !SpiritualSwordItem.isFirstReleaseUnlocked(sword)) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.max_title"));
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.max_desc"));
            player.sendSystemMessage(Component.empty());

            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.2f);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.5f);
            player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.4, 0.6, 0.4, 0.15);
        } else {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.sword.affinity.set", newAffinity, maxAffinity));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        }

        return 1;
    }

    private static int executeChoose(ServerPlayer player, String statName) {
        StatType statType = StatType.fromString(statName);
        if (statType == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.choose.invalid_stat"));
            return 0;
        }

        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return 0;
        }

        if (data.getPendingPointsCount() < 1) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.choose.no_pending"));
            return 0;
        }

        // Allocate 1 point
        boolean success = data.allocatePoint(statType);
        if (!success) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.choose.not_enough"));
            return 0;
        }

        // Refresh player attributes dynamically
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncMana(player);

        // Feedback
        int pendingRemaining = data.getPendingPointsCount();
        Component statLabel = Component.translatable(statType.getTranslationKey());
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.choose.success", statLabel, pendingRemaining));
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.85f, 1.2f);

        return 1;
    }

    private static int executeFreeStatReset(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (!data.consumeFreeStatReset()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.stat.free_reset.none"));
            return 0;
        }
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncMana(player);
        player.sendSystemMessage(Component.translatable("tenseicraft.stat.free_reset.done", data.getPendingPointsCount()));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        return 1;
    }

    private static int executeMasteryInfo(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        player.sendSystemMessage(Component.translatable("tenseicraft.mastery.info.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.mastery.info.progress",
                data.getMasteryXp(), MasteryPerk.XP_PER_POINT, data.getMasteryPoints()));
        for (MasteryPerk perk : MasteryPerk.values()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.info.perk",
                    perk.getDisplayName(), data.getMasteryRank(perk), MasteryPerk.MAX_RANK, perk.getDescription()));
        }
        if (data.getMasteryPoints() > 0) {
            player.sendSystemMessage(data.buildMasteryChoiceLine());
        } else if (!data.isLevelCapped()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.info.how_to_earn"));
        }
        return 1;
    }

    private static int executeMasterySpend(ServerPlayer player, String perkName) {
        MasteryPerk perk = MasteryPerk.fromString(perkName);
        if (perk == null) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.invalid_perk"));
            return 0;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.getMasteryPoints() < 1) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.no_points"));
            return 0;
        }
        if (!data.spendMasteryPoint(perk)) {
            player.sendSystemMessage(Component.translatable("tenseicraft.mastery.perk_maxed", perk.getDisplayName()));
            return 0;
        }
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncMana(player);
        player.sendSystemMessage(Component.translatable("tenseicraft.mastery.spent",
                perk.getDisplayName(), data.getMasteryRank(perk), MasteryPerk.MAX_RANK, data.getMasteryPoints()));
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.85f, 1.4f);
        if (data.getMasteryPoints() > 0) {
            player.sendSystemMessage(data.buildMasteryChoiceLine());
        }
        return 1;
    }

    private static int executeMasteryAdd(CommandSourceStack source, Collection<ServerPlayer> targets, int points) {
        for (ServerPlayer target : targets) {
            PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
            int granted = data.grantMasteryPoints(points);
            ModNetworking.syncToPlayer(target);
            target.sendSystemMessage(Component.translatable("tenseicraft.mastery.admin_granted", granted, data.getMasteryPoints()));
            if (granted > 0) {
                target.sendSystemMessage(data.buildMasteryChoiceLine());
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.mastery.admin_granted_source", points, targets.size()), true);
        return targets.size();
    }

    private static int executeInfo(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return 0;
        }

        int currentLvl = data.getRpgLevel();
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.header"));
        GreekGod patronGod = data.hasDivineBlessingUnlocked() ? data.getPatronGod() : null;
        Component godComp = (patronGod != null)
                ? Component.translatable("tenseicraft.cmd.info.patron", patronGod.getBadge(), data.getDivineAffinity(), PlayerRpgData.MAX_DIVINE_AFFINITY)
                : Component.translatable("tenseicraft.cmd.info.no_blessing");
        if (data.isGuildRegistered()) {
            if (data.isCriminal()) {
                ThreatLevel threat = ThreatLevel.getThreatForPlayer(player, data);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.status.registered_criminal",
                        threat.getBadge(), currentLvl, godComp));
            } else {
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.status.registered",
                        data.getRank().getBadge(), currentLvl, data.getCurrentMilestoneCap(), data.getRpgXp(), data.getXpForNextLevel(), godComp));
            }
        } else {
            if (data.isCriminal()) {
                ThreatLevel threat = ThreatLevel.getThreatForPlayer(player, data);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.status.unregistered_criminal",
                        threat.getBadge(), currentLvl, godComp));
            } else {
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.status.unregistered",
                        currentLvl, godComp));
            }
        }

        for (StatType stat : StatType.values()) {
            int totalPoints = data.getTotalStatPoints(player, stat);
            int permPoints = data.getPermanentPoints(stat);
            int activeLifePoints = data.getLifePoints(stat);
            int curiosBonus = data.getCuriosBonus(player, stat);
            Component statName = Component.translatable(stat.getTranslationKey());

            Component bonusDesc = switch (stat) {
                case FORTITUDE -> Component.translatable("tenseicraft.cmd.info.stat.fortitude_desc",
                        String.format(Locale.ROOT, "%.2f", data.getPhysicalRelationDamageBonus(player)));
                case DEXTERITY -> Component.translatable("tenseicraft.cmd.info.stat.dexterity_desc",
                        String.format(Locale.ROOT, "%.2f", data.getPhysicalRelationDamageBonus(player)),
                        String.format(Locale.ROOT, "%.0f", data.getMagicRelationSpellPowerBonus(player) * 100.0));
                case SPIRIT -> Component.translatable("tenseicraft.cmd.info.stat.spirit_desc",
                        (int) data.getMaxMana(player),
                        String.format(Locale.ROOT, "%.2f", data.getSpiritualSwordSpiritBonus(player)),
                        String.format(Locale.ROOT, "%.0f", data.getMagicRelationSpellPowerBonus(player) * 100.0));
                case LUCK -> Component.translatable("tenseicraft.cmd.info.stat.luck_desc",
                        String.format(Locale.ROOT, "%.1f", data.getCritChance(player)),
                        (totalPoints * 3));
                case DAMAGE -> Component.translatable("tenseicraft.cmd.info.stat.damage_desc",
                        Component.translatable(com.pablo.tenseicraft.data.AdaptiveDamage.typeOf(data).getTranslationKey()));
            };

            Component curiosPart = curiosBonus > 0
                    ? Component.translatable("tenseicraft.cmd.info.stat.curios_part", curiosBonus)
                    : Component.empty();
            Component detail = Component.translatable("tenseicraft.cmd.info.stat.detail", permPoints, activeLifePoints, curiosPart);
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.stat_line",
                    stat.getIcon(), statName, totalPoints, bonusDesc, detail));
        }

        int allocated = data.getAllocatedPointsCount();
        int maxEarned = data.getTotalEarnedPoints();
        int pending = data.getPendingPointsCount();
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.points", allocated, maxEarned, pending));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.skills", data.getUnlockedSkills().size()));

        ReputationTier repTier = data.getReputationTier();
        String repScoreStr = (data.getReputationScore() > 0 ? "+" : "") + data.getReputationScore();
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.reputation", repTier.getDisplayName(), repScoreStr));
        if (data.getBounty() > 0L) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.info.bounty",
                    WantedPosterItem.formatTencs(data.getBounty()),
                    WantedPosterItem.formatTencs(data.getBounty() / RoyalTencItem.TENC_VALUE)));
        }
        String heraldSummary = DivineHeraldManager.getStatusSummary(player);
        player.sendSystemMessage(heraldSummary.startsWith("tenseicraft.") ? Component.translatable(heraldSummary) : Component.literal(heraldSummary));

        return 1;
    }

    private static int executeFactionStatus(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return 0;
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.header"));
        for (FactionType f : FactionType.values()) {
            int val = data.getFactionStanding(f);
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.faction.line",
                    f.getBadge(), val, f.getMaxStanding(), f.getRelationTitleComponent(val)));
        }
        return 1;
    }

    private static int executeAscend(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) {
            return 0;
        }

        if (!data.hasDivineBlessingUnlocked()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.ascend.no_blessing"));
            return 0;
        }

        if (data.getRank().isMaxRank()) {
            player.sendSystemMessage(Component.translatable("tenseicraft.ascension.max_rank"));
            return 0;
        }

        int reqLevel = data.getCurrentMilestoneCap();
        if (data.getRpgLevel() < reqLevel) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.ascend.level_too_low", reqLevel, data.getRpgLevel()));
            return 0;
        }

        GreekGod god = data.getPatronGod();
        Component godComp = (god != null) ? god.getDisplayNameComponent() : Component.translatable("tenseicraft.cmd.ascend.your_god");
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.ascend.ready", reqLevel, godComp));
        return 1;
    }

    private static int executeReset(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.resetProgress();
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);

                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.reset.target"));
                player.playNotifySound(SoundEvents.ANVIL_BREAK, SoundSource.PLAYERS, 0.7f, 1.0f);
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.reset.source", targets.size()), true);
        return targets.size();
    }

    private static int executeSetRank(CommandSourceStack source, Collection<ServerPlayer> targets, String rankName) {
        AdventurerRank targetRank = null;
        for (AdventurerRank r : AdventurerRank.values()) {
            if (r.getName().equalsIgnoreCase(rankName)) {
                targetRank = r;
                break;
            }
        }

        if (targetRank == null) {
            source.sendFailure(Component.translatable("tenseicraft.cmd.rank.invalid"));
            return 0;
        }

        final AdventurerRank finalRank = targetRank;
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setRank(finalRank);
                data.setGuildRegistered(true);
                ModNetworking.syncToPlayer(player);
                com.pablo.tenseicraft.skills.SkillTree.refreshSpellWheel(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.rank.set_target", finalRank.getBadge()));
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.rank.set_source", finalRank.getName(), targets.size()), true);
        return targets.size();
    }

    private static int executeAddStats(CommandSourceStack source, Collection<ServerPlayer> targets, String statName, int amount) {
        StatType statType = StatType.fromString(statName);
        if (statType == null) {
            source.sendFailure(Component.translatable("tenseicraft.cmd.choose.invalid_stat"));
            return 0;
        }

        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.addPermanentPoints(statType, amount);
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.stats.add_target",
                        amount, Component.translatable(statType.getTranslationKey())));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.stats.add_source",
                amount, Component.translatable(statType.getTranslationKey()), targets.size()), true);
        return targets.size();
    }

    private static int executeSetStat(CommandSourceStack source, Collection<ServerPlayer> targets, String statName, int amount) {
        StatType statType = StatType.fromString(statName);
        if (statType == null) {
            source.sendFailure(Component.translatable("tenseicraft.cmd.choose.invalid_stat"));
            return 0;
        }

        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setPermanentPoints(statType, amount);
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.stats.set_target",
                        Component.translatable(statType.getTranslationKey()), amount));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.stats.set_source",
                Component.translatable(statType.getTranslationKey()), amount, targets.size()), true);
        return targets.size();
    }

    private static int executeAddPoints(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.addBonusPendingPoints(amount);
                ModNetworking.syncToPlayer(player);
                int pending = data.getPendingPointsCount();
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.points.add_target", amount, pending));
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.3f);
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.points.add_source", amount, targets.size()), true);
        return targets.size();
    }

    private static int executeSetPoints(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setBonusPendingPoints(amount);
                ModNetworking.syncToPlayer(player);
                int pending = data.getPendingPointsCount();
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.points.set_target", pending));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.points.set_source", amount, targets.size()), true);
        return targets.size();
    }

    private static int executeSetReputation(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setReputationScore(amount);
                ModNetworking.syncToPlayer(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.reputation.set_target",
                        data.getReputationTier().getDisplayName(), amount));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.reputation.set_source", amount, targets.size()), true);
        return targets.size();
    }

    private static int executeAddReputation(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        for (ServerPlayer player : targets) {
            ReputationEvents.modifyReputation(player, amount, "tenseicraft.reputation.reason.admin_grant");
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.reputation.add_source", amount, targets.size()), true);
        return targets.size();
    }

    private static int executeSetBounty(CommandSourceStack source, Collection<ServerPlayer> targets, long amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                if (amount > 0L && data.getReputationScore() > -100) {
                    data.setReputationScore(-100);
                }
                data.setBounty(amount);
                ModNetworking.syncToPlayer(player);
                if (player.getServer() != null && player.getServer().overworld() != null) {
                    WantedPosterManager.syncCapitalPostersForPlayer(
                            player.getServer().overworld(), player, amount);
                }
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.bounty.set_target",
                        WantedPosterItem.formatTencs(amount),
                        WantedPosterItem.formatTencs(amount / RoyalTencItem.TENC_VALUE)));
                TrueHeroLeoHuntEvents.tryTriggerHunt(player);
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.bounty.set_source",
                WantedPosterItem.formatTencs(amount), targets.size()), true);
        return targets.size();
    }

    private static int executeAddBounty(CommandSourceStack source, Collection<ServerPlayer> targets, long amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                if (data.getReputationScore() > -100) {
                    data.setReputationScore(-100);
                }
                ReputationEvents.increaseBounty(player, amount);
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.bounty.add_source",
                WantedPosterItem.formatTencs(amount), targets.size()), true);
        return targets.size();
    }

    private static int executeGiveWantedPoster(ServerPlayer receiver, ServerPlayer target) {
        PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
        long bounty = (data != null && data.getBounty() > 0L) ? data.getBounty() : 1000L;
        ItemStack stack = WantedPosterItem.createForPlayer(
                target.getUUID(), target.getScoreboardName(), bounty);
        if (!receiver.getInventory().add(stack)) {
            receiver.drop(stack, false);
        }
        receiver.sendSystemMessage(Component.translatable("tenseicraft.cmd.wanted_poster.given",
                target.getScoreboardName(),
                WantedPosterItem.formatTencs(bounty)));
        return 1;
    }

    private static int executeSetTencs(CommandSourceStack source, Collection<ServerPlayer> targets, long amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setTencsBalance(amount);
                ModNetworking.syncReputationAndBounty(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.tencs.set_target",
                        WalletActionPayload.formatSignedBalance(amount)));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.tencs.set_source",
                WalletActionPayload.formatSignedBalance(amount), targets.size()), true);
        return targets.size();
    }

    private static int executeAddTencs(CommandSourceStack source, Collection<ServerPlayer> targets, long amount) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                long newBal = data.addTencsBalance(amount);
                ModNetworking.syncReputationAndBounty(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.tencs.add_target",
                        WalletActionPayload.formatSignedBalance(amount),
                        WalletActionPayload.formatSignedBalance(newBal)));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.tencs.add_source",
                WalletActionPayload.formatSignedBalance(amount), targets.size()), true);
        return targets.size();
    }

    private static int executeIrregular(CommandSourceStack source, ServerPlayer player) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 viewVec = player.getViewVector(1.0f);
        AABB box = player.getBoundingBox().inflate(8.0);
        List<Mob> nearbyMobs = player.level().getEntitiesOfClass(Mob.class, box, LivingEntity::isAlive);
        Mob targetMob = null;
        double bestDot = 0.5;
        for (Mob mob : nearbyMobs) {
            Vec3 toMob = mob.position().subtract(eyePos).normalize();
            double dot = viewVec.dot(toMob);
            if (dot > bestDot) {
                bestDot = dot;
                targetMob = mob;
            }
        }

        if (targetMob != null) {
            IrregularMobHandler.makeIrregular(targetMob);
            Mob finalMob = targetMob;
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.irregular.transformed", finalMob.getName()), true);
            return 1;
        }

        // Otherwise spawn an Irregular Zombie directly in front of the player
        ServerLevel level = player.serverLevel();
        Zombie zombie = new Zombie(level);
        Vec3 spawnPos = eyePos.add(viewVec.scale(3.0));
        zombie.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, player.getYRot(), 0.0f);
        IrregularMobHandler.makeIrregular(zombie);
        level.addFreshEntity(zombie);

        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.irregular.spawned"), true);
        return 1;
    }

    private static int executeLocateGuild(CommandSourceStack source, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        try {
            var structReg = level.registryAccess().registry(Registries.STRUCTURE);
            if (structReg.isEmpty()) {
                source.sendFailure(Component.translatable("tenseicraft.cmd.locate.no_registry"));
                return 0;
            }

            ResourceLocation guildRl = ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "guild_house");
            var guildKey = ResourceKey.create(Registries.STRUCTURE, guildRl);
            var holderOpt = structReg.get().getHolder(guildKey);

            if (holderOpt.isEmpty()) {
                source.sendFailure(Component.translatable("tenseicraft.cmd.locate.not_in_registry"));
                return 0;
            }

            HolderSet<Structure> holderSet = HolderSet.direct(holderOpt.get());
            com.mojang.datafixers.util.Pair<BlockPos, Holder<Structure>> result =
                    level.getChunkSource().getGenerator().findNearestMapStructure(level, holderSet, player.blockPosition(), 100, false);

            if (result == null || result.getFirst() == null) {
                source.sendFailure(Component.translatable("tenseicraft.cmd.locate.not_found", guildRl.toString()));
                return 0;
            }

            BlockPos pos = result.getFirst();
            int distance = (int) Math.round(Math.sqrt(player.blockPosition().distSqr(pos)));

            Component tpComponent = Component.literal("§e[" + pos.getX() + ", ~, " + pos.getZ() + "]")
                    .withStyle(style -> style
                            .withColor(ChatFormatting.GREEN)
                            .withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + pos.getX() + " ~ " + pos.getZ()))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("tenseicraft.cmd.locate.tp_hover"))));

            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.locate.found", tpComponent, distance), false);
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.locate.vanilla_hint"), false);
            return 1;
        } catch (Throwable t) {
            TenseiCraftMod.LOGGER.error("Error al localizar Casa del Gremio: ", t);
            source.sendFailure(Component.translatable("tenseicraft.cmd.locate.error", String.valueOf(t.getMessage())));
            return 0;
        }
    }

    private static int executeHelp(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.help"), false);
        return 1;
    }

    private static int executeResetQuests(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            var qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (qData != null) {
                qData.resetAllQuests();
                QuestEvents.syncMainQuests(player, true);
                ModNetworking.syncQuestsToPlayer(player);
                player.sendSystemMessage(Component.translatable("tenseicraft.cmd.quests.reset_target"));
            }
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.quests.reset_source", targets.size()), true);
        return targets.size();
    }

    private static int executeAuraCheck(CommandSourceStack source, Entity explicitTarget) {
        ServerPlayer player = null;
        try {
            player = source.getPlayerOrException();
        } catch (Exception ignored) {}

        LivingEntity target = null;
        if (explicitTarget instanceof LivingEntity living) {
            target = living;
        } else if (player != null) {
            // Raycast what the player is looking at (up to 32 blocks)
            target = findTargetedEntity(player, 32.0);
            if (target == null) {
                target = player; // Si no mira a ninguna criatura, analiza su propia aura
            }
        }

        if (target == null) {
            source.sendFailure(Component.translatable("tenseicraft.cmd.aura.no_target"));
            return 0;
        }

        AuraStatHelper.AuraBreakdown b = AuraStatHelper.getAuraBreakdown(target);
        Component nameComp = target.getDisplayName();
        String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();

        LivingEntity finalTarget = target;
        source.sendSuccess(() -> Component.literal("§5========================================"), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.header").withStyle(ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.entity", nameComp, typeId), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.fortitude",
                String.format(Locale.ROOT, "%.1f", b.fortitude()),
                String.format(Locale.ROOT, "%.0f", finalTarget.getHealth()),
                String.format(Locale.ROOT, "%.0f", finalTarget.getMaxHealth()),
                String.format(Locale.ROOT, "%.2f", finalTarget.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE))), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.dexterity",
                String.format(Locale.ROOT, "%.1f", b.dexterity()),
                String.format(Locale.ROOT, "%.3f", finalTarget.getAttributeValue(Attributes.MOVEMENT_SPEED))), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.spirit",
                String.format(Locale.ROOT, "%.1f", b.spirit())), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.luck",
                String.format(Locale.ROOT, "%.1f", b.luck()),
                String.format(Locale.ROOT, "%.1f", (double) finalTarget.getArmorValue()),
                String.format(Locale.ROOT, "%.1f", finalTarget.getAttributeValue(Attributes.ARMOR_TOUGHNESS))), false);
        if (b.presenceBonus() > 0.0f) {
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.presence",
                    String.format(Locale.ROOT, "%.1f", b.presenceBonus())), false);
        }
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.total",
                String.format(Locale.ROOT, "%.1f", b.totalAura())), false);

        if (player != null && target != player) {
            PlayerRpgData pData = player.getData(ModAttachments.PLAYER_RPG_DATA);
            float playerAura = (pData != null) ? pData.getAuraStat(player) : 1.0f;
            float diff = playerAura - b.totalAura();
            String effectKey;
            if (diff <= 0) {
                effectKey = "tenseicraft.cmd.aura.reaction_resist";
            } else if (diff < 15.0f) {
                effectKey = "tenseicraft.cmd.aura.reaction_tier1";
            } else if (diff < 35.0f) {
                effectKey = "tenseicraft.cmd.aura.reaction_tier2";
            } else if (diff < 60.0f) {
                effectKey = "tenseicraft.cmd.aura.reaction_tier3";
            } else {
                effectKey = "tenseicraft.cmd.aura.reaction_tier4";
            }
            source.sendSuccess(() -> Component.literal("§7----------------------------------------"), false);
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.comparison",
                    String.format(Locale.ROOT, "%.1f", playerAura),
                    String.format(Locale.ROOT, "%+.1f", diff)), false);
            source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.aura.reaction", Component.translatable(effectKey)), false);
        }
        source.sendSuccess(() -> Component.literal("§5========================================"), false);

        return 1;
    }

    private static LivingEntity findTargetedEntity(ServerPlayer player, double maxDist) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 viewVec = player.getViewVector(1.0f);
        Vec3 reachVec = eyePos.add(viewVec.scale(maxDist));
        AABB box = player.getBoundingBox().expandTowards(viewVec.scale(maxDist)).inflate(2.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player.level(), player, eyePos, reachVec, box,
                e -> e instanceof LivingEntity && !e.isSpectator()
        );
        if (hit != null && hit.getEntity() instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    private static int executeToggleCelestialMantle(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                boolean newState = !data.isCelestialMantleActive();
                data.setCelestialMantleActive(newState);

                // Sincronizar datos RPG y avisar a clientes que trackean al jugador
                PacketDistributor.sendToPlayer(player, new SyncRpgDataPayload(data.serializeNBT(player.registryAccess())));
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                        new SyncEntitySmokePayload(player.getId(), newState, 0L));

                Component msg = Component.translatable("tenseicraft.cmd.mantle.toggled",
                        Component.translatable(newState ? "tenseicraft.cmd.state.enabled_upper" : "tenseicraft.cmd.state.disabled_upper"));
                player.sendSystemMessage(msg);
            }
        }
        return targets.size();
    }

    private static final List<String> SOUL_DENSITY_SUGGESTIONS = List.of("minor", "moderate", "high", "irregular");

    private static LiteralArgumentBuilder<CommandSourceStack> buildSoulSubcommand(String literalName) {
        return Commands.literal(literalName)
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> executeSoulInfo(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("info")
                        .executes(ctx -> executeSoulInfo(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> executeSoulInfo(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("set")
                        .then(Commands.argument("density", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SOUL_DENSITY_SUGGESTIONS, builder))
                                .executes(ctx -> executeSoulSet(
                                        ctx.getSource(),
                                        Collections.singleton(ctx.getSource().getPlayerOrException()),
                                        StringArgumentType.getString(ctx, "density")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> executeSoulSet(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                StringArgumentType.getString(ctx, "density"))))))
                .then(Commands.literal("reroll")
                        .executes(ctx -> executeSoulReroll(ctx.getSource(), Collections.singleton(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> executeSoulReroll(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))));
    }

    private static int executeSoulInfo(CommandSourceStack source, ServerPlayer target) {
        PlayerRpgData data = target.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return 0;

        SoulDensity density = data.getSoulDensity();
        Component capComp = Component.translatable("tenseicraft.cmd.soul.cap_soft", data.getSoulDensityStatCap());
        Component pathComp = Component.translatable(density.isDenseSoul()
                ? "tenseicraft.cmd.soul.path_fury"
                : "tenseicraft.cmd.soul.path_release");

        source.sendSuccess(() -> Component.literal("§5========================================"), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.info.header", target.getName()), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.info.level", density.getDisplayNameComponent(), density.getId()), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.info.cap", capComp), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.info.path", pathComp), false);
        source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.info.uncontrolled",
                String.format(Locale.ROOT, "%.2f", data.getSkillManaCostMultiplier()),
                String.format(Locale.ROOT, "%.0f", data.getTechniqueFailChance() * 100.0f),
                String.format(Locale.ROOT, "%.0f", data.getTechniqueEffectivenessMultiplier() * 100.0f)), false);
        source.sendSuccess(() -> Component.literal("§5========================================"), false);
        return 1;
    }

    private static int executeSoulSet(CommandSourceStack source, Collection<ServerPlayer> targets, String densityArg) {
        SoulDensity density = SoulDensity.fromId(densityArg);
        if (density == null) {
            source.sendFailure(Component.translatable("tenseicraft.cmd.soul.invalid"));
            return 0;
        }

        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                data.setSoulDensity(density, player.getRandom());
                if (!density.isDenseSoul() && data.isPrimordialFuryActive()) {
                    data.setPrimordialFuryActive(false);
                    data.setCelestialMantleActive(false);
                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                            new SyncEntitySmokePayload(player.getId(), false, 0L));
                }
                syncPlayerSwordsToSoulDensity(player, data);
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);
                ModNetworking.syncMana(player);
                Component capComp = Component.translatable("tenseicraft.cmd.soul.cap_soft", data.getSoulDensityStatCap());
                source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.set_success",
                        player.getName(), density.getDisplayNameComponent(), capComp), true);
            }
        }
        return targets.size();
    }

    private static int executeSoulReroll(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null) {
                SoulDensity rolled = SoulDensity.rollRandom(player.getRandom());
                data.setSoulDensity(rolled, player.getRandom());
                if (!rolled.isDenseSoul() && data.isPrimordialFuryActive()) {
                    data.setPrimordialFuryActive(false);
                    data.setCelestialMantleActive(false);
                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                            new SyncEntitySmokePayload(player.getId(), false, 0L));
                }
                syncPlayerSwordsToSoulDensity(player, data);
                ModAttributesHandler.updatePlayerAttributes(player);
                ModNetworking.syncToPlayer(player);
                ModNetworking.syncMana(player);
                Component capComp = Component.translatable("tenseicraft.cmd.soul.cap_soft", data.getSoulDensityStatCap());
                source.sendSuccess(() -> Component.translatable("tenseicraft.cmd.soul.reroll_success",
                        player.getName(), rolled.getDisplayNameComponent(), capComp), true);
            }
        }
        return targets.size();
    }

    private static void syncPlayerSwordsToSoulDensity(ServerPlayer player, PlayerRpgData data) {
        boolean dense = data.isDenseSoul();
        boolean changed = false;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isSoulBound(stack)) {
                SpiritualSwordItem.setDenseSoulBlade(stack, dense);
                if (dense) {
                    SpiritualSwordItem.setFirstRelease(stack, true);
                    SpiritualSwordItem.syncAwakenedSpell(stack, false);
                } else {
                    if (!SpiritualSwordItem.isFirstReleaseUnlocked(stack)) {
                        SpiritualSwordItem.setFirstRelease(stack, false);
                    }
                    SpiritualSwordItem.syncAwakenedSpell(stack, true);
                }
                changed = true;
            }
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof SpiritualSwordItem && SpiritualSwordItem.isSoulBound(off)) {
            SpiritualSwordItem.setDenseSoulBlade(off, dense);
            if (dense) {
                SpiritualSwordItem.setFirstRelease(off, true);
                SpiritualSwordItem.syncAwakenedSpell(off, false);
            } else {
                if (!SpiritualSwordItem.isFirstReleaseUnlocked(off)) {
                    SpiritualSwordItem.setFirstRelease(off, false);
                }
                SpiritualSwordItem.syncAwakenedSpell(off, true);
            }
            changed = true;
        }
        if (changed) {
            PacketDistributor.sendToPlayer(player, new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
        }
    }

    private static int executeVoidInvasion(ServerPlayer player, int level) {
        ServerLevel overworld = player.getServer() != null ? player.getServer().overworld() : null;
        if (overworld == null) return 0;

        BlockPos target = VoidInvasionManager.findVillageTargetNear(overworld, player.blockPosition());
        if (target == null) {
            target = player.blockPosition();
        }
        boolean ok = VoidInvasionManager.triggerInvasionAt(overworld, target, level, player);
        if (ok) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.voidinvasion.started",
                    level, target.getX(), target.getZ()).withStyle(ChatFormatting.LIGHT_PURPLE));
            return 1;
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.voidinvasion.failed").withStyle(ChatFormatting.RED));
        return 0;
    }
}
