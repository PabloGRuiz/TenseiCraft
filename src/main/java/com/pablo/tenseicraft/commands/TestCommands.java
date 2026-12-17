package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.compat.irons.IronsSpellsCompat;
import com.pablo.tenseicraft.data.CourtMagePath;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.SoulDensity;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.events.MagicAdvancementEvents;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SummonGrimoirePayload;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /&lt;root&gt; test ... — atajos para probar el mod en solitario sin repetir el progreso a mano.
 * <ul>
 *   <li>{@code test refresh}: vida, hambre y maná al máximo, sin enfriamientos ni efectos negativos.</li>
 *   <li>{@code test density <densidad>} y {@code test stat <stat> <valor>}: perfilar el personaje.</li>
 *   <li>{@code test court <standard|noble|antimagic|reset>}: entrar (o salir) de la Corte al instante.</li>
 *   <li>{@code test dummy [clear]}: muñeco de entrenamiento que mide el daño y el DPS de cada golpe.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class TestCommands {

    private static final String DUMMY_TAG = "TenseiTrainingDummy";
    private static final double DUMMY_HEALTH = 2000.0D;
    /** Sin golpes durante este tiempo, la sesión del medidor se cierra y se resume en el chat. */
    private static final long DPS_IDLE_TICKS = 80L;

    private static final Map<UUID, DpsSession> SESSIONS = new ConcurrentHashMap<>();

    private TestCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("test")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> help(ctx.getSource().getPlayerOrException()))
                .then(refreshNode())
                .then(Commands.literal("density")
                        .then(Commands.argument("density", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(SoulDensity.values()).map(d -> d.name().toLowerCase(Locale.ROOT)), b))
                                .executes(ctx -> density(ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "density")))))
                .then(Commands.literal("stat")
                        .then(Commands.argument("stat", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(StatType.values()).map(s -> s.name().toLowerCase(Locale.ROOT)), b))
                                .then(Commands.argument("value", IntegerArgumentType.integer(0, 999))
                                        .executes(ctx -> stat(ctx.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(ctx, "stat"),
                                                IntegerArgumentType.getInteger(ctx, "value"))))))
                .then(Commands.literal("court")
                        .then(Commands.literal("standard").executes(ctx -> court(ctx.getSource().getPlayerOrException(), CourtMagePath.STANDARD)))
                        .then(Commands.literal("noble").executes(ctx -> court(ctx.getSource().getPlayerOrException(), CourtMagePath.NOBLE)))
                        .then(Commands.literal("antimagic").executes(ctx -> court(ctx.getSource().getPlayerOrException(), CourtMagePath.ANTIMAGIC)))
                        .then(Commands.literal("reset").executes(ctx -> courtReset(ctx.getSource().getPlayerOrException()))))
                .then(dummyNode())
                .then(Commands.literal("guild")
                        .then(Commands.literal("exam").executes(ctx -> guildExam(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("pass").executes(ctx -> guildPass(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("reset").executes(ctx -> guildReset(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("field").executes(ctx -> guildField(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("tp").executes(ctx -> guildTp(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("ranking").executes(ctx -> {
                            com.pablo.tenseicraft.guild.GuildRanking.openFor(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(Commands.literal("points")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000))
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            com.pablo.tenseicraft.guild.GuildRanking.award(p, IntegerArgumentType.getInteger(ctx, "amount"),
                                                    Component.literal("prueba"));
                                            return 1;
                                        }))))
                .then(godNode())
                .then(gateNode())
                .then(Commands.literal("path").then(Commands.literal("reset").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    com.pablo.tenseicraft.quests.PlayerQuestData qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
                    if (qd != null) {
                        qd.resetPath();
                        qd.addPathCounter("path_init", 1);
                        com.pablo.tenseicraft.network.ModNetworking.syncQuestsToPlayer(p);
                    }
                    msg(p, ChatFormatting.GREEN, "✔ Camino del Aventurero reiniciado (los pasos que cumplas darán recompensa).");
                    return 1;
                })));
    }

    // ------------------------------------------------------------------ /tc test gate ...

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> gateNode() {
        var spawn = Commands.literal("spawn").executes(ctx -> gateSpawn(ctx.getSource().getPlayerOrException(), -1, false));
        for (com.pablo.tenseicraft.data.AdventurerRank r : com.pablo.tenseicraft.data.AdventurerRank.values()) {
            String id = r.name().toLowerCase(java.util.Locale.ROOT);
            spawn.then(Commands.literal(id)
                    .executes(ctx -> gateSpawn(ctx.getSource().getPlayerOrException(), r.getIndex(), false))
                    .then(Commands.literal("red").executes(ctx -> gateSpawn(ctx.getSource().getPlayerOrException(), r.getIndex(), true))));
        }
        return Commands.literal("gate")
                .then(spawn)
                .then(Commands.literal("natural").executes(ctx -> {
                    com.pablo.tenseicraft.gate.GateManager.forceNatural(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("clear").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!com.pablo.tenseicraft.gate.GateManager.testClear(p)) {
                        msg(p, ChatFormatting.RED, "No estás dentro de un Portal.");
                    }
                    return 1;
                }))
                .then(Commands.literal("close").executes(ctx -> {
                    com.pablo.tenseicraft.gate.GateManager.testCloseAll(ctx.getSource().getServer());
                    msg(ctx.getSource().getPlayerOrException(), ChatFormatting.GREEN, "✔ Todos los Portales cerrados.");
                    return 1;
                }))
                .then(Commands.literal("list").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    for (Component line : com.pablo.tenseicraft.gate.GateManager.describe(ctx.getSource().getServer())) {
                        p.sendSystemMessage(line);
                    }
                    return 1;
                }));
    }

    private static int gateSpawn(ServerPlayer player, int rank, boolean red) {
        int r = rank;
        if (r < 0) {
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            r = data != null ? data.getRank().getIndex() : 0;
        }
        com.pablo.tenseicraft.gate.GateManager.spawnTest(player, r, red);
        return 1;
    }

    // ------------------------------------------------------------------ /tc test god ...

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> godNode() {
        var patron = Commands.literal("patron");
        for (com.pablo.tenseicraft.data.GreekGod g : com.pablo.tenseicraft.data.GreekGod.values()) {
            patron.then(Commands.literal(g.getId()).executes(ctx -> godPatron(ctx.getSource().getPlayerOrException(), g)));
        }
        var event = Commands.literal("event");
        for (com.pablo.tenseicraft.divine.DivineWorldEvents.Type t : com.pablo.tenseicraft.divine.DivineWorldEvents.Type.values()) {
            event.then(Commands.literal(t.name().toLowerCase(java.util.Locale.ROOT).replaceAll("_.*", ""))
                    .executes(ctx -> {
                        com.pablo.tenseicraft.divine.DivineWorldEvents.start(ctx.getSource().getServer(), t);
                        return 1;
                    }));
        }
        event.then(Commands.literal("stop").executes(ctx -> {
            com.pablo.tenseicraft.divine.DivineWorldEvents.stop(ctx.getSource().getServer(), true);
            return 1;
        }));
        return Commands.literal("god")
                .then(patron)
                .then(Commands.literal("defense").executes(ctx -> godErrand(ctx.getSource().getPlayerOrException(),
                        com.pablo.tenseicraft.divine.DivineErrandManager.Kind.DEFENSE, 0)))
                .then(Commands.literal("offering").executes(ctx -> godErrand(ctx.getSource().getPlayerOrException(),
                        com.pablo.tenseicraft.divine.DivineErrandManager.Kind.OFFERING, 0)))
                .then(Commands.literal("trial")
                        .then(Commands.literal("relic").executes(ctx -> godErrand(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.divine.DivineErrandManager.Kind.TRIAL, 1)))
                        .then(Commands.literal("avatar").executes(ctx -> godErrand(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.divine.DivineErrandManager.Kind.TRIAL, 2))))
                .then(Commands.literal("win").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!com.pablo.tenseicraft.divine.DivineTrialManager.forceWin(p)) {
                        msg(p, ChatFormatting.RED, "No estás en una Prueba Divina activa.");
                    }
                    return 1;
                }))
                .then(Commands.literal("relic").executes(ctx -> godStage(ctx.getSource().getPlayerOrException(), 1)))
                .then(Commands.literal("avatar").executes(ctx -> godStage(ctx.getSource().getPlayerOrException(), 2)))
                .then(Commands.literal("reset").executes(ctx -> godStage(ctx.getSource().getPlayerOrException(), 0)))
                .then(Commands.literal("rival").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!com.pablo.tenseicraft.divine.DivineRivalryManager.testRival(p)) {
                        msg(p, ChatFormatting.RED, "No se pudo invocar al heraldo rival (¿sin dios patrón, ocupado o fuera del Overworld?).");
                    }
                    return 1;
                }))
                .then(Commands.literal("ally").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!com.pablo.tenseicraft.divine.DivineRivalryManager.testAlly(p)) {
                        msg(p, ChatFormatting.RED, "Necesitas un dios patrón.");
                    }
                    return 1;
                }))
                .then(Commands.literal("shrine").executes(ctx -> godShrine(ctx.getSource().getPlayerOrException())))
                .then(event);
    }

    private static int godPatron(ServerPlayer player, com.pablo.tenseicraft.data.GreekGod god) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return 0;
        data.setDivineBlessingUnlocked(true);
        data.setPatronGodId(god.getId());
        if (data.getDivineAffinity() < 200) data.setDivineAffinity(200);
        data.setDivinePrayerDay(-1L);
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        msg(player, ChatFormatting.GREEN, "Dios patrón: " + god.getDisplayName() + " (afinidad " + data.getDivineAffinity() + "). Rezo diario reiniciado.");
        return 1;
    }

    private static int godErrand(ServerPlayer player, com.pablo.tenseicraft.divine.DivineErrandManager.Kind kind, int stage) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getPatronGod() == null) {
            msg(player, ChatFormatting.RED, "Primero elige dios: /tc test god patron <dios>");
            return 0;
        }
        var ret = new com.pablo.tenseicraft.divine.DivineErrandManager.ReturnPoint(player.level().dimension(),
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        boolean ok;
        if (kind == com.pablo.tenseicraft.divine.DivineErrandManager.Kind.TRIAL) {
            ok = com.pablo.tenseicraft.divine.DivineTrialManager.start(player, data.getPatronGod(), stage, ret);
        } else {
            data.setDivineOffering(null);
            ok = com.pablo.tenseicraft.divine.DivineErrandManager.launch(player, data.getPatronGod(), kind, ret);
        }
        if (!ok) {
            msg(player, ChatFormatting.RED, "No se pudo iniciar (¿ya hay un encargo activo o no hay santuarios a menos de ~1000 bloques?).");
        }
        return ok ? 1 : 0;
    }

    private static int godStage(ServerPlayer player, int stage) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || data.getPatronGod() == null) {
            msg(player, ChatFormatting.RED, "Primero elige dios: /tc test god patron <dios>");
            return 0;
        }
        data.setDivineTrialStage(stage);
        if (stage == 0) {
            data.setDivineOffering(null);
            data.setDivinePrayerDay(-1L);
            data.setDivineAffinity(Math.min(data.getDivineAffinity(), 290));
        } else {
            data.setDivineAffinity(Math.max(data.getDivineAffinity(), stage == 2 ? PlayerRpgData.MAX_DIVINE_AFFINITY : PlayerRpgData.DIVINE_AFFINITY_RELIC));
            if (!com.pablo.tenseicraft.divine.DivineShrineManager.hasRelic(player, data.getPatronGod())) {
                player.getInventory().add(com.pablo.tenseicraft.items.ModItems.relicFor(data.getPatronGod()));
            }
        }
        com.pablo.tenseicraft.events.ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
        msg(player, ChatFormatting.GREEN, switch (stage) {
            case 1 -> "Reliquia concedida (etapa 1).";
            case 2 -> "Ahora eres Avatar (etapa 2). A nivel 90: agáchate + clic derecho con la Reliquia para la Forma de Avatar.";
            default -> "Progreso divino reiniciado (sin reliquia, sin ofrenda, afinidad ≤ 290).";
        });
        return 1;
    }

    private static int godShrine(ServerPlayer player) {
        net.minecraft.server.level.ServerLevel ow = player.server.overworld();
        net.minecraft.core.BlockPos from = player.level() == ow ? player.blockPosition() : ow.getSharedSpawnPos();
        net.minecraft.core.BlockPos approx = com.pablo.tenseicraft.divine.DivineShrineManager.locateNearest(ow, from, 100);
        if (approx == null) {
            msg(player, ChatFormatting.RED, "No hay santuarios cerca (¿mundo creado antes del Sprint 4? Explora chunks nuevos).");
            return 0;
        }
        net.minecraft.core.BlockPos altar = com.pablo.tenseicraft.divine.DivineShrineManager.resolveAltar(ow, approx);
        player.teleportTo(ow, altar.getX() + 0.5, altar.getY(), altar.getZ() + 3.5, java.util.Set.of(), 180.0F, 0.0F);
        msg(player, ChatFormatting.GREEN, "Santuario de " + com.pablo.tenseicraft.divine.DivineShrineManager.godAt(ow, altar).getDisplayName()
                + " en " + altar.getX() + ", " + altar.getY() + ", " + altar.getZ());
        return 1;
    }

    private static int guildExam(ServerPlayer player) {
        com.pablo.tenseicraft.guild.GuildExamManager.clearRetryCooldown(player);
        if (!com.pablo.tenseicraft.guild.GuildExamManager.tryStart(player)) {
            msg(player, ChatFormatting.RED, "No se pudo iniciar el examen (¿rango A, ya en examen o dentro de Entre Mundos?).");
        }
        return 1;
    }

    private static int guildPass(ServerPlayer player) {
        com.pablo.tenseicraft.guild.GuildExamManager.forcePass(player);
        msg(player, ChatFormatting.GREEN, "Examen del siguiente rango marcado como aprobado: ya podés dormir para ascender.");
        return 1;
    }

    private static int guildReset(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null) return 0;
        data.setGuildExamClearedRank(data.getRank().getIndex());
        com.pablo.tenseicraft.guild.GuildExamManager.clearRetryCooldown(player);
        ModNetworking.syncToPlayer(player);
        msg(player, ChatFormatting.YELLOW, "Examen pendiente reiniciado y sin espera de reintento.");
        return 1;
    }

    private static int guildField(ServerPlayer player) {
        com.pablo.tenseicraft.quests.PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (q == null) return 0;
        for (String line : com.pablo.tenseicraft.guild.GuildFieldOps.describe(q).split("\n")) {
            msg(player, ChatFormatting.GRAY, line);
        }
        return 1;
    }

    private static int guildTp(ServerPlayer player) {
        if (!com.pablo.tenseicraft.guild.GuildFieldOps.teleportToPinned(player)) {
            msg(player, ChatFormatting.RED, "No hay contrato fijado con objetivo en el mapa.");
        }
        return 1;
    }

    /** {@code dummy [clear]}: también registrado como atajo directo {@code /tc dummy}. */
    public static LiteralArgumentBuilder<CommandSourceStack> dummyNode() {
        return Commands.literal("dummy")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> spawnDummy(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("clear").executes(ctx -> clearDummies(ctx.getSource().getPlayerOrException())));
    }

    /** {@code refresh}: también registrado como atajo directo {@code /tc refresh}. */
    public static LiteralArgumentBuilder<CommandSourceStack> refreshNode() {
        return Commands.literal("refresh")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> refresh(ctx.getSource().getPlayerOrException()));
    }

    // =========================================================================
    // Comandos
    // =========================================================================

    private static int help(ServerPlayer player) {
        msg(player, ChatFormatting.GOLD, "⚙ Comandos de prueba (/tc test ...)");
        msg(player, ChatFormatting.YELLOW, " Atajos: /tc dummy y /tc refresh");
        msg(player, ChatFormatting.GRAY, " refresh — vida, hambre y maná llenos, sin enfriamientos ni efectos negativos");
        msg(player, ChatFormatting.GRAY, " density <minor|moderate|high|irregular> — cambia la densidad del alma");
        msg(player, ChatFormatting.GRAY, " stat <fortitude|dexterity|spirit|luck> <valor> — fija los puntos de un atributo");
        msg(player, ChatFormatting.GRAY, " court <standard|noble|antimagic> — entra a la Corte con grimorio al instante");
        msg(player, ChatFormatting.GRAY, " court reset — sale de la Corte para repetir la iniciación");
        msg(player, ChatFormatting.GRAY, " dummy [clear] — muñeco de entrenamiento con medidor de daño y DPS");
        msg(player, ChatFormatting.GRAY, " guild exam — rinde YA el examen del siguiente rango (sin espera)");
        msg(player, ChatFormatting.GRAY, " guild pass | reset — aprueba / reinicia el examen pendiente");
        msg(player, ChatFormatting.GRAY, " guild tp — te lleva cerca del objetivo del contrato fijado");
        msg(player, ChatFormatting.GRAY, " guild field — muestra el estado de tus contratos de campo");
        msg(player, ChatFormatting.GRAY, " guild ranking | points <n> — abre el ranking / suma Puntos de Gremio");
        msg(player, ChatFormatting.GRAY, " god patron <dios> — bendición + dios patrón + afinidad 200");
        msg(player, ChatFormatting.GRAY, " god defense | offering — encargo divino al instante");
        msg(player, ChatFormatting.GRAY, " god trial relic|avatar — Prueba Divina al instante; god win la aprueba");
        msg(player, ChatFormatting.GRAY, " god relic | avatar | reset — fija la etapa divina");
        msg(player, ChatFormatting.GRAY, " god rival | ally — heraldo rival (duelo) / aliado");
        msg(player, ChatFormatting.GRAY, " god shrine — te lleva al santuario más cercano");
        msg(player, ChatFormatting.GRAY, " god event zeus|poseidon|demeter|stop — evento divino del mundo");
        msg(player, ChatFormatting.GRAY, " gate spawn [f..a] [red] — abre un Portal delante tuyo (por defecto, de tu rango)");
        msg(player, ChatFormatting.GRAY, " gate natural | list | close — portal natural ya / listar / cerrar todos");
        msg(player, ChatFormatting.GRAY, " gate clear — dentro de un Portal: lo despeja al instante (jefe derrotado)");
        msg(player, ChatFormatting.GRAY, " path reset — reinicia el Camino del Aventurero");
        msg(player, ChatFormatting.DARK_GRAY, " Ver también: /tc balance, /tc level set|dominion|affinity, /tc kit, /tc furia max");
        return 1;
    }

    private static int refresh(ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(20.0F);
        player.clearFire();
        player.setAirSupply(player.getMaxAirSupply());
        List<MobEffectInstance> bad = player.getActiveEffects().stream()
                .filter(e -> !e.getEffect().value().isBeneficial()).toList();
        bad.forEach(e -> player.removeEffect(e.getEffect()));
        if (IronsSpellsCompat.isLoaded()) {
            MagicData magic = MagicData.getPlayerMagicData(player);
            AttributeInstance maxMana = player.getAttribute(AttributeRegistry.MAX_MANA);
            if (maxMana != null) {
                magic.setMana((float) maxMana.getValue());
            }
            magic.getPlayerCooldowns().clearCooldowns();
            magic.getPlayerCooldowns().syncToPlayer(player);
        }
        msg(player, ChatFormatting.GREEN, "✔ Vida, hambre y maná al máximo; enfriamientos y efectos negativos eliminados.");
        return 1;
    }

    private static int density(ServerPlayer player, String raw) {
        SoulDensity density;
        try {
            density = SoulDensity.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            msg(player, ChatFormatting.RED, "Densidad desconocida: " + raw);
            return 0;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        data.setSoulDensity(density, player.getRandom());
        resync(player);
        msg(player, ChatFormatting.GREEN, "✔ Densidad del alma: " + density.name());
        return 1;
    }

    private static int stat(ServerPlayer player, String raw, int value) {
        StatType stat;
        try {
            stat = StatType.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            msg(player, ChatFormatting.RED, "Atributo desconocido: " + raw);
            return 0;
        }
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        data.setPermanentPoints(stat, value);
        resync(player);
        msg(player, ChatFormatting.GREEN, "✔ " + stat.name() + " = " + value
                + " (efectivo " + data.getTotalStatPoints(player, stat) + ")");
        return 1;
    }

    private static int court(ServerPlayer player, CourtMagePath path) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.hasCourtGrimoire()) {
            msg(player, ChatFormatting.RED, "Ya tenés grimorio. Usá /tc test court reset primero.");
            return 0;
        }
        data.setCourtPath(path);
        if (data.getFactionStanding(FactionType.COURT_MAGES) < 15) {
            data.setFactionStanding(FactionType.COURT_MAGES, 15);
        }
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        data.setHasCourtGrimoire(true);
        if (path != CourtMagePath.ANTIMAGIC) {
            data.unlockSkill(MagicAdvancementEvents.SKILL_ID);
            AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
            if (starter != null) {
                data.unlockGrimoireSpell(starter.getSpellId(), 1);
            }
            GrimoireElementHelper.tryGrantRankCSpell(player, data);
        }
        GrimoireAffinity.migrateIfNeeded(player, data);
        resync(player);
        msg(player, ChatFormatting.GREEN, "✔ Mago de la Corte (" + path.name() + "), elemento "
                + Component.translatable(element.getTranslationKey()).getString() + ". Invocá el grimorio con [X].");
        return 1;
    }

    private static int courtReset(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.isGrimoireSummoned()) {
            data.setGrimoireSummoned(false);
            SummonGrimoirePayload.discardPlayerGrimoires(player.serverLevel(), player);
            Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        AntiMagic.removeSwords(player);
        data.setHasCourtGrimoire(false);
        data.setCourtPath(CourtMagePath.NONE);
        data.clearGrimoireSpells();
        data.setGrimoireAffinity(0);
        data.setGrimoireAffinityAnnouncedTier(0);
        data.setFactionStanding(FactionType.COURT_MAGES, 0);
        resync(player);
        msg(player, ChatFormatting.GREEN, "✔ Saliste de la Corte: sin grimorio, rama ni afinidad. Ya podés repetir la iniciación.");
        return 1;
    }

    private static int spawnDummy(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Husk dummy = EntityType.HUSK.create(level);
        if (dummy == null) return 0;
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize();
        Vec3 pos = player.position().add(flat.scale(3.0D));
        dummy.moveTo(pos.x, player.getY(), pos.z, player.getYRot() + 180.0F, 0.0F);
        dummy.setNoAi(true);
        dummy.setSilent(true);
        dummy.setPersistenceRequired();
        dummy.setCustomName(Component.literal("Muñeco de entrenamiento").withStyle(ChatFormatting.YELLOW));
        dummy.setCustomNameVisible(true);
        dummy.getPersistentData().putBoolean(DUMMY_TAG, true);
        AttributeInstance hp = dummy.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(DUMMY_HEALTH);
        AttributeInstance kb = dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.setBaseValue(1.0D);
        dummy.setHealth((float) DUMMY_HEALTH);
        level.addFreshEntity(dummy);
        msg(player, ChatFormatting.GREEN, "✔ Muñeco creado: pegale para medir daño y DPS (se cura solo).");
        return 1;
    }

    private static int clearDummies(ServerPlayer player) {
        List<Husk> dummies = player.serverLevel().getEntitiesOfClass(Husk.class, player.getBoundingBox().inflate(64.0D),
                h -> h.getPersistentData().getBoolean(DUMMY_TAG));
        dummies.forEach(Husk::discard);
        msg(player, ChatFormatting.GREEN, "✔ Muñecos eliminados: " + dummies.size());
        return 1;
    }

    // =========================================================================
    // Medidor de daño del muñeco
    // =========================================================================

    private static boolean isDummy(net.minecraft.world.entity.Entity e) {
        return e != null && e.getPersistentData().getBoolean(DUMMY_TAG);
    }

    @SubscribeEvent
    public static void onDummyDamaged(LivingDamageEvent.Post event) {
        if (!isDummy(event.getEntity()) || event.getEntity().level().isClientSide()) return;
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            long now = player.serverLevel().getGameTime();
            DpsSession s = SESSIONS.computeIfAbsent(player.getUUID(), k -> new DpsSession(now));
            s.hits++;
            s.total += event.getNewDamage();
            s.max = Math.max(s.max, event.getNewDamage());
            s.lastTick = now;
            double seconds = Math.max(1.0D, now - s.startTick) / 20.0D;
            player.displayClientMessage(Component.literal(String.format(Locale.ROOT,
                    "Golpe %.1f | Total %.0f en %.1fs | DPS %.1f", event.getNewDamage(), s.total, seconds, s.total / seconds))
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        // Mantener al muñeco siempre en pie
        if (event.getEntity().getHealth() < event.getEntity().getMaxHealth() * 0.5F) {
            event.getEntity().setHealth(event.getEntity().getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onDummyDeath(LivingDeathEvent event) {
        if (isDummy(event.getEntity())) {
            event.setCanceled(true);
            event.getEntity().setHealth(event.getEntity().getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) return;
        long now = event.getServer().overworld().getGameTime();
        SESSIONS.entrySet().removeIf(entry -> {
            DpsSession s = entry.getValue();
            if (now - s.lastTick < DPS_IDLE_TICKS) return false;
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                double seconds = Math.max(1.0D, s.lastTick - s.startTick + 10) / 20.0D;
                msg(player, ChatFormatting.GOLD, String.format(Locale.ROOT,
                        "⚔ Resumen: %d golpes | daño total %.0f | golpe máx. %.1f | %.1fs | DPS %.1f",
                        s.hits, s.total, s.max, seconds, s.total / seconds));
            }
            return true;
        });
    }

    private static final class DpsSession {
        final long startTick;
        long lastTick;
        int hits;
        double total;
        float max;

        DpsSession(long startTick) {
            this.startTick = startTick;
            this.lastTick = startTick;
        }
    }

    // =========================================================================

    private static void resync(ServerPlayer player) {
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);
    }

    private static void msg(ServerPlayer player, ChatFormatting color, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }
}
