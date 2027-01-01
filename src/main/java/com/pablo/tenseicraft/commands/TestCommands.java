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
import com.pablo.tenseicraft.items.RiftShardItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.AntiMagic;
import com.pablo.tenseicraft.magic.GrimoireAffinity;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.mobs.VegaBreachManager;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SummonGrimoirePayload;
import com.pablo.tenseicraft.quests.CultistHuntManager;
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
 *   <li>{@code test abyss ...}: misión del Cultista, brecha de Ciudad Vega y llaves del Portal del Abismo.</li>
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
                        .then(Commands.literal("tonormal").executes(ctx -> courtToNormal(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("reset").executes(ctx -> courtReset(ctx.getSource().getPlayerOrException()))))
                .then(dummyNode())
                .then(AureonTestCommands.node())
                .then(Commands.literal("threat").executes(ctx -> threatInfo(ctx.getSource().getPlayerOrException())))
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
                .then(abyssNode())
                .then(reaperNode())
                .then(courtNode())
                .then(npcNode())
                .then(skillsNode())
                .then(Commands.literal("senda")
                        .then(Commands.argument("senda", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"healer", "warrior", "guardian", "reset"}, b))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(ctx, "senda");
                                    PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
                                    for (com.pablo.tenseicraft.skills.SkillNode n : com.pablo.tenseicraft.skills.SkillNode.values()) {
                                        if (n.getSenda() != null) d.getSkillTree().setLevel(n.getId(), 0);
                                    }
                                    d.getSkillTree().setSenda("");
                                    com.pablo.tenseicraft.skills.Senda s = com.pablo.tenseicraft.skills.Senda.byId(id);
                                    if (s != null) {
                                        d.setHasMetWorldTraveler(true);
                                        d.getSkillTree().setAwakened(true);
                                        com.pablo.tenseicraft.skills.SkillTree.chooseSenda(p, s);
                                    } else {
                                        com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                                        com.pablo.tenseicraft.skills.SkillTree.refreshSpellWheel(p);
                                    }
                                    msg(p, ChatFormatting.GREEN, s != null ? "✔ Senda: " + id : "✔ Senda borrada");
                                    return 1;
                                })))
                .then(Commands.literal("unique")
                        .then(Commands.literal("evolve").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            com.pablo.tenseicraft.skills.SkillTree.onAscended(p, 1);
                            msg(p, ChatFormatting.GREEN, "✔ Anuncio de evolución del rango actual (sube de rango con /tc rank <F..A>).");
                            return 1;
                        }))
                        .then(Commands.literal("branchreset").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            p.getData(ModAttachments.PLAYER_RPG_DATA).getSkillTree().setUniqueBranch("");
                            com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                            msg(p, ChatFormatting.GREEN, "✔ Rama de la Habilidad Única borrada.");
                            return 1;
                        }))
                        .then(Commands.argument("unique", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(
                                        com.pablo.tenseicraft.skills.UniqueSkill.values()).map(com.pablo.tenseicraft.skills.UniqueSkill::getId), b))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    com.pablo.tenseicraft.skills.UniqueSkill u = com.pablo.tenseicraft.skills.UniqueSkill
                                            .byId(StringArgumentType.getString(ctx, "unique"));
                                    if (u == null) return 0;
                                    p.getData(ModAttachments.PLAYER_RPG_DATA).getSkillTree().setUnique(u.getId());
                                    p.getData(ModAttachments.PLAYER_RPG_DATA).getSkillTree().setUniqueBranch("");
                                    com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                                    com.pablo.tenseicraft.skills.SkillTree.refreshSpellWheel(p);
                                    msg(p, ChatFormatting.GREEN, "✔ Habilidad Única: " + u.getId());
                                    return 1;
                                })))
                .then(Commands.literal("faction")
                        .then(Commands.literal("resonance").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            p.getData(ModAttachments.PLAYER_RPG_DATA).getSkillTree()
                                    .addUnlockedFlag(com.pablo.tenseicraft.skills.FactionTech.RESONANCE_FLAG);
                            com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                            msg(p, ChatFormatting.GREEN, "✔ Resonancia Espiritual visible en la pestaña Facción (no aplica a Almas Densas).");
                            return 1;
                        }))
                        .then(Commands.literal("mana_zone").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            p.getData(ModAttachments.PLAYER_RPG_DATA).setManaZoneUnlocked(true);
                            com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                            msg(p, ChatFormatting.GREEN, "✔ Mana Zone desbloqueada (y visible en la pestaña Facción).");
                            return 1;
                        })))
                .then(Commands.literal("intro").executes(ctx -> {
                    com.pablo.tenseicraft.skills.IntroCinematic.start(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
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

    // ------------------------------------------------------------------ /tc test skills ...

    private static LiteralArgumentBuilder<CommandSourceStack> skillsNode() {
        return Commands.literal("skills")
                .executes(ctx -> skillsInfo(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("awaken").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    com.pablo.tenseicraft.skills.SkillTree.awaken(p);
                    msg(p, ChatFormatting.GREEN, "✔ Árbol de habilidades despertado.");
                    return 1;
                }))
                .then(Commands.literal("points")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 999))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
                                    d.getSkillTree().setBonusPoints(IntegerArgumentType.getInteger(ctx, "amount"));
                                    com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                                    return skillsInfo(p);
                                })))
                .then(Commands.literal("reset").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    p.getData(ModAttachments.PLAYER_RPG_DATA).getSkillTree().reset();
                    com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                    msg(p, ChatFormatting.GREEN, "✔ Árbol reiniciado (sin despertar, sin niveles, sin hazañas).");
                    return 1;
                }))
                .then(Commands.literal("respec").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    com.pablo.tenseicraft.skills.SkillTree.respec(p);
                    msg(p, ChatFormatting.GREEN, "✔ Puntos devueltos.");
                    return 1;
                }))
                .then(Commands.literal("unlock")
                        .then(Commands.argument("node", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(
                                        java.util.stream.Stream.of("all"),
                                        Arrays.stream(com.pablo.tenseicraft.skills.SkillNode.values()).map(com.pablo.tenseicraft.skills.SkillNode::getId)), b))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(ctx, "node");
                                    int n = 0;
                                    for (com.pablo.tenseicraft.skills.SkillNode node : com.pablo.tenseicraft.skills.SkillNode.values()) {
                                        if (("all".equals(id) || node.getId().equals(id))
                                                && com.pablo.tenseicraft.skills.SkillTree.unlock(p, node)) n++;
                                    }
                                    msg(p, ChatFormatting.GREEN, "✔ Nodos desbloqueados: " + n);
                                    return n;
                                })));
    }

    private static int skillsInfo(ServerPlayer p) {
        PlayerRpgData d = p.getData(ModAttachments.PLAYER_RPG_DATA);
        com.pablo.tenseicraft.skills.SkillTreeData t = d.getSkillTree();
        msg(p, ChatFormatting.GOLD, "Árbol: despertado=" + t.isAwakened()
                + " · ganados=" + com.pablo.tenseicraft.skills.SkillTree.earnedPoints(d)
                + " (extra " + t.getBonusPoints() + ") · gastados=" + com.pablo.tenseicraft.skills.SkillTree.spentPoints(d)
                + " · libres=" + com.pablo.tenseicraft.skills.SkillTree.availablePoints(d));
        StringBuilder sb = new StringBuilder("Hazañas: ");
        for (com.pablo.tenseicraft.skills.SkillNode node : com.pablo.tenseicraft.skills.SkillNode.values()) {
            if (node.getDeedKey() != null) {
                sb.append(node.getId()).append(' ').append(t.getDeed(node.getDeedKey())).append('/').append(node.getDeedTarget()).append("  ");
            }
        }
        msg(p, ChatFormatting.GRAY, sb.toString());
        return 1;
    }

    // ------------------------------------------------------------------ /tc test npc ...

    private static LiteralArgumentBuilder<CommandSourceStack> npcNode() {
        return Commands.literal("npc")
                .then(Commands.literal("home").executes(ctx -> npcHome(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("greet").executes(ctx -> npcGreet(ctx.getSource().getPlayerOrException())));
    }

    private static net.minecraft.world.entity.PathfinderMob nearestSocialNpc(ServerPlayer player) {
        return player.level().getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class,
                        player.getBoundingBox().inflate(8.0D), com.pablo.tenseicraft.entities.ai.NpcSocial::canTalk)
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
    }

    /** Mueve el puesto de trabajo del NPC más cercano a tu posición (útil si ya se había alejado). */
    private static int npcHome(ServerPlayer player) {
        net.minecraft.world.entity.PathfinderMob npc = nearestSocialNpc(player);
        if (npc == null || com.pablo.tenseicraft.entities.ai.NpcSocial.homeRadius(npc) <= 0) {
            msg(player, ChatFormatting.RED, "No hay cerca (8 bloques) un NPC con puesto de trabajo (Gremio, Hechicero, Megu, Viajero).");
            return 0;
        }
        com.pablo.tenseicraft.entities.ai.NpcSocial.setHome(npc, player.blockPosition());
        msg(player, ChatFormatting.GREEN, "✔ Puesto de " + npc.getName().getString() + " fijado aquí (radio "
                + com.pablo.tenseicraft.entities.ai.NpcSocial.homeRadius(npc) + ").");
        return 1;
    }

    /** Hace que el NPC más cercano te vuelva a saludar al acercarte. */
    private static int npcGreet(ServerPlayer player) {
        net.minecraft.world.entity.PathfinderMob npc = nearestSocialNpc(player);
        if (npc == null || com.pablo.tenseicraft.entities.ai.NpcSocial.typeOf(npc) == null) {
            msg(player, ChatFormatting.RED, "No hay cerca (8 bloques) un NPC que salude.");
            return 0;
        }
        com.pablo.tenseicraft.entities.ai.NpcSocial.resetGreetings(npc);
        msg(player, ChatFormatting.GREEN, "✔ " + npc.getName().getString() + " te saludará en un instante.");
        return 1;
    }

    // ------------------------------------------------------------------ /tc test court ...

    private static LiteralArgumentBuilder<CommandSourceStack> courtNode() {
        return Commands.literal("court")
                .then(Commands.literal("board").executes(ctx -> courtBoardRotate(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("eclipse")
                        .then(Commands.literal("start").executes(ctx -> eclipseResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.court.EclipseInvasionManager.testStart(ctx.getSource().getPlayerOrException()),
                                "Tormenta y oleadas alrededor tuyo (20 derrotas para Noctis).")))
                        .then(Commands.literal("noctis").executes(ctx -> eclipseResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.court.EclipseInvasionManager.testNoctis(ctx.getSource().getPlayerOrException()),
                                "Noctis aparece ya. Bájale al 35% para que abra el Abismo.")))
                        .then(Commands.literal("final").executes(ctx -> eclipseResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.court.EclipseInvasionManager.testFinal(ctx.getSource().getPlayerOrException()),
                                "Última oleada; al vaciarla llega Vesperion.")))
                        .then(Commands.literal("relic").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            com.pablo.tenseicraft.court.EclipseInvasionManager.grantVesperionRelic(p);
                            msg(p, ChatFormatting.GREEN, "✔ Recompensa de Vesperion entregada (requiere grimorio de la Corte).");
                            return 1;
                        }))
                        .then(Commands.literal("lose").executes(ctx -> eclipseResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.court.EclipseInvasionManager.testLose(ctx.getSource().getServer().overworld()),
                                "La ciudad cae (cráteres y espera de un día).")))
                        .then(Commands.literal("reset").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            com.pablo.tenseicraft.court.EclipseInvasionManager.testReset(p);
                            msg(p, ChatFormatting.GREEN, "✔ Invasión del Eclipse detenida; carta, misión y derrota de hoy olvidadas.");
                            return 1;
                        })))
                .then(Commands.literal("erika")
                        .then(Commands.literal("spawn").executes(ctx -> courtErikaSpawn(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("duel")
                                .then(Commands.literal("entry").executes(ctx -> courtErikaDuel(ctx.getSource().getPlayerOrException(),
                                        com.pablo.tenseicraft.court.CourtProgress.DuelKind.ENTRY)))
                                .then(Commands.literal("ascension").executes(ctx -> courtErikaDuel(ctx.getSource().getPlayerOrException(),
                                        com.pablo.tenseicraft.court.CourtProgress.DuelKind.ASCENSION))))
                        .then(Commands.literal("stage")
                                .then(Commands.argument("stage", IntegerArgumentType.integer(0, 1)).executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    int st = IntegerArgumentType.getInteger(ctx, "stage");
                                    com.pablo.tenseicraft.court.ErikaWorldData.get(p.serverLevel()).forceStage(st);
                                    msg(p, ChatFormatting.GREEN, "✔ Erika ahora está en la etapa " + st + " (0 Inferior, 1 Intermedia).");
                                    return 1;
                                }))))
                .then(Commands.literal("contracts")
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, 10)).executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            var qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
                            String id = com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS;
                            qd.acceptQuest(id);
                            qd.setProgress(id, IntegerArgumentType.getInteger(ctx, "count"));
                            ModNetworking.syncQuestsToPlayer(p);
                            msg(p, ChatFormatting.GREEN, "✔ Primeras misiones: " + qd.getProgress(id) + "/10.");
                            return 1;
                        })))
                .then(Commands.literal("reset").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var qd = p.getData(ModAttachments.PLAYER_QUEST_DATA);
                    for (String id : new String[]{
                            com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_TRIAL,
                            com.pablo.tenseicraft.court.CourtProgress.Q_FIRST_MISSIONS,
                            com.pablo.tenseicraft.court.CourtProgress.Q_ERIKA_REMATCH}) {
                        qd.failQuest(id);
                        qd.unclaimQuest(id);
                    }
                    ModNetworking.syncQuestsToPlayer(p);
                    msg(p, ChatFormatting.GREEN, "✔ Duelos con Erika y primeras misiones reiniciados (el grimorio y el manto se conservan).");
                    return 1;
                }));
    }

    private static int courtErikaSpawn(ServerPlayer player) {
        var erika = com.pablo.tenseicraft.entities.ModEntities.ERIKA.get().create(player.serverLevel());
        if (erika == null) return 0;
        erika.moveTo(player.getX() + 3, player.getY(), player.getZ(), player.getYRot() + 180.0F, 0.0F);
        erika.finalizeSpawn(player.serverLevel(), player.serverLevel().getCurrentDifficultyAt(player.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        player.serverLevel().addFreshEntity(erika);
        msg(player, ChatFormatting.GREEN, "✔ Erika de prueba generada (no cuenta como la Erika de Ciudad Vega).");
        return 1;
    }

    private static int courtErikaDuel(ServerPlayer player, com.pablo.tenseicraft.court.CourtProgress.DuelKind kind) {
        if (!com.pablo.tenseicraft.court.ErikaDuelManager.forceChallenge(player, kind)) {
            msg(player, ChatFormatting.RED, "✘ No hay una Erika libre a menos de 48 bloques. Usa /tc test court erika spawn.");
            return 0;
        }
        return 1;
    }

    // ------------------------------------------------------------------ /tc test abyss ...

    private static LiteralArgumentBuilder<CommandSourceStack> abyssNode() {
        return Commands.literal("abyss")
                .then(Commands.literal("cultist")
                        .executes(ctx -> abyssCultist(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("start").executes(ctx -> abyssCultistNear(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("win").executes(ctx -> breachResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.quests.CultistSiegeManager.testWin(ctx.getSource().getServer().overworld()))))
                        .then(Commands.literal("lose").executes(ctx -> breachResult(ctx.getSource().getPlayerOrException(),
                                com.pablo.tenseicraft.quests.CultistSiegeManager.testLose(ctx.getSource().getServer().overworld()))))
                        .then(Commands.literal("reset").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            CultistHuntManager.reset(p);
                            com.pablo.tenseicraft.quests.CultistSiegeManager.testReset(p);
                            p.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA).setCultistBossDefeated(false);
                            com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                            msg(p, ChatFormatting.GREEN, "✔ Misión del Cultista reiniciada.");
                            return 1;
                        })))
                .then(Commands.literal("breach")
                        .executes(ctx -> abyssBreach(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("win").executes(ctx -> breachResult(ctx.getSource().getPlayerOrException(),
                                VegaBreachManager.testWin())))
                        .then(Commands.literal("lose").executes(ctx -> breachResult(ctx.getSource().getPlayerOrException(),
                                VegaBreachManager.testLose(ctx.getSource().getServer().overworld()))))
                        .then(Commands.literal("reset").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            VegaBreachManager.testReset(p);
                            msg(p, ChatFormatting.GREEN, "✔ Misión de la brecha reiniciada; ya puedes repetirla hoy.");
                            return 1;
                        })))
                .then(Commands.literal("key").executes(ctx -> abyssKey(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("shard").executes(ctx -> {
                    RiftShardItem.give(ctx.getSource().getPlayerOrException());
                    return 1;
                }));
    }

    /** Da la misión de Mirai: el asedio empieza al entrar en Ciudad Vega. */
    private static int abyssCultist(ServerPlayer player) {
        com.pablo.tenseicraft.quests.CultistSiegeManager.accept(player);
        msg(player, ChatFormatting.GREEN, "✔ Misión del Cultista aceptada: entra en Ciudad Vega para que empiece el asedio.");
        return 1;
    }

    /** Empieza el asedio ya mismo en la plaza de Vega. */
    private static int abyssCultistNear(ServerPlayer player) {
        boolean ok = com.pablo.tenseicraft.quests.CultistSiegeManager.testStart(player);
        msg(player, ok ? ChatFormatting.GREEN : ChatFormatting.RED, ok
                ? "✔ El asedio del Cultista empieza en la plaza de Vega."
                : "Ya hay un asedio en curso.");
        return ok ? 1 : 0;
    }

    // ------------------------------------------------------------------ /tc test reaper ...

    private static LiteralArgumentBuilder<CommandSourceStack> reaperNode() {
        return Commands.literal("reaper")
                .then(Commands.literal("sublt").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var data = p.getData(com.pablo.tenseicraft.data.ModAttachments.PLAYER_RPG_DATA);
                    data.setMiraiRecruited(true);
                    data.setMiraiSubLieutenant(true);
                    com.pablo.tenseicraft.network.ModNetworking.syncToPlayer(p);
                    msg(p, ChatFormatting.GREEN, "✔ Ahora eres Sub-Teniente del escuadrón de Mirai (puedes reclutar un Segador).");
                    return 1;
                }))
                .then(Commands.literal("spawn").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var reaper = com.pablo.tenseicraft.entities.ModEntities.SPIRITUAL_REAPER.get().create(p.serverLevel());
                    if (reaper == null) return 0;
                    reaper.moveTo(p.getX() + 2.0, p.getY(), p.getZ(), p.getYRot() + 180.0F, 0.0F);
                    reaper.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(p.blockPosition()),
                            net.minecraft.world.entity.MobSpawnType.COMMAND, null);
                    p.serverLevel().addFreshEntity(reaper);
                    msg(p, ChatFormatting.GREEN, "✔ Segador errante invocado: agáchate y haz clic para reclutarlo.");
                    return 1;
                }));
    }

    private static int abyssBreach(ServerPlayer player) {
        boolean ok = VegaBreachManager.testStart(player);
        msg(player, ok ? ChatFormatting.GREEN : ChatFormatting.RED, ok
                ? "✔ La brecha se abre en Ciudad Vega en 5 segundos. Ve a la plaza."
                : "Ya hay una brecha en curso.");
        return ok ? 1 : 0;
    }

    private static int breachResult(ServerPlayer player, boolean ok) {
        if (!ok) {
            msg(player, ChatFormatting.RED, "No hay ninguna invasión activa en Ciudad Vega (¿ya llegaste a la plaza?).");
        }
        return ok ? 1 : 0;
    }

    private static int abyssKey(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data.hasCourtGrimoire()) {
            VegaBreachManager.teachPortalKey(player, data);
            return 1;
        }
        if (data.hasReceivedSpiritualSword()) {
            CultistHuntManager.teachConnectRealities(player);
            resync(player);
            return 1;
        }
        msg(player, ChatFormatting.RED, "No eres Segador ni Mago de la Corte: usa /tc test abyss shard.");
        return 0;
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

    /** {@code court board}: descarta el lote actual del tablón de la Corte y trae uno nuevo. */
    private static int courtBoardRotate(ServerPlayer player) {
        com.pablo.tenseicraft.quests.PlayerQuestData q = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (q == null || rpg == null) return 0;
        q.forceRotateCourtBoard();
        com.pablo.tenseicraft.quests.CourtContractManager.getHourlyCourtQuests(q, rpg.getRank());
        ModNetworking.syncQuestsToPlayer(player);
        msg(player, ChatFormatting.YELLOW, "Tablón de la Corte rotado (ciclo " + q.getCourtBoardCycle() + ").");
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

    private static int eclipseResult(ServerPlayer player, boolean ok, String detail) {
        if (ok) {
            msg(player, ChatFormatting.GREEN, "✔ " + detail);
        } else {
            msg(player, ChatFormatting.RED, "✘ No se pudo: hay otra invasión en curso o no estás en el mundo normal. Prueba /tc test court eclipse reset.");
        }
        return ok ? 1 : 0;
    }

    private static int help(ServerPlayer player) {
        msg(player, ChatFormatting.GOLD, "⚙ Comandos de prueba (/tc test ...)");
        msg(player, ChatFormatting.YELLOW, " Atajos: /tc dummy y /tc refresh");
        msg(player, ChatFormatting.GRAY, " refresh — vida, hambre y maná llenos, sin enfriamientos ni efectos negativos");
        msg(player, ChatFormatting.GRAY, " density <minor|moderate|high|irregular> — cambia la densidad del alma");
        msg(player, ChatFormatting.GRAY, " stat <fortitude|dexterity|spirit|luck> <valor> — fija los puntos de un atributo");
        msg(player, ChatFormatting.GRAY, " court <standard|noble|antimagic> — entra a la Corte con grimorio al instante");
        msg(player, ChatFormatting.GRAY, " court reset — sale de la Corte para repetir la iniciación");
        msg(player, ChatFormatting.GRAY, " court eclipse <start|noctis|final|relic|lose|reset> — invasión de la Orden del Eclipse");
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
        msg(player, ChatFormatting.GRAY, " abyss cultist [near|reset] — misión del Cultista: marcar / aparecer aquí / reiniciar");
        msg(player, ChatFormatting.GRAY, " abyss breach [win|lose|reset] — brecha de Ciudad Vega: lanzar / ganar / perder / reiniciar");
        msg(player, ChatFormatting.GRAY, " abyss key | shard — tu forma de encender el portal / Fragmento de Brecha");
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

    /**
     * Convierte al jugador del camino Antimagia (o cualquier otro) a Mago de la Corte común, sin pasar por la
     * iniciación del Mago Anciano (que recalcula el camino con la densidad de alma y puede volver a dar Antimagia).
     */
    private static int courtToNormal(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        boolean wasAntiMagic = data.isAntiMagicMage();
        if (data.isGrimoireSummoned()) {
            data.setGrimoireSummoned(false);
            SummonGrimoirePayload.discardPlayerGrimoires(player.serverLevel(), player);
            Utils.setPlayerSpellbookStack(player, ItemStack.EMPTY);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());
        }
        AntiMagic.removeSwords(player);
        data.setAntiMagicBlackFormUntilTick(0L);
        data.clearGrimoireSpells();
        data.setCourtPath(CourtMagePath.STANDARD);
        data.setGrimoireAffinity(data.getGrimoireAffinity()); // recorta al tope normal (1000)
        data.setGrimoireAffinityAnnouncedTier(Math.min(data.getGrimoireAffinityAnnouncedTier(), data.getGrimoireAffinity() / 100));
        if (data.getFactionStanding(FactionType.COURT_MAGES) < 15) {
            data.setFactionStanding(FactionType.COURT_MAGES, 15);
        }
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, data);
        data.setHasCourtGrimoire(true);
        data.unlockSkill(MagicAdvancementEvents.SKILL_ID);
        AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
        if (starter != null) {
            data.unlockGrimoireSpell(starter.getSpellId(), 1);
        }
        GrimoireElementHelper.tryGrantRankCSpell(player, data);
        GrimoireAffinity.migrateIfNeeded(player, data);
        resync(player);
        msg(player, ChatFormatting.GREEN, "✔ " + (wasAntiMagic ? "Antimagia eliminada. " : "")
                + "Ahora sos Mago de la Corte común, elemento "
                + Component.translatable(element.getTranslationKey()).getString()
                + ". Invocá el grimorio con [X].");
        if (data.getSoulDensity().isDenseSoul()) {
            msg(player, ChatFormatting.YELLOW, "⚠ Tu densidad de alma es " + data.getSoulDensity().name()
                    + ": la magia te cuesta más y puede fallar (es la penalización normal de alma densa).");
        }
        return 1;
    }

    private static int courtReset(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        com.pablo.tenseicraft.magic.GrimoireDemon.reset(player); // el demonio vuelve a hablar desde el principio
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

    /** /tc test threat: rango del mob que estás mirando y cómo lo calculó el autoasignador. */
    private static int threatInfo(ServerPlayer player) {
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 look = player.getViewVector(1.0F).scale(24.0);
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(look).inflate(1.0);
        net.minecraft.world.phys.EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                player, eye, eye.add(look), box, e -> e instanceof net.minecraft.world.entity.LivingEntity && e != player, 24.0 * 24.0);
        if (hit == null || !(hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity living)) {
            player.sendSystemMessage(Component.literal("§cMirá a un mob (hasta 24 bloques)."));
            return 0;
        }
        var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        com.pablo.tenseicraft.data.ThreatLevel finalRank = com.pablo.tenseicraft.data.ThreatLevel.determineThreatLevel(living);
        double power = com.pablo.tenseicraft.data.ThreatAutoRanker.measurePower(living);
        String source;
        if (living instanceof com.pablo.tenseicraft.data.ThreatRanked) source = "declarado por el mob";
        else if (com.pablo.tenseicraft.mobs.RareMobHandler.isRare(living)) source = "Raro";
        else if (com.pablo.tenseicraft.mobs.IrregularMobHandler.isIrregular(living)) source = "Irregular";
        else if (com.pablo.tenseicraft.data.ThreatAutoRanker.hasStoredRank(living)) source = "guardado al aparecer";
        else source = "lista fija / medido ahora";
        player.sendSystemMessage(Component.literal("§6" + id + " §7→ ").append(finalRank.getBadge()));
        player.sendSystemMessage(Component.literal(String.format(java.util.Locale.ROOT,
                "§7Origen: §f%s §8| §7poder actual §f%.2f §7(zombie = 1.0) → %s",
                source, power, com.pablo.tenseicraft.data.ThreatAutoRanker.fromPower(power).getId())));
        player.sendSystemMessage(Component.literal(String.format(java.util.Locale.ROOT,
                "§7Vida %.0f/%.0f §8| §7daño %.1f §8| §7armadura %.1f",
                living.getHealth(), living.getMaxHealth(),
                living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) != null
                        ? living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) : 0.0,
                living.getArmorValue() * 1.0)));
        return 1;
    }
}
