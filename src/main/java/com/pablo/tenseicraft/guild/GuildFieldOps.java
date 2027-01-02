package com.pablo.tenseicraft.guild;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.AdventurerNpcEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.party.PartyManager;
import com.pablo.tenseicraft.quests.GuildContractManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import com.pablo.tenseicraft.world.city.CapitalCityManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Contratos de Campo del Gremio: misiones con objetivo físico en el mundo.
 *
 * - RECOMPENSA (bounty): un forajido con nombre propio y su banda acampan lejos de la ciudad.
 * - ESCOLTA: un aprendiz del Gremio te sigue hasta un punto lejano; a mitad de ruta hay emboscada.
 * - INVESTIGACIÓN: tres pistas marcadas con columnas de luz cuentan una historia y revelan al culpable.
 * - GRAN ENCARGO (semanal): mini-raid de 4 oleadas + jefe, escalada por el tamaño del grupo.
 *
 * El objetivo se guarda en PlayerQuestData (posición -> marcador del minimapa) y el estado en un
 * CompoundTag por misión. Las criaturas se generan de forma perezosa cuando el jugador se acerca.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class GuildFieldOps {

    public static final String TAG_QUEST = "TenseiFieldOpQuest";
    public static final String TAG_OWNER = "TenseiFieldOpOwner";
    public static final String TAG_ROLE = "TenseiFieldOpRole";

    private static final String KIND_BOUNTY = "bounty";
    private static final String KIND_ESCORT = "escort";
    private static final String KIND_INVESTIGATE = "investigate";
    private static final String KIND_GRAND = "grand";

    public static final String K_KIND = "Kind";
    public static final String K_STAGE = "Stage";
    public static final String K_TARGET = "Target";
    public static final String K_NAME = "Name";
    public static final String K_THEME = "Theme";
    private static final String K_LINKED = "LinkedOwner";
    public static final String K_LOST = "Lost";

    private static final int GRAND_WAVES = 4;

    private static final String[] OUTLAW_NAMES = {
            "Varn \"el Cuervo\"", "Dagna Tres Cicatrices", "Krell el Desollador", "Moria la Envenenadora",
            "Bors \"Puño de Brea\"", "Silas el Falsario", "Ulma la Quemapuentes", "Thorne \"Diente Negro\"",
            "Ivo el Saqueador", "Greta \"la Hiena\""
    };
    private static final String[] APPRENTICE_NAMES = {
            "Tim", "Lia", "Bram", "Nell", "Otto", "Mina", "Ferran", "Ada", "Quill", "Rosa"
    };

    /** Escoltas completadas que deben desvanecerse tras despedirse. */
    private static final Map<UUID, Integer> PENDING_VANISH = new HashMap<>();
    /** Barras de jefe del Gran Encargo por (dueño|misión). */
    private static final Map<String, ServerBossEvent> GRAND_BARS = new HashMap<>();

    private GuildFieldOps() {}

    // ================================================================== API

    public static boolean isFieldQuest(@Nullable Quest quest) {
        if (quest == null) return false;
        QuestType t = quest.type();
        return t == QuestType.FIELD_BOUNTY || t == QuestType.FIELD_ESCORT
                || t == QuestType.FIELD_INVESTIGATE || t == QuestType.GRAND_COMMISSION
                || com.pablo.tenseicraft.court.CourtFieldOps.isCourtFieldType(t);
    }

    /**
     * Prepara el contrato recién aceptado: elige el lugar, crea el estado y marca el mapa.
     * Si no encuentra un lugar válido, deshace la aceptación y devuelve false.
     */
    public static boolean start(ServerPlayer player, Quest quest, PlayerQuestData data) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        ServerLevel overworld = server.overworld();
        RandomSource random = overworld.getRandom();

        BlockPos origin = player.level().dimension() == Level.OVERWORLD
                ? player.blockPosition()
                : CapitalCityManager.resolveVegaCenter(overworld);

        int rankIdx = quest.requiredRank().getIndex();
        CompoundTag op = new CompoundTag();
        op.putInt(K_STAGE, 0);
        BlockPos site;

        switch (quest.type()) {
            case FIELD_BOUNTY -> {
                site = findSite(overworld, origin, 170, 260);
                op.putString(K_KIND, KIND_BOUNTY);
                op.putString(K_NAME, OUTLAW_NAMES[random.nextInt(OUTLAW_NAMES.length)]);
            }
            case FIELD_INVESTIGATE -> {
                site = findSite(overworld, origin, 140, 220);
                op.putString(K_KIND, KIND_INVESTIGATE);
                op.putInt(K_THEME, random.nextInt(3));
                op.putString(K_NAME, OUTLAW_NAMES[random.nextInt(OUTLAW_NAMES.length)]);
                for (int i = 0; i < 3; i++) {
                    double a = Math.toRadians(i * 120.0 + random.nextInt(50));
                    int r = 7 + random.nextInt(9);
                    op.putInt("C" + i + "X", (int) Math.round(Math.cos(a) * r));
                    op.putInt("C" + i + "Z", (int) Math.round(Math.sin(a) * r));
                }
                op.putInt("Clues", 0);
            }
            case FIELD_ESCORT -> {
                site = findSite(overworld, origin, 190, 270);
                op.putString(K_KIND, KIND_ESCORT);
                op.putInt("OX", origin.getX());
                op.putInt("OZ", origin.getZ());
                if (!spawnEscort(player, quest, op, rankIdx)) {
                    return false;
                }
            }
            case GRAND_COMMISSION -> {
                site = findSite(overworld, origin, 260, 360);
                op.putString(K_KIND, KIND_GRAND);
                op.putInt(K_THEME, (int) Math.floorMod(GuildContractManager.currentWeek(), 3L));
                op.putInt("Wave", 0);
            }
            default -> {
                if (!com.pablo.tenseicraft.court.CourtFieldOps.isCourtFieldType(quest.type())) return false;
                site = com.pablo.tenseicraft.court.CourtFieldOps.prepare(player, quest, op, origin, overworld);
            }
        }
        if (site == null) {
            return false;
        }

        op.putInt("X", site.getX());
        op.putInt("Y", site.getY());
        op.putInt("Z", site.getZ());
        data.putFieldOp(quest.id(), op);
        data.setQuestTargetPos(quest.id(), site, player.level().dimension());
        data.setPinnedQuestId(quest.id());

        int dist = (int) Math.round(Math.hypot(site.getX() - origin.getX(), site.getZ() - origin.getZ()));
        String dir = compass(origin, site);
        String briefingKind = isCourt(quest.id()) && KIND_ESCORT.equals(op.getString(K_KIND))
                ? "court_escort" : op.getString(K_KIND);
        player.sendSystemMessage(Component.translatable("tenseicraft.field." + briefingKind + ".briefing",
                op.getString(K_NAME), dist, dir, site.getX(), site.getZ()).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("tenseicraft.field.map_hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return true;
    }

    /** Un miembro del grupo aceptó el mismo contrato: comparte objetivo y progreso con el dueño. */
    public static void linkMember(ServerPlayer owner, ServerPlayer member, String questId) {
        PlayerQuestData od = owner.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerQuestData md = member.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (od == null || md == null) return;
        CompoundTag op = od.getFieldOp(questId);
        BlockPos pos = od.getQuestTargetPos(questId);
        if (op == null || pos == null) return;
        CompoundTag link = new CompoundTag();
        link.putUUID(K_LINKED, owner.getUUID());
        link.putString(K_KIND, op.getString(K_KIND));
        md.putFieldOp(questId, link);
        md.setQuestTargetPos(questId, pos, net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(od.getQuestTargetDimension(questId))));
    }

    /** Recompensa única del Gran Encargo, entregada al cobrar el contrato. */
    public static void grantGrandTrophy(ServerPlayer player, Quest quest) {
        RandomSource random = player.getRandom();
        int r = quest.requiredRank().getIndex();
        boolean high = r >= AdventurerRank.C.getIndex();
        boolean top = r >= AdventurerRank.A.getIndex();
        Item[] pool = top
                ? new Item[]{Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_HELMET, Items.BOW}
                : high
                ? new Item[]{Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.BOW, Items.CROSSBOW}
                : new Item[]{Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_CHESTPLATE, Items.IRON_HELMET, Items.BOW, Items.SHIELD};
        ItemStack trophy = new ItemStack(pool[random.nextInt(pool.length)]);
        trophy = EnchantmentHelper.enchantItem(random, trophy, 14 + r * 5, player.registryAccess(), Optional.empty());
        int theme = (int) Math.floorMod(GuildContractManager.currentWeek(), 3L);
        trophy.set(DataComponents.CUSTOM_NAME, Component.translatable("tenseicraft.field.grand.trophy_name." + theme,
                trophy.getHoverName()).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        trophy.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("tenseicraft.field.grand.trophy_lore", player.getName()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC))));
        trophy.set(DataComponents.RARITY, Rarity.EPIC);
        if (!player.addItem(trophy)) {
            player.drop(trophy, false);
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.field.grand.trophy_awarded", trophy.getHoverName())
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
    }

    // ================================================================== Bucle por jugador

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % 10 != 0) return;
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data == null || data.getFieldOps().isEmpty()) return;

        for (String qid : new ArrayList<>(data.getFieldOps().keySet())) {
            CompoundTag op = data.getFieldOp(qid);
            if (op == null) continue;
            boolean linked = op.hasUUID(K_LINKED);

            if (!data.isQuestActive(qid)) {
                if (!linked) cleanup(player, qid, op);
                data.removeFieldOp(qid);
                continue;
            }
            if (linked) continue;
            if (QuestRegistry.getQuest(qid) == null) {
                PlayerRpgData rpg = rpg(player);
                GuildContractManager.ensureRegistered(qid, rpg != null ? rpg.getRank() : AdventurerRank.F);
            }
            if (data.isCompleted(qid)) continue;
            if (player.level().dimension() != Level.OVERWORLD) continue;

            switch (op.getString(K_KIND)) {
                case KIND_BOUNTY -> tickBounty(player, qid, op, data);
                case KIND_INVESTIGATE -> tickInvestigation(player, qid, op, data);
                case KIND_ESCORT -> tickEscort(player, qid, op);
                case KIND_GRAND -> tickGrand(player, qid, op);
                default -> com.pablo.tenseicraft.court.CourtFieldOps.tick(player, qid, op, data);
            }
        }
    }

    // ------------------------------------------------------------------ Recompensa

    private static void tickBounty(ServerPlayer player, String qid, CompoundTag op, PlayerQuestData data) {
        ServerLevel level = player.serverLevel();
        BlockPos site = sitePos(op);
        int stage = op.getInt(K_STAGE);
        if (stage == 0) {
            if (horizontalDistSqr(player, site) < 56 * 56 && isReady(level, site)) {
                LivingEntity elite = spawnElite(player, qid, site, op.getString(K_NAME), "bounty",
                        rankOf(qid), 18.0, 0.07);
                if (elite != null) {
                    op.putUUID(K_TARGET, elite.getUUID());
                    op.putInt(K_STAGE, 1);
                    spawnMinions(player, qid, site, rankOf(qid), 2 + rankOf(qid).getIndex() / 2, "minion");
                    player.sendSystemMessage(Component.translatable("tenseicraft.field.bounty.found", op.getString(K_NAME))
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                    player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6F, 1.3F);
                }
            }
        } else if (stage == 1) {
            trackTarget(player, op, site, 0);
        }
    }

    // ------------------------------------------------------------------ Investigación

    private static void tickInvestigation(ServerPlayer player, String qid, CompoundTag op, PlayerQuestData data) {
        ServerLevel level = player.serverLevel();
        BlockPos site = sitePos(op);
        int stage = op.getInt(K_STAGE);
        double d2 = horizontalDistSqr(player, site);

        if (stage == 0) {
            if (d2 > 80 * 80) return;
            int mask = op.getInt("Clues");
            int theme = op.getInt(K_THEME);
            for (int i = 0; i < 3; i++) {
                if ((mask & (1 << i)) != 0) continue;
                int cx = site.getX() + op.getInt("C" + i + "X");
                int cz = site.getZ() + op.getInt("C" + i + "Z");
                if (!level.hasChunkAt(new BlockPos(cx, 0, cz))) continue;
                int cy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);

                for (int h = 0; h < 8; h++) {
                    level.sendParticles(player, ParticleTypes.END_ROD, true, cx + 0.5, cy + 0.3 + h * 1.4, cz + 0.5,
                            1, 0.05, 0.15, 0.05, 0.0);
                }
                level.sendParticles(player, ParticleTypes.WAX_ON, true, cx + 0.5, cy + 0.4, cz + 0.5, 4, 0.4, 0.2, 0.4, 0.0);

                double dx = player.getX() - (cx + 0.5);
                double dz = player.getZ() - (cz + 0.5);
                if (dx * dx + dz * dz < 2.8 * 2.8 && Math.abs(player.getY() - cy) < 4.0) {
                    mask |= (1 << i);
                    op.putInt("Clues", mask);
                    player.sendSystemMessage(Component.translatable("tenseicraft.field.investigate.clue_found", Integer.bitCount(mask))
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                    player.sendSystemMessage(Component.translatable("tenseicraft.field.investigate.clue." + theme + "." + i)
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
                    progress(player, qid, 1);
                }
            }
            if (mask == 0b111) {
                op.putInt(K_STAGE, 1);
                player.sendSystemMessage(Component.translatable("tenseicraft.field.investigate.culprit." + theme, op.getString(K_NAME))
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            }
        } else if (stage == 1) {
            if (d2 < 56 * 56 && isReady(level, site)) {
                RandomSource random = level.getRandom();
                double a = random.nextDouble() * Math.PI * 2;
                BlockPos spot = surface(level, site.offset((int) (Math.cos(a) * 14), 0, (int) (Math.sin(a) * 14)));
                LivingEntity culprit = spawnElite(player, qid, spot, op.getString(K_NAME), "culprit",
                        rankOf(qid), 16.0, 0.065);
                if (culprit != null) {
                    op.putUUID(K_TARGET, culprit.getUUID());
                    op.putInt(K_STAGE, 2);
                    spawnMinions(player, qid, spot, rankOf(qid), 1 + rankOf(qid).getIndex() / 2, "minion");
                    player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.5F, 1.4F);
                }
            }
        } else if (stage == 2) {
            trackTarget(player, op, site, 1);
        }
    }

    /** Sigue al objetivo vivo (élite o culpable). Si desapareció sin morir, lo vuelve a generar. */
    public static void trackTarget(ServerPlayer player, CompoundTag op, BlockPos site, int respawnStage) {
        ServerLevel level = player.serverLevel();
        Entity e = op.hasUUID(K_TARGET) ? level.getEntity(op.getUUID(K_TARGET)) : null;
        if (e instanceof LivingEntity le && le.isAlive()) {
            op.putInt(K_LOST, 0);
            if (player.distanceToSqr(le) < 36 * 36) {
                le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
            }
            return;
        }
        if (horizontalDistSqr(player, site) < 40 * 40 && isReady(level, site)) {
            int lost = op.getInt(K_LOST) + 10;
            op.putInt(K_LOST, lost);
            if (lost > 100) {
                op.putInt(K_LOST, 0);
                op.putInt(K_STAGE, respawnStage);
            }
        }
    }

    // ------------------------------------------------------------------ Escolta

    private static boolean spawnEscort(ServerPlayer player, Quest quest, CompoundTag op, int rankIdx) {
        ServerLevel level = player.serverLevel();
        AdventurerNpcEntity apprentice = ModEntities.ADVENTURER_NPC.get().create(level);
        if (apprentice == null) return false;
        AdventurerRank r = AdventurerRank.fromIndex(Math.max(0, rankIdx - 1));
        String name = APPRENTICE_NAMES[level.getRandom().nextInt(APPRENTICE_NAMES.length)];
        apprentice.moveTo(player.getX() + 1.0, player.getY(), player.getZ() + 1.0, player.getYRot(), 0.0F);
        apprentice.setData(ModAttachments.MOB_RANK, r.getIndex());
        apprentice.finalizeSpawn(level, level.getCurrentDifficultyAt(player.blockPosition()), MobSpawnType.EVENT, null);
        apprentice.setRank(r);
        apprentice.setCustomName(Component.translatable(escortKey(quest.id(), "npc_name"), name)
                .withStyle(isCourt(quest.id()) ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN));
        apprentice.setCustomNameVisible(true);
        apprentice.setPersistenceRequired();
        tag(apprentice, quest.id(), player.getUUID(), "escort");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            apprentice.setDropChance(slot, 0.0F);
        }
        level.addFreshEntity(apprentice);
        AttributeInstance hp = apprentice.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(40.0 + rankIdx * 25.0 + player.getMaxHealth() * 0.5);
        apprentice.setHealth(apprentice.getMaxHealth());
        apprentice.hire(player, 3);
        // La escolta entra en el grupo aunque ya seáis 4: ocupa la 5.ª plaza
        com.pablo.tenseicraft.party.PartyManager.addCompanion(player, apprentice, true);

        op.putUUID(K_TARGET, apprentice.getUUID());
        op.putString(K_NAME, name);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, apprentice.getX(), apprentice.getY() + 1.0, apprentice.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
        player.sendSystemMessage(Component.translatable("tenseicraft.npc.adventurer.banter_format",
                apprentice.getDisplayName(), Component.translatable(escortKey(quest.id(), "hello"), player.getName())));
        return true;
    }

    private static void tickEscort(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = sitePos(op);
        if (op.getInt(K_STAGE) >= 2) return;
        Entity e = op.hasUUID(K_TARGET) ? level.getEntity(op.getUUID(K_TARGET)) : null;

        if (!(e instanceof AdventurerNpcEntity adv) || !adv.isAlive()) {
            int lost = op.getInt(K_LOST) + 10;
            op.putInt(K_LOST, lost);
            if (lost % 400 == 200) {
                player.sendSystemMessage(Component.translatable("tenseicraft.field.escort.lost", op.getString(K_NAME),
                        op.getInt("LX"), op.getInt("LZ")).withStyle(ChatFormatting.YELLOW));
            }
            return;
        }
        op.putInt(K_LOST, 0);
        op.putInt("LX", adv.getBlockX());
        op.putInt("LZ", adv.getBlockZ());
        if (!adv.isHiredBy(player)) {
            adv.hire(player, 2);
            com.pablo.tenseicraft.party.PartyManager.addCompanion(player, adv, true);
        }

        double total = Math.max(1.0, Math.hypot(site.getX() - op.getInt("OX"), site.getZ() - op.getInt("OZ")));
        double remaining = Math.hypot(site.getX() - adv.getX(), site.getZ() - adv.getZ());
        double done = 1.0 - remaining / total;

        if (!op.getBoolean("Ambush") && done >= 0.45) {
            op.putBoolean("Ambush", true);
            spawnAmbush(player, qid, adv);
        }

        if (remaining < 10.0) {
            op.putInt(K_STAGE, 2);
            adv.dismissContract();
            adv.getNavigation().stop();
            player.sendSystemMessage(Component.translatable("tenseicraft.npc.adventurer.banter_format",
                    adv.getDisplayName(), Component.translatable(escortKey(qid, "thanks"), player.getName())));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, adv.getX(), adv.getY() + 1.2, adv.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
            level.playSound(null, adv.getX(), adv.getY(), adv.getZ(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.2F);
            PENDING_VANISH.put(adv.getUUID(), 80);
            progress(player, qid, 1);
        } else if ((player.tickCount / 10) % 4 == 0) {
            player.displayClientMessage(Component.translatable("tenseicraft.field.escort.status",
                    op.getString(K_NAME), (int) remaining, compass(adv.blockPosition(), site),
                    (int) Math.ceil(adv.getHealth()), (int) Math.ceil(adv.getMaxHealth())).withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static void spawnAmbush(ServerPlayer player, String qid, AdventurerNpcEntity escort) {
        ServerLevel level = player.serverLevel();
        AdventurerRank rank = rankOf(qid);
        int count = 2 + rank.getIndex();
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = 10 + random.nextDouble() * 4;
            BlockPos pos = surface(level, BlockPos.containing(escort.getX() + Math.cos(a) * r, escort.getY(), escort.getZ() + Math.sin(a) * r));
            if (isCourt(qid)) {
                // A los aprendices de la Corte los embosca la Orden del Eclipse
                Mob cultist = com.pablo.tenseicraft.court.CourtFieldOps.spawnCultist(player, qid, pos, rank,
                        i == 0 && rank.getIndex() >= AdventurerRank.C.getIndex(), "ambush", 5.0, 0.045);
                if (cultist != null) cultist.setTarget(escort);
                continue;
            }
            EntityType<? extends Mob> type = rank.getIndex() >= AdventurerRank.C.getIndex() && i == 0
                    ? ModEntities.OUTLAW.get() : ModEntities.BANDIT.get();
            Mob mob = spawnMob(level, type, pos, qid, player.getUUID(), "ambush");
            if (mob != null) {
                GuildScaling.apply(mob, player, rank, 5.0, 0.045);
                mob.setTarget(escort);
            }
        }
        player.sendSystemMessage(Component.translatable("tenseicraft.field.escort.ambush").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.7F, 1.1F);
    }

    // ------------------------------------------------------------------ Gran Encargo

    private static void tickGrand(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = sitePos(op);
        int stage = op.getInt(K_STAGE);
        String barKey = player.getUUID() + "|" + qid;

        if (stage == 0) {
            if (horizontalDistSqr(player, site) < 44 * 44 && isReady(level, site)) {
                op.putInt(K_STAGE, 1);
                op.putInt("Wave", 1);
                spawnGrandWave(player, qid, op, site, 1);
                player.sendSystemMessage(Component.translatable("tenseicraft.field.grand.begin." + op.getInt(K_THEME))
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            }
            return;
        }
        if (stage != 1) return;

        ServerBossEvent bar = GRAND_BARS.computeIfAbsent(barKey, k -> new ServerBossEvent(Component.empty(),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6));
        List<ServerPlayer> squad = squadNear(player, site, 96.0);
        for (ServerPlayer sp : new ArrayList<>(bar.getPlayers())) {
            if (!squad.contains(sp)) bar.removePlayer(sp);
        }
        for (ServerPlayer sp : squad) bar.addPlayer(sp);

        if (!isReady(level, site)) return;
        List<Mob> alive = level.getEntitiesOfClass(Mob.class, new AABB(site).inflate(72.0), m -> m.isAlive()
                && qid.equals(m.getPersistentData().getString(TAG_QUEST))
                && m.getPersistentData().hasUUID(TAG_OWNER)
                && player.getUUID().equals(m.getPersistentData().getUUID(TAG_OWNER)));

        int wave = op.getInt("Wave");
        int size = Math.max(1, op.getInt("WaveSize"));
        Component title = Component.translatable("tenseicraft.quest.grand." + op.getInt(K_THEME) + ".title");
        bar.setName(wave > GRAND_WAVES
                ? Component.translatable("tenseicraft.field.grand.bar_boss", title)
                : Component.translatable("tenseicraft.field.grand.bar_wave", title, wave, GRAND_WAVES, alive.size()));
        bar.setProgress(Mth.clamp(alive.size() / (float) size, 0.0F, 1.0F));

        for (Mob m : alive) {
            if (m.getTarget() == null || !m.getTarget().isAlive()) {
                ServerPlayer nearest = squad.isEmpty() ? player : squad.get(0);
                m.setTarget(nearest);
            }
        }

        long now = level.getGameTime();
        if (!alive.isEmpty() || now - op.getLong("WaveAt") < 60L) return;

        progress(player, qid, 1);
        if (wave < GRAND_WAVES) {
            op.putInt("Wave", wave + 1);
            spawnGrandWave(player, qid, op, site, wave + 1);
            for (ServerPlayer sp : squad) {
                sp.displayClientMessage(Component.translatable("tenseicraft.field.grand.next_wave", wave + 1, GRAND_WAVES)
                        .withStyle(ChatFormatting.GOLD), true);
                sp.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6F, 1.0F);
            }
        } else if (wave == GRAND_WAVES) {
            op.putInt("Wave", wave + 1);
            spawnGrandBoss(player, qid, op, site);
        } else {
            op.putInt(K_STAGE, 2);
            ServerBossEvent removed = GRAND_BARS.remove(barKey);
            if (removed != null) removed.removeAllPlayers();
            for (ServerPlayer sp : squad) {
                sp.sendSystemMessage(Component.translatable("tenseicraft.field.grand.victory").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                sp.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            level.sendParticles(ParticleTypes.FIREWORK, site.getX() + 0.5, site.getY() + 3, site.getZ() + 0.5, 80, 2.0, 2.0, 2.0, 0.2);
        }
    }

    public static List<ServerPlayer> squadNear(ServerPlayer owner, BlockPos site, double radius) {
        List<ServerPlayer> out = new ArrayList<>();
        List<ServerPlayer> members = new ArrayList<>(PartyManager.getOnlinePartyMembers(owner));
        if (!members.contains(owner)) members.add(owner);
        for (ServerPlayer sp : members) {
            if (sp.level() == owner.level() && horizontalDistSqr(sp, site) < radius * radius) {
                out.add(sp);
            }
        }
        if (out.isEmpty()) out.add(owner);
        return out;
    }

    private static void spawnGrandWave(ServerPlayer player, String qid, CompoundTag op, BlockPos site, int wave) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        AdventurerRank rank = rankOf(qid);
        int squad = squadNear(player, site, 96.0).size();
        int count = Math.min(14, 3 + wave + 2 * (squad - 1));
        double hpSec = (3.5 + wave) * (1.0 + 0.5 * (squad - 1));
        double hit = 0.035 + 0.005 * wave;
        int theme = op.getInt(K_THEME);

        int spawned = 0;
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = 8 + random.nextDouble() * 7;
            BlockPos pos = surface(level, site.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
            EntityType<? extends Mob> type = grandMobType(theme, wave, i, random);
            Mob mob = spawnMob(level, type, pos, qid, player.getUUID(), "wave");
            if (mob == null) continue;
            if (theme == 2) {
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                mob.setDropChance(EquipmentSlot.HEAD, 0.0F);
            }
            GuildScaling.apply(mob, player, rank, hpSec, hit);
            mob.setTarget(player);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 10, 0.3, 0.5, 0.3, 0.02);
            spawned++;
        }
        op.putInt("WaveSize", Math.max(1, spawned));
        op.putLong("WaveAt", level.getGameTime());
    }

    private static EntityType<? extends Mob> grandMobType(int theme, int wave, int index, RandomSource random) {
        return switch (theme) {
            case 1 -> (wave >= 3 && index % 3 == 0) ? ModEntities.HORNLESS_VOIDBORN.get()
                    : (index % 2 == 0 ? ModEntities.VOIDBORN.get() : ModEntities.VOIDBORN_LEECH.get());
            case 2 -> (wave >= 4 && index % 4 == 0) ? EntityType.WITHER_SKELETON
                    : (index % 3 == 0 ? EntityType.SKELETON : (wave >= 2 && random.nextBoolean() ? EntityType.HUSK : EntityType.ZOMBIE));
            default -> (wave >= 3 && index % 4 == 0) ? ModEntities.OUTLAW.get() : ModEntities.BANDIT.get();
        };
    }

    private static void spawnGrandBoss(ServerPlayer player, String qid, CompoundTag op, BlockPos site) {
        ServerLevel level = player.serverLevel();
        int theme = op.getInt(K_THEME);
        int squad = squadNear(player, site, 96.0).size();
        BlockPos pos = surface(level, site);
        EntityType<? extends Mob> type = switch (theme) {
            case 1 -> ModEntities.HORNED_VOIDBORN.get();
            case 2 -> ModEntities.UNDEAD_ADVENTURER.get();
            default -> ModEntities.OUTLAW.get();
        };
        Mob boss = spawnMob(level, type, pos, qid, player.getUUID(), "boss");
        if (boss == null) return;
        boss.setCustomName(Component.translatable("tenseicraft.field.grand.boss_name." + theme).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        boss.setCustomNameVisible(true);
        AdventurerRank rank = rankOf(qid);
        GuildScaling.apply(boss, player, rank.getNextRank(), 32.0 * (1.0 + 0.6 * (squad - 1)), 0.085);
        boss.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 600, 0, false, false));
        boss.setTarget(player);
        op.putInt("WaveSize", 1);
        op.putLong("WaveAt", level.getGameTime());
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
        level.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.2F, 0.9F);
        for (ServerPlayer sp : squadNear(player, site, 96.0)) {
            sp.sendSystemMessage(Component.translatable("tenseicraft.field.grand.boss_arrives." + theme).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
    }

    // ================================================================== Generación de criaturas

    public static void tag(Entity e, String qid, UUID owner, String role) {
        CompoundTag pd = e.getPersistentData();
        pd.putString(TAG_QUEST, qid);
        pd.putUUID(TAG_OWNER, owner);
        pd.putString(TAG_ROLE, role);
    }

    @Nullable
    public static Mob spawnMob(ServerLevel level, EntityType<? extends Mob> type, BlockPos pos, String qid, UUID owner, String role) {
        Mob mob = type.create(level);
        if (mob == null) return null;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360F, 0.0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        mob.setPersistenceRequired();
        tag(mob, qid, owner, role);
        level.addFreshEntity(mob);
        return mob.isRemoved() ? null : mob;
    }

    @Nullable
    private static LivingEntity spawnElite(ServerPlayer player, String qid, BlockPos site, String name, String role,
                                           AdventurerRank rank, double hpSec, double hit) {
        ServerLevel level = player.serverLevel();
        EntityType<? extends Mob> type;
        if (rank.getIndex() <= AdventurerRank.E.getIndex()) {
            type = ModEntities.BANDIT.get();
        } else if (rank.getIndex() <= AdventurerRank.C.getIndex() || level.getRandom().nextBoolean()) {
            type = ModEntities.OUTLAW.get();
        } else {
            type = ModEntities.ROGUE_MAGE.get();
        }
        Mob elite = spawnMob(level, type, surface(level, site), qid, player.getUUID(), role);
        if (elite == null) return null;
        MutableComponent display = Component.translatable("tenseicraft.field.bounty.elite_name", name)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        elite.setCustomName(display);
        elite.setCustomNameVisible(true);
        elite.restrictTo(site, 20);
        GuildScaling.apply(elite, player, rank.getNextRank(), hpSec, hit);
        AttributeInstance armor = elite.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.setBaseValue(armor.getBaseValue() + 2.0 + rank.getIndex() * 2.0);
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, elite.getX(), elite.getY() + 2.0, elite.getZ(), 6, 0.3, 0.3, 0.3, 0.0);
        return elite;
    }

    private static void spawnMinions(ServerPlayer player, String qid, BlockPos around, AdventurerRank rank, int count, String role) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            BlockPos pos = surface(level, around.offset((int) (Math.cos(a) * 5), 0, (int) (Math.sin(a) * 5)));
            Mob mob = spawnMob(level, ModEntities.BANDIT.get(), pos, qid, player.getUUID(), role);
            if (mob != null) {
                mob.restrictTo(around, 20);
                GuildScaling.apply(mob, player, rank, 5.0, 0.04);
            }
        }
    }

    // ================================================================== Progreso / fallo / limpieza

    private static List<ServerPlayer> recipients(ServerPlayer owner) {
        List<ServerPlayer> list = new ArrayList<>(PartyManager.getOnlinePartyMembers(owner));
        if (!list.contains(owner)) list.add(owner);
        return list;
    }

    public static void progress(ServerPlayer owner, String qid, int amount) {
        Quest quest = QuestRegistry.getQuest(qid);
        if (quest == null) return;
        for (ServerPlayer p : recipients(owner)) {
            PlayerQuestData d = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (d == null || !d.isQuestActive(qid)) continue;
            if (!d.addProgress(qid, amount)) continue;
            int cur = d.getProgress(qid);
            boolean done = d.isCompleted(qid);
            ModNetworking.sendQuestToast(p, quest.titleKey(), cur + "/" + quest.targetCount(), done);
            if (done) {
                if (!isCourt(qid)) {
                    com.pablo.tenseicraft.quests.AdventurerPath.count(p, quest.type() == QuestType.GRAND_COMMISSION ? "grand_commissions" : "field_contracts");
                }
                d.clearQuestTargetPos(qid);
                p.sendSystemMessage(Component.translatable("tenseicraft.field.completed", quest.getTitle())
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                rewardCompanions(p, quest);
            }
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    /** Los compañeros contratados que participaron también progresan. */
    private static void rewardCompanions(ServerPlayer player, Quest quest) {
        int xp = 120 + quest.requiredRank().getIndex() * 60;
        if (quest.type() == QuestType.GRAND_COMMISSION) xp *= 3;
        for (AdventurerNpcEntity adv : player.serverLevel().getEntitiesOfClass(AdventurerNpcEntity.class,
                player.getBoundingBox().inflate(32.0), a -> a.isHiredBy(player) && !isFieldEntity(a))) {
            adv.addExperience(xp);
            player.sendSystemMessage(Component.translatable("tenseicraft.field.companion_xp", adv.getDisplayName(), xp)
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    public static void fail(ServerPlayer owner, String qid, String reasonKey) {
        for (ServerPlayer p : recipients(owner)) {
            PlayerQuestData d = p.getData(ModAttachments.PLAYER_QUEST_DATA);
            if (d == null || !d.isQuestActive(qid)) continue;
            d.failQuest(qid);
            d.removeFieldOp(qid);
            p.sendSystemMessage(Component.translatable(reasonKey).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            p.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0F, 0.8F);
            ModNetworking.syncQuestsToPlayer(p);
        }
    }

    private static void cleanup(ServerPlayer player, String qid, CompoundTag op) {
        ServerBossEvent bar = GRAND_BARS.remove(player.getUUID() + "|" + qid);
        if (bar != null) bar.removeAllPlayers();
        com.pablo.tenseicraft.court.CourtFieldOps.cleanup(player, qid);
        ServerLevel level = player.getServer() != null ? player.getServer().overworld() : null;
        if (level == null) return;
        if (op.hasUUID(K_TARGET)) {
            Entity e = level.getEntity(op.getUUID(K_TARGET));
            if (e instanceof AdventurerNpcEntity adv) {
                adv.dismissContract();
                level.sendParticles(ParticleTypes.POOF, adv.getX(), adv.getY() + 0.8, adv.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                adv.discard();
            } else if (e != null && e.isAlive()) {
                e.discard();
            }
        }
        BlockPos site = sitePos(op);
        if (level.hasChunkAt(site)) {
            for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(site).inflate(72.0),
                    m -> qid.equals(m.getPersistentData().getString(TAG_QUEST)))) {
                m.discard();
            }
        }
    }

    public static boolean isFieldEntity(Entity e) {
        return e != null && e.getPersistentData().contains(TAG_QUEST);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (event.isCanceled() || victim.level().isClientSide()) return;
        CompoundTag pd = victim.getPersistentData();
        if (!pd.contains(TAG_QUEST) || !pd.hasUUID(TAG_OWNER)) return;
        MinecraftServer server = victim.getServer();
        if (server == null) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(pd.getUUID(TAG_OWNER));
        if (owner == null) return;
        String qid = pd.getString(TAG_QUEST);
        String role = pd.getString(TAG_ROLE);
        PlayerQuestData data = owner.getData(ModAttachments.PLAYER_QUEST_DATA);
        CompoundTag op = data != null ? data.getFieldOp(qid) : null;
        if (op == null || !data.isQuestActive(qid)) return;

        switch (role) {
            case "bounty" -> {
                op.putInt(K_STAGE, 2);
                progress(owner, qid, 1);
                owner.sendSystemMessage(Component.translatable("tenseicraft.field.bounty.defeated", op.getString(K_NAME))
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            case "culprit" -> {
                op.putInt(K_STAGE, 3);
                progress(owner, qid, 1);
                owner.sendSystemMessage(Component.translatable("tenseicraft.field.investigate.solved", op.getString(K_NAME))
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            case "escort" -> fail(owner, qid, "tenseicraft.field.escort.died");
            default -> com.pablo.tenseicraft.court.CourtFieldOps.onRoleDeath(owner, qid, role, op);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING_VANISH.isEmpty()) return;
        ServerLevel level = event.getServer().overworld();
        Iterator<Map.Entry<UUID, Integer>> it = PENDING_VANISH.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            it.remove();
            Entity e = level.getEntity(entry.getKey());
            if (e != null) {
                level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.8, e.getZ(), 15, 0.3, 0.5, 0.3, 0.02);
                e.discard();
            }
        }
    }

    // ================================================================== Utilidades

    public static boolean isCourt(String qid) {
        return com.pablo.tenseicraft.quests.CourtContractManager.isCourtContractId(qid);
    }

    private static String escortKey(String qid, String suffix) {
        return (isCourt(qid) ? "tenseicraft.field.court_escort." : "tenseicraft.field.escort.") + suffix;
    }

    public static AdventurerRank rankOf(String qid) {
        Quest q = QuestRegistry.getQuest(qid);
        return q != null ? q.requiredRank() : AdventurerRank.F;
    }

    public static BlockPos sitePos(CompoundTag op) {
        return new BlockPos(op.getInt("X"), op.getInt("Y"), op.getInt("Z"));
    }

    public static double horizontalDistSqr(Entity e, BlockPos p) {
        double dx = e.getX() - (p.getX() + 0.5);
        double dz = e.getZ() - (p.getZ() + 0.5);
        return dx * dx + dz * dz;
    }

    public static boolean isReady(ServerLevel level, BlockPos pos) {
        return level.isPositionEntityTicking(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    public static BlockPos surface(ServerLevel level, BlockPos pos) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return new BlockPos(pos.getX(), Math.max(level.getMinBuildHeight() + 1, y), pos.getZ());
    }

    private static String compass(BlockPos from, BlockPos to) {
        double angle = Math.toDegrees(Math.atan2(to.getZ() - from.getZ(), to.getX() - from.getX()));
        // 0° = Este; Minecraft: +Z = Sur
        String[] dirs = {"E", "SE", "S", "SO", "O", "NO", "N", "NE"};
        int idx = (int) Math.floorMod(Math.round(angle / 45.0), 8L);
        return dirs[idx];
    }

    /** Busca un punto de superficie seco a cierta distancia del origen (genera chunks: se llama solo al aceptar). */
    @Nullable
    public static BlockPos findSite(ServerLevel level, BlockPos origin, int minDist, int maxDist) {
        RandomSource random = level.getRandom();
        BlockPos fallback = null;
        for (int attempt = 0; attempt < 14; attempt++) {
            double a = random.nextDouble() * Math.PI * 2;
            int d = minDist + random.nextInt(Math.max(1, maxDist - minDist));
            int x = origin.getX() + (int) Math.round(Math.cos(a) * d);
            int z = origin.getZ() + (int) Math.round(Math.sin(a) * d);
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos candidate = new BlockPos(x, y, z);
            if (fallback == null) fallback = candidate;
            if (y <= level.getSeaLevel() || y > 150) continue;
            BlockState ground = level.getBlockState(candidate.below());
            if (!ground.getFluidState().isEmpty() || !level.getBlockState(candidate).getFluidState().isEmpty()) continue;
            if (CapitalCityManager.isNearInitialCapital(candidate, 40)) continue;
            return candidate;
        }
        return fallback;
    }

    /** Lectura para el comando de prueba. */
    public static String describe(PlayerQuestData data) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, CompoundTag> e : data.getFieldOps().entrySet()) {
            sb.append(e.getKey()).append(" -> ").append(e.getValue()).append('\n');
        }
        return sb.length() == 0 ? "(sin contratos de campo)" : sb.toString();
    }

    /** Teletransporta al jugador cerca del objetivo del contrato fijado (comando de prueba). */
    public static boolean teleportToPinned(ServerPlayer player) {
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        if (data == null) return false;
        String qid = data.getPinnedQuestId();
        BlockPos pos = data.getQuestTargetPos(qid);
        if (pos == null) return false;
        ServerLevel overworld = player.getServer() != null ? player.getServer().overworld() : null;
        if (overworld == null) return false;
        BlockPos spot = surface(overworld, pos.offset(20, 0, 0));
        player.teleportTo(overworld, spot.getX() + 0.5, spot.getY() + 1, spot.getZ() + 0.5, player.getYRot(), player.getXRot());
        return true;
    }

    private static PlayerRpgData rpg(ServerPlayer p) {
        return p.getData(ModAttachments.PLAYER_RPG_DATA);
    }
}
