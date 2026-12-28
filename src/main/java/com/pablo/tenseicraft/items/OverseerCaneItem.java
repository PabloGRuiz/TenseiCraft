package com.pablo.tenseicraft.items;

import com.pablo.tenseicraft.entities.TownswomanNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Bastón del Patrón (Overseer's Cane): asistente guiado de 3 pasos para configurar a un trabajador.
 * <ol>
 *     <li>Cama: clic derecho en una cama.</li>
 *     <li>Cofre Único: clic derecho en un cofre o barril (comida, herramientas y entregas).</li>
 *     <li>Trabajo: clic derecho en una Estación de Trabajo (Modo Operario) o sobre el propio trabajador (Modo Hogar).</li>
 * </ol>
 * El paso actual es siempre el primero que falta, así que cama y cofre se pueden tocar en cualquier orden y
 * reasignar en cualquier momento. Con "Editar Trabajo" el bastón llega con la cama y el cofre ya cargados:
 * tocar una estación o al trabajador cambia su trabajo al instante.
 */
public class OverseerCaneItem extends Item {

    public static final String TAG_WORKER_UUID = "WorkerUUID";
    public static final String TAG_WORKER_NAME = "WorkerName";
    public static final String TAG_IS_EDIT = "IsEditMode";
    public static final String TAG_STEP = "Step";
    public static final String TAG_BED_X = "BedX";
    public static final String TAG_BED_Y = "BedY";
    public static final String TAG_BED_Z = "BedZ";
    public static final String TAG_HAS_BED = "HasBed";
    public static final String TAG_CHEST_X = "ChestX";
    public static final String TAG_CHEST_Y = "ChestY";
    public static final String TAG_CHEST_Z = "ChestZ";
    public static final String TAG_HAS_CHEST = "HasChest";

    public static final int STEP_BED = 1;
    public static final int STEP_CHEST = 2;
    public static final int STEP_JOB = 3;

    public OverseerCaneItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createCaneForWorker(TownswomanNpcEntity worker) {
        return createCaneForWorker(worker, false);
    }

    public static ItemStack createCaneForWorker(TownswomanNpcEntity worker, boolean isEditMode) {
        ItemStack stack = new ItemStack(ModItems.OVERSEER_CANE.get());
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("item.tenseicraft.overseer_cane.named", worker.getName()));

        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_WORKER_UUID, worker.getUUID().toString());
        tag.putString(TAG_WORKER_NAME, worker.getName().getString());
        tag.putBoolean(TAG_IS_EDIT, isEditMode);

        // Lo que ya tenga asignado se conserva: así "Editar Trabajo" salta directo al paso 3
        if (worker.getBedPos() != null) putBed(tag, worker.getBedPos());
        if (worker.getChestPos() != null) putChest(tag, worker.getChestPos());
        tag.putInt(TAG_STEP, computeStep(tag));

        // Sin cama o sin cofre no puede trabajar: queda en espera hasta completar el asistente
        if (tag.getInt(TAG_STEP) < STEP_JOB) {
            worker.setWorkerStatus(TownswomanNpcEntity.WorkerStatus.WAITING_SETUP);
        }

        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true; // Enchanted glint effect
    }

    // ------------------------------------------------------------------ interacción

    /**
     * Se ejecuta antes de que la cama o el cofre reaccionen (si no, la cama intentaría dormir y el cofre se abriría).
     */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!isBed(state) && !isChest(state) && !TownswomanNpcEntity.isWorkstationBlock(state)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (context.getPlayer() instanceof ServerPlayer player) {
            handleBlockClick(player, stack, pos, state);
        }
        return InteractionResult.SUCCESS;
    }

    /** Cualquier otro bloque: recuerda qué toca hacer. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (context.getPlayer() instanceof ServerPlayer player) {
            showStepHint(player, context.getItemInHand());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        // El trabajador lo gestiona en su mobInteract; esto cubre el caso en que el clic llegue al ítem.
        if (target instanceof TownswomanNpcEntity worker) {
            if (player instanceof ServerPlayer serverPlayer) {
                handleWorkerClick(serverPlayer, stack, worker);
            }
            return InteractionResult.sidedSuccess(player.level().isClientSide());
        }
        return super.interactLivingEntity(stack, player, target, hand);
    }

    public static void handleBlockClick(ServerPlayer player, ItemStack stack, BlockPos pos, BlockState state) {
        CompoundTag tag = getTag(stack);
        TownswomanNpcEntity worker = resolveWorker(player, tag);
        if (worker == null) return;
        ServerLevel level = player.serverLevel();

        // Paso 1: cama (siempre se puede reasignar)
        if (isBed(state)) {
            BlockPos head = toBedHead(pos, state);
            putBed(tag, head);
            worker.setBedPos(head);
            saveTag(stack, tag);
            level.playSound(null, head, SoundEvents.VILLAGER_WORK_CLERIC, SoundSource.BLOCKS, 0.9F, 1.0F);
            markBlock(level, head, ParticleTypes.HAPPY_VILLAGER);
            sendDoneThenNext(player, tag, "tenseicraft.overseer_cane.bed_set");
            return;
        }

        // Paso 2: Cofre Único (siempre se puede reasignar)
        if (isChest(state)) {
            BlockPos chest = pos.immutable();
            putChest(tag, chest);
            worker.setChestPos(chest);
            saveTag(stack, tag);
            level.playSound(null, chest, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.9F, 1.2F);
            markBlock(level, chest, ParticleTypes.HAPPY_VILLAGER);
            sendDoneThenNext(player, tag, "tenseicraft.overseer_cane.chest_set");
            return;
        }

        // Paso 3: Estación de Trabajo -> Modo Operario
        if (TownswomanNpcEntity.isWorkstationBlock(state)) {
            if (computeStep(tag) < STEP_JOB) {
                refuse(player, tag);
                return;
            }
            BlockPos chest = getChest(tag);
            if (chest != null && !chest.closerThan(pos, TownswomanNpcEntity.MAX_WORKSTATION_DISTANCE)) {
                player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.too_far",
                        TownswomanNpcEntity.MAX_WORKSTATION_DISTANCE), true);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.8F, 0.6F);
                return;
            }
            applyFinalSetup(worker, tag);
            worker.setWorkstationPos(pos.immutable());
            worker.setWorkRole(TownswomanNpcEntity.WorkRole.WORKSTATION);
            worker.setWorkerStatus(TownswomanNpcEntity.WorkerStatus.WORKING);
            markBlock(level, pos, ParticleTypes.WITCH);
            finish(player, stack, worker, "tenseicraft.overseer_cane.workstation_set");
        }
    }

    /** Paso 3 alternativo: tocar al trabajador -> Modo Hogar. */
    public static void handleWorkerClick(ServerPlayer player, ItemStack stack, TownswomanNpcEntity target) {
        CompoundTag tag = getTag(stack);
        String linked = tag.getString(TAG_WORKER_UUID);
        if (linked.isEmpty()) {
            player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.unlinked"), true);
            return;
        }
        if (!linked.equals(target.getUUID().toString())) {
            player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.wrong_worker",
                    tag.getString(TAG_WORKER_NAME)), true);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.8F, 0.6F);
            return;
        }
        if (!target.isHiredBy(player)) {
            return;
        }
        if (computeStep(tag) < STEP_JOB) {
            refuse(player, tag);
            return;
        }
        applyFinalSetup(target, tag);
        target.setWorkstationPos(null);
        target.setWorkRole(TownswomanNpcEntity.WorkRole.HOMESTEAD);
        target.setWorkerStatus(TownswomanNpcEntity.WorkerStatus.WORKING);
        player.serverLevel().sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1.9, target.getZ(),
                4, 0.3, 0.2, 0.3, 0.0);
        finish(player, stack, target, "tenseicraft.overseer_cane.homestead_set");
    }

    /** Clic izquierdo con el bastón: solo recuerda el paso actual (no rompe bloques). */
    public static void showStepHint(ServerPlayer player, ItemStack stack) {
        CompoundTag tag = getTag(stack);
        if (tag.getString(TAG_WORKER_UUID).isEmpty()) {
            player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.unlinked"), true);
            return;
        }
        player.displayClientMessage(stepPrompt(tag), true);
    }

    /** Mensaje al recibir el bastón: una línea en el chat y el paso actual en la actionbar. */
    public static void sendSetupGuide(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("tenseicraft.overseer_cane.guide.short"));
        // El bastón recién entregado suele estar en el inventario, no en la mano
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof OverseerCaneItem && !getTag(st).getString(TAG_WORKER_UUID).isEmpty()) {
                showStepHint(player, st);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ pasos

    public static int computeStep(CompoundTag tag) {
        if (!tag.getBoolean(TAG_HAS_BED)) return STEP_BED;
        if (!tag.getBoolean(TAG_HAS_CHEST)) return STEP_CHEST;
        return STEP_JOB;
    }

    private static Component stepPrompt(CompoundTag tag) {
        String name = tag.getString(TAG_WORKER_NAME);
        return switch (computeStep(tag)) {
            case STEP_BED -> Component.translatable("tenseicraft.overseer_cane.step.bed", name);
            case STEP_CHEST -> Component.translatable("tenseicraft.overseer_cane.step.chest", name);
            default -> Component.translatable("tenseicraft.overseer_cane.step.job", name);
        };
    }

    private static void sendDoneThenNext(ServerPlayer player, CompoundTag tag, String doneKey) {
        player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.done_then",
                Component.translatable(doneKey), stepPrompt(tag)), true);
    }

    private static void refuse(ServerPlayer player, CompoundTag tag) {
        player.displayClientMessage(stepPrompt(tag), true);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.8F, 0.6F);
    }

    private static void applyFinalSetup(TownswomanNpcEntity worker, CompoundTag tag) {
        BlockPos bed = getBed(tag);
        BlockPos chest = getChest(tag);
        if (bed != null) worker.setBedPos(bed);
        if (chest != null) worker.setChestPos(chest);
        worker.setWorkerAlert(TownswomanNpcEntity.WorkerAlert.NONE);
    }

    private static void finish(ServerPlayer player, ItemStack stack, TownswomanNpcEntity worker, String confirmKey) {
        stack.shrink(1);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.0F);
        player.displayClientMessage(Component.translatable(confirmKey, worker.getDisplayName()), true);
        player.sendSystemMessage(Component.translatable("tenseicraft.overseer_cane.setup_complete.reconfigure_hint", worker.getDisplayName()));
    }

    // ------------------------------------------------------------------ marcadores al sostenerlo

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean isSelected) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) return;
        if (!isSelected && player.getOffhandItem() != stack) return;
        if (level.getGameTime() % 20 != 0) return;

        CompoundTag tag = getTag(stack);
        ServerLevel sl = (ServerLevel) level;
        BlockPos bed = getBed(tag);
        BlockPos chest = getChest(tag);
        if (bed != null && bed.closerThan(player.blockPosition(), 48)) markBlock(sl, bed, ParticleTypes.HAPPY_VILLAGER);
        if (chest != null && chest.closerThan(player.blockPosition(), 48)) markBlock(sl, chest, ParticleTypes.HAPPY_VILLAGER);
    }

    private static void markBlock(ServerLevel level, BlockPos pos, ParticleOptions particle) {
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 4, 0.25, 0.1, 0.25, 0.0);
    }

    // ------------------------------------------------------------------ utilidades

    private static boolean isBed(BlockState state) {
        return state.getBlock() instanceof BedBlock;
    }

    private static boolean isChest(BlockState state) {
        return state.getBlock() instanceof AbstractChestBlock || state.getBlock() instanceof BarrelBlock;
    }

    private static BlockPos toBedHead(BlockPos pos, BlockState state) {
        if (state.hasProperty(BedBlock.PART) && state.getValue(BedBlock.PART) == BedPart.FOOT) {
            Direction facing = state.getValue(BedBlock.FACING);
            return pos.relative(facing).immutable();
        }
        return pos.immutable();
    }

    @Nullable
    private static TownswomanNpcEntity resolveWorker(ServerPlayer player, CompoundTag tag) {
        String uuidStr = tag.getString(TAG_WORKER_UUID);
        if (uuidStr.isEmpty()) {
            player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.unlinked"), true);
            return null;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(uuidStr);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (player.serverLevel().getEntity(uuid) instanceof TownswomanNpcEntity worker && worker.isHiredBy(player)) {
            return worker;
        }
        player.displayClientMessage(Component.translatable("tenseicraft.overseer_cane.worker_missing", tag.getString(TAG_WORKER_NAME)), true);
        return null;
    }

    private static CompoundTag getTag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void saveTag(ItemStack stack, CompoundTag tag) {
        tag.putInt(TAG_STEP, computeStep(tag));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void putBed(CompoundTag tag, BlockPos pos) {
        tag.putInt(TAG_BED_X, pos.getX());
        tag.putInt(TAG_BED_Y, pos.getY());
        tag.putInt(TAG_BED_Z, pos.getZ());
        tag.putBoolean(TAG_HAS_BED, true);
    }

    private static void putChest(CompoundTag tag, BlockPos pos) {
        tag.putInt(TAG_CHEST_X, pos.getX());
        tag.putInt(TAG_CHEST_Y, pos.getY());
        tag.putInt(TAG_CHEST_Z, pos.getZ());
        tag.putBoolean(TAG_HAS_CHEST, true);
    }

    @Nullable
    private static BlockPos getBed(CompoundTag tag) {
        return tag.getBoolean(TAG_HAS_BED) ? new BlockPos(tag.getInt(TAG_BED_X), tag.getInt(TAG_BED_Y), tag.getInt(TAG_BED_Z)) : null;
    }

    @Nullable
    private static BlockPos getChest(CompoundTag tag) {
        return tag.getBoolean(TAG_HAS_CHEST) ? new BlockPos(tag.getInt(TAG_CHEST_X), tag.getInt(TAG_CHEST_Y), tag.getInt(TAG_CHEST_Z)) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = getTag(stack);

        String workerName = tag.getString(TAG_WORKER_NAME);
        if (workerName.isEmpty()) {
            tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.unlinked"));
            return;
        }
        tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.linked_to", workerName));
        if (tag.getBoolean(TAG_IS_EDIT)) {
            tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.edit_mode"));
        }

        int step = computeStep(tag);
        tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.step", step));
        tooltip.add(Component.translatable(tag.getBoolean(TAG_HAS_BED)
                ? "tenseicraft.overseer_cane.tooltip.bed_done"
                : "tenseicraft.overseer_cane.tooltip.bed_pending"));
        tooltip.add(Component.translatable(tag.getBoolean(TAG_HAS_CHEST)
                ? "tenseicraft.overseer_cane.tooltip.chest_done"
                : "tenseicraft.overseer_cane.tooltip.chest_pending"));
        tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.job_pending", workerName));
        tooltip.add(Component.translatable("tenseicraft.overseer_cane.tooltip.modes").withStyle(ChatFormatting.DARK_GRAY));
    }
}
