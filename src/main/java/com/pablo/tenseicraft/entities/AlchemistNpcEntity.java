package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.economy.FactionShopCatalog;
import com.pablo.tenseicraft.network.ModNetworking;
import com.pablo.tenseicraft.network.OpenFactionShopPayload;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Alquimista de Ciudad Vega: vende las Pociones Prismáticas (incluyendo la nueva Poción de Recuperación),
 * frascos de experiencia y Polvo Arcano a cambio de Tencs.
 * <p>Clic derecho abre primero su diálogo (npcType "alchemist", con afinidad y saludo); la tienda se abre
 * desde el botón "Tienda" ({@code NpcDialogueActionPayload.ACTION_ALCHEMIST_SHOP}).
 */
public class AlchemistNpcEntity extends PathfinderMob {

    public static final String NPC_TYPE = "alchemist";
    public static final String GREETING_KEY = "tenseicraft.social.alchemist.greeting";

    @Nullable
    private BlockPos homePos;

    private final Map<UUID, Integer> affinityMap = new HashMap<>();

    public AlchemistNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("entity.tenseicraft.alchemist"));
        this.setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 60.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.75D));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public void setHomePos(@Nullable BlockPos pos) {
        this.homePos = pos;
    }

    @Nullable
    public BlockPos getHomePos() {
        return this.homePos;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide() && this.homePos != null && this.tickCount % 80 == 0) {
            if (this.distanceToSqr(homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5) > 22.0 * 22.0) {
                this.getNavigation().moveTo(homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5, 0.9D);
            }
        }
    }

    // ------------------------------------------------------------------ afinidad

    public int getAffinity(Player player) {
        if (player == null) return 0;
        return affinityMap.getOrDefault(player.getUUID(), 0);
    }

    public void addAffinity(Player player, int amount) {
        if (player == null) return;
        int next = Math.max(0, Math.min(100, getAffinity(player) + amount));
        affinityMap.put(player.getUUID(), next);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CompoundTag affTag = new CompoundTag();
        for (Map.Entry<UUID, Integer> entry : affinityMap.entrySet()) {
            affTag.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put("Affinities", affTag);
        if (homePos != null) tag.putLong("AlchemistHome", homePos.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        affinityMap.clear();
        if (tag.contains("Affinities")) {
            CompoundTag affTag = tag.getCompound("Affinities");
            for (String key : affTag.getAllKeys()) {
                try {
                    affinityMap.put(UUID.fromString(key), affTag.getInt(key));
                } catch (IllegalArgumentException ignored) {
                    // UUID corrupto: se ignora
                }
            }
        }
        if (tag.contains("AlchemistHome")) homePos = BlockPos.of(tag.getLong("AlchemistHome"));
    }

    // ------------------------------------------------------------------ diálogo y tienda

    /**
     * Abre (o refresca) el diálogo del Alquimista.
     *
     * @param dialogueKey clave de lang de la línea a mostrar; null usa el saludo
     */
    public void openDialogue(ServerPlayer player, @Nullable String dialogueKey) {
        PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIndex = data != null ? data.getRank().getIndex() : 0;
        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                this.getId(),
                "entity.tenseicraft.alchemist",
                NPC_TYPE,
                0,
                rankIndex,
                this.getAffinity(player),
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
                dialogueKey != null ? dialogueKey : GREETING_KEY
        ));
    }

    /** Abre la tienda de Pociones Prismáticas (SHOP_ALCHEMIST). */
    public void openShop(ServerPlayer player) {
        ModNetworking.syncReputationAndBounty(player);
        PacketDistributor.sendToPlayer(player, new OpenFactionShopPayload(
                this.getId(),
                FactionShopCatalog.SHOP_ALCHEMIST,
                this.getDisplayName().getString()
        ));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer sp) {
            this.getNavigation().stop();
            this.getLookControl().setLookAt(sp, 30.0F, 30.0F);
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BREWING_STAND_BREW, SoundSource.NEUTRAL, 0.65F, 1.25F);
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        this.getX(), this.getY() + 1.4, this.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
            }
            openDialogue(sp, null);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }
}
