package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Capitana Mirai: Capitana de Escuadrón de los Segadores Espirituales.
 * Aguarda en el espacio liminal "Between Worlds" cuando un iniciado solicita audiencia con el Emblema de los Segadores.
 * - Recluta al jugador en su escuadrón (Segador Espiritual Oficial).
 * - Asigna la misión de facción de despertar la Espada Espiritual (o Fuerza Primordial) para ascender a Sub-Teniente.
 * - Felicita y entrega recompensas (Tencs + XP RPG) por cada Invasión del Vacío completada.
 */
public class MiraiCaptainNpcEntity extends PathfinderMob {

    public MiraiCaptainNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.ARMOR, 14.0D);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void registerGoals() {
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.setCustomName(Component.translatable("tenseicraft.npc.mirai.custom_name"));
        this.setCustomNameVisible(true);
        this.setPersistenceRequired();
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SPIRITUAL_SWORD.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        return data;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer sp) {
            PlayerRpgData rpg = sp.getData(ModAttachments.PLAYER_RPG_DATA);
            if (rpg == null) return InteractionResult.SUCCESS;

            boolean awakened = hasAwakenedSwordOrPrimordial(sp, rpg);
            String dialogueKey;
            if (!rpg.isMiraiRecruited()) {
                dialogueKey = "tenseicraft.dialogue.mirai.greeting_recruit";
            } else if (rpg.getPendingInvasionReports() > 0) {
                dialogueKey = OpenNpcDialoguePayload.encodeText(
                        "tenseicraft.dialogue.mirai.greeting_invasions",
                        rpg.getPendingInvasionReports());
            } else if (!rpg.isMiraiSubLieutenant() && awakened) {
                dialogueKey = "tenseicraft.dialogue.mirai.greeting_sub_lt_ready";
            } else if (!rpg.isMiraiSubLieutenant()) {
                dialogueKey = "tenseicraft.dialogue.mirai.greeting_sub_lt_wait";
            } else {
                dialogueKey = "tenseicraft.dialogue.mirai.greeting_sub_lt_done";
            }

            sp.serverLevel().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.85F, 1.1F);

            PacketDistributor.sendToPlayer(sp, new OpenNpcDialoguePayload(
                    this.getId(),
                    "Mirai",
                    "mirai",
                    0,
                    rpg.getRank().getIndex(),
                    50,
                    false,
                    false,
                    0L,
                    false,
                    0,
                    awakened,
                    rpg.getPendingInvasionReports(),
                    false,
                    0,
                    false,
                    dialogueKey
            ));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    public static boolean hasAwakenedSwordOrPrimordial(Player player, PlayerRpgData rpg) {
        if (rpg == null) return false;
        if (rpg.isFirstReleaseUnlocked() || rpg.isPrimordialFuryTrained() || rpg.isPrimordialFuryTabUnlocked()) {
            return true;
        }
        if (player != null) {
            for (ItemStack stack : player.getInventory().items) {
                if (!stack.isEmpty() && stack.getItem() instanceof SpiritualSwordItem
                        && SpiritualSwordItem.isFirstReleaseUnlocked(stack)) {
                    return true;
                }
            }
            ItemStack off = player.getOffhandItem();
            if (!off.isEmpty() && off.getItem() instanceof SpiritualSwordItem
                    && SpiritualSwordItem.isFirstReleaseUnlocked(off)) {
                return true;
            }
        }
        return false;
    }
}
