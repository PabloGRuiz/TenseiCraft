package com.pablo.tenseicraft.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.SoulDensity;
import com.pablo.tenseicraft.data.StatType;
import com.pablo.tenseicraft.entities.GrimoireEntity;
import com.pablo.tenseicraft.events.LevelCheckEvents;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.spiritual.SpiritualSpells;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SummonGrimoirePayload;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.network.EquipmentChangedPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public class RpgKitCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), "tenseikit");
        register(event.getDispatcher(), "tckit");
        register(event.getDispatcher(), "kit");
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, String commandName) {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal(commandName)
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    showUsage(player);
                    return 1;
                })
                .then(Commands.literal("regular")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveRegularKit(player);
                            return 1;
                        }))
                .then(Commands.literal("avanzado")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedKit(player, false);
                            return 1;
                        })
                        .then(Commands.literal("2")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    giveAdvancedKit(player, true);
                                    return 1;
                                })))
                .then(Commands.literal("avanzado2")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedKit(player, true);
                            return 1;
                        }))
                .then(Commands.literal("advanced")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedKit(player, false);
                            return 1;
                        })
                        .then(Commands.literal("2")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    giveAdvancedKit(player, true);
                                    return 1;
                                }))
                        .then(Commands.literal("mage")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    giveAdvancedMageKit(player);
                                    return 1;
                                })))
                .then(Commands.literal("advanced2")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedKit(player, true);
                            return 1;
                        }))
                .then(Commands.literal("advanced_mage")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedMageKit(player);
                            return 1;
                        }))
                .then(Commands.literal("mago_avanzado")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedMageKit(player);
                            return 1;
                        }))
                .then(Commands.literal("mage")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            giveAdvancedMageKit(player);
                            return 1;
                        }));

        dispatcher.register(cmd);
    }

    private static void showUsage(ServerPlayer player) {
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.usage.header"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.usage.regular"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.usage.avanzado"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.usage.avanzado2"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.usage.advanced_mage"));
        player.sendSystemMessage(Component.empty());
    }

    /**
     * Kit 1: Regular — Rango D a punto de ascender a Rango C (Nivel 45), armadura y herramientas de hierro.
     */
    public static void giveRegularKit(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int reqAscension = AdventurerRank.D.getRequiredAscensionLevel(); // 45
        if (data != null) {
            prepareBaseRpgState(player, data, AdventurerRank.D, reqAscension, null, GreekGod.ARES.getId());
            data.setLastNotifiedMilestone(0);
            finalizeAndSyncPlayer(player, data);
            LevelCheckEvents.checkAndPromptMilestones(player);
        } else {
            player.setExperienceLevels(Math.max(player.experienceLevel, reqAscension));
        }

        // Armadura completa de Hierro y Escudo
        equipOrGive(player, EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        equipOrGive(player, EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        equipOrGive(player, EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        equipOrGive(player, EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        equipOrGive(player, EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));

        // Set completo de armas y herramientas de Hierro
        equipOrGive(player, EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        giveItem(player, new ItemStack(Items.IRON_PICKAXE));
        giveItem(player, new ItemStack(Items.IRON_AXE));
        giveItem(player, new ItemStack(Items.IRON_SHOVEL));
        giveItem(player, new ItemStack(Items.IRON_HOE));

        // Provisiones y frascos de experiencia
        giveItem(player, new ItemStack(Items.COOKED_BEEF, 32));
        giveItem(player, new ItemStack(ModItems.RPG_EXPERIENCE_BOTTLE.get(), 2));
        giveItem(player, new ItemStack(ModItems.HIGH_EXPERIENCE_BOTTLE.get(), 2));

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0F, 1.0F);

        int pendingPoints = (data != null) ? data.getPendingPointsCount() : (reqAscension - 1);
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.regular.title"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.regular.rank", AdventurerRank.D.getBadge(), reqAscension));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.points", pendingPoints));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.armor"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.tools"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.provisions"));
        player.sendSystemMessage(Component.empty());
    }

    /**
     * Kits 2 y 3: Avanzado (Densidad Normal) y Avanzado 2 (Alma Alta/Irregular + Furia Primordial desbloqueada).
     * Ambos en Rango A, Nivel 90, estadísticas aleatorias repartidas y Espada Espiritual lista para nombrar con afinidad máxima.
     */
    public static void giveAdvancedKit(ServerPlayer player, boolean densePrimordial) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        SoulDensity targetDensity = densePrimordial ? SoulDensity.IRREGULAR : SoulDensity.MODERATE;
        int targetLevel = 90;

        if (data != null) {
            prepareBaseRpgState(player, data, AdventurerRank.A, targetLevel, targetDensity, GreekGod.ARES.getId());
            distributePointsRandomly(player, data, false);
            data.setReceivedSpiritualSword(true);
            data.setReaperOfficial(true);

            if (densePrimordial) {
                data.setSwordRejectionTriggered(true);
                data.setAliceSentToRedfox(true);
                data.setPrimordialFuryTabUnlocked(true);
                data.setPrimordialFuryTrained(true);
                data.setPrimordialFuryActive(false);
                data.setPrimordialFuryCharge(100.0f);
            }

            finalizeAndSyncPlayer(player, data);
        } else {
            player.setExperienceLevels(Math.max(player.experienceLevel, targetLevel));
        }

        // Armadura de Diamante + Escudo
        equipOrGive(player, EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        equipOrGive(player, EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        equipOrGive(player, EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        equipOrGive(player, EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        equipOrGive(player, EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));

        // Espada Espiritual sin nombrar con afinidad máxima esperando ser nombrada
        ItemStack sword = new ItemStack(ModItems.SPIRITUAL_SWORD.get());
        SpiritualSwordItem.setReadyToName(sword, true);
        if (!densePrimordial) {
            SpiritualSwordItem.setFirstReleaseUnlocked(sword, true);
            SpiritualSwordItem.setAffinity(sword, 200);
        } else {
            SpiritualSwordItem.setAffinity(sword, 100);
        }
        equipOrGive(player, EquipmentSlot.MAINHAND, sword);

        giveItem(player, new ItemStack(Items.COOKED_BEEF, 32));
        giveItem(player, new ItemStack(Items.GOLDEN_APPLE, 8));

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARMOR_EQUIP_DIAMOND.value(), SoundSource.PLAYERS, 1.0F, 1.0F);

        int fort = (data != null) ? data.getTotalStatPoints(player, StatType.FORTITUDE) : 0;
        int dex = (data != null) ? data.getTotalStatPoints(player, StatType.DEXTERITY) : 0;
        int spi = (data != null) ? data.getTotalStatPoints(player, StatType.SPIRIT) : 0;
        int lck = (data != null) ? data.getTotalStatPoints(player, StatType.LUCK) : 0;
        int dmg = (data != null) ? data.getTotalStatPoints(player, StatType.DAMAGE) : 0;
        int allocated = (data != null) ? data.getAllocatedPointsCount() : 0;

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable(densePrimordial
                ? "tenseicraft.cmd.kit.advanced2.title"
                : "tenseicraft.cmd.kit.advanced.title"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.rank", AdventurerRank.A.getBadge(), targetLevel));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.stats", fort, dex, spi, lck, dmg, allocated));
        player.sendSystemMessage(Component.translatable(densePrimordial
                ? "tenseicraft.cmd.kit.advanced.soul_dense"
                : "tenseicraft.cmd.kit.advanced.soul_normal"));
        if (densePrimordial) {
            player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.primordial"));
        }
        player.sendSystemMessage(Component.translatable(densePrimordial
                ? "tenseicraft.cmd.kit.advanced.sword_dense"
                : "tenseicraft.cmd.kit.advanced.sword_normal"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.armor"));
        player.sendSystemMessage(Component.empty());
    }

    /**
     * Kit 4: Advanced Mage — Rango A, Nivel 90, stats orientadas a Espíritu, Grimorio con 2+ habilidades y Mana Zone.
     */
    public static void giveAdvancedMageKit(ServerPlayer player) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int targetLevel = 90;
        SpiritualSwordItem.BladeElement element = SpiritualSwordItem.BladeElement.IGNIS;
        int spellCount = 3;

        if (data != null) {
            prepareBaseRpgState(player, data, AdventurerRank.A, targetLevel, SoulDensity.MODERATE, GreekGod.ATHENA.getId());
            distributePointsRandomly(player, data, true);

            data.unlockSkill("magic_affinity");
            data.setHasCourtGrimoire(true);

            element = GrimoireElementHelper.ensurePlayerElement(player, data);
            AbstractSpell starter = GrimoireElementHelper.getStarterSpell(element);
            if (starter != null) {
                data.unlockGrimoireSpell(starter.getSpellId(), 3);
            }

            // Garantizar al menos 2 hechizos elementales adicionales del Grimorio
            List<AbstractSpell> pool = GrimoireElementHelper.getRankCSpellPool(element);
            int extraAdded = 0;
            for (AbstractSpell candidate : pool) {
                if (candidate == null || candidate == starter) continue;
                data.unlockGrimoireSpell(candidate.getSpellId(), 3);
                extraAdded++;
                if (extraAdded >= 2) break;
            }
            data.setGrimoireRankCSpellClaimed(true);

            // Desbloquear e inscribir Mana Zone
            data.setManaZoneUnlocked(true);
            AbstractSpell manaZone = SpiritualSpells.MANA_ZONE.get();
            if (manaZone != null) {
                data.unlockGrimoireSpell(manaZone.getSpellId(), 1);
            }

            // Invocar y equipar el Grimorio Personal al instante
            ServerLevel sl = player.serverLevel();
            SummonGrimoirePayload.discardPlayerGrimoires(sl, player);
            SummonGrimoirePayload.removeStrayGrimoires(player);
            data.setGrimoireSummoned(true);
            ItemStack grimoireStack = GrimoireElementHelper.buildGrimoireStack(player, data);
            Utils.setPlayerSpellbookStack(player, grimoireStack);
            GrimoireEntity grimoireEntity = new GrimoireEntity(sl, player, element);
            sl.addFreshEntity(grimoireEntity);
            PacketDistributor.sendToPlayer(player, new EquipmentChangedPacket());

            spellCount = GrimoireElementHelper.countExpectedGrimoireSpells(data, element);
            finalizeAndSyncPlayer(player, data);
        } else {
            player.setExperienceLevels(Math.max(player.experienceLevel, targetLevel));
        }

        // Equipo de combate mágico
        equipOrGive(player, EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        equipOrGive(player, EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        equipOrGive(player, EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        equipOrGive(player, EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        equipOrGive(player, EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        giveItem(player, new ItemStack(Items.COOKED_BEEF, 32));
        giveItem(player, new ItemStack(Items.GOLDEN_APPLE, 8));

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.25F);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.1F, 1.1F);

        int fort = (data != null) ? data.getTotalStatPoints(player, StatType.FORTITUDE) : 0;
        int dex = (data != null) ? data.getTotalStatPoints(player, StatType.DEXTERITY) : 0;
        int spi = (data != null) ? data.getTotalStatPoints(player, StatType.SPIRIT) : 0;
        int lck = (data != null) ? data.getTotalStatPoints(player, StatType.LUCK) : 0;
        int dmg = (data != null) ? data.getTotalStatPoints(player, StatType.DAMAGE) : 0;
        int allocated = (data != null) ? data.getAllocatedPointsCount() : 0;
        Component elemComp = Component.translatable(element.getTranslationKey()).withStyle(element.getColor());

        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.mage.title"));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.rank", AdventurerRank.A.getBadge(), targetLevel));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.stats", fort, dex, spi, lck, dmg, allocated));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.mage.grimoire", elemComp, spellCount));
        player.sendSystemMessage(Component.translatable("tenseicraft.cmd.kit.advanced.armor"));
        player.sendSystemMessage(Component.empty());
    }

    private static void prepareBaseRpgState(
            ServerPlayer player,
            PlayerRpgData data,
            AdventurerRank rank,
            int rpgLevel,
            SoulDensity density,
            String defaultGodId
    ) {
        data.rollBirthStatsIfNeeded(player.getRandom());
        data.setDivineBlessingUnlocked(true);
        if (data.getPatronGodId().isEmpty()) {
            data.setPatronGodId(defaultGodId);
        }

        data.setRank(rank);
        data.setGuildRegistered(true);
        data.setReceivedAdventurerCard(true);

        data.setRpgLevel(rpgLevel);
        data.setRpgXp(0);

        if (density != null) {
            data.setSoulDensity(density, player.getRandom());
        }

        data.resetAllocatedPoints();
        data.setLifePoints(StatType.FORTITUDE, 0);
        data.setLifePoints(StatType.DEXTERITY, 0);
        data.setLifePoints(StatType.SPIRIT, 0);
        data.setLifePoints(StatType.LUCK, 0);
        data.setLifePoints(StatType.DAMAGE, 0);
        data.setBonusPendingPoints(0);

        // Limpiar flags de Furia Primordial por defecto (avanzado2 los activará luego)
        data.setSwordRejectionTriggered(false);
        data.setAliceSentToRedfox(false);
        data.setPrimordialFuryTabUnlocked(false);
        data.setPrimordialFuryTrained(false);
        data.setPrimordialFuryActive(false);
        data.setPrimordialFuryCharge(0.0f);

        player.setExperienceLevels(Math.max(player.experienceLevel, rpgLevel));
    }

    private static void distributePointsRandomly(ServerPlayer player, PlayerRpgData data, boolean mageWeighted) {
        RandomSource rand = player.getRandom();
        int cap = data.getSoulDensityStatCap();
        StatType[] allStats = StatType.values();

        while (data.getPendingPointsCount() > 0) {
            List<StatType> eligible = new ArrayList<>(4);
            for (StatType st : allStats) {
                if (data.getBaseStatPoints(st) < cap) {
                    eligible.add(st);
                }
            }
            if (eligible.isEmpty()) {
                // Todo al tope: con el techo blando los puntos extra siguen sumando (a mitad de rendimiento)
                eligible.addAll(List.of(allStats));
            }

            StatType chosen;
            if (!mageWeighted) {
                chosen = eligible.get(rand.nextInt(eligible.size()));
            } else {
                int totalWeight = 0;
                int[] weights = new int[eligible.size()];
                for (int i = 0; i < eligible.size(); i++) {
                    weights[i] = switch (eligible.get(i)) {
                        case SPIRIT -> 45;
                        case FORTITUDE -> 20;
                        case DEXTERITY -> 20;
                        case LUCK -> 15;
                        case DAMAGE -> 35;
                    };
                    totalWeight += weights[i];
                }
                int roll = rand.nextInt(totalWeight);
                int acc = 0;
                chosen = eligible.get(0);
                for (int i = 0; i < eligible.size(); i++) {
                    acc += weights[i];
                    if (roll < acc) {
                        chosen = eligible.get(i);
                        break;
                    }
                }
            }

            if (!data.allocatePoint(chosen)) {
                break;
            }
        }
    }

    private static void finalizeAndSyncPlayer(ServerPlayer player, PlayerRpgData data) {
        ModAttributesHandler.updatePlayerAttributes(player);
        player.setHealth(player.getMaxHealth());
        data.setCurrentMana(player, data.getMaxMana(player));
        data.setLastReleasedManaCap(data.getMaxMana(player));
        ModNetworking.syncToPlayer(player);
        ModNetworking.syncMana(player);
    }

    private static void equipOrGive(ServerPlayer player, EquipmentSlot slot, ItemStack stack) {
        if (player.getItemBySlot(slot).isEmpty()) {
            player.setItemSlot(slot, stack);
        } else {
            giveItem(player, stack);
        }
    }

    private static void giveItem(ServerPlayer player, ItemStack stack) {
        boolean added = player.getInventory().add(stack);
        if (!added || !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }
}
