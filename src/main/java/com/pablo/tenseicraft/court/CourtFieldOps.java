package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.entities.EclipseCultistEntity;
import com.pablo.tenseicraft.entities.ModEntities;
import com.pablo.tenseicraft.guild.GuildFieldOps;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.AntiMagicSwordItem;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.quests.CourtContractManager;
import com.pablo.tenseicraft.quests.PlayerQuestData;
import com.pablo.tenseicraft.quests.Quest;
import com.pablo.tenseicraft.quests.QuestRegistry;
import com.pablo.tenseicraft.quests.QuestType;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * Contratos de campo del tablón de la Corte. El estado vive en el CompoundTag de {@link GuildFieldOps}
 * (mismo guardado, marcador del mapa y reparto con el grupo); aquí está lo propio de cada tipo:
 * <ul>
 *   <li>Caza de Fugitivo: un mago de Iron's se esconde en el lugar marcado.</li>
 *   <li>Célula del Eclipse: un hechicero y sus acólitos acampan en el lugar.</li>
 *   <li>Anomalía de Maná: una grieta escupe 3 oleadas de voidborn; después hay que sellarla quedándose encima.</li>
 *   <li>Ritual de Sellado (semanal): sellar un círculo mientras la Orden ataca en oleadas; al final, un Hierofante.</li>
 * </ul>
 * La Prueba del Grimorio no tiene lugar: cuenta bajas con magia (o con la espada, en el camino Antimagia).
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class CourtFieldOps {

    public static final String KIND_FUGITIVE = "court_fugitive";
    public static final String KIND_CELL = "court_cell";
    public static final String KIND_ANOMALY = "court_anomaly";
    public static final String KIND_RITUAL = "court_ritual";

    private static final int ANOMALY_WAVES = 3;
    private static final int SEAL_TICKS = 100;
    private static final int RITUAL_WAVE_EVERY = 400;
    private static final double RITUAL_RADIUS = 9.0;
    private static final int VIOLET = 0x9A55FF;
    private static final int GOLD = 0xD9A441;

    private static final String[] FUGITIVE_NAMES = {
            "Ezran el Renegado", "Vaela Sin Sello", "Corvin Ojo de Ceniza", "Maris la Desterrada", "Oldric el Perjuro",
            "Sefa la Ladrona de Runas", "Hadrik Lengua de Hielo", "Ilse la Quemalibros", "Teodor el Exiliado"
    };

    private static final Map<String, ServerBossEvent> RITUAL_BARS = new HashMap<>();

    private CourtFieldOps() {}

    public static boolean isCourtFieldType(QuestType type) {
        return type == QuestType.COURT_FUGITIVE || type == QuestType.COURT_ECLIPSE_CELL
                || type == QuestType.COURT_MANA_ANOMALY || type == QuestType.COURT_RITUAL;
    }

    /** Elige el lugar y prepara el estado al aceptar. Devuelve null si no hay sitio válido. */
    @Nullable
    public static BlockPos prepare(ServerPlayer player, Quest quest, CompoundTag op, BlockPos origin, ServerLevel overworld) {
        RandomSource random = overworld.getRandom();
        switch (quest.type()) {
            case COURT_FUGITIVE -> {
                op.putString(GuildFieldOps.K_KIND, KIND_FUGITIVE);
                op.putString(GuildFieldOps.K_NAME, FUGITIVE_NAMES[random.nextInt(FUGITIVE_NAMES.length)]);
                return GuildFieldOps.findSite(overworld, origin, 160, 250);
            }
            case COURT_ECLIPSE_CELL -> {
                op.putString(GuildFieldOps.K_KIND, KIND_CELL);
                return GuildFieldOps.findSite(overworld, origin, 170, 260);
            }
            case COURT_MANA_ANOMALY -> {
                op.putString(GuildFieldOps.K_KIND, KIND_ANOMALY);
                op.putInt("Wave", 0);
                return GuildFieldOps.findSite(overworld, origin, 140, 230);
            }
            case COURT_RITUAL -> {
                op.putString(GuildFieldOps.K_KIND, KIND_RITUAL);
                op.putInt("Seal", 0);
                op.putInt("Wave", 0);
                return GuildFieldOps.findSite(overworld, origin, 240, 340);
            }
            default -> {
                return null;
            }
        }
    }

    public static void tick(ServerPlayer player, String qid, CompoundTag op, PlayerQuestData data) {
        switch (op.getString(GuildFieldOps.K_KIND)) {
            case KIND_FUGITIVE -> tickFugitive(player, qid, op);
            case KIND_CELL -> tickCell(player, qid, op);
            case KIND_ANOMALY -> tickAnomaly(player, qid, op);
            case KIND_RITUAL -> tickRitual(player, qid, op);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Caza de Fugitivo

    private static void tickFugitive(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = GuildFieldOps.sitePos(op);
        int stage = op.getInt(GuildFieldOps.K_STAGE);
        if (stage == 0) {
            if (GuildFieldOps.horizontalDistSqr(player, site) > 56 * 56 || !GuildFieldOps.isReady(level, site)) return;
            Quest quest = QuestRegistry.getQuest(qid);
            String mage = quest != null && quest.targetMobId() != null ? quest.targetMobId() : "pyromancer";
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", mage));
            Mob fugitive = null;
            if (type.create(level) instanceof Mob created) {
                created.discard();
                @SuppressWarnings("unchecked")
                EntityType<? extends Mob> mobType = (EntityType<? extends Mob>) type;
                fugitive = GuildFieldOps.spawnMob(level, mobType, GuildFieldOps.surface(level, site), qid, player.getUUID(), "fugitive");
            }
            if (fugitive == null) return;
            AdventurerRank rank = GuildFieldOps.rankOf(qid);
            fugitive.setCustomName(Component.translatable("tenseicraft.field.court_fugitive.name", op.getString(GuildFieldOps.K_NAME))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            fugitive.setCustomNameVisible(true);
            fugitive.restrictTo(site, 24);
            GuildScaling.apply(fugitive, player, rank.getNextRank(), 18.0, 0.07);
            fugitive.setTarget(player);
            op.putUUID(GuildFieldOps.K_TARGET, fugitive.getUUID());
            op.putInt(GuildFieldOps.K_STAGE, 1);
            SpawnVfx3dPayload.sendMagicCircle(level, fugitive.getX(), fugitive.getY() + 0.05, fugitive.getZ(), 0.0F, 90.0F, VIOLET, 3.0F, 40);
            player.sendSystemMessage(Component.translatable("tenseicraft.field.court_fugitive.found", op.getString(GuildFieldOps.K_NAME))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            player.playNotifySound(SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 0.8F, 1.0F);
        } else if (stage == 1) {
            GuildFieldOps.trackTarget(player, op, site, 0);
        }
    }

    // ------------------------------------------------------------------ Célula del Eclipse

    private static void tickCell(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = GuildFieldOps.sitePos(op);
        int stage = op.getInt(GuildFieldOps.K_STAGE);
        AdventurerRank rank = GuildFieldOps.rankOf(qid);
        if (stage == 0) {
            if (GuildFieldOps.horizontalDistSqr(player, site) > 56 * 56 || !GuildFieldOps.isReady(level, site)) return;
            int acolytes = 2 + rank.getIndex() / 2;
            int spawned = 0;
            if (spawnCultist(player, qid, GuildFieldOps.surface(level, site), rank, true, "cell", 14.0, 0.06) != null) spawned++;
            RandomSource random = level.getRandom();
            for (int i = 0; i < acolytes; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                BlockPos pos = GuildFieldOps.surface(level, site.offset((int) (Math.cos(a) * 5), 0, (int) (Math.sin(a) * 5)));
                if (spawnCultist(player, qid, pos, rank, false, "cell", 6.0, 0.045) != null) spawned++;
            }
            if (spawned == 0) return;
            op.putInt(GuildFieldOps.K_STAGE, 1);
            op.putInt("Size", spawned);
            player.sendSystemMessage(Component.translatable("tenseicraft.field.court_cell.found").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
            player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6F, 0.8F);
        } else if (stage == 1) {
            if (!GuildFieldOps.isReady(level, site)) return;
            List<Mob> alive = tagged(level, site, qid, player, "cell");
            if (alive.isEmpty()) {
                if (op.getInt(GuildFieldOps.K_LOST) < 40) {
                    // Puede que aún no hayan cargado: espera unos segundos antes de darla por limpia
                    op.putInt(GuildFieldOps.K_LOST, op.getInt(GuildFieldOps.K_LOST) + 10);
                    return;
                }
                op.putInt(GuildFieldOps.K_STAGE, 2);
                player.sendSystemMessage(Component.translatable("tenseicraft.field.court_cell.cleared").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                GuildFieldOps.progress(player, qid, 1);
                return;
            }
            op.putInt(GuildFieldOps.K_LOST, 0);
            if ((player.tickCount / 10) % 4 == 0 && GuildFieldOps.horizontalDistSqr(player, site) < 48 * 48) {
                player.displayClientMessage(Component.translatable("tenseicraft.field.court_cell.status", alive.size(),
                        Math.max(alive.size(), op.getInt("Size"))).withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            for (Mob m : alive) {
                m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
            }
        }
    }

    // ------------------------------------------------------------------ Anomalía de Maná

    private static void tickAnomaly(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = GuildFieldOps.sitePos(op);
        int stage = op.getInt(GuildFieldOps.K_STAGE);
        double d2 = GuildFieldOps.horizontalDistSqr(player, site);
        if (d2 < 90 * 90 && stage < 3) {
            riftParticles(level, player, site, stage == 2);
        }
        if (!GuildFieldOps.isReady(level, site)) return;

        if (stage == 0) {
            if (d2 > 22 * 22) return;
            op.putInt(GuildFieldOps.K_STAGE, 1);
            op.putInt("Wave", 1);
            spawnAnomalyWave(player, qid, op, site, 1);
            player.sendSystemMessage(Component.translatable("tenseicraft.field.court_anomaly.begin").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        } else if (stage == 1) {
            List<Mob> alive = tagged(level, site, qid, player, "wave");
            int wave = op.getInt("Wave");
            if (!alive.isEmpty() || level.getGameTime() - op.getLong("WaveAt") < 60L) {
                if (!alive.isEmpty() && (player.tickCount / 10) % 4 == 0) {
                    player.displayClientMessage(Component.translatable("tenseicraft.field.court_anomaly.wave", wave, ANOMALY_WAVES,
                            alive.size()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                for (Mob m : alive) {
                    if (m.getTarget() == null || !m.getTarget().isAlive()) m.setTarget(player);
                }
                return;
            }
            if (wave < ANOMALY_WAVES) {
                op.putInt("Wave", wave + 1);
                spawnAnomalyWave(player, qid, op, site, wave + 1);
                player.playNotifySound(SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.5F, 0.6F);
            } else {
                op.putInt(GuildFieldOps.K_STAGE, 2);
                op.putInt("Seal", 0);
                player.sendSystemMessage(Component.translatable("tenseicraft.field.court_anomaly.seal_now").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            }
        } else if (stage == 2) {
            int seal = op.getInt("Seal");
            boolean inside = d2 < 3.5 * 3.5 && Math.abs(player.getY() - site.getY()) < 4.0;
            seal = Mth.clamp(seal + (inside ? 10 : -5), 0, SEAL_TICKS);
            op.putInt("Seal", seal);
            int pct = seal * 100 / SEAL_TICKS;
            player.displayClientMessage(Component.translatable(inside ? "tenseicraft.field.court_anomaly.sealing"
                    : "tenseicraft.field.court_anomaly.come_back", pct).withStyle(ChatFormatting.AQUA), true);
            if (inside) {
                SpawnVfx3dPayload.sendMagicCircle(level, site.getX() + 0.5, site.getY() + 0.05, site.getZ() + 0.5, 0.0F, 90.0F,
                        VIOLET, 2.5F + pct / 50.0F, 12);
            }
            if (seal >= SEAL_TICKS) {
                op.putInt(GuildFieldOps.K_STAGE, 3);
                SpawnVfx3dPayload.sendShockwave(level, site.getX() + 0.5, site.getY() + 0.2, site.getZ() + 0.5, VIOLET, 6.0F, 24);
                level.playSound(null, site, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2F, 0.8F);
                player.sendSystemMessage(Component.translatable("tenseicraft.field.court_anomaly.sealed").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                GuildFieldOps.progress(player, qid, 1);
            }
        }
    }

    private static void spawnAnomalyWave(ServerPlayer player, String qid, CompoundTag op, BlockPos site, int wave) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        AdventurerRank rank = GuildFieldOps.rankOf(qid);
        int count = Math.min(10, 2 + wave + rank.getIndex() / 2);
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = 5 + random.nextDouble() * 6;
            BlockPos pos = GuildFieldOps.surface(level, site.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
            EntityType<? extends Mob> type = (wave == ANOMALY_WAVES && i == 0) ? ModEntities.HORNLESS_VOIDBORN.get()
                    : (i % 2 == 0 ? ModEntities.VOIDBORN.get() : ModEntities.VOIDBORN_LEECH.get());
            Mob mob = GuildFieldOps.spawnMob(level, type, pos, qid, player.getUUID(), "wave");
            if (mob == null) continue;
            GuildScaling.apply(mob, player, rank, 3.5 + wave, 0.035 + 0.005 * wave);
            mob.setTarget(player);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 20, 0.3, 0.6, 0.3, 0.05);
            spawned++;
        }
        op.putLong("WaveAt", level.getGameTime());
        op.putInt("WaveSize", Math.max(1, spawned));
    }

    private static void riftParticles(ServerLevel level, ServerPlayer viewer, BlockPos site, boolean sealing) {
        double x = site.getX() + 0.5;
        double z = site.getZ() + 0.5;
        int y = level.hasChunkAt(site) ? GuildFieldOps.surface(level, site).getY() : site.getY();
        for (int h = 0; h < 10; h++) {
            level.sendParticles(viewer, sealing ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL, true,
                    x, y + 0.4 + h * 1.3, z, 2, 0.15, 0.2, 0.15, 0.01);
        }
        level.sendParticles(viewer, ParticleTypes.WITCH, true, x, y + 1.0, z, 6, 1.0, 0.6, 1.0, 0.02);
    }

    // ------------------------------------------------------------------ Ritual de Sellado (semanal)

    private static void tickRitual(ServerPlayer player, String qid, CompoundTag op) {
        ServerLevel level = player.serverLevel();
        BlockPos site = GuildFieldOps.sitePos(op);
        int stage = op.getInt(GuildFieldOps.K_STAGE);
        String barKey = player.getUUID() + "|" + qid;
        double d2 = GuildFieldOps.horizontalDistSqr(player, site);
        if (d2 < 100 * 100 && stage < 3) {
            riftParticles(level, player, site, true);
        }

        if (stage == 0) {
            if (d2 > 40 * 40 || !GuildFieldOps.isReady(level, site)) return;
            op.putInt(GuildFieldOps.K_STAGE, 1);
            op.putLong("WaveAt", level.getGameTime() - RITUAL_WAVE_EVERY + 60);
            player.sendSystemMessage(Component.translatable("tenseicraft.field.court_ritual.begin").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            return;
        }
        if (stage > 2) return;

        ServerBossEvent bar = RITUAL_BARS.computeIfAbsent(barKey, k -> new ServerBossEvent(Component.empty(),
                BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10));
        List<ServerPlayer> squad = GuildFieldOps.squadNear(player, site, 96.0);
        for (ServerPlayer sp : new java.util.ArrayList<>(bar.getPlayers())) {
            if (!squad.contains(sp)) bar.removePlayer(sp);
        }
        for (ServerPlayer sp : squad) bar.addPlayer(sp);
        if (!GuildFieldOps.isReady(level, site)) return;
        List<Mob> alive = tagged(level, site, qid, player, null);

        if (stage == 1) {
            boolean anyoneInside = false;
            for (ServerPlayer sp : squad) {
                if (GuildFieldOps.horizontalDistSqr(sp, site) < RITUAL_RADIUS * RITUAL_RADIUS) anyoneInside = true;
            }
            int seal = op.getInt("Seal");
            // 10 ticks por llamada: ~90 s de sello con alguien dentro del círculo; se pierde poco a poco si lo abandonan
            seal = Mth.clamp(seal + (anyoneInside ? 10 : -4), 0, 1800);
            op.putInt("Seal", seal);
            int pct = seal * 100 / 1800;
            bar.setName(Component.translatable("tenseicraft.field.court_ritual.bar", pct, alive.size()));
            bar.setProgress(pct / 100.0F);
            SpawnVfx3dPayload.sendTelegraphCircle(level, site.getX() + 0.5, site.getY() + 0.05, site.getZ() + 0.5,
                    anyoneInside ? GOLD : 0xFF3344, (float) RITUAL_RADIUS, 12);

            long now = level.getGameTime();
            if (now - op.getLong("WaveAt") >= RITUAL_WAVE_EVERY && op.getInt("Wave") < 5) {
                int wave = op.getInt("Wave") + 1;
                op.putInt("Wave", wave);
                op.putLong("WaveAt", now);
                spawnRitualWave(player, qid, site, wave, squad.size());
                for (ServerPlayer sp : squad) {
                    sp.displayClientMessage(Component.translatable("tenseicraft.field.court_ritual.wave", wave).withStyle(ChatFormatting.DARK_PURPLE), true);
                    sp.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6F, 0.9F);
                }
            }
            for (Mob m : alive) {
                if (m.getTarget() == null || !m.getTarget().isAlive()) m.setTarget(squad.get(0));
            }
            if (seal >= 1800) {
                op.putInt(GuildFieldOps.K_STAGE, 2);
                Mob boss = spawnCultist(player, qid, GuildFieldOps.surface(level, site.offset(6, 0, 0)), GuildFieldOps.rankOf(qid).getNextRank(),
                        true, "ritual_boss", 32.0 * (1.0 + 0.6 * (squad.size() - 1)), 0.085);
                if (boss != null) {
                    boss.setCustomName(Component.translatable("tenseicraft.field.court_ritual.boss_name").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                    boss.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 600, 0, false, false));
                    op.putUUID(GuildFieldOps.K_TARGET, boss.getUUID());
                }
                level.playSound(null, site, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.2F);
                for (ServerPlayer sp : squad) {
                    sp.sendSystemMessage(Component.translatable("tenseicraft.field.court_ritual.boss_arrives").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
                }
            }
        } else {
            bar.setName(Component.translatable("tenseicraft.field.court_ritual.bar_boss"));
            LivingEntity boss = op.hasUUID(GuildFieldOps.K_TARGET) && level.getEntity(op.getUUID(GuildFieldOps.K_TARGET)) instanceof LivingEntity le ? le : null;
            bar.setProgress(boss != null && boss.isAlive() ? Mth.clamp(boss.getHealth() / boss.getMaxHealth(), 0.0F, 1.0F) : 0.0F);
            if (boss == null || !boss.isAlive()) {
                // Si se descargó o desapareció sin morir, vuelve a invocarse al regresar
                if (GuildFieldOps.horizontalDistSqr(player, site) < 40 * 40) {
                    int lost = op.getInt(GuildFieldOps.K_LOST) + 10;
                    op.putInt(GuildFieldOps.K_LOST, lost);
                    if (lost > 100) {
                        op.putInt(GuildFieldOps.K_LOST, 0);
                        op.putInt("Seal", 1790);
                        op.putInt(GuildFieldOps.K_STAGE, 1);
                    }
                }
            }
        }
    }

    private static void spawnRitualWave(ServerPlayer player, String qid, BlockPos site, int wave, int squad) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        AdventurerRank rank = GuildFieldOps.rankOf(qid);
        int count = Math.min(12, 2 + wave + 2 * (squad - 1));
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = 12 + random.nextDouble() * 6;
            BlockPos pos = GuildFieldOps.surface(level, site.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
            double hpSec = (3.5 + wave) * (1.0 + 0.5 * (squad - 1));
            if (i % 3 == 2) {
                Mob vb = GuildFieldOps.spawnMob(level, ModEntities.VOIDBORN.get(), pos, qid, player.getUUID(), "wave");
                if (vb != null) {
                    GuildScaling.apply(vb, player, rank, hpSec, 0.04);
                    vb.setTarget(player);
                }
            } else {
                Mob c = spawnCultist(player, qid, pos, rank, i % 4 == 0, "wave", hpSec, 0.04 + 0.004 * wave);
                if (c != null) c.setTarget(player);
            }
        }
    }

    // ------------------------------------------------------------------ Muertes y limpieza

    public static void onRoleDeath(ServerPlayer owner, String qid, String role, CompoundTag op) {
        if (!CourtContractManager.isCourtContractId(qid)) return;
        switch (role) {
            case "fugitive" -> {
                op.putInt(GuildFieldOps.K_STAGE, 2);
                owner.sendSystemMessage(Component.translatable("tenseicraft.field.court_fugitive.defeated", op.getString(GuildFieldOps.K_NAME))
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                GuildFieldOps.progress(owner, qid, 1);
            }
            case "ritual_boss" -> {
                op.putInt(GuildFieldOps.K_STAGE, 3);
                ServerBossEvent bar = RITUAL_BARS.remove(owner.getUUID() + "|" + qid);
                if (bar != null) bar.removeAllPlayers();
                owner.sendSystemMessage(Component.translatable("tenseicraft.field.court_ritual.victory").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                owner.serverLevel().sendParticles(ParticleTypes.END_ROD, owner.getX(), owner.getY() + 2, owner.getZ(), 60, 2.0, 2.0, 2.0, 0.1);
                GuildFieldOps.progress(owner, qid, 1);
            }
            default -> { }
        }
    }

    public static void cleanup(ServerPlayer player, String qid) {
        ServerBossEvent bar = RITUAL_BARS.remove(player.getUUID() + "|" + qid);
        if (bar != null) bar.removeAllPlayers();
    }

    // ------------------------------------------------------------------ Prueba del Grimorio

    /** Cuenta bajas con magia (o con la espada Antimagia) para la Prueba del Grimorio activa. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onKill(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity victim = event.getEntity();
        if (!(victim instanceof Enemy)) return;
        PlayerQuestData data = player.getData(ModAttachments.PLAYER_QUEST_DATA);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (data == null || rpg == null) return;
        boolean counts = rpg.isAntiMagicMage()
                ? player.getMainHandItem().getItem() instanceof AntiMagicSwordItem
                : event.getSource() instanceof SpellDamageSource || event.getSource().is(Tags.DamageTypes.IS_MAGIC);
        if (!counts) return;
        for (Entry<String, Integer> e : new java.util.ArrayList<>(data.getActiveQuests().entrySet())) {
            Quest quest = QuestRegistry.getQuest(e.getKey());
            if (quest == null || quest.type() != QuestType.COURT_GRIMOIRE_TRIAL || data.isCompleted(quest.id())) continue;
            if (data.addProgress(quest.id(), 1)) {
                int cur = data.getProgress(quest.id());
                ModNetworking.sendQuestToast(player, quest.titleKey(), cur + "/" + quest.targetCount(), data.isCompleted(quest.id()));
                ModNetworking.syncQuestsToPlayer(player);
            }
        }
    }

    // ------------------------------------------------------------------ Utilidades

    /** Genera un sectario de la Orden del Eclipse ligado al contrato y lo escala al jugador. */
    @Nullable
    public static Mob spawnCultist(ServerPlayer player, String qid, BlockPos pos, AdventurerRank rank, boolean sorcerer,
                                   String role, double hpSeconds, double hitFraction) {
        ServerLevel level = player.serverLevel();
        EclipseCultistEntity cultist = ModEntities.ECLIPSE_CULTIST.get().create(level);
        if (cultist == null) return null;
        cultist.setVariant(sorcerer ? EclipseCultistEntity.SORCERER : EclipseCultistEntity.ACOLYTE);
        cultist.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360F, 0.0F);
        cultist.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        cultist.setPersistenceRequired();
        GuildFieldOps.tag(cultist, qid, player.getUUID(), role);
        level.addFreshEntity(cultist);
        if (cultist.isRemoved()) return null;
        int threat = Math.min(rank.getIndex(), ThreatLevel.A.ordinal());
        cultist.configureFor(ThreatLevel.values()[threat]);
        GuildScaling.apply(cultist, player, rank, hpSeconds, hitFraction);
        level.sendParticles(ParticleTypes.SQUID_INK, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 10, 0.3, 0.5, 0.3, 0.02);
        return cultist;
    }

    private static List<Mob> tagged(ServerLevel level, BlockPos site, String qid, ServerPlayer owner, @Nullable String role) {
        return level.getEntitiesOfClass(Mob.class, new AABB(site).inflate(72.0), m -> m.isAlive()
                && qid.equals(m.getPersistentData().getString(GuildFieldOps.TAG_QUEST))
                && m.getPersistentData().hasUUID(GuildFieldOps.TAG_OWNER)
                && owner.getUUID().equals(m.getPersistentData().getUUID(GuildFieldOps.TAG_OWNER))
                && (role == null || role.equals(m.getPersistentData().getString(GuildFieldOps.TAG_ROLE))));
    }
}
