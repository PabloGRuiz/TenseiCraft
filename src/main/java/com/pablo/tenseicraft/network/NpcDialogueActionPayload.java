package com.pablo.tenseicraft.network;

import com.pablo.tenseicraft.court.CourtProgress;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.advancements.ModAdvancements;
import com.pablo.tenseicraft.compat.patchouli.PatchouliCompat;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.FactionType;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ReputationTier;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.economy.FactionShopCatalog;
import com.pablo.tenseicraft.economy.TencEconomyHelper;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.AliceNpcEntity;
import com.pablo.tenseicraft.entities.CompanionStance;
import com.pablo.tenseicraft.entities.ElderWizardNpcEntity;
import com.pablo.tenseicraft.entities.GuildMasterNpcEntity;
import com.pablo.tenseicraft.entities.MeguNpcEntity;
import com.pablo.tenseicraft.entities.MiraiCaptainNpcEntity;
import com.pablo.tenseicraft.entities.ShadowFrogNpcEntity;
import com.pablo.tenseicraft.entities.WindMasterNpcEntity;
import com.pablo.tenseicraft.entities.RedfoxEntity;
import com.pablo.tenseicraft.entities.ReimuNpcEntity;
import com.pablo.tenseicraft.entities.RogueMageEntity;
import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import com.pablo.tenseicraft.entities.WorldTravelerNpcEntity;
import com.pablo.tenseicraft.events.BetweenWorldsDimensionEvents;
import com.pablo.tenseicraft.events.MagicAdvancementEvents;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.events.QuestEvents;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.items.AdventurerCardItem;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.OverseerCaneItem;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.WantedPosterItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.mobs.VegaBreachManager;
import com.pablo.tenseicraft.quests.CultistHuntManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.social.NpcSocialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record NpcDialogueActionPayload(int entityId, int actionType) implements CustomPacketPayload {

    public static final int ACTION_CHAT = 1;
    public static final int ACTION_GIFT = 2;
    public static final int ACTION_HIRE = 3;
    public static final int ACTION_TOGGLE_STAY = 4;
    public static final int ACTION_DISMISS = 5;
    public static final int ACTION_HIRE_WORKER = 6;
    public static final int ACTION_ARRIVE_BASE = 7;
    public static final int ACTION_EDIT_WORK = 8;
    public static final int ACTION_DISMISS_WORKER = 9;
    public static final int ACTION_OPEN_WORKER_INVENTORY = 10;
    public static final int ACTION_DEVOTION_PACT = 11;
    public static final int ACTION_MANA_BAPTISM = 12;
    public static final int ACTION_REGISTER_GUILD = 13;
    public static final int ACTION_ALICE_START_QUEST = 14;
    public static final int ACTION_ALICE_CLAIM_REWARD = 15;
    public static final int ACTION_ALICE_TECHNIQUES_GUIDE = 16;
    public static final int ACTION_GUILD_ASCEND = 17;
    public static final int ACTION_STANCE_FOLLOW = 18;
    public static final int ACTION_STANCE_BASE = 19;
    public static final int ACTION_STANCE_GUARD = 20;
    public static final int ACTION_GUILD_ASCEND_COMPANION = 21;
    public static final int ACTION_ALICE_START_CULTIST_QUEST = 23;
    public static final int ACTION_ALICE_CLAIM_CULTIST_REWARD = 24;
    public static final int ACTION_OPEN_COMPANION_INVENTORY = 25;
    public static final int ACTION_ALICE_HIRE_SUPPORT = 26;
    public static final int ACTION_ALICE_BUY_REPLACEMENT_SWORD = 27;
    public static final int ACTION_ALICE_REROLL_SOUL_BLADE = 29;
    public static final int ACTION_MEGU_REFORGE = 30;
    public static final int ACTION_MEGU_BUY_MAGIC_ANVIL = 31;
    public static final int ACTION_REIMU_CHALLENGE = 32;
    public static final int ACTION_REDFOX_TRAIN_PRIMORDIAL_FURY = 33;
    public static final int ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE = 34;
    public static final int ACTION_ELDER_WIZARD_START_INITIATION = 35;
    public static final int ACTION_ALICE_START_COMBAT_TRIAL = 36;
    public static final int ACTION_ALICE_START_REDFOX_TRIAL = 37;
    public static final int ACTION_ALICE_START_SQUAD_QUEST = 38;
    public static final int ACTION_ALICE_CLAIM_EMBLEM = 39;
    public static final int ACTION_ALICE_BUY_EMBLEM = 40;
    public static final int ACTION_MIRAI_RECRUIT = 41;
    public static final int ACTION_MIRAI_PROMOTE_SUB_LT = 42;
    public static final int ACTION_MIRAI_CLAIM_INVASIONS = 43;
    public static final int ACTION_MIRAI_RETURN_WORLD = 44;
    public static final int ACTION_MIRAI_CULTIST = 52;
    public static final int ACTION_MEGU_OPEN_SHOP = 45;
    public static final int ACTION_ELDER_WIZARD_START_ROGUE_HUNT = 46;
    public static final int ACTION_ELDER_WIZARD_CLAIM_MANTLE = 47;
    public static final int ACTION_GUILD_RANKING = 48;
    public static final int ACTION_GUILD_SHOP = 49;
    public static final int ACTION_ELDER_WIZARD_VOID_BREACH = 50;
    /** Ceremonia de ascenso a Caballero Mágico Intermedio tras las primeras misiones. */
    public static final int ACTION_ELDER_WIZARD_ASCEND = 51;
    public static final int ACTION_FROG_INTERACT = 53;
    public static final int ACTION_FROG_CHAT = 54;
    public static final int ACTION_KAELEN_LEARN_DASH = 55;
    public static final int ACTION_KAELEN_DUEL = 56;
    public static final int ACTION_KAELEN_CHAT = 57;
    public static final int ACTION_STORY_RECRUIT = 58;
    public static final int ACTION_STORY_DISMISS = 59;
    /** Botón "Tienda" del Alquimista de Vega: abre SHOP_ALCHEMIST. */
    public static final int ACTION_ALCHEMIST_SHOP = 60;
    /** Trabajador de la base: ascender al siguiente rango de oficio (Tencs + material). */
    public static final int ACTION_WORKER_PROMOTE = 61;
    public static final int ACTION_TOMPER_TRIAL = 62;
    public static final int ACTION_TOMPER_BEAR = 63;
    public static final int ACTION_TOMPER_HEAL = 64;
    public static final int ACTION_TOMPER_CHAT = 65;
    /** Croaky / Tomper: entrar a la arena de su prueba de combate. */
    public static final int ACTION_FROG_START_TRIAL = 66;
    public static final int ACTION_TOMPER_START_TRIAL = 67;
    /** Encargo de accesorio a un maestro de Altair (Tomper, Croaky o Kaelen): abre su tienda. */
    public static final int ACTION_MASTER_COMMISSION = 68;

    public static final Type<NpcDialogueActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, "npc_dialogue_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcDialogueActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, NpcDialogueActionPayload::entityId,
                    ByteBufCodecs.VAR_INT, NpcDialogueActionPayload::actionType,
                    NpcDialogueActionPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NpcDialogueActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            Entity entity = player.serverLevel().getEntity(payload.entityId());
            if (entity == null || entity.distanceToSqr(player) > 64.0) {
                return;
            }

            if (entity instanceof AdventurerNpcEntity adventurer) {
                handleAdventurerAction(player, adventurer, payload.actionType());
            } else if (entity instanceof TownswomanNpcEntity townswoman) {
                handleTownswomanAction(player, townswoman, payload.actionType());
            } else if (entity instanceof Villager villager) {
                handleVillagerAction(player, villager, payload.actionType());
            } else if (entity instanceof GuildMasterNpcEntity guildMaster) {
                handleGuildMasterAction(player, guildMaster, payload.actionType());
            } else if (entity instanceof AliceNpcEntity alice) {
                handleAliceAction(player, alice, payload.actionType());
            } else if (entity instanceof RedfoxEntity redfox) {
                handleRedfoxAction(player, redfox, payload.actionType());
            } else if (entity instanceof MeguNpcEntity megu) {
                handleMeguAction(player, megu, payload.actionType());
            } else if (entity instanceof ReimuNpcEntity reimu) {
                handleReimuAction(player, reimu, payload.actionType());
            } else if (entity instanceof ElderWizardNpcEntity wizard) {
                handleElderWizardAction(player, wizard, payload.actionType());
            } else if (entity instanceof WorldTravelerNpcEntity traveler) {
                handleWorldTravelerAction(player, traveler, payload.actionType());
            } else if (entity instanceof MiraiCaptainNpcEntity mirai) {
                handleMiraiAction(player, mirai, payload.actionType());
            } else if (entity instanceof ShadowFrogNpcEntity frog) {
                handleShadowFrogAction(player, frog, payload.actionType());
            } else if (entity instanceof WindMasterNpcEntity kaelen) {
                handleWindMasterAction(player, kaelen, payload.actionType());
            } else if (entity instanceof com.pablo.tenseicraft.entities.ErikaEntity erika) {
                handleErikaAction(player, erika, payload.actionType());
            } else if (entity instanceof com.pablo.tenseicraft.entities.AlchemistNpcEntity alchemist) {
                handleAlchemistAction(player, alchemist, payload.actionType());
            } else if (entity instanceof com.pablo.tenseicraft.entities.TomperNpcEntity tomper) {
                handleTomperAction(player, tomper, payload.actionType());
            }
        });
    }

    private static void handleAlchemistAction(ServerPlayer player,
                                              com.pablo.tenseicraft.entities.AlchemistNpcEntity alchemist, int action) {
        ServerLevel level = player.serverLevel();
        switch (action) {
            case ACTION_ALCHEMIST_SHOP -> alchemist.openShop(player);
            case ACTION_CHAT -> {
                alchemist.addAffinity(player, 2);
                level.playSound(null, alchemist.getX(), alchemist.getY(), alchemist.getZ(),
                        SoundEvents.BREWING_STAND_BREW, SoundSource.NEUTRAL, 0.7F, 1.35F);
                level.sendParticles(ParticleTypes.WITCH,
                        alchemist.getX(), alchemist.getY() + 1.4, alchemist.getZ(), 6, 0.25, 0.25, 0.25, 0.02);
                alchemist.openDialogue(player, "tenseicraft.dialogue.alchemist.chat_" + (player.getRandom().nextInt(4) + 1));
            }
            case ACTION_GIFT -> {
                ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
                boolean rare = !held.isEmpty() && (held.is(Items.GHAST_TEAR) || held.is(Items.DRAGON_BREATH)
                        || held.is(Items.PHANTOM_MEMBRANE) || held.is(Items.RABBIT_FOOT)
                        || held.is(Items.GOLDEN_CARROT) || held.is(Items.TURTLE_SCUTE));
                boolean common = !held.isEmpty() && (held.is(Items.NETHER_WART) || held.is(Items.BLAZE_POWDER)
                        || held.is(Items.GLOWSTONE_DUST) || held.is(Items.REDSTONE) || held.is(Items.SUGAR)
                        || held.is(Items.GLISTERING_MELON_SLICE) || held.is(Items.SPIDER_EYE)
                        || held.is(Items.AMETHYST_SHARD) || held.is(Items.GLASS_BOTTLE));
                String reply;
                if (rare || common) {
                    if (!player.isCreative()) held.shrink(1);
                    alchemist.addAffinity(player, rare ? 12 : 6);
                    level.playSound(null, alchemist.getX(), alchemist.getY(), alchemist.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 1.4F);
                    level.sendParticles(ParticleTypes.HEART,
                            alchemist.getX(), alchemist.getY() + 1.3, alchemist.getZ(), 5, 0.3, 0.3, 0.3, 0.04);
                    reply = rare ? "tenseicraft.dialogue.alchemist.gift_high" : "tenseicraft.dialogue.alchemist.gift_standard";
                } else {
                    level.playSound(null, alchemist.getX(), alchemist.getY(), alchemist.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.1F);
                    reply = "tenseicraft.dialogue.alchemist.gift_other";
                }
                alchemist.openDialogue(player, reply);
            }
            default -> {
                // Acción no aplicable al Alquimista: se ignora
            }
        }
    }

    private static void handleShadowFrogAction(ServerPlayer player, ShadowFrogNpcEntity frog, int action) {
        var patron = com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron.CROAKY;
        if (action == ACTION_FROG_INTERACT) {
            frog.openDialogue(player, com.pablo.tenseicraft.quests.PatronFavorQuests.onInteract(player, patron));
        } else if (action == ACTION_FROG_START_TRIAL) {
            if (!com.pablo.tenseicraft.quests.PatronFavorQuests.startTrial(player, patron)) frog.openDialogue(player, null);
        } else if (action == ACTION_MASTER_COMMISSION) {
            PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(frog.getId(),
                    com.pablo.tenseicraft.economy.FactionShopCatalog.SHOP_CROAKY, frog.getDisplayName().getString()));
        } else if (action == ACTION_FROG_CHAT) {
            player.serverLevel().playSound(null, frog.getX(), frog.getY(), frog.getZ(),
                    SoundEvents.FROG_AMBIENT, SoundSource.NEUTRAL, 0.9F, 1.45F);
            frog.openDialogue(player, com.pablo.tenseicraft.quests.PatronFavorQuests.line(patron, "chat." + player.getRandom().nextInt(3)));
        }
    }

    private static void handleTomperAction(ServerPlayer player, com.pablo.tenseicraft.entities.TomperNpcEntity tomper, int action) {
        var patron = com.pablo.tenseicraft.world.arena.PatronArenaManager.Patron.TOMPER;
        if (action == ACTION_TOMPER_TRIAL) {
            tomper.openDialogue(player, com.pablo.tenseicraft.quests.PatronFavorQuests.onInteract(player, patron));
        } else if (action == ACTION_TOMPER_START_TRIAL) {
            if (!com.pablo.tenseicraft.quests.PatronFavorQuests.startTrial(player, patron)) tomper.openDialogue(player, null);
        } else if (action == ACTION_MASTER_COMMISSION) {
            PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(tomper.getId(),
                    com.pablo.tenseicraft.economy.FactionShopCatalog.SHOP_TOMPER, tomper.getDisplayName().getString()));
        } else if (action == ACTION_TOMPER_HEAL) {
            tomper.handleDialogueHeal(player);
        } else if (action == ACTION_TOMPER_CHAT || action == ACTION_CHAT) {
            tomper.handleDialogueChat(player);
        }
    }

    private static void handleWindMasterAction(ServerPlayer player, WindMasterNpcEntity kaelen, int action) {
        if (action == ACTION_KAELEN_LEARN_DASH) {
            if (kaelen.teachDash(player)) {
                kaelen.openDialogue(player, Component.translatable("tenseicraft.npc.wind_master.skill_learned_1").getString());
            } else {
                kaelen.openDialogue(player, null);
            }
        } else if (action == ACTION_KAELEN_DUEL) {
            kaelen.triggerRematch(player);
        } else if (action == ACTION_MASTER_COMMISSION) {
            PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(kaelen.getId(),
                    com.pablo.tenseicraft.economy.FactionShopCatalog.SHOP_KAELEN, kaelen.getDisplayName().getString()));
        } else if (action == ACTION_CHAT || action == ACTION_KAELEN_CHAT) {
            if (kaelen.canChatDaily(player)) {
                kaelen.recordChatDaily(player);
                int gain = 3 + player.getRandom().nextInt(3); // +3..+5
                kaelen.addAffinity(player, gain);
                NpcSocialManager.spawnAffinityEffects(kaelen, false);
                player.serverLevel().playSound(null, kaelen.getX(), kaelen.getY(), kaelen.getZ(),
                        SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.85F, 1.15F);
                String line = Component.translatable("tenseicraft.social.kaelen.chat." + player.getRandom().nextInt(3)).getString();
                kaelen.openDialogue(player, line);
            } else {
                kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.chat_cooldown").getString());
            }
        } else if (action == ACTION_GIFT) {
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (held.isEmpty()) {
                kaelen.openDialogue(player, Component.translatable("tenseicraft.social.gift_empty").getString());
                return;
            }
            com.pablo.tenseicraft.entities.StoryCompanion.GiftReaction react =
                    com.pablo.tenseicraft.entities.StoryCompanion.evaluateKaelenGift(held);
            if (!player.isCreative()) held.shrink(1);
            switch (react) {
                case LOVED -> {
                    kaelen.addAffinity(player, 8);
                    NpcSocialManager.spawnAffinityEffects(kaelen, true);
                    player.serverLevel().playSound(null, kaelen.getX(), kaelen.getY(), kaelen.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7F, 1.3F);
                    kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.gift_loved").getString());
                }
                case DISLIKED -> {
                    kaelen.addAffinity(player, -5);
                    player.serverLevel().playSound(null, kaelen.getX(), kaelen.getY(), kaelen.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 0.9F);
                    kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.gift_disliked").getString());
                }
                default -> {
                    kaelen.addAffinity(player, 2);
                    NpcSocialManager.spawnAffinityEffects(kaelen, false);
                    kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.gift_neutral").getString());
                }
            }
        } else if (action == ACTION_STORY_RECRUIT) {
            if (kaelen.getAffinity(player) < com.pablo.tenseicraft.entities.StoryCompanion.RECRUIT_AFFINITY_THRESHOLD) {
                kaelen.openDialogue(player, Component.translatable("tenseicraft.story_companion.need_affinity").getString());
            } else if (!kaelen.recruitCompanion(player)) {
                kaelen.openDialogue(player, Component.translatable("tenseicraft.dialogue.adventurer.hire_party_full").getString());
            } else {
                player.serverLevel().playSound(null, kaelen.getX(), kaelen.getY(), kaelen.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.2F);
                kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.recruited").getString());
            }
        } else if (action == ACTION_STORY_DISMISS) {
            if (kaelen.isRecruitedBy(player)) {
                kaelen.dismissCompanion(player);
                kaelen.openDialogue(player, Component.translatable("tenseicraft.social.kaelen.dismissed").getString());
            }
        }
    }

    private static void handleErikaAction(ServerPlayer player, com.pablo.tenseicraft.entities.ErikaEntity erika, int action) {
        if (action == ACTION_CHAT) {
            if (erika.canChatDaily(player)) {
                erika.recordChatDaily(player);
                int gain = 3 + player.getRandom().nextInt(3); // +3..+5
                erika.addAffinity(player, gain);
                NpcSocialManager.spawnAffinityEffects(erika, false);
                player.serverLevel().playSound(null, erika.getX(), erika.getY(), erika.getZ(),
                        SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.85F, 1.2F);
                String line = Component.translatable("tenseicraft.social.erika.chat." + player.getRandom().nextInt(3)).getString();
                erika.openDialogue(player, line);
            } else {
                erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.chat_cooldown").getString());
            }
        } else if (action == ACTION_GIFT) {
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (held.isEmpty()) {
                erika.openDialogue(player, Component.translatable("tenseicraft.social.gift_empty").getString());
                return;
            }
            com.pablo.tenseicraft.entities.StoryCompanion.GiftReaction react =
                    com.pablo.tenseicraft.entities.StoryCompanion.evaluateErikaGift(held);
            if (!player.isCreative()) held.shrink(1);
            switch (react) {
                case LOVED -> {
                    erika.addAffinity(player, 8);
                    NpcSocialManager.spawnAffinityEffects(erika, true);
                    player.serverLevel().playSound(null, erika.getX(), erika.getY(), erika.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7F, 1.35F);
                    erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.gift_loved").getString());
                }
                case FLOWER_TSUNDERE -> {
                    erika.addAffinity(player, -5);
                    com.pablo.tenseicraft.entities.StoryCompanion.triggerErikaTsundereSlap(erika, player);
                    player.sendSystemMessage(Component.translatable("tenseicraft.social.erika.gift_flower_tsundere")
                            .withStyle(ChatFormatting.RED));
                    erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.gift_flower_tsundere").getString());
                }
                case DISLIKED -> {
                    erika.addAffinity(player, -5);
                    player.serverLevel().playSound(null, erika.getX(), erika.getY(), erika.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 0.9F);
                    erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.gift_disliked").getString());
                }
                default -> {
                    erika.addAffinity(player, 2);
                    NpcSocialManager.spawnAffinityEffects(erika, false);
                    erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.gift_neutral").getString());
                }
            }
        } else if (action == ACTION_STORY_RECRUIT) {
            if (erika.getAffinity(player) < com.pablo.tenseicraft.entities.StoryCompanion.RECRUIT_AFFINITY_THRESHOLD) {
                erika.openDialogue(player, Component.translatable("tenseicraft.story_companion.need_affinity").getString());
            } else if (!erika.recruitCompanion(player)) {
                erika.openDialogue(player, Component.translatable("tenseicraft.dialogue.adventurer.hire_party_full").getString());
            } else {
                player.serverLevel().playSound(null, erika.getX(), erika.getY(), erika.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.25F);
                erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.recruited").getString());
            }
        } else if (action == ACTION_STORY_DISMISS) {
            if (erika.isRecruitedBy(player)) {
                erika.dismissCompanion(player);
                erika.openDialogue(player, Component.translatable("tenseicraft.social.erika.dismissed").getString());
            }
        }
    }

    private static void handleAdventurerAction(ServerPlayer player, AdventurerNpcEntity adventurer, int action) {
        String npcName = adventurer.hasCustomName() ? adventurer.getCustomName().getString() : "entity.tenseicraft.adventurer_npc";
        String playerName = player.getName().getString();
        int currentAffinity = adventurer.getAffinity(player);
        AdventurerRank rank = adventurer.getRank();

        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                if (adventurer.hasPendingFriendshipEvent(player)) {
                    adventurer.setEternalComrade(true);
                    adventurer.setStance(CompanionStance.FOLLOW);
                    com.pablo.tenseicraft.party.PartyManager.addCompanion(player, adventurer, true);
                    player.serverLevel().playSound(null, adventurer.getX(), adventurer.getY(), adventurer.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                    if (player.serverLevel() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.HEART, adventurer.getX(), adventurer.getY() + 1.5, adventurer.getZ(), 15, 0.4, 0.4, 0.4, 0.1);
                        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, adventurer.getX(), adventurer.getY() + 1.0, adventurer.getZ(), 25, 0.4, 0.5, 0.4, 0.1);
                    }
                    responseDialogue = "tenseicraft.dialogue.adventurer.eternal_comrade";
                    player.sendSystemMessage(Component.translatable("tenseicraft.social.eternal_comrade_unlocked"));
                } else {
                    boolean canChat = adventurer.canChat(player);
                    if (canChat) {
                        adventurer.recordChat(player);
                        adventurer.addAffinity(player, 3);
                        currentAffinity = adventurer.getAffinity(player);
                        NpcSocialManager.spawnAffinityEffects(adventurer, false);
                    }
                    responseDialogue = NpcSocialManager.getChatDialogue("adventurer", currentAffinity, rank, npcName, playerName);
                }
            }
            case ACTION_GIFT -> {
                ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND);
                NpcSocialManager.GiftResult result = NpcSocialManager.evaluateGift(heldItem, adventurer.getGiftPersonalityId(), true);
                if (result.affinityGain() > 0 && !heldItem.isEmpty()) {
                    if (!player.isCreative()) {
                        heldItem.shrink(1);
                    }
                    adventurer.addAffinity(player, result.affinityGain());
                    currentAffinity = adventurer.getAffinity(player);
                    NpcSocialManager.spawnAffinityEffects(adventurer, result.isLoved());
                } else {
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
                responseDialogue = result.responseDialogue();
            }
            case ACTION_HIRE -> {
                PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                if (rpgData != null && rpgData.getReputationTier() == ReputationTier.PUBLIC_ENEMY) {
                    responseDialogue = "tenseicraft.dialogue.adventurer.hire_public_enemy";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (adventurer.isHired() && !adventurer.isHiredBy(player)) {
                    responseDialogue = "tenseicraft.dialogue.adventurer.hire_already_hired";
                } else if (!adventurer.isHiredBy(player)
                        && !com.pablo.tenseicraft.party.PartyManager.hasRoomForCompanion(player, false)) {
                    responseDialogue = "tenseicraft.dialogue.adventurer.hire_party_full";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else {
                    int hireCost = adventurer.getHireCost();
                    long emeraldCount = countEmeralds(player);
                    if (emeraldCount < hireCost && !player.isCreative()) {
                        responseDialogue = OpenNpcDialoguePayload.encodeText(
                                hireCost == 1 ? "tenseicraft.dialogue.adventurer.hire_no_emeralds_one" : "tenseicraft.dialogue.adventurer.hire_no_emeralds_many",
                                hireCost,
                                adventurer.getRank().getName()
                        );
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                    } else {
                        consumeEmeralds(player, hireCost);

                        adventurer.hirePaid(player); // 1 día Minecraft, renovación automática cobrando del monedero
                        com.pablo.tenseicraft.party.PartyManager.addCompanion(player, adventurer, false);
                        adventurer.addAffinity(player, 5);
                        currentAffinity = adventurer.getAffinity(player);

                        ModAdvancements.award(player, ModAdvancements.HIRE_ADVENTURER);

                        NpcSocialManager.spawnAffinityEffects(adventurer, true);
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0F, 1.0F);

                        // Hero bonus dialogue vs standard
                        if (rpgData != null && rpgData.getReputationTier() == ReputationTier.HERO_LEGENDARY) {
                            responseDialogue = "tenseicraft.dialogue.adventurer.hire_hero";
                        } else {
                            responseDialogue = "tenseicraft.dialogue.adventurer.hire_standard";
                        }

                        player.sendSystemMessage(Component.translatable("tenseicraft.social.hired_broadcast", adventurer.getDisplayName()).withStyle(ChatFormatting.BOLD));
                    }
                }
            }
            case ACTION_TOGGLE_STAY -> {
                if (adventurer.isHiredBy(player)) {
                    boolean nowStaying = adventurer.toggleStaying();
                    if (nowStaying) {
                        responseDialogue = "tenseicraft.dialogue.adventurer.stay_guard";
                    } else {
                        responseDialogue = "tenseicraft.dialogue.adventurer.stay_follow";
                    }
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                }
            }
            case ACTION_DISMISS -> {
                if (adventurer.isHiredBy(player)) {
                    adventurer.dismissContract();
                    responseDialogue = "tenseicraft.dialogue.adventurer.dismiss";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
            }
            case ACTION_STANCE_FOLLOW -> {
                if (adventurer.isHiredBy(player)) {
                    adventurer.setStance(CompanionStance.FOLLOW);
                    responseDialogue = "tenseicraft.dialogue.adventurer.stance_follow";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                }
            }
            case ACTION_STANCE_BASE -> {
                if (adventurer.isHiredBy(player)) {
                    adventurer.setHomeBasePos(adventurer.blockPosition());
                    adventurer.setStance(CompanionStance.WANDER_BASE);
                    responseDialogue = "tenseicraft.dialogue.adventurer.stance_base";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                }
            }
            case ACTION_STANCE_GUARD -> {
                if (adventurer.isHiredBy(player)) {
                    adventurer.setStance(CompanionStance.STAY_GUARD);
                    responseDialogue = "tenseicraft.dialogue.adventurer.stance_guard";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                }
            }
            case ACTION_OPEN_COMPANION_INVENTORY -> {
                if (adventurer.isHiredBy(player)) {
                    adventurer.openCompanionInventory(player);
                    return;
                }
            }
        }

        // Send back updated payload to keep dialogue screen open with live state
        long remainingTicks = adventurer.getHireRemainingTicks(player.level().getGameTime());
        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                adventurer.getId(),
                npcName,
                "adventurer",
                adventurer.getSkinVariant(),
                rank.getIndex(),
                currentAffinity,
                adventurer.isHired(),
                adventurer.isHiredBy(player),
                remainingTicks,
                adventurer.isStaying(),
                0,
                false,
                0,
                adventurer.isEternalComrade(),
                adventurer.getStance().getId(),
                adventurer.isReadyToAscend(),
                responseDialogue
        ));
    }

    private static void handleTownswomanAction(ServerPlayer player, TownswomanNpcEntity townswoman, int action) {
        String npcName = townswoman.hasCustomName() ? townswoman.getCustomName().getString() : "entity.tenseicraft.townswoman_npc";
        String playerName = player.getName().getString();
        int currentAffinity = townswoman.getAffinity(player);
        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                boolean canChat = townswoman.canChat(player);
                if (canChat) {
                    townswoman.recordChat(player);
                    townswoman.addAffinity(player, 3);
                    currentAffinity = townswoman.getAffinity(player);
                    NpcSocialManager.spawnAffinityEffects(townswoman, false);
                }
                responseDialogue = NpcSocialManager.getChatDialogue("townswoman", currentAffinity, AdventurerRank.F, npcName, playerName);
            }
            case ACTION_GIFT -> {
                ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND);
                NpcSocialManager.GiftResult result = NpcSocialManager.evaluateGift(heldItem, false);
                if (result.affinityGain() > 0 && !heldItem.isEmpty()) {
                    if (!player.isCreative()) {
                        heldItem.shrink(1);
                    }
                    townswoman.addAffinity(player, result.affinityGain());
                    currentAffinity = townswoman.getAffinity(player);
                    NpcSocialManager.spawnAffinityEffects(townswoman, result.isLoved());
                } else {
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
                responseDialogue = result.responseDialogue();
            }
            case ACTION_HIRE_WORKER -> {
                final int hireCost = 5;
                if (townswoman.isHiredWorker() && !townswoman.isHiredBy(player)) {
                    responseDialogue = "tenseicraft.dialogue.townswoman.hire_already_hired";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else if (!townswoman.isHiredWorker()) {
                    long tencs = countEmeralds(player);
                    if (tencs < hireCost && !player.isCreative()) {
                        responseDialogue = "tenseicraft.dialogue.townswoman.hire_no_tencs";
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    } else {
                        consumeEmeralds(player, hireCost);
                        townswoman.hireAsWorker(player);
                        townswoman.addAffinity(player, 5);
                        currentAffinity = townswoman.getAffinity(player);
                        NpcSocialManager.spawnAffinityEffects(townswoman, true);
                        responseDialogue = "tenseicraft.dialogue.townswoman.hire_success";
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                    }
                }
            }
            case ACTION_ARRIVE_BASE -> {
                if (townswoman.isHiredBy(player) && townswoman.getWorkerStatus() == TownswomanNpcEntity.WorkerStatus.ESCORTING) {
                    townswoman.arrivedAtBase(player);
                    ItemStack cane = OverseerCaneItem.createCaneForWorker(townswoman);
                    if (!player.getInventory().add(cane)) {
                        player.drop(cane, false);
                    }
                    OverseerCaneItem.sendSetupGuide(player);
                    responseDialogue = "tenseicraft.dialogue.townswoman.arrive_base";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.2F);
                }
            }
            case ACTION_EDIT_WORK -> {
                if (townswoman.isHiredBy(player)) {
                    ItemStack cane = OverseerCaneItem.createCaneForWorker(townswoman, true);
                    if (!player.getInventory().add(cane)) {
                        player.drop(cane, false);
                    }
                    responseDialogue = "tenseicraft.dialogue.townswoman.edit_work";
                    player.sendSystemMessage(Component.translatable("tenseicraft.worker.edit_cane_received", townswoman.getDisplayName()).withStyle(ChatFormatting.AQUA));
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.2F);
                }
            }
            case ACTION_DISMISS_WORKER -> {
                if (townswoman.isHiredBy(player)) {
                    townswoman.dismissWorkerContract(player, "tenseicraft.worker.dismiss_reason.voluntary");
                    responseDialogue = "tenseicraft.dialogue.townswoman.dismiss";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
            }
            case ACTION_OPEN_WORKER_INVENTORY -> {
                if (townswoman.isHiredBy(player)) {
                    townswoman.openWorkerInventory(player);
                    return; // Container screen opened, skip resending dialogue packet
                }
            }
            case ACTION_WORKER_PROMOTE -> {
                if (townswoman.isHiredBy(player)) {
                    responseDialogue = promoteWorker(player, townswoman);
                }
            }
            case ACTION_DEVOTION_PACT -> {
                if (townswoman.isHiredBy(player) && !townswoman.isDevoted()) {
                    if (townswoman.getAffinity(player) >= 100) {
                        townswoman.setDevoted(true);
                        townswoman.setVassalRank(1);

                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
                        player.serverLevel().playSound(null, townswoman.getX(), townswoman.getY(), townswoman.getZ(),
                                SoundEvents.TOTEM_USE, SoundSource.NEUTRAL, 0.8F, 1.1F);

                        if (player.serverLevel() instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, townswoman.getX(), townswoman.getY() + 1.0, townswoman.getZ(), 30, 0.4, 0.6, 0.4, 0.2);
                            sl.sendParticles(ParticleTypes.HEART, townswoman.getX(), townswoman.getY() + 1.5, townswoman.getZ(), 10, 0.4, 0.4, 0.4, 0.0);
                        }

                        player.sendSystemMessage(Component.translatable("tenseicraft.worker.devotion_pact_broadcast", townswoman.getDisplayName()).withStyle(ChatFormatting.GOLD));

                        responseDialogue = "tenseicraft.dialogue.townswoman.devotion_accepted";
                    } else {
                        responseDialogue = "tenseicraft.dialogue.townswoman.devotion_low_affinity";
                    }
                }
            }
            case ACTION_MANA_BAPTISM -> {
                if (townswoman.isHiredBy(player) && townswoman.isDevoted()) {
                    if (townswoman.getVassalRank() >= 4) {
                        responseDialogue = "tenseicraft.dialogue.townswoman.baptism_max";
                    } else {
                        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
                        float requiredMana = 50.0F;
                        if (rpgData != null && rpgData.consumeMana(player, requiredMana)) {
                            PacketDistributor.sendToPlayer(player, new SyncManaPayload(rpgData.getCurrentMana(player), rpgData.getMaxMana(player)));

                            townswoman.promoteVassalRank();

                            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 0.8F);
                            player.serverLevel().playSound(null, townswoman.getX(), townswoman.getY(), townswoman.getZ(),
                                    SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 1.0F, 1.3F);

                            if (player.serverLevel() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.ENCHANTED_HIT, townswoman.getX(), townswoman.getY() + 1.2, townswoman.getZ(), 25, 0.4, 0.6, 0.4, 0.15);
                                sl.sendParticles(ParticleTypes.SOUL, townswoman.getX(), townswoman.getY() + 1.0, townswoman.getZ(), 15, 0.3, 0.5, 0.3, 0.05);
                            }

                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.worker.mana_baptism_broadcast",
                                    townswoman.getDisplayName(),
                                    Component.translatable("tenseicraft.vassal.rank." + townswoman.getVassalRank())
                            ).withStyle(ChatFormatting.AQUA));

                            responseDialogue = "tenseicraft.dialogue.townswoman.baptism_success";
                        } else {
                            responseDialogue = "tenseicraft.dialogue.townswoman.baptism_no_mana";
                            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                        }
                    }
                }
            }
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                townswoman.getId(),
                npcName,
                "townswoman",
                townswoman.getSkinVariant(),
                0,
                currentAffinity,
                townswoman.isHiredWorker(),
                townswoman.isHiredBy(player),
                0,
                false,
                townswoman.getWorkerStatus().ordinal(),
                townswoman.isDevoted(),
                townswoman.getVassalRank(),
                false,
                0,
                false,
                responseDialogue
        ));
    }

    /** Cobra el ascenso (Tencs + material del rango) y sube de rango al trabajador. Devuelve la clave de respuesta. */
    private static String promoteWorker(ServerPlayer player, TownswomanNpcEntity worker) {
        if (!worker.isReadyToPromote()) {
            return "tenseicraft.dialogue.townswoman.promote_not_ready";
        }
        int rank = worker.getWorkerRank();
        long tencs = com.pablo.tenseicraft.worker.WorkerProgress.promotionTencs(rank);
        net.minecraft.world.item.Item mat = com.pablo.tenseicraft.worker.WorkerProgress.promotionItem(rank);
        int matCount = com.pablo.tenseicraft.worker.WorkerProgress.promotionItemCount(rank);
        if (!player.isCreative()) {
            int have = 0;
            for (ItemStack st : player.getInventory().items) {
                if (!st.isEmpty() && st.is(mat)) have += st.getCount();
            }
            if (have < matCount || !TencEconomyHelper.canAfford(player, tencs)) {
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                player.displayClientMessage(Component.translatable("tenseicraft.worker.promote_missing",
                        com.pablo.tenseicraft.items.WantedPosterItem.formatTencs(tencs), matCount, new ItemStack(mat).getHoverName()), true);
                return "tenseicraft.dialogue.townswoman.promote_missing";
            }
            if (!TencEconomyHelper.spend(player, tencs)) {
                return "tenseicraft.dialogue.townswoman.promote_missing";
            }
            int left = matCount;
            for (ItemStack st : player.getInventory().items) {
                if (left <= 0) break;
                if (!st.isEmpty() && st.is(mat)) {
                    int take = Math.min(left, st.getCount());
                    st.shrink(take);
                    left -= take;
                }
            }
        }
        worker.promoteWorkerRank();
        player.serverLevel().playSound(null, worker.getX(), worker.getY(), worker.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.NEUTRAL, 0.9F, 1.1F);
        if (player.serverLevel() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, worker.getX(), worker.getY() + 1.0, worker.getZ(), 25, 0.4, 0.6, 0.4, 0.15);
        }
        player.displayClientMessage(Component.translatable("tenseicraft.worker.promoted",
                worker.getDisplayName(), com.pablo.tenseicraft.worker.WorkerProgress.rankName(worker.getWorkerRank())), true);
        return "tenseicraft.dialogue.townswoman.promote_success";
    }

    private static long countEmeralds(Player player) {
        return TencEconomyHelper.getEffectiveBalance(player);
    }

    private static void consumeEmeralds(Player player, int amount) {
        if (player instanceof ServerPlayer serverPlayer) {
            TencEconomyHelper.spend(serverPlayer, amount);
        }
    }

    private static void handleVillagerAction(ServerPlayer player, Villager villager, int action) {
        String villagerName = villager.hasCustomName() ? villager.getCustomName().getString() : "entity.minecraft.villager";
        String playerName = player.getName().getString();
        String affKey = "RpgAffinity_" + player.getUUID();
        int currentAffinity = villager.getPersistentData().getInt(affKey);
        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                String chatKey = "RpgLastChat_" + player.getUUID();
                long lastChat = villager.getPersistentData().getLong(chatKey);
                long now = player.level().getGameTime();

                if (now - lastChat >= 2400L) { // 2 minutes cooldown
                    villager.getPersistentData().putLong(chatKey, now);
                    currentAffinity = Math.min(100, currentAffinity + 3);
                    villager.getPersistentData().putInt(affKey, currentAffinity);
                    NpcSocialManager.spawnAffinityEffects(villager, false);
                }
                responseDialogue = NpcSocialManager.getChatDialogue("villager", currentAffinity, AdventurerRank.F, villagerName, playerName);
            }
            case ACTION_GIFT -> {
                ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND);
                NpcSocialManager.GiftResult result = NpcSocialManager.evaluateGift(heldItem, false);
                if (result.affinityGain() > 0 && !heldItem.isEmpty()) {
                    if (!player.isCreative()) {
                        heldItem.shrink(1);
                    }
                    currentAffinity = Math.min(100, currentAffinity + result.affinityGain());
                    villager.getPersistentData().putInt(affKey, currentAffinity);
                    NpcSocialManager.spawnAffinityEffects(villager, result.isLoved());
                } else {
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
                responseDialogue = result.responseDialogue();
            }
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                villager.getId(),
                villagerName,
                "villager",
                0,
                0,
                currentAffinity,
                false,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static void handleGuildMasterAction(ServerPlayer player, GuildMasterNpcEntity guildMaster, int action) {
        String masterName = guildMaster.hasCustomName() ? guildMaster.getCustomName().getString() : "entity.tenseicraft.guild_master";
        String playerName = player.getName().getString();
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                GreekGod god = rpgData.getPatronGod();
                String godKey = (god != null) ? ("tenseicraft.god." + god.getId() + ".name") : "tenseicraft.dialogue.guild.olympian_god";
                if (rpgData.getReputationScore() < 0) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_criminal", godKey);
                } else if (!rpgData.isGuildRegistered()) {
                    responseDialogue = "tenseicraft.dialogue.guild.chat_unregistered";
                } else if (!rpgData.hasReceivedAdventurerCard()) {
                    rpgData.setReceivedAdventurerCard(true);
                    ModNetworking.syncToPlayer(player);

                    ItemStack card = AdventurerCardItem.createPlayerCard(player, rpgData);
                    if (!player.getInventory().add(card)) {
                        player.drop(card, false);
                    }

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            guildMaster.getX(), guildMaster.getY() + 1.2, guildMaster.getZ(), 15, 0.4, 0.4, 0.4, 0.05);

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_card_given", playerName);
                } else if (!rpgData.hasDivineBlessingUnlocked()) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_no_blessing", playerName);
                } else if (rpgData.needsGuildExam()) {
                    String nextRankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", rpgData.getRank().getNextRank().getName());
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_exam_needed",
                            playerName, rpgData.getCurrentMilestoneCap(), nextRankSub);
                } else if (rpgData.isAtMilestoneCap()) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_milestone_cap",
                            rpgData.getCurrentMilestoneCap(), playerName, godKey);
                } else {
                    String nextRankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", rpgData.getRank().getNextRank().getName());
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.chat_progress",
                            godKey, playerName, nextRankSub, rpgData.getCurrentMilestoneCap(), rpgData.getRpgLevel());
                }
            }
            case ACTION_REGISTER_GUILD -> {
                if (rpgData.getReputationScore() < 0) {
                    responseDialogue = "tenseicraft.dialogue.guild.register_rejected";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (rpgData.isGuildRegistered()) {
                    String rankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", rpgData.getRank().getName());
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.already_registered", rankSub);
                } else {
                    AdventurerRank currentRank = rpgData.getRank();
                    rpgData.setGuildRegistered(true);
                    rpgData.setReceivedAdventurerCard(true);
                    ModNetworking.syncToPlayer(player);
                    QuestEvents.syncMainQuests(player, true);
                    ModNetworking.syncQuestsToPlayer(player);

                    // Deliver official Adventurer Card
                    ItemStack card = AdventurerCardItem.createPlayerCard(player, rpgData);
                    if (!player.getInventory().add(card)) {
                        player.drop(card, false);
                    }

                    // Deliver Patchouli Guide Book if available
                    ItemStack guideBook = PatchouliCompat.getGuideBookStack();
                    if (!guideBook.isEmpty()) {
                        if (!player.getInventory().add(guideBook)) {
                            player.drop(guideBook, false);
                        }
                    }

                    ModAdvancements.award(player, ModAdvancements.FIND_GUILD);

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.0F);

                    player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            guildMaster.getX(), guildMaster.getY() + 1.2, guildMaster.getZ(), 15, 0.4, 0.4, 0.4, 0.05);
                    player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.4, 0.3, 0.1);

                    player.sendSystemMessage(Component.translatable("tenseicraft.guild.register.welcome"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.guild.register.rank", currentRank.getBadge()));
                    player.sendSystemMessage(Component.translatable("tenseicraft.guild.register.card"));

                    if (currentRank.getIndex() > AdventurerRank.F.getIndex()) {
                        String rankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", currentRank.getName());
                        responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.register_high_rank", playerName, rankSub);
                    } else {
                        responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.register_rank_f", playerName);
                    }
                }
            }
            case ACTION_GUILD_ASCEND -> {
                GreekGod god = rpgData.getPatronGod();
                String godKey = (god != null) ? ("tenseicraft.god." + god.getId() + ".name") : "tenseicraft.dialogue.guild.your_god";
                if (!rpgData.isGuildRegistered()) {
                    responseDialogue = "tenseicraft.dialogue.guild.ascend_not_registered";
                } else if (rpgData.getRank().isMaxRank()) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.ascend_max_rank", godKey);
                } else {
                    int reqLevel = rpgData.getCurrentMilestoneCap();
                    if (rpgData.getRpgLevel() < reqLevel) {
                        responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.ascend_level_low",
                                reqLevel, rpgData.getRpgLevel(), godKey);
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                    } else if (rpgData.needsGuildExam()) {
                        // Examen de Ascenso: el Maestro lleva al aventurero al Coliseo del Gremio
                        if (com.pablo.tenseicraft.guild.GuildExamManager.tryStart(player)) {
                            return;
                        }
                        int wait = com.pablo.tenseicraft.guild.GuildExamManager.retrySecondsLeft(player);
                        responseDialogue = wait > 0
                                ? OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.exam_retry", wait)
                                : "tenseicraft.dialogue.guild.exam_unavailable";
                    } else {
                        String nextRankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", rpgData.getRank().getNextRank().getName());
                        responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.ascend_ready",
                                reqLevel, godKey, nextRankSub);
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                    }
                }
            }
            case ACTION_GUILD_RANKING -> {
                com.pablo.tenseicraft.guild.GuildRanking.openFor(player);
                return;
            }
            case ACTION_GUILD_SHOP -> {
                if (!rpgData.isGuildRegistered()) {
                    responseDialogue = "tenseicraft.dialogue.guild.ascend_not_registered";
                } else {
                    PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(
                            guildMaster.getId(), com.pablo.tenseicraft.economy.FactionShopCatalog.SHOP_ADVENTURERS_GUILD, masterName));
                    return;
                }
            }
            case ACTION_GUILD_ASCEND_COMPANION -> {
                List<AdventurerNpcEntity> readyComps = player.serverLevel().getEntitiesOfClass(
                        AdventurerNpcEntity.class,
                        player.getBoundingBox().inflate(16),
                        adv -> adv.isHiredBy(player) && adv.isReadyToAscend()
                );
                if (!readyComps.isEmpty()) {
                    AdventurerNpcEntity comp = readyComps.get(0);
                    String compKey = comp.hasCustomName() ? comp.getCustomName().getString() : "tenseicraft.dialogue.guild.your_comrade";
                    comp.ascendRank();
                    AdventurerRank newRank = comp.getRank();

                    player.serverLevel().playSound(null, guildMaster.getX(), guildMaster.getY(), guildMaster.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.serverLevel().playSound(null, comp.getX(), comp.getY(), comp.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);

                    String newRankSub = OpenNpcDialoguePayload.encodeSub("tenseicraft.rank.badge", newRank.getName());
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.guild.companion_ascended",
                            playerName, compKey, newRankSub);
                    player.sendSystemMessage(Component.translatable("tenseicraft.guild.companion_ascended", comp.getDisplayName(), newRank.getBadge()));
                } else {
                    responseDialogue = "tenseicraft.dialogue.guild.companion_not_ready";
                }
            }
        }

        List<AdventurerNpcEntity> companions = player.serverLevel().getEntitiesOfClass(
                AdventurerNpcEntity.class,
                player.getBoundingBox().inflate(16),
                adv -> adv.isHiredBy(player) && adv.isReadyToAscend()
        );
        boolean anyReady = !companions.isEmpty();

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                guildMaster.getId(),
                masterName,
                "guild_master",
                0,
                rpgData.getRank().getIndex(),
                50,
                rpgData.isGuildRegistered(),
                false,
                0L,
                false,
                0,
                false,
                0,
                false,
                0,
                anyReady,
                responseDialogue
        ));
    }

    private static void handleAliceAction(ServerPlayer player, AliceNpcEntity alice, int action) {
        String playerName = player.getName().getString();
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        ModAdvancements.award(player, ModAdvancements.MEET_ALICE);

        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                ItemStack sword = findSpiritualSword(player);
                if (rpgData.isPrimordialFuryTrained()) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_primordial_trained", playerName);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                } else if (rpgData.isAliceSentToRedfox()) {
                    responseDialogue = "tenseicraft.dialogue.alice.chat_sent_redfox";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                } else if (rpgData.isSwordRejectionTriggered()) {
                    rpgData.setAliceSentToRedfox(true);
                    ModNetworking.syncToPlayer(player);
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_sword_rejected", playerName);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.05F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.0, player.getZ(), 35, 0.5, 0.7, 0.5, 0.05);
                    player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.1, player.getZ(), 25, 0.4, 0.6, 0.4, 0.08);
                } else if (sword != null && SpiritualSwordItem.isFirstReleaseUnlocked(sword)) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_release_unlocked", playerName);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.2F);
                } else if (sword != null && SpiritualSwordItem.getAffinity(sword) >= 100) {
                    SpiritualSwordItem.setTrialReady(sword, true);
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_trial_ready", playerName);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.4, 0.6, 0.4, 0.2);
                } else if (sword != null && SpiritualSwordItem.isSoulBound(sword)) {
                    int affinity = SpiritualSwordItem.getAffinity(sword);
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_affinity_progress", affinity);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (sword != null) {
                    responseDialogue = "tenseicraft.dialogue.alice.chat_unbound_sword";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.chat_greeting", playerName);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                }
            }
            case ACTION_ALICE_START_COMBAT_TRIAL -> {
                if (rpgData.getRank().getIndex() < AdventurerRank.D.getIndex()) {
                    responseDialogue = "tenseicraft.npc.alice.dialogue.rank_d_required";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else {
                    BetweenWorldsDimensionEvents.startAliceCombatTrial(player);
                    return; // Teletransporta directo a Between Worlds sin reabrir el diálogo
                }
            }
            case ACTION_ALICE_START_REDFOX_TRIAL -> {
                if (!rpgData.isAliceCombatTrialCompleted()) {
                    responseDialogue = "tenseicraft.npc.alice.dialogue.trial1_intro";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else {
                    BetweenWorldsDimensionEvents.startRedfoxCombatTrial(player);
                    return;
                }
            }
            case ACTION_ALICE_START_QUEST -> {
                if (rpgData.getRank().getIndex() < AdventurerRank.D.getIndex()) {
                    responseDialogue = "tenseicraft.npc.alice.dialogue.rank_d_required";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    break;
                }
                if (!rpgData.isAliceCombatTrialCompleted()) {
                    responseDialogue = "tenseicraft.npc.alice.dialogue.trial1_intro";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    break;
                }
                rpgData.setAliceQuestActive(true);
                rpgData.setAliceDMonstersKilled(0);
                rpgData.setAliceQuestCompleted(false);
                ModNetworking.syncToPlayer(player);

                PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (questData != null) {
                    questData.acceptQuest("alice_spiritual_trial");
                    ModNetworking.sendQuestToast(player, "tenseicraft.quest.alice_trial.title", "0/5", false);
                    ModNetworking.syncQuestsToPlayer(player);
                }

                responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.quest_started", playerName);
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
            }
            case ACTION_ALICE_CLAIM_REWARD -> {
                if (rpgData.isAliceQuestCompleted() && !rpgData.hasReceivedSpiritualSword()) {
                    rpgData.unlockSkill("magic_affinity"); // Despierta la afinidad espiritual del jugador
                    rpgData.setReceivedSpiritualSword(true);
                    ModNetworking.syncToPlayer(player);

                    boolean claimedFromQuest = false;
                    PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                    if (questData != null) {
                        claimedFromQuest = questData.claimReward("alice_spiritual_trial", player);
                        ModNetworking.syncQuestsToPlayer(player);
                    }

                    // Entregar Espada Espiritual solo si no vino ya de la recompensa de la misión
                    if (!claimedFromQuest) {
                        rpgData.addFactionStanding(FactionType.SPIRITUAL_REAPERS, 25);
                        ModNetworking.syncToPlayer(player);
                        ItemStack sword = new ItemStack(ModItems.SPIRITUAL_SWORD.get());
                        if (!player.addItem(sword)) {
                            player.drop(sword, false);
                        }
                    }

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);

                    ModAdvancements.award(player, ModAdvancements.OBTAIN_SPIRITUAL_SWORD);

                    player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.4, 0.5, 0.4, 0.1);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT,
                            player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.5, 0.4, 0.15);

                    sendAliceTeachingsMessage(player);

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.quest_claimed", playerName);
                } else {
                    responseDialogue = "tenseicraft.dialogue.alice.quest_incomplete";
                }
            }
            case ACTION_ALICE_TECHNIQUES_GUIDE -> {
                player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);

                sendAliceTeachingsMessage(player);

                responseDialogue = "tenseicraft.dialogue.alice.techniques_guide";
            }
            case ACTION_ALICE_START_CULTIST_QUEST -> {
                PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                // Desde la 1.0.7 la misión del Cultista la encarga la Capitana Mirai
                if (rpgData.hasReceivedSpiritualSword() && questData != null
                        && !questData.isQuestClaimed(CultistHuntManager.QUEST_ID)
                        && !questData.isCompleted(CultistHuntManager.QUEST_ID)) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText(questData.isQuestActive(CultistHuntManager.QUEST_ID)
                            ? "tenseicraft.dialogue.alice.cultist_defend_vega"
                            : "tenseicraft.dialogue.alice.cultist_ask_mirai", playerName);
                } else if (!rpgData.hasReceivedSpiritualSword()) {
                    responseDialogue = "tenseicraft.dialogue.alice.cultist_not_initiated";
                } else if (!CultistHuntManager.meetsRequirements(rpgData)) {
                    responseDialogue = "tenseicraft.dialogue.alice.cultist_rank";
                } else if (questData == null || questData.isQuestClaimed(CultistHuntManager.QUEST_ID)
                        || questData.isCompleted(CultistHuntManager.QUEST_ID)) {
                    responseDialogue = "tenseicraft.dialogue.alice.cultist_done";
                } else {
                    boolean retry = questData.isQuestActive(CultistHuntManager.QUEST_ID);
                    if (!CultistHuntManager.startOrRelocate(player)) {
                        responseDialogue = "tenseicraft.dialogue.alice.cultist_no_trail";
                    } else {
                        if (!retry) {
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.cultist_hunt.title", "0/1", false);
                        }
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
                        responseDialogue = OpenNpcDialoguePayload.encodeText(retry
                                ? "tenseicraft.dialogue.alice.cultist_retry"
                                : "tenseicraft.dialogue.alice.cultist_started", playerName);
                    }
                }
            }
            case ACTION_ALICE_CLAIM_CULTIST_REWARD -> {
                PlayerQuestData questData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (questData != null && questData.claimReward(CultistHuntManager.QUEST_ID, player)) {
                    CultistHuntManager.teachConnectRealities(player);
                    ModNetworking.syncQuestsToPlayer(player);

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.cultist_claimed", playerName);
                } else {
                    responseDialogue = "tenseicraft.dialogue.alice.cultist_incomplete";
                }
            }
            case ACTION_GIFT -> {
                ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND);
                boolean alreadyDelivered = player.getPersistentData().getBoolean("AliceShadowbladeGifted");
                NpcSocialManager.GiftResult result = NpcSocialManager.evaluateAliceGift(heldItem, alreadyDelivered);

                if (result.affinityGain() > 0 && !heldItem.isEmpty()) {
                    boolean wasShadowblade = heldItem.is(ModItems.CULTIST_SPIRITUAL_SWORD.get());
                    if (!player.isCreative()) {
                        heldItem.shrink(1);
                    }
                    if (wasShadowblade) {
                        player.getPersistentData().putBoolean("AliceShadowbladeGifted", true);
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.2F, 1.0F);
                        player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, alice.getX(), alice.getY() + 1.2, alice.getZ(), 35, 0.4, 0.6, 0.4, 0.15);
                    }
                    alice.addAffinity(player, result.affinityGain());
                    NpcSocialManager.spawnAffinityEffects(alice, result.isLoved());
                } else {
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
                responseDialogue = result.responseDialogue();
            }
            case ACTION_ALICE_HIRE_SUPPORT -> {
                boolean alreadyDelivered = player.getPersistentData().getBoolean("AliceShadowbladeGifted") || alice.getAffinity(player) >= 50;
                if (!alreadyDelivered) {
                    responseDialogue = "tenseicraft.dialogue.alice.support_no_trust";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (alice.isEscorting()) {
                    if (alice.isEscorting(player)) {
                        responseDialogue = "tenseicraft.dialogue.alice.support_already_with_player";
                    } else {
                        responseDialogue = "tenseicraft.dialogue.alice.support_busy";
                    }
                } else if (!com.pablo.tenseicraft.party.PartyManager.hasRoomForCompanion(player, false)) {
                    responseDialogue = "tenseicraft.dialogue.alice.support_party_full";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else {
                    alice.startEscort(player, 24000L); // 20 minutos (24,000 ticks)
                    com.pablo.tenseicraft.party.PartyManager.addCompanion(player, alice, false);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, alice.getX(), alice.getY() + 1.2, alice.getZ(), 30, 0.4, 0.6, 0.4, 0.1);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, alice.getX(), alice.getY() + 1.2, alice.getZ(), 25, 0.4, 0.6, 0.4, 0.1);
                    responseDialogue = "tenseicraft.dialogue.alice.support_started";
                }
            }
            case ACTION_ALICE_BUY_REPLACEMENT_SWORD -> {
                if (!rpgData.hasReceivedSpiritualSword()) {
                    responseDialogue = "tenseicraft.dialogue.alice.replace_not_initiated";
                } else if (findSpiritualSword(player) != null) {
                    responseDialogue = "tenseicraft.dialogue.alice.replace_already_has";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (countEmeralds(player) < 20 && !player.isCreative()) {
                    responseDialogue = "tenseicraft.dialogue.alice.replace_no_emeralds";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else {
                    consumeEmeralds(player, 20);
                    ItemStack newSword = new ItemStack(ModItems.SPIRITUAL_SWORD.get());
                    if (!player.addItem(newSword)) {
                        player.drop(newSword, false);
                    }

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.2F);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT,
                            player.getX(), player.getY() + 1.0, player.getZ(), 35, 0.4, 0.5, 0.4, 0.15);

                    responseDialogue = "tenseicraft.dialogue.alice.replace_success";
                }
            }
            case ACTION_ALICE_REROLL_SOUL_BLADE -> {
                if (!rpgData.hasReceivedSpiritualSword()) {
                    responseDialogue = "tenseicraft.dialogue.alice.reroll_not_initiated";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else if (countEmeralds(player) < 25 && !player.isCreative()) {
                    responseDialogue = "tenseicraft.dialogue.alice.reroll_no_emeralds";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
                } else {
                    consumeEmeralds(player, 25);

                    // Roll new traits
                    var random = player.getRandom();
                    SpiritualSwordItem.BladeStyle newStyle =
                            SpiritualSwordItem.BladeStyle.values()[random.nextInt(SpiritualSwordItem.BladeStyle.values().length)];
                    SpiritualSwordItem.BladeElement newElement =
                            SpiritualSwordItem.BladeElement.ACTIVE_ELEMENTS[random.nextInt(SpiritualSwordItem.BladeElement.ACTIVE_ELEMENTS.length)];
                    SpiritualSwordItem.BladeRelease newRelease =
                            SpiritualSwordItem.BladeRelease.values()[random.nextInt(SpiritualSwordItem.BladeRelease.values().length)];
                    SpiritualSwordItem.BladeResonance newResonance =
                            SpiritualSwordItem.BladeResonance.values()[random.nextInt(SpiritualSwordItem.BladeResonance.values().length)];
                    int newVariant = random.nextInt(2);

                    // Update player RPG data (retains FirstReleaseUnlocked!)
                    rpgData.setSoulBladeTraits(newStyle.getId(), newElement.getId(), newRelease.getId(), newResonance.getId(), newVariant);

                    // Mutate any spiritual swords in inventory/hand
                    for (ItemStack item : player.getInventory().items) {
                        if (!item.isEmpty() && item.getItem() instanceof SpiritualSwordItem) {
                            SpiritualSwordItem.setBladeStyle(item, newStyle);
                            SpiritualSwordItem.setBladeElement(item, newElement);
                            SpiritualSwordItem.setBladeRelease(item, newRelease);
                            SpiritualSwordItem.setBladeResonance(item, newResonance);
                            SpiritualSwordItem.setBladeVariant(item, newVariant);
                            if (SpiritualSwordItem.isFirstRelease(item)) {
                                SpiritualSwordItem.syncAwakenedSpell(item);
                            }
                        }
                    }

                    // Special sound & particles
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.2F, 0.9F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.6F);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 45, 0.5, 0.5, 0.5, 0.2);
                    player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.4, 0.4, 0.4, 0.08);

                    Component styleComp = Component.translatable(newStyle.getTranslationKey());
                    Component elemComp = Component.translatable(newElement.getTranslationKey());
                    Component releaseComp = Component.translatable(newRelease.getTranslationKey());
                    Component resComp = Component.translatable(newResonance.getTranslationKey());
                    String varKey = (newVariant == 1) ? "tenseicraft.spiritual_sword.variant.alternative" : "tenseicraft.spiritual_sword.variant.classic";
                    Component varComp = Component.translatable(varKey);

                    player.displayClientMessage(Component.translatable("tenseicraft.alice.reroll.actionbar", styleComp, elemComp, releaseComp, varComp), true);
                    player.sendSystemMessage(Component.translatable("tenseicraft.alice.reroll.title"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.alice.reroll.summary", styleComp, elemComp, releaseComp, resComp, varComp));
                    player.sendSystemMessage(Component.translatable("tenseicraft.alice.reroll.note"));

                    responseDialogue = OpenNpcDialoguePayload.encodeText(
                            "tenseicraft.dialogue.alice.reroll_success",
                            newStyle.getTranslationKey(),
                            newElement.getTranslationKey(),
                            varKey
                    );
                }
            }
            case ACTION_ALICE_START_SQUAD_QUEST -> {
                if (!rpgData.hasReceivedSpiritualSword()) {
                    responseDialogue = "tenseicraft.dialogue.alice.squad_not_reaper";
                } else if (rpgData.isReaperEmblemUnlocked()) {
                    responseDialogue = "tenseicraft.dialogue.alice.emblem_already_unlocked";
                } else {
                    PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                    if (qd != null && !qd.isQuestActive("reaper_squad_voidborns") && !qd.isQuestClaimed("reaper_squad_voidborns")) {
                        qd.acceptQuest("reaper_squad_voidborns");
                        ModNetworking.sendQuestToast(player, "tenseicraft.quest.reaper_squad_voidborns.title", "0/5", false);
                        ModNetworking.syncQuestsToPlayer(player);
                    }
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.squad_quest_started", playerName);
                }
            }
            case ACTION_ALICE_CLAIM_EMBLEM -> {
                PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                boolean ready = qd != null && (qd.isCompleted("reaper_squad_voidborns") || qd.isQuestClaimed("reaper_squad_voidborns"));
                if (!rpgData.hasReceivedSpiritualSword() || !ready) {
                    responseDialogue = "tenseicraft.dialogue.alice.squad_incomplete";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else if (rpgData.isReaperEmblemUnlocked()) {
                    responseDialogue = "tenseicraft.dialogue.alice.emblem_already_unlocked";
                } else {
                    if (qd.isCompleted("reaper_squad_voidborns") && !qd.isQuestClaimed("reaper_squad_voidborns")) {
                        qd.claimReward("reaper_squad_voidborns", player);
                        ModNetworking.syncQuestsToPlayer(player);
                    }
                    rpgData.setReaperEmblemUnlocked(true);
                    ModNetworking.syncToPlayer(player);

                    ItemStack emblem = new ItemStack(ModItems.REAPER_EMBLEM.get());
                    if (!player.addItem(emblem)) {
                        player.drop(emblem, false);
                    }

                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.1F, 1.3F);
                    player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.5, 0.4, 0.15);

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.emblem_granted", playerName);
                }
            }
            case ACTION_ALICE_BUY_EMBLEM -> {
                final int emblemCost = 150;
                boolean hasEmblem = false;
                for (ItemStack it : player.getInventory().items) {
                    if (!it.isEmpty() && it.is(ModItems.REAPER_EMBLEM.get())) {
                        hasEmblem = true;
                        break;
                    }
                }
                if (player.getOffhandItem().is(ModItems.REAPER_EMBLEM.get())) {
                    hasEmblem = true;
                }

                if (!rpgData.isReaperEmblemUnlocked()) {
                    responseDialogue = "tenseicraft.dialogue.alice.emblem_locked";
                } else if (hasEmblem) {
                    responseDialogue = "tenseicraft.dialogue.alice.emblem_already_have";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else if (countEmeralds(player) < emblemCost && !player.isCreative()) {
                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.alice.emblem_no_tencs", emblemCost);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else {
                    if (!player.isCreative()) {
                        consumeEmeralds(player, emblemCost);
                    }
                    ItemStack emblem = new ItemStack(ModItems.REAPER_EMBLEM.get());
                    if (!player.addItem(emblem)) {
                        player.drop(emblem, false);
                    }
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.25F);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANT,
                            player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.4, 0.5, 0.4, 0.12);
                    responseDialogue = "tenseicraft.dialogue.alice.emblem_rebought";
                }
            }
        }

        boolean hasDeliveredShadowblade = player.getPersistentData().getBoolean("AliceShadowbladeGifted");
        long remainingTicks = alice.getEscortRemainingTicks(player.level().getGameTime());

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                alice.getId(),
                "Alice",
                "alice",
                0,
                rpgData.getRank().getIndex(),
                alice.getAffinity(player),
                alice.isEscorting(),
                alice.isEscorting(player),
                remainingTicks,
                false,
                0,
                hasDeliveredShadowblade,
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static ItemStack findSpiritualSword(ServerPlayer player) {
        if (player == null) return null;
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
        return null;
    }

    private static void sendAliceTeachingsMessage(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("tenseicraft.alice.teachings.header"));
        // La lista completa (secuencias, cánticos y coste) está en H › Técnicas aprendidas.
        player.sendSystemMessage(Component.translatable("tenseicraft.alice.teachings.intro"));
        player.sendSystemMessage(Component.translatable("tenseicraft.alice.teachings.where",
                net.minecraft.network.chat.Component.keybind("key.tenseicraft.open_skills")));
    }

    private static void handleRedfoxAction(ServerPlayer player, RedfoxEntity redfox, int action) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIdx = data != null ? data.getRank().getIndex() : AdventurerRank.F.getIndex();
        int currentAffinity = redfox.getAffinity(player);

        String dialogue;
        switch (action) {
            case ACTION_CHAT -> {
                redfox.addAffinity(player, 1);
                if (data != null && data.isAliceSentToRedfox() && !data.isPrimordialFuryTrained()) {
                    dialogue = "tenseicraft.dialogue.redfox.chat_primordial_offer";
                    player.serverLevel().playSound(null, redfox.getX(), redfox.getY(), redfox.getZ(),
                            SoundEvents.FOX_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.25F);
                    player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                            redfox.getX(), redfox.getY() + 1.2, redfox.getZ(),
                            12, 0.3, 0.4, 0.3, 0.04);
                } else if (data != null && data.isPrimordialFuryTrained()) {
                    dialogue = "tenseicraft.dialogue.redfox.chat_primordial_trained";
                    player.serverLevel().playSound(null, redfox.getX(), redfox.getY(), redfox.getZ(),
                            SoundEvents.FOX_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.15F);
                } else {
                    dialogue = redfox.getRandomGreeting();
                    player.serverLevel().playSound(null, redfox.getX(), redfox.getY(), redfox.getZ(),
                            SoundEvents.FOX_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.1F);
                    player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            redfox.getX(), redfox.getY() + 1.2, redfox.getZ(),
                            4, 0.2, 0.2, 0.2, 0.02);
                }
            }
            case ACTION_REDFOX_TRAIN_PRIMORDIAL_FURY -> {
                if (data != null && data.isAliceSentToRedfox() && !data.isPrimordialFuryTrained()) {
                    data.setPrimordialFuryTabUnlocked(true);
                    data.setPrimordialFuryTrained(true);
                    data.setPrimordialFuryCharge(100.0f); // Lista al 100% para probar inmediatamente
                    ModNetworking.syncToPlayer(player);
                    redfox.addAffinity(player, 10);

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.0F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.3F);
                    sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.0, player.getZ(), 45, 0.6, 0.8, 0.6, 0.08);
                    sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.1, player.getZ(), 35, 0.5, 0.7, 0.5, 0.12);

                    // Aviso del sistema (fuera del diálogo inmersivo del NPC)
                    player.sendSystemMessage(Component.translatable("tenseicraft.redfox.primordial_awakened.title"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.redfox.primordial_awakened.hint"));

                    dialogue = "tenseicraft.dialogue.redfox.train_success";
                } else {
                    dialogue = "tenseicraft.dialogue.redfox.already_trained";
                }
            }
            case ACTION_GIFT -> {
                ItemStack held = player.getMainHandItem();
                if (held.isEmpty()) {
                    dialogue = "tenseicraft.dialogue.redfox.gift_empty";
                } else if (held.is(Items.SWEET_BERRIES) || held.is(Items.GLOW_BERRIES) || held.is(Items.SALMON) || held.is(Items.COOKED_SALMON) || held.is(Items.EMERALD) || held.is(ModItems.TENC.get())) {
                    held.shrink(1);
                    redfox.addAffinity(player, 5);
                    dialogue = "tenseicraft.dialogue.redfox.gift_liked";
                    player.serverLevel().playSound(null, redfox.getX(), redfox.getY(), redfox.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.8F, 1.3F);
                    player.serverLevel().sendParticles(ParticleTypes.HEART,
                            redfox.getX(), redfox.getY() + 1.2, redfox.getZ(),
                            6, 0.3, 0.3, 0.3, 0.05);
                } else {
                    dialogue = "tenseicraft.dialogue.redfox.gift_other";
                }
            }
            default -> dialogue = redfox.getRandomGreeting();
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                redfox.getId(),
                redfox.hasCustomName() ? redfox.getCustomName().getString() : "tenseicraft.npc.redfox.name",
                "redfox",
                0,
                rankIdx,
                redfox.getAffinity(player),
                false,
                false,
                0L,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                dialogue
        ));
    }

    private static void handleMeguAction(ServerPlayer player, MeguNpcEntity megu, int action) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                megu.addAffinity(player, 2);
                int idx = player.getRandom().nextInt(6);
                responseDialogue = "tenseicraft.dialogue.megu.chat_" + (idx + 1);
                player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                        SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9F, 1.2F);
                player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        megu.getX(), megu.getY() + 1.2, megu.getZ(),
                        4, 0.2, 0.2, 0.2, 0.02);
            }
            case ACTION_GIFT -> {
                ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
                boolean highTierMat = !held.isEmpty() && (
                        held.is(ModItems.LESSER_SOUL_FRAGMENT.get())
                        || held.is(ModItems.RESONANT_SOUL_CRYSTAL.get())
                        || held.is(ModItems.RADIANT_SOUL_GEM.get())
                        || held.is(ModItems.PRIMORDIAL_SOUL_CORE.get())
                        || held.is(ModItems.RAW_VOIDSTEEL.get())
                        || held.is(ModItems.VOIDSTEEL_INGOT.get())
                );
                boolean standardMat = !held.isEmpty() && (
                        held.is(Items.DIAMOND)
                        || held.is(Items.EMERALD)
                        || held.is(ModItems.TENC.get())
                        || held.is(Items.IRON_INGOT)
                        || held.is(Items.GOLD_INGOT)
                        || held.is(Items.AMETHYST_SHARD)
                );

                if (highTierMat || standardMat) {
                    int gain = highTierMat ? 15 : 8;
                    if (!player.isCreative()) {
                        held.shrink(1);
                    }
                    megu.addAffinity(player, gain);
                    player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 1.4F);
                    player.serverLevel().sendParticles(ParticleTypes.HEART,
                            megu.getX(), megu.getY() + 1.3, megu.getZ(),
                            6, 0.3, 0.3, 0.3, 0.04);
                    responseDialogue = highTierMat
                            ? "tenseicraft.dialogue.megu.gift_high"
                            : "tenseicraft.dialogue.megu.gift_standard";
                } else {
                    player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.1F);
                    responseDialogue = "tenseicraft.dialogue.megu.gift_other";
                }
            }
            case ACTION_MEGU_REFORGE -> {
                PacketDistributor.sendToPlayer(player, new OpenReforgeScreenPayload(
                        false,
                        megu.getId(),
                        BlockPos.ZERO
                ));
                return;
            }
            case ACTION_MEGU_OPEN_SHOP -> {
                ModNetworking.syncReputationAndBounty(player);
                PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(
                        megu.getId(),
                        FactionShopCatalog.SHOP_MEGU_FORGE,
                        "Megu"));
                return;
            }
            case ACTION_MEGU_BUY_MAGIC_ANVIL -> {
                final int magicAnvilCost = 2500;
                if (!rpgData.isMeguAnvilUnlocked()) {
                    player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    responseDialogue = "tenseicraft.dialogue.megu.anvil_locked";
                } else if (countEmeralds(player) < magicAnvilCost && !player.isCreative()) {
                    player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    responseDialogue = "tenseicraft.dialogue.megu.anvil_no_emeralds";
                } else {
                    if (!player.isCreative()) {
                        consumeEmeralds(player, magicAnvilCost);
                    }
                    ItemStack anvilStack = new ItemStack(ModBlocks.MAGIC_ANVIL.get());
                    if (!player.addItem(anvilStack)) {
                        player.drop(anvilStack, false);
                    }

                    player.serverLevel().playSound(null, megu.getX(), megu.getY(), megu.getZ(),
                            SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1.0F, 1.25F);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
                    player.serverLevel().sendParticles(ParticleTypes.ENCHANT,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            40, 0.4, 0.6, 0.4, 0.18);

                    responseDialogue = "tenseicraft.dialogue.megu.anvil_bought";
                }
            }
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                megu.getId(),
                "Megu",
                "megu",
                0,
                rpgData.getRank().getIndex(),
                megu.getAffinity(player),
                false,
                false,
                0L,
                false,
                rpgData.getMeguReforgeCount(),
                rpgData.isMeguAnvilUnlocked(),
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static void handleReimuAction(ServerPlayer player, ReimuNpcEntity reimu, int action) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        if (action == ACTION_REIMU_CHALLENGE) {
            reimu.startRematch(player);
            return;
        }

        String responseDialogue = "";

        switch (action) {
            case ACTION_CHAT -> {
                int idx = player.getRandom().nextInt(10);
                responseDialogue = "tenseicraft.dialogue.reimu.chat_" + (idx + 1);
                reimu.addAffinity(player, 3);
                player.serverLevel().playSound(null, reimu.getX(), reimu.getY(), reimu.getZ(),
                        SoundEvents.CHERRY_WOOD_STEP, SoundSource.NEUTRAL, 0.9F, 1.25F);
                player.serverLevel().sendParticles(ParticleTypes.CHERRY_LEAVES,
                        reimu.getX(), reimu.getY() + 1.2, reimu.getZ(),
                        6, 0.3, 0.3, 0.3, 0.03);
            }
            case ACTION_GIFT -> {
                ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
                boolean treasure = !held.isEmpty() && (
                        held.is(ModItems.TENC.get())
                        || held.is(Items.EMERALD)
                        || held.is(Items.GOLD_INGOT)
                        || held.is(Items.GOLD_NUGGET)
                        || held.is(Items.DIAMOND)
                );
                boolean shrineItem = !held.isEmpty() && (
                        held.is(Items.CHERRY_SAPLING)
                        || held.is(Items.PINK_PETALS)
                        || held.is(Items.SWEET_BERRIES)
                        || held.is(Items.CAKE)
                        || held.is(Items.HONEY_BOTTLE)
                        || held.is(Items.PAPER)
                );

                if (treasure || shrineItem) {
                    int gain = treasure ? 15 : 8;
                    if (!player.isCreative()) {
                        held.shrink(1);
                    }
                    reimu.addAffinity(player, gain);
                    player.serverLevel().playSound(null, reimu.getX(), reimu.getY(), reimu.getZ(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 1.0F, 1.3F);
                    player.serverLevel().sendParticles(ParticleTypes.HEART,
                            reimu.getX(), reimu.getY() + 1.4, reimu.getZ(),
                            6, 0.3, 0.3, 0.3, 0.05);
                    responseDialogue = treasure
                            ? "tenseicraft.dialogue.reimu.gift_treasure"
                            : "tenseicraft.dialogue.reimu.gift_shrine";
                } else {
                    player.serverLevel().playSound(null, reimu.getX(), reimu.getY(), reimu.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.1F);
                    responseDialogue = "tenseicraft.dialogue.reimu.gift_other";
                }
            }
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                reimu.getId(),
                "Reimu Hakurei",
                "reimu",
                0,
                rpgData.getRank().getIndex(),
                reimu.getAffinity(player),
                false,
                false,
                0L,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static void handleElderWizardAction(ServerPlayer player, ElderWizardNpcEntity wizard, int action) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        String responseDialogue = "";

        switch (action) {
            case ACTION_ELDER_WIZARD_START_INITIATION -> {
                PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (rpgData.hasCourtGrimoire()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.already_has_grimoire";
                } else if (rpgData.getRank().getIndex() < AdventurerRank.D.getIndex()) {
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.9F);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rank_too_low";
                } else if (qData != null) {
                    boolean special = com.pablo.tenseicraft.magic.SpecialGrimoireHelper.hasSpecialGrimoire(player);
                    // El camino se decide (y queda fijado) al presentarse ante el Hechicero Anciano
                    if (rpgData.getCourtPath() == com.pablo.tenseicraft.data.CourtMagePath.NONE) {
                        int spirit = rpgData.getTotalStatPoints(player, com.pablo.tenseicraft.data.StatType.SPIRIT);
                        com.pablo.tenseicraft.data.CourtMagePath resolved =
                                com.pablo.tenseicraft.data.CourtMagePath.resolve(rpgData.getSoulDensity(), spirit);
                        // Quien ya tiene un grimorio especial tiene magia propia: nunca es un rechazado sin magia.
                        // El alma Irregular que perdió así su destino Antimagia sigue el camino Noble (manto blanco).
                        if (special && resolved == com.pablo.tenseicraft.data.CourtMagePath.ANTIMAGIC) {
                            resolved = com.pablo.tenseicraft.data.CourtMagePath.NOBLE;
                        }
                        rpgData.setCourtPath(resolved);
                        ModNetworking.syncToPlayer(player);
                    }
                    com.pablo.tenseicraft.data.CourtMagePath path = rpgData.getCourtPath();
                    if (special && path != com.pablo.tenseicraft.data.CourtMagePath.ANTIMAGIC) {
                        // Grimorio ajeno a la Corte: Erika exige probarlo en duelo (sin demonio que ayude)
                        if (!qData.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                                && !qData.isQuestClaimed(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
                            qData.acceptQuest(CourtProgress.Q_ERIKA_SPECIAL_TRIAL);
                            qData.setPinnedQuestId(CourtProgress.Q_ERIKA_SPECIAL_TRIAL);
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_erika_special_trial.title", "0/1", false);
                        }
                        ModNetworking.syncQuestsToPlayer(player);
                        player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9F, 0.8F);
                        responseDialogue = OpenNpcDialoguePayload.encodeText(
                                "tenseicraft.dialogue.elder_wizard.initiation_special", player.getName().getString());
                    } else if (path == com.pablo.tenseicraft.data.CourtMagePath.ANTIMAGIC) {
                        // Sin magia que examinar, el Anciano lo rechaza. Será Erika quien despierte su Antimagia.
                        boolean legacyOutcast = qData.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_TRIAL)
                                || qData.isQuestActive(CourtProgress.Q_LEGACY_OUTCAST_GRIMOIRE);
                        if (!legacyOutcast && !qData.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)
                                && !qData.isQuestClaimed(CourtProgress.Q_ERIKA_TRIAL)) {
                            qData.acceptQuest(CourtProgress.Q_ERIKA_TRIAL);
                            qData.setPinnedQuestId(CourtProgress.Q_ERIKA_TRIAL);
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_erika_trial.title", "0/1", false);
                        }
                        ModNetworking.syncQuestsToPlayer(player);
                        player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                                SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.8F);
                        // Alguien más escuchó el rechazo: el demonio susurra por primera vez
                        com.pablo.tenseicraft.magic.GrimoireDemon.whisperOnRejection(player);
                        responseDialogue = OpenNpcDialoguePayload.encodeText(
                                "tenseicraft.dialogue.elder_wizard.initiation_outcast", player.getName().getString());
                    } else {
                        if (!qData.isQuestActive("court_magic_initiation") && !qData.isQuestClaimed("court_magic_initiation")) {
                            qData.acceptQuest("court_magic_initiation");
                            qData.setPinnedQuestId("court_magic_initiation");
                            ModNetworking.syncQuestsToPlayer(player);
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_magic_initiation.title", "0/1", false);
                            player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9F, 1.25F);
                        }
                        responseDialogue = (path == com.pablo.tenseicraft.data.CourtMagePath.NOBLE)
                                ? OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.initiation_noble",
                                        player.getName().getString())
                                : "tenseicraft.dialogue.elder_wizard.initiation_started";
                    }
                }
            }
            case ACTION_ELDER_WIZARD_RECEIVE_GRIMOIRE -> {
                PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                boolean outcast = rpgData.isAntiMagicMage();
                boolean specialHolder = !outcast && com.pablo.tenseicraft.magic.SpecialGrimoireHelper.hasSpecialGrimoire(player);
                boolean trialDone = qData != null && specialHolder
                        ? isQuestDone(qData, CourtProgress.Q_ERIKA_SPECIAL_TRIAL)
                        : qData != null && (outcast
                        ? (isQuestDone(qData, "court_outcast_trial") && isQuestDone(qData, "court_outcast_grimoire"))
                        : (qData.isCompleted("court_magic_initiation") || qData.isQuestClaimed("court_magic_initiation")));
                if (rpgData.hasCourtGrimoire()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.already_has_grimoire";
                } else if (rpgData.getRank().getIndex() < AdventurerRank.D.getIndex()) {
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.9F);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rank_too_low";
                } else if (!trialDone) {
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.95F);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.trial_not_completed";
                } else if (specialHolder) {
                    responseDialogue = joinCourtWithSpecialGrimoire(player, rpgData, qData);
                } else if (outcast) {
                    responseDialogue = grantAntiMagicGrimoire(player, rpgData, qData);
                } else {
                    if (qData != null && qData.isQuestActive("court_magic_initiation")) {
                        qData.claimReward("court_magic_initiation", player);
                        ModNetworking.syncQuestsToPlayer(player);
                    }
                    // Al recibir el Grimorio aún falta la Prueba Final (cazar un Mago Desertor) para recibir el Manto oficial
                    if (rpgData.getFactionStanding(FactionType.COURT_MAGES) < 15) {
                        rpgData.setFactionStanding(FactionType.COURT_MAGES, 15);
                    }

                    SpiritualSwordItem.BladeElement element =
                            GrimoireElementHelper.ensurePlayerElement(player, rpgData);
                    io.redspace.ironsspellbooks.api.spells.AbstractSpell starterSpell =
                            GrimoireElementHelper.getStarterSpell(element);

                    rpgData.setHasCourtGrimoire(true);
                    rpgData.unlockSkill(MagicAdvancementEvents.SKILL_ID);
                    if (starterSpell != null) {
                        rpgData.unlockGrimoireSpell(starterSpell.getSpellId(), 1);
                    }
                    io.redspace.ironsspellbooks.api.spells.AbstractSpell rankCSpell =
                            GrimoireElementHelper.tryGrantRankCSpell(player, rpgData);
                    ModAttributesHandler.updatePlayerAttributes(player);
                    ModNetworking.syncToPlayer(player);

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.1F, 1.3F);
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.1, player.getZ(), 35, 0.45, 0.6, 0.45, 0.14);
                    sl.sendParticles(ParticleTypes.ENCHANT,
                            player.getX(), player.getY() + 1.2, player.getZ(), 45, 0.5, 0.7, 0.5, 0.12);

                    Component elemComp = Component.translatable(element.getTranslationKey()).withStyle(element.getColor(), ChatFormatting.BOLD);
                    Component spellComp = (starterSpell != null)
                            ? Component.translatable(starterSpell.getComponentId()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                            : Component.translatable("tenseicraft.elder_wizard.ceremony.starter_spell_fallback");

                    player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.title"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.summary", elemComp, spellComp));
                    player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.rank_granted"));
                    player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.hint"));

                    responseDialogue = (rankCSpell != null)
                            ? OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.grimoire_granted_rank_c", rpgData.getRank().getName())
                            : "tenseicraft.dialogue.elder_wizard.grimoire_granted";
                }
            }
            case ACTION_ELDER_WIZARD_START_ROGUE_HUNT -> {
                PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (!rpgData.hasCourtGrimoire()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rogue_need_grimoire";
                } else if (rpgData.isCourtMantleAwarded()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.mantle_already_awarded";
                } else if (qData != null) {
                    if (!qData.isQuestActive("court_rogue_mage_hunt") && !qData.isQuestClaimed("court_rogue_mage_hunt")) {
                        // Elegir un rango de amenaza entre D y A acorde al rango del jugador
                        int pIdx = rpgData.getRank().getIndex();
                        ThreatLevel rogueRank;
                        if (pIdx <= AdventurerRank.D.getIndex()) {
                            rogueRank = player.getRandom().nextBoolean() ? ThreatLevel.D : ThreatLevel.C;
                        } else if (pIdx == AdventurerRank.C.getIndex()) {
                            rogueRank = player.getRandom().nextBoolean() ? ThreatLevel.C : ThreatLevel.B;
                        } else {
                            rogueRank = player.getRandom().nextBoolean() ? ThreatLevel.B : ThreatLevel.A;
                        }

                        BlockPos roguePos = RogueMageEntity
                                .spawnRogueMageForQuest(player.serverLevel(), player, rogueRank);
                        qData.acceptQuest("court_rogue_mage_hunt");
                        if (roguePos != null) {
                            qData.setQuestTargetPos("court_rogue_mage_hunt", roguePos);
                            qData.setPinnedQuestId("court_rogue_mage_hunt");
                            int dist = (int) Math.round(Math.hypot(roguePos.getX() - player.getX(), roguePos.getZ() - player.getZ()));
                            player.sendSystemMessage(Component.translatable(
                                    "tenseicraft.quest.court_rogue_mage.spawned_coords",
                                    rogueRank.getBadge(), roguePos.getX(), roguePos.getY(), roguePos.getZ(), dist)
                                    .withStyle(ChatFormatting.AQUA));
                        }
                        ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_rogue_mage_hunt.title", "0/1", false);
                        ModNetworking.syncQuestsToPlayer(player);
                        player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                                SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 0.9F, 1.1F);
                    }
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rogue_hunt_started";
                }
            }
            case ACTION_ELDER_WIZARD_VOID_BREACH -> {
                PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                if (!rpgData.hasCourtGrimoire()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rogue_need_grimoire";
                } else if (com.pablo.tenseicraft.court.CourtProgress.eclipseDone(qData)) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.eclipse_done";
                } else if (!com.pablo.tenseicraft.court.CourtProgress.eclipseReady(rpgData, qData)) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.eclipse_locked";
                } else {
                    // La invasión de la Orden del Eclipse reemplaza a la antigua brecha del vacío
                    responseDialogue = OpenNpcDialoguePayload.encodeText(switch (
                            com.pablo.tenseicraft.court.EclipseInvasionManager.request(player, wizard.blockPosition())) {
                        case STARTED -> "tenseicraft.dialogue.elder_wizard.eclipse_letter";
                        case LETTER_ACTIVE -> "tenseicraft.dialogue.elder_wizard.eclipse_letter_again";
                        case JOINED -> "tenseicraft.dialogue.elder_wizard.eclipse_joined";
                        case WAIT_TOMORROW -> "tenseicraft.dialogue.elder_wizard.eclipse_tomorrow";
                        case UNAVAILABLE -> "tenseicraft.dialogue.elder_wizard.breach_peaceful";
                        case CITY_BUSY -> "tenseicraft.dialogue.elder_wizard.eclipse_city_busy";
                    }, player.getName().getString());
                    player.serverLevel().playSound(null, wizard.blockPosition(),
                            SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 1.0F, 0.8F);
                }
            }
            case ACTION_ELDER_WIZARD_ASCEND -> responseDialogue = ascendToIntermediate(player, wizard, rpgData);
            case ACTION_ELDER_WIZARD_CLAIM_MANTLE -> {
                PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                // El rechazado del camino Antimagia recibe su manto tras el duelo con Erika, sin cazar al Desertor
                boolean antiMagicReady = CourtProgress.antiMagicMantleReady(rpgData, qData);
                boolean huntDone = antiMagicReady || (qData != null
                        && (qData.isCompleted("court_rogue_mage_hunt") || qData.isQuestClaimed("court_rogue_mage_hunt")));
                if (!rpgData.hasCourtGrimoire() || !huntDone) {
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.95F);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.rogue_not_completed";
                } else if (rpgData.isCourtMantleAwarded()) {
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.mantle_already_awarded";
                } else {
                    if (qData.isQuestActive("court_rogue_mage_hunt")) {
                        qData.claimReward("court_rogue_mage_hunt", player);
                    }
                    if (qData.isQuestActive(CourtProgress.Q_ERIKA_TRIAL)) {
                        qData.claimReward(CourtProgress.Q_ERIKA_TRIAL, player);
                    }
                    // Comienzan las primeras misiones como Caballero Mágico
                    if (qData.acceptQuest(CourtProgress.Q_FIRST_MISSIONS)) {
                        qData.setPinnedQuestId(CourtProgress.Q_FIRST_MISSIONS);
                        ModNetworking.sendQuestToast(player, "tenseicraft.quest.court_first_missions.title",
                                "0/" + CourtProgress.CONTRACTS_FOR_ASCENSION, false);
                    }
                    ModNetworking.syncQuestsToPlayer(player);
                    rpgData.setCourtMantleAwarded(true);
                    if (rpgData.getFactionStanding(FactionType.COURT_MAGES) < 40) {
                        rpgData.setFactionStanding(FactionType.COURT_MAGES, 40);
                    }
                    if (!rpgData.hasManaZoneUnlocked()) {
                        GrimoireElementHelper.grantManaZone(player, rpgData);
                    }
                    ModNetworking.syncToPlayer(player);

                    boolean noble = rpgData.isNobleMage();
                    ItemStack mantle = new ItemStack(noble
                            ? ModItems.NOBLE_MAGIC_KNIGHT_MANTLE.get()
                            : ModItems.MAGIC_KNIGHT_MANTLE.get());
                    if (!player.addItem(mantle)) {
                        player.drop(mantle, false);
                    }
                    if (noble) {
                        player.sendSystemMessage(Component.translatable("tenseicraft.court.noble.mantle_header"));
                        player.sendSystemMessage(Component.translatable("tenseicraft.court.noble.mantle_desc"));
                        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendNobleAura(player.serverLevel(),
                                player.getX(), player.getY() + 0.05, player.getZ(), 0xFFE7A0, 1.6F, 40);
                    }

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.05F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.25F);
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.1, player.getZ(), 45, 0.5, 0.7, 0.5, 0.18);

                    Component rankTitle = FactionType.COURT_MAGES.getRelationTitleComponent(40);
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.quest.claimed.faction_tier_up",
                            FactionType.COURT_MAGES.getDisplayNameComponent(),
                            rankTitle));

                    responseDialogue = OpenNpcDialoguePayload.encodeText(
                            rpgData.isNobleMage()
                                    ? "tenseicraft.dialogue.elder_wizard.mantle_awarded_noble"
                                    : "tenseicraft.dialogue.elder_wizard.mantle_awarded",
                            player.getName().getString());
                }
            }
            case ACTION_CHAT -> {
                int idx = player.getRandom().nextInt(4);
                responseDialogue = "tenseicraft.dialogue.elder_wizard.chat_" + (idx + 1);
                wizard.addAffinity(player, 3);
                player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                        SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.9F, 1.1F);
                player.serverLevel().sendParticles(ParticleTypes.ENCHANT,
                        wizard.getX(), wizard.getY() + 1.3, wizard.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
            }
            case ACTION_GIFT -> {
                ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
                boolean liked = !held.isEmpty() && (
                        held.is(Items.BOOK)
                        || held.is(Items.ENCHANTED_BOOK)
                        || held.is(Items.AMETHYST_SHARD)
                        || held.is(Items.LAPIS_LAZULI)
                        || held.is(Items.EMERALD)
                        || held.is(ModItems.TENC.get())
                );
                if (liked) {
                    if (!player.isCreative()) {
                        held.shrink(1);
                    }
                    wizard.addAffinity(player, 10);
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 1.0F, 1.2F);
                    player.serverLevel().sendParticles(ParticleTypes.HEART,
                            wizard.getX(), wizard.getY() + 1.5, wizard.getZ(), 6, 0.3, 0.3, 0.3, 0.05);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.gift_liked";
                } else {
                    player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                    responseDialogue = "tenseicraft.dialogue.elder_wizard.gift_other";
                }
            }
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                wizard.getId(),
                wizard.hasCustomName() ? wizard.getCustomName().getString() : "entity.tenseicraft.elder_wizard",
                "elder_wizard",
                0,
                rpgData.getRank().getIndex(),
                wizard.getAffinity(player),
                false,
                false,
                0L,
                false,
                0,
                rpgData.hasCourtGrimoire(),
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static void handleWorldTravelerAction(ServerPlayer player, WorldTravelerNpcEntity traveler, int action) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        String responseDialogue = "tenseicraft.dialogue.world_traveler.greeting";
        if (action == ACTION_CHAT) {
            int idx = player.getRandom().nextInt(4);
            responseDialogue = "tenseicraft.dialogue.world_traveler.guide_" + (idx + 1);
            traveler.addAffinity(player, 2);
            player.serverLevel().playSound(null, traveler.getX(), traveler.getY(), traveler.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.7F, 1.25F);
        } else if (action == ACTION_GIFT) {
            responseDialogue = "tenseicraft.dialogue.world_traveler.gift_refuse";
            player.serverLevel().playSound(null, traveler.getX(), traveler.getY(), traveler.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.8F, 1.1F);
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                traveler.getId(),
                "Jake",
                "world_traveler",
                0,
                rpgData.getRank().getIndex(),
                traveler.getAffinity(player),
                false,
                false,
                0L,
                false,
                0,
                false,
                0,
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static void handleMiraiAction(ServerPlayer player, MiraiCaptainNpcEntity mirai, int action) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (rpgData == null) return;

        String playerName = player.getName().getString();
        String responseDialogue = "tenseicraft.dialogue.mirai.greeting_sub_lt_done";

        switch (action) {
            case ACTION_CHAT -> {
                int idx = player.getRandom().nextInt(3) + 1;
                responseDialogue = "tenseicraft.dialogue.mirai.chat_" + idx;
                player.serverLevel().playSound(null, mirai.getX(), mirai.getY(), mirai.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.85F, 1.15F);
            }
            case ACTION_GIFT -> {
                responseDialogue = "tenseicraft.dialogue.mirai.gift_refuse";
                player.serverLevel().playSound(null, mirai.getX(), mirai.getY(), mirai.getZ(),
                        SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.85F, 1.05F);
            }
            case ACTION_MIRAI_RECRUIT -> {
                if (!rpgData.hasReceivedSpiritualSword()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.not_reaper";
                } else if (rpgData.isMiraiRecruited()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.already_recruited";
                } else {
                    rpgData.setMiraiRecruited(true);
                    int curStanding = rpgData.getFactionStanding(FactionType.SPIRITUAL_REAPERS);
                    if (curStanding < 120) {
                        rpgData.addFactionStanding(FactionType.SPIRITUAL_REAPERS, 120 - curStanding);
                    }
                    ModNetworking.syncToPlayer(player);

                    PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                    if (qd != null && !qd.isQuestActive("reaper_mirai_awakening") && !qd.isQuestClaimed("reaper_mirai_awakening")) {
                        qd.acceptQuest("reaper_mirai_awakening");
                        boolean alreadyAwakened = MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(player, rpgData);
                        if (alreadyAwakened) {
                            qd.setProgress("reaper_mirai_awakening", 1);
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.reaper_mirai_awakening.title", "1/1", true);
                        } else {
                            ModNetworking.sendQuestToast(player, "tenseicraft.quest.reaper_mirai_awakening.title", "0/1", false);
                        }
                        ModNetworking.syncQuestsToPlayer(player);
                    }

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 0.7, 0.5, 0.18);

                    Component rankTitle = FactionType.SPIRITUAL_REAPERS.getRelationTitleComponent(120);
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.quest.claimed.faction_tier_up",
                            FactionType.SPIRITUAL_REAPERS.getDisplayNameComponent(),
                            rankTitle));

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.mirai.recruited", playerName);
                }
            }
            case ACTION_MIRAI_PROMOTE_SUB_LT -> {
                boolean awakened = MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(player, rpgData);
                if (!rpgData.isMiraiRecruited()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.greeting_recruit";
                } else if (rpgData.isMiraiSubLieutenant()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.greeting_sub_lt_done";
                } else if (!awakened) {
                    responseDialogue = "tenseicraft.dialogue.mirai.greeting_sub_lt_wait";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else {
                    PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                    if (qd != null) {
                        if (!qd.isQuestActive("reaper_mirai_awakening") && !qd.isQuestClaimed("reaper_mirai_awakening")) {
                            qd.acceptQuest("reaper_mirai_awakening");
                        }
                        if (qd.isQuestActive("reaper_mirai_awakening")) {
                            qd.setProgress("reaper_mirai_awakening", 1);
                            qd.claimReward("reaper_mirai_awakening", player);
                        }
                        ModNetworking.syncQuestsToPlayer(player);
                    }

                    rpgData.setMiraiSubLieutenant(true);
                    int curStanding = rpgData.getFactionStanding(FactionType.SPIRITUAL_REAPERS);
                    if (curStanding < 250) {
                        rpgData.addFactionStanding(FactionType.SPIRITUAL_REAPERS, 250 - curStanding);
                    }
                    if (rpgData.hasDivineBlessingUnlocked()) {
                        rpgData.addRpgXp(player, 1500);
                    }
                    ModNetworking.syncToPlayer(player);

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.0F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.25F);
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getX(), player.getY() + 1.1, player.getZ(), 55, 0.6, 0.8, 0.6, 0.22);

                    Component rankTitle = FactionType.SPIRITUAL_REAPERS.getRelationTitleComponent(250);
                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.quest.claimed.faction_tier_up",
                            FactionType.SPIRITUAL_REAPERS.getDisplayNameComponent(),
                            rankTitle));

                    responseDialogue = OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.mirai.promoted_sub_lt", playerName);
                }
            }
            case ACTION_MIRAI_CLAIM_INVASIONS -> {
                int count = rpgData.getPendingInvasionReports();
                if (count <= 0) {
                    responseDialogue = "tenseicraft.dialogue.mirai.no_invasions";
                } else {
                    int lvlSum = Math.max(count, rpgData.getPendingInvasionLevelSum());
                    long tencReward = lvlSum * 120L;
                    int rpgXpReward = lvlSum * 350;
                    int vanillaXpReward = lvlSum * 80;

                    TencEconomyHelper.deposit(player, tencReward);
                    player.giveExperiencePoints(vanillaXpReward);
                    if (rpgData.hasDivineBlessingUnlocked()) {
                        rpgData.addRpgXp(player, rpgXpReward);
                    }
                    rpgData.clearPendingInvasionReports();
                    ModNetworking.syncToPlayer(player);

                    ServerLevel sl = player.serverLevel();
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            mirai.getX(), mirai.getY() + 1.2, mirai.getZ(), 20, 0.4, 0.5, 0.4, 0.08);

                    player.sendSystemMessage(Component.translatable(
                            "tenseicraft.mirai.invasion_reward_chat",
                            count,
                            WantedPosterItem.formatTencs(tencReward),
                            rpgXpReward)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

                    responseDialogue = OpenNpcDialoguePayload.encodeText(
                            "tenseicraft.dialogue.mirai.invasions_claimed",
                            count,
                            WantedPosterItem.formatTencs(tencReward),
                            rpgXpReward);
                }
            }
            case ACTION_MIRAI_RETURN_WORLD -> {
                BetweenWorldsDimensionEvents.returnFromBetweenWorlds(player);
                return;
            }
            case ACTION_MIRAI_CULTIST -> {
                PlayerQuestData qd = player.getData(ModAttachments.PLAYER_QUEST_DATA);
                String qid = CultistHuntManager.QUEST_ID;
                if (!rpgData.isMiraiRecruited()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.greeting_recruit";
                } else if (!com.pablo.tenseicraft.quests.CultistSiegeManager.meetsRequirements(rpgData)) {
                    responseDialogue = "tenseicraft.dialogue.mirai.cultist_rank";
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.9F, 1.0F);
                } else if (qd.isQuestClaimed(qid) || rpgData.hasDefeatedCultistBoss()) {
                    responseDialogue = "tenseicraft.dialogue.mirai.cultist_done";
                } else {
                    boolean again = qd.isQuestActive(qid);
                    com.pablo.tenseicraft.quests.CultistSiegeManager.accept(player);
                    player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.1F);
                    responseDialogue = OpenNpcDialoguePayload.encodeText(again
                            ? "tenseicraft.dialogue.mirai.cultist_again"
                            : "tenseicraft.dialogue.mirai.cultist_given", player.getName().getString());
                }
            }
        }

        boolean awakened = MiraiCaptainNpcEntity.hasAwakenedSwordOrPrimordial(player, rpgData);
        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                mirai.getId(),
                "Mirai",
                "mirai",
                0,
                rpgData.getRank().getIndex(),
                50,
                false,
                false,
                0L,
                false,
                0,
                awakened,
                rpgData.getPendingInvasionReports(),
                false,
                0,
                false,
                responseDialogue
        ));
    }

    private static boolean isQuestDone(PlayerQuestData qData, String questId) {
        return qData.isCompleted(questId) || qData.isQuestClaimed(questId);
    }

    /**
     * Camino Antimagia: el Hechicero Anciano entrega el Grimorio Polvoriento recuperado de la grieta.
     * Ninguna página tiene magia; al invocarlo con [X] emerge la Espada Antimagia.
     */
    /** Ceremonia de ascenso: Caballero Mágico Intermedio, y Erika pide el duelo de rivales. */
    private static String ascendToIntermediate(ServerPlayer player, ElderWizardNpcEntity wizard, PlayerRpgData rpgData) {
        PlayerQuestData qData = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (qData == null) return "";
        if (CourtProgress.isIntermediate(qData)) {
            return "tenseicraft.dialogue.elder_wizard.ascend_already";
        }
        if (!qData.isCompleted(CourtProgress.Q_FIRST_MISSIONS)) {
            player.serverLevel().playSound(null, wizard.getX(), wizard.getY(), wizard.getZ(),
                    SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9F, 0.95F);
            return OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.ascend_not_ready",
                    String.valueOf(qData.getProgress(CourtProgress.Q_FIRST_MISSIONS)),
                    String.valueOf(CourtProgress.CONTRACTS_FOR_ASCENSION));
        }
        qData.claimReward(CourtProgress.Q_FIRST_MISSIONS, player);
        if (rpgData.getFactionStanding(FactionType.COURT_MAGES) < CourtProgress.INTERMEDIATE_STANDING) {
            rpgData.setFactionStanding(FactionType.COURT_MAGES, CourtProgress.INTERMEDIATE_STANDING);
        }
        if (qData.acceptQuest(CourtProgress.Q_ERIKA_REMATCH)) {
            qData.setPinnedQuestId(CourtProgress.Q_ERIKA_REMATCH);
        }
        ModNetworking.syncQuestsToPlayer(player);
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.0F);
        sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.1F);
        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.1, player.getZ(), 45, 0.5, 0.7, 0.5, 0.18);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendMagicCircle(sl, player.getX(), player.getY() + 0.05, player.getZ(),
                0.0F, 90.0F, 0xFFAA33, 2.6F, 50);

        player.sendSystemMessage(Component.translatable("tenseicraft.court.ascend.title"));
        player.sendSystemMessage(Component.translatable("tenseicraft.quest.claimed.faction_tier_up",
                FactionType.COURT_MAGES.getDisplayNameComponent(),
                FactionType.COURT_MAGES.getRelationTitleComponent(CourtProgress.INTERMEDIATE_STANDING)));
        player.sendSystemMessage(Component.translatable("tenseicraft.court.ascend.erika_hint",
                CourtProgress.RIVAL_DUEL_RANK.getName()));
        return OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.ascend_done", player.getName().getString());
    }

    /** Otorga el Grimorio Antimagia. Con qData también entrega las pruebas antiguas de "Los Excluidos" si seguían abiertas. */
    /**
     * Entrada a la Corte de quien ya tiene un grimorio especial (Tomper / Rana): no recibe un libro nuevo,
     * su grimorio queda reconocido por la Corte y desde ahora también recibe sus hechizos.
     */
    public static String joinCourtWithSpecialGrimoire(ServerPlayer player, PlayerRpgData rpgData,
                                                     @org.jetbrains.annotations.Nullable PlayerQuestData qData) {
        if (qData != null) {
            if (qData.isQuestActive(CourtProgress.Q_ERIKA_SPECIAL_TRIAL)) {
                qData.claimReward(CourtProgress.Q_ERIKA_SPECIAL_TRIAL, player);
            }
            ModNetworking.syncQuestsToPlayer(player);
        }
        if (rpgData.getFactionStanding(FactionType.COURT_MAGES) < 15) {
            rpgData.setFactionStanding(FactionType.COURT_MAGES, 15);
        }
        SpiritualSwordItem.BladeElement element = GrimoireElementHelper.ensurePlayerElement(player, rpgData);
        io.redspace.ironsspellbooks.api.spells.AbstractSpell starterSpell = GrimoireElementHelper.getStarterSpell(element);
        rpgData.setHasCourtGrimoire(true);
        rpgData.unlockSkill(MagicAdvancementEvents.SKILL_ID);
        if (starterSpell != null) rpgData.unlockGrimoireSpell(starterSpell.getSpellId(), 1);
        GrimoireElementHelper.tryGrantRankCSpell(player, rpgData);
        ModAttributesHandler.updatePlayerAttributes(player);
        if (rpgData.isGrimoireSummoned()) {
            io.redspace.ironsspellbooks.api.util.Utils.setPlayerSpellbookStack(player,
                    GrimoireElementHelper.buildGrimoireStack(player, rpgData));
            PacketDistributor.sendToPlayer(player, new io.redspace.ironsspellbooks.network.EquipmentChangedPacket());
        }
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.15F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.1F, 1.3F);
        sl.sendParticles(ParticleTypes.ENCHANT,
                player.getX(), player.getY() + 1.2, player.getZ(), 45, 0.5, 0.7, 0.5, 0.12);
        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.title"));
        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.special"));
        player.sendSystemMessage(Component.translatable("tenseicraft.elder_wizard.ceremony.rank_granted"));
        return OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.grimoire_granted_special",
                player.getName().getString());
    }

    public static String grantAntiMagicGrimoire(ServerPlayer player, PlayerRpgData rpgData, @org.jetbrains.annotations.Nullable PlayerQuestData qData) {
        return grantAntiMagicGrimoire(player, rpgData, qData, true);
    }

    /**
     * @param introduce si el demonio del grimorio se presenta enseguida. La cinemática con Erika lo deja para después
     *                  de su diálogo.
     */
    public static String grantAntiMagicGrimoire(ServerPlayer player, PlayerRpgData rpgData,
                                                @org.jetbrains.annotations.Nullable PlayerQuestData qData, boolean introduce) {
        if (qData != null) {
            for (String id : new String[]{"court_outcast_trial", "court_outcast_grimoire"}) {
                if (qData.isQuestActive(id)) {
                    qData.claimReward(id, player);
                }
            }
            ModNetworking.syncQuestsToPlayer(player);
        }
        if (rpgData.getFactionStanding(FactionType.COURT_MAGES) < 15) {
            rpgData.setFactionStanding(FactionType.COURT_MAGES, 15);
        }
        GrimoireElementHelper.ensurePlayerElement(player, rpgData);
        rpgData.setHasCourtGrimoire(true);
        com.pablo.tenseicraft.magic.GrimoireAffinity.migrateIfNeeded(player, rpgData);
        ModAttributesHandler.updatePlayerAttributes(player);
        ModNetworking.syncToPlayer(player);

        ServerLevel sl = player.serverLevel();
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_SKELETON_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.6F);
        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 0.8F);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE,
                player.getX(), player.getY() + 1.1, player.getZ(), 40, 0.45, 0.6, 0.45, 0.04);
        com.pablo.tenseicraft.network.SpawnVfx3dPayload.sendSpellNullify(sl,
                player.getX(), player.getY() + 1.0, player.getZ(), 1.8F, 24);

        // Ya no hay textos largos en el chat: es el demonio del grimorio quien explica el pacto
        if (introduce) com.pablo.tenseicraft.magic.GrimoireDemon.introducePact(player);
        return OpenNpcDialoguePayload.encodeText("tenseicraft.dialogue.elder_wizard.grimoire_granted_antimagic",
                player.getName().getString());
    }
}
