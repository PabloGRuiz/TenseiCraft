package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.init.ModSounds;
import com.pablo.tenseicraft.magic.SpecialGrimoireHelper;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Tomper: NPC sastrera y maestra de magia sanadora y de soporte.
 * - Siempre viaja acompañada de su fiel Osito ({@link TomperBearEntity}), que la defiende si alguien la ataca.
 * - Su carrete de hilo en la espalda es su grimorio vivo (Grimorio del Carrete Vital).
 * - Cadena de 3 encargos de prueba:
 *   1) 8 Hilo + 4 Lana -> entrega Grimorio del Carrete Vital con "Costura Vital".
 *   2) 3 Lingotes de Hierro + 4 Polvo de Glowstone -> entrega Aguja de Tomper + inscribe "Égida de Seda".
 *   3) 4 Azúcar + 2 Lana -> inscribe "Invocar Osito de Tomper" y desbloquea la invocación directa del osito.
 */
public class TomperNpcEntity extends PathfinderMob {

    private static final String TAG_TRIAL_STAGE = "tenseicraft_tomper_stage";

    @Nullable
    private UUID companionBearUuid;
    private int respawnBearCooldown = 0;
    private int interactCooldown = 0;
    private int needleAttackCooldown = 0;

    public TomperNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("entity.tenseicraft.tomper"));
        this.setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) {
            // Destellos suaves del carrete-grimorio flotando en su espalda
            if (this.tickCount % 14 == 0) {
                double angle = Math.toRadians(this.yBodyRot);
                double backX = this.getX() + Math.sin(angle) * 0.45D;
                double backZ = this.getZ() - Math.cos(angle) * 0.45D;
                this.level().addParticle(ParticleTypes.ENCHANT,
                        backX + (this.random.nextDouble() - 0.5D) * 0.25D,
                        this.getY() + 1.25D + (this.random.nextDouble() - 0.5D) * 0.2D,
                        backZ + (this.random.nextDouble() - 0.5D) * 0.25D,
                        0.0D, 0.02D, 0.0D);
            }
            return;
        }

        if (this.interactCooldown > 0) {
            this.interactCooldown--;
        }
        if (this.needleAttackCooldown > 0) {
            this.needleAttackCooldown--;
        }

        // Combate propio de Tomper con su aguja (cuerpo a cuerpo si se acercan, o arrojando agujas a distancia)
        if (this.level() instanceof ServerLevel serverLevel) {
            tickNeedleCombat(serverLevel);
        }

        // Regeneración pasiva suave
        if (this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
            this.heal(2.0F);
        }

        // Mantener siempre a su osito compañero a su lado
        if (this.level() instanceof ServerLevel serverLevel) {
            if (this.respawnBearCooldown > 0) {
                this.respawnBearCooldown--;
            } else if (this.tickCount % 20 == 0) {
                ensureCompanionBear(serverLevel);
            }

            // Aura sanadora suave para jugadores heridos muy cerca de Tomper
            if (this.tickCount % 100 == 0) {
                for (Player nearby : serverLevel.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(5.0D))) {
                    if (nearby.isAlive() && nearby.getHealth() < nearby.getMaxHealth()) {
                        nearby.heal(2.0F);
                        serverLevel.sendParticles(ParticleTypes.HEART,
                                nearby.getX(), nearby.getY() + 1.2D, nearby.getZ(),
                                3, 0.3D, 0.3D, 0.3D, 0.02D);
                    }
                }
            }
        }
    }

    private void ensureCompanionBear(ServerLevel serverLevel) {
        if (this.companionBearUuid != null) {
            Entity existing = serverLevel.getEntity(this.companionBearUuid);
            if (existing instanceof TomperBearEntity bear && bear.isAlive()) {
                return;
            }
            this.companionBearUuid = null;
            this.respawnBearCooldown = 100;
            return;
        }

        TomperBearEntity bear = ModEntities.TOMPER_BEAR.get().create(serverLevel);
        if (bear != null) {
            double offsetX = (this.random.nextDouble() - 0.5D) * 2.2D;
            double offsetZ = (this.random.nextDouble() - 0.5D) * 2.2D;
            bear.moveTo(this.getX() + offsetX, this.getY(), this.getZ() + offsetZ, this.getYRot(), 0.0F);
            bear.setNpcMaster(this);
            serverLevel.addFreshEntity(bear);
            serverLevel.sendParticles(ParticleTypes.HEART,
                    bear.getX(), bear.getY() + 0.7D, bear.getZ(),
                    4, 0.3D, 0.3D, 0.3D, 0.02D);
            this.companionBearUuid = bear.getUUID();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (!this.level().isClientSide && result && this.level() instanceof ServerLevel serverLevel) {
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity livingAttacker
                    && !(livingAttacker instanceof TomperBearEntity)
                    && livingAttacker != this) {
                this.setTarget(livingAttacker);
                alertCompanionBear(serverLevel, livingAttacker);
            }
        }
        return result;
    }

    /** Llamado por su osito compañero cuando alguien lo ataca, para que Tomper también lo defienda con agujas. */
    public void onCompanionBearHurt(LivingEntity attacker) {
        if (attacker != null && attacker.isAlive() && attacker != this && !(attacker instanceof TomperBearEntity)) {
            this.setTarget(attacker);
        }
    }

    private void tickNeedleCombat(ServerLevel serverLevel) {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceToSqr(target) > 400.0D) {
            if (target != null) this.setTarget(null);
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (this.needleAttackCooldown > 0) return;

        double distSq = this.distanceToSqr(target);
        if (distSq <= 6.76D) {
            // Estocada rápida con la aguja cuerpo a cuerpo
            this.swing(InteractionHand.MAIN_HAND);
            target.hurt(this.damageSources().mobAttack(this), 6.5F);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                    6, 0.2D, 0.2D, 0.2D, 0.06D);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.7F, 1.5F);
            this.needleAttackCooldown = 18;
        } else {
            // Lanza su aguja enhebrada hacia el enemigo
            this.swing(InteractionHand.MAIN_HAND);
            ThrownNeedleEntity needle = new ThrownNeedleEntity(serverLevel, this);
            double dx = target.getX() - this.getX();
            double dy = target.getY(0.5D) - (this.getEyeY() - 0.1D);
            double dz = target.getZ() - this.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            needle.setPos(this.getX(), this.getEyeY() - 0.1D, this.getZ());
            needle.shoot(dx, dy + horiz * 0.08D, dz, 2.2F, 1.5F);
            serverLevel.addFreshEntity(needle);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.TRIDENT_THROW, SoundSource.NEUTRAL, 0.75F, 1.5F);
            this.needleAttackCooldown = 26;
        }
    }

    private void alertCompanionBear(ServerLevel serverLevel, LivingEntity attacker) {
        if (this.companionBearUuid != null) {
            Entity existing = serverLevel.getEntity(this.companionBearUuid);
            if (existing instanceof TomperBearEntity bear && bear.isAlive()) {
                bear.setTarget(attacker);
                return;
            }
        }
        AABB box = this.getBoundingBox().inflate(20.0D);
        List<TomperBearEntity> bears = serverLevel.getEntitiesOfClass(TomperBearEntity.class, box,
                b -> this.getUUID().equals(b.getNpcMasterUuid()));
        for (TomperBearEntity bear : bears) {
            bear.setTarget(attacker);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (this.interactCooldown > 0) {
            return InteractionResult.CONSUME;
        }
        this.interactCooldown = 15;

        if (!(this.level() instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        openDialogue(serverPlayer, null);
        return InteractionResult.CONSUME;
    }

    public int getTrialStage(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_TRIAL_STAGE);
    }

    public boolean hasMaterialsForCurrentTrial(ServerPlayer player) {
        int stage = getTrialStage(player);
        Predicate<ItemStack> isWool = s -> s.is(ItemTags.WOOL);
        return switch (stage) {
            case 0 -> countItems(player, s -> s.is(Items.STRING)) >= 8 && countItems(player, isWool) >= 4;
            case 1 -> countItems(player, s -> s.is(Items.IRON_INGOT)) >= 3 && countItems(player, s -> s.is(Items.GLOWSTONE_DUST)) >= 4;
            case 2 -> countItems(player, s -> s.is(Items.SUGAR)) >= 4 && countItems(player, isWool) >= 2;
            default -> false;
        };
    }

    public boolean hasActivePlayerBear(ServerPlayer player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) return false;
        AABB searchArea = player.getBoundingBox().inflate(48.0D);
        return !serverLevel.getEntitiesOfClass(TomperBearEntity.class, searchArea,
                bear -> bear.isTame() && player.getUUID().equals(bear.getOwnerUUID())).isEmpty();
    }

    public void openDialogue(ServerPlayer player, @Nullable String overrideDialogue) {
        int stage = getTrialStage(player);
        boolean ready = hasMaterialsForCurrentTrial(player);
        boolean hasBear = hasActivePlayerBear(player);
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        int rankIdx = rpg != null ? rpg.getRank().getIndex() : 0;

        String dialogue = overrideDialogue;
        if (dialogue == null || dialogue.isEmpty()) {
            dialogue = switch (stage) {
                case 0 -> Component.translatable(ready ? "tenseicraft.social.tomper.trial1.ready" : "tenseicraft.social.tomper.trial1.ask").getString();
                case 1 -> Component.translatable(ready ? "tenseicraft.social.tomper.trial2.ready" : "tenseicraft.social.tomper.trial2.ask").getString();
                case 2 -> Component.translatable(ready ? "tenseicraft.social.tomper.trial3.ready" : "tenseicraft.social.tomper.trial3.ask").getString();
                default -> Component.translatable("tenseicraft.social.tomper.idle." + player.getRandom().nextInt(3)).getString();
            };
        }

        PacketDistributor.sendToPlayer(player, new OpenNpcDialoguePayload(
                this.getId(),
                this.getDisplayName().getString(),
                "tomper",
                stage,
                rankIdx,
                0,
                false,
                false,
                0L,
                hasBear,
                ready ? 1 : 0,
                false,
                0,
                false,
                0,
                false,
                dialogue
        ));
    }

    public void handleDialogueTrial(ServerPlayer player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        int stage = getTrialStage(player);
        String reply = switch (stage) {
            case 0 -> tryCompleteTrial1(serverLevel, player);
            case 1 -> tryCompleteTrial2(serverLevel, player);
            case 2 -> tryCompleteTrial3(serverLevel, player);
            default -> Component.translatable("tenseicraft.social.tomper.completed").getString();
        };
        openDialogue(player, reply);
    }

    public void handleDialogueBearToggle(ServerPlayer player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        if (getTrialStage(player) < 3) {
            openDialogue(player, Component.translatable("tenseicraft.social.tomper.trial3.ask").getString());
            return;
        }
        boolean summoned = togglePlayerBearSummon(serverLevel, player);
        String reply = Component.translatable(summoned
                ? "tenseicraft.social.tomper.bear_summoned"
                : "tenseicraft.social.tomper.bear_dismissed").getString();
        openDialogue(player, reply);
    }

    public void handleDialogueHeal(ServerPlayer player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        player.setHealth(player.getMaxHealth());
        PlayerRpgData rpg = player.getData(ModAttachments.PLAYER_RPG_DATA);
        rpg.addMana(player, rpg.getMaxMana(player));
        serverLevel.sendParticles(ParticleTypes.HEART,
                player.getX(), player.getY() + 1.2D, player.getZ(),
                10, 0.4D, 0.4D, 0.4D, 0.03D);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.35F);
        openDialogue(player, Component.translatable("tenseicraft.social.tomper.healed").getString());
    }

    public void handleDialogueChat(ServerPlayer player) {
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.HEART,
                    this.getX(), this.getY() + 1.4D, this.getZ(),
                    3, 0.25D, 0.25D, 0.25D, 0.02D);
        }
        String line = Component.translatable("tenseicraft.social.tomper.chat." + player.getRandom().nextInt(3)).getString();
        openDialogue(player, line);
    }

    // Encargo 1: 8 Hilo + 4 Lana -> Grimorio del Carrete Vital (Costura Vital + elemento innato)
    private String tryCompleteTrial1(ServerLevel level, ServerPlayer player) {
        PlayerRpgData rpgData = player.getData(ModAttachments.PLAYER_RPG_DATA);
        if (SpecialGrimoireHelper.isBlockedFrom(player, rpgData, SpecialGrimoireHelper.PATH_TOMPER)) {
            return Component.translatable("tenseicraft.social.tomper.grimoire_blocked").getString();
        }
        Predicate<ItemStack> isWool = s -> s.is(ItemTags.WOOL);
        if (countItems(player, s -> s.is(Items.STRING)) >= 8 && countItems(player, isWool) >= 4) {
            consumeItems(player, s -> s.is(Items.STRING), 8);
            consumeItems(player, isWool, 4);
            player.getPersistentData().putInt(TAG_TRIAL_STAGE, 1);

            SpecialGrimoireHelper.setChosenPath(player, SpecialGrimoireHelper.PATH_TOMPER);
            SpecialGrimoireHelper.updateOrGiveTomperGrimoire(player, 1);
            celebrate(level, player);
            return Component.translatable("tenseicraft.social.tomper.trial1.complete").getString();
        }
        return Component.translatable("tenseicraft.social.tomper.trial1.ask").getString();
    }

    // Encargo 2: 3 Lingotes de Hierro + 4 Polvo de Glowstone -> inscribe Égida de Seda en el Grimorio del Carrete Vital
    private String tryCompleteTrial2(ServerLevel level, ServerPlayer player) {
        if (countItems(player, s -> s.is(Items.IRON_INGOT)) >= 3
                && countItems(player, s -> s.is(Items.GLOWSTONE_DUST)) >= 4) {
            consumeItems(player, s -> s.is(Items.IRON_INGOT), 3);
            consumeItems(player, s -> s.is(Items.GLOWSTONE_DUST), 4);
            player.getPersistentData().putInt(TAG_TRIAL_STAGE, 2);

            SpecialGrimoireHelper.updateOrGiveTomperGrimoire(player, 2);
            celebrate(level, player);
            return Component.translatable("tenseicraft.social.tomper.trial2.complete").getString();
        }
        return Component.translatable("tenseicraft.social.tomper.trial2.ask").getString();
    }

    // Encargo 3: 4 Azúcar + 2 Lana -> inscribe Invocar Osito de Tomper en el Grimorio del Carrete Vital
    private String tryCompleteTrial3(ServerLevel level, ServerPlayer player) {
        Predicate<ItemStack> isWool = s -> s.is(ItemTags.WOOL);
        if (countItems(player, s -> s.is(Items.SUGAR)) >= 4 && countItems(player, isWool) >= 2) {
            consumeItems(player, s -> s.is(Items.SUGAR), 4);
            consumeItems(player, isWool, 2);
            player.getPersistentData().putInt(TAG_TRIAL_STAGE, 3);

            SpecialGrimoireHelper.updateOrGiveTomperGrimoire(player, 3);
            celebrate(level, player);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.PLAYERS, 0.75F, 1.15F);
            return Component.translatable("tenseicraft.social.tomper.trial3.complete").getString();
        }
        return Component.translatable("tenseicraft.social.tomper.trial3.ask").getString();
    }

    private static int countItems(ServerPlayer player, Predicate<ItemStack> predicate) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void consumeItems(ServerPlayer player, Predicate<ItemStack> predicate, int count) {
        int remaining = count;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }

    private void celebrate(ServerLevel level, ServerPlayer player) {
        level.sendParticles(ParticleTypes.CHERRY_LEAVES,
                player.getX(), player.getY() + 1.2D, player.getZ(),
                18, 0.6D, 0.5D, 0.6D, 0.05D);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.35F);
    }

    private boolean togglePlayerBearSummon(ServerLevel serverLevel, Player player) {
        AABB searchArea = player.getBoundingBox().inflate(48.0D);
        List<TomperBearEntity> existingBears = serverLevel.getEntitiesOfClass(TomperBearEntity.class, searchArea,
                bear -> bear.isTame() && player.getUUID().equals(bear.getOwnerUUID()));

        if (!existingBears.isEmpty()) {
            for (TomperBearEntity bear : existingBears) {
                serverLevel.sendParticles(ParticleTypes.CLOUD,
                        bear.getX(), bear.getY() + 0.5D, bear.getZ(),
                        10, 0.3D, 0.3D, 0.3D, 0.02D);
                bear.discard();
            }
            return false;
        }

        TomperBearEntity bear = ModEntities.TOMPER_BEAR.get().create(serverLevel);
        if (bear != null) {
            bear.moveTo(player.getX() + 1.0D, player.getY(), player.getZ() + 1.0D, player.getYRot(), 0.0F);
            bear.tame(player);
            serverLevel.addFreshEntity(bear);
            serverLevel.sendParticles(ParticleTypes.GLOW,
                    bear.getX(), bear.getY() + 0.6D, bear.getZ(),
                    14, 0.4D, 0.4D, 0.4D, 0.04D);
            serverLevel.playSound(null, bear.getX(), bear.getY(), bear.getZ(),
                    ModSounds.TOMPER_BEAR_CHEER.get(), SoundSource.PLAYERS, 0.7F, 1.15F);
            return true;
        }
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.companionBearUuid != null) {
            tag.putUUID("CompanionBear", this.companionBearUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("CompanionBear")) {
            this.companionBearUuid = tag.getUUID("CompanionBear");
        }
    }
}
