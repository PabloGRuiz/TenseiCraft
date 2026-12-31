package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.blocks.BasicStoneGeneratorBlock;
import com.pablo.tenseicraft.blocks.BasicWoodGeneratorBlock;
import com.pablo.tenseicraft.data.AdventurerRank;
import com.pablo.tenseicraft.energy.VoidEnergyNetwork;
import com.pablo.tenseicraft.worker.WorkerOficio;
import com.pablo.tenseicraft.worker.WorkerProgress;
import com.pablo.tenseicraft.worker.WorkerTrait;
import com.pablo.tenseicraft.entities.ai.TownswomanEscortGoal;
import com.pablo.tenseicraft.entities.ai.TownswomanOffDutyGoal;
import com.pablo.tenseicraft.entities.ai.TownswomanSleepGoal;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.OverseerCaneItem;
import com.pablo.tenseicraft.network.OpenNpcDialoguePayload;
import com.pablo.tenseicraft.social.NpcSocialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TownswomanNpcEntity extends PathfinderMob {

    public enum WorkerStatus {
        CIVILIAN,
        ESCORTING,
        WAITING_SETUP,
        WORKING
    }

    /**
     * Rol del trabajador. El orden importa por compatibilidad: el ordinal 1 era LUMBERJACK en mundos
     * previos y ahora se carga como HOMESTEAD.
     */
    public enum WorkRole {
        NONE,
        HOMESTEAD,
        WORKSTATION;

        /** Alias del rol retirado de leñador (solo para que el código antiguo compile; equivale a HOMESTEAD). */
        @Deprecated
        public static final WorkRole LUMBERJACK = HOMESTEAD;
    }

    /** Motivo por el que el trabajador no puede trabajar. Sincronizado al cliente (icono sobre la cabeza). */
    public enum WorkerAlert {
        NONE,
        NO_FOOD,
        CHEST_FULL,
        NO_ENERGY,
        OVERLOADED,
        MISSING_BED,
        MISSING_CHEST,
        /** Avisos que no detienen el trabajo: herramienta gastada y listo para ascender de rango. */
        TOOL_WORN,
        READY_TO_PROMOTE
    }

    private static final EntityDataAccessor<Integer> DATA_SKIN_VARIANT =
            SynchedEntityData.defineId(TownswomanNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WORKER_ALERT =
            SynchedEntityData.defineId(TownswomanNpcEntity.class, EntityDataSerializers.INT);
    /** Perfil empaquetado: nivel (bits 0-6), rango (8-10), oficio (12-13), rasgo (16-18), perfil asignado (24). */
    private static final EntityDataAccessor<Integer> DATA_WORKER_PROFILE =
            SynchedEntityData.defineId(TownswomanNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WORKER_XP =
            SynchedEntityData.defineId(TownswomanNpcEntity.class, EntityDataSerializers.INT);
    /** Bono de la herramienta en % (−1 sin herramienta, −2 gastada). */
    private static final EntityDataAccessor<Integer> DATA_WORKER_TOOL =
            SynchedEntityData.defineId(TownswomanNpcEntity.class, EntityDataSerializers.INT);

    public static final int TOTAL_VARIANTS = 7;

    /** Radio de cosecha y recogida del Modo Hogar, alrededor del cofre (o la cama). */
    public static final int HOMESTEAD_RADIUS = 10;
    /** Ticks base entre interacciones con la estación, a x1.0 de velocidad. */
    public static final int WORKSTATION_BASE_INTERVAL = 40;
    /** Ítems producidos por comida, o ticks trabajando por comida (~3 min). */
    public static final int ITEMS_PER_MEAL = 10;
    public static final int WORK_TICKS_PER_MEAL = 3600;
    /** Distancia máxima entre la estación y el Cofre Único. */
    public static final int MAX_WORKSTATION_DISTANCE = 32;
    /** Ranura del inventario del trabajador (fila de 9) reservada a la herramienta del oficio. */
    public static final int TOOL_SLOT = 8;

    private static final double ALERT_DISTANCE = 4.5;
    private static final int ALERT_COOLDOWN = 80;
    private static final double REGEN_DISTANCE = 6.0;
    private static final int REGEN_COOLDOWN = 2400;

    private static final String[] FEMALE_NAMES = {
            "Elena", "Rosalía", "Lyra", "Celia", "Evelyn",
            "Maeve", "Beatriz", "Yvaine", "Clara", "Aria", "Silvia", "Gwendolyn"
    };

    private static final String[] MALE_NAMES = {
            "Leo", "Lucas", "Mateo", "Hugo", "Alden", "Dante",
            "Finn", "Noel", "Kael", "Gael", "Ren", "Tomás"
    };

    private long lastGiftDay = -1;

    // Social & Relationships
    private final Map<UUID, Integer> affinityMap = new HashMap<>();
    private final Map<UUID, Long> lastChatGameTime = new HashMap<>();

    // Base Worker System
    private UUID hiredOwnerUuid = null;
    private WorkerStatus workerStatus = WorkerStatus.CIVILIAN;
    private WorkRole workRole = WorkRole.NONE;
    private BlockPos baseCenterPos = null;
    private int workRadius = 8;
    /** Cofre Único: depósito y comida apuntan al mismo bloque desde el Sprint 2 (los mundos viejos pueden tener dos). */
    private BlockPos depositChestPos = null;
    private BlockPos foodChestPos = null;
    private BlockPos bedPos = null;
    private BlockPos workstationPos = null;

    // Comida y avisos
    private int producedSinceMeal = 0;
    private int workTicksSinceMeal = 0;
    private boolean needsMeal = false;
    private long lastAlertShownTick = -1000L;
    private long lastRegenTick = -100000L;

    // Devotion & Vassal System (Tensura Style)
    private boolean isDevoted = false;
    private int vassalRank = 0; // 0 = None, 1 = Rango C, 2 = Rango B, 3 = Rango A, 4 = Rango S
    private String rawName = null;

    // 3 ranuras de carga (lo que lleva encima antes de vaciarlo en el Cofre Único)
    private final SimpleContainer workerInventory = new SimpleContainer(3);
    /** Herramienta del oficio (azada, hacha o pico): ranura 9 del inventario del trabajador. */
    private ItemStack workerTool = ItemStack.EMPTY;

    // Farmeo a distancia (AFB/AFK): foto de la estación mientras estaba cargada y ausencia pendiente de simular
    private double awayEvMult = 0.0D;
    private int awayStep = 1;
    private int awayAutonomy = 0;
    private long pendingAwaySince = -1L;
    private long pendingOwnerOnline = 0L;
    private int awayRetries = 0;
    private String lastAwayReport = "";

    public TownswomanNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        if (this.getNavigation() instanceof GroundPathNavigation groundNav) {
            groundNav.setCanOpenDoors(true);
            groundNav.setCanPassDoors(true);
        }
        this.setPathfindingMalus(PathType.DOOR_OPEN, 0.0F);
        this.setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, 0.0F);
        // La mano solo muestra una copia de la herramienta: la real va en workerTool y se suelta al morir
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ARMOR, 0.0);
    }

    public static boolean checkTownswomanSpawnRules(EntityType<? extends PathfinderMob> type, LevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return level.getRawBrightness(pos, 0) > 8 && level.getBlockState(pos.below()).isValidSpawn(level, pos.below(), type);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_VARIANT, 0);
        builder.define(DATA_WORKER_ALERT, 0);
        builder.define(DATA_WORKER_PROFILE, 1);
        builder.define(DATA_WORKER_XP, 0);
        builder.define(DATA_WORKER_TOOL, -1);
    }

    public int getSkinVariant() {
        return this.entityData.get(DATA_SKIN_VARIANT);
    }

    public void setSkinVariant(int variant) {
        this.entityData.set(DATA_SKIN_VARIANT, Math.max(0, variant % TOTAL_VARIANTS));
    }

    @Override
    protected void registerGoals() {
        // Quieto al hablarle, saludo al acercarte y puesto de trabajo
        com.pablo.tenseicraft.entities.ai.NpcSocial.install(this, this.goalSelector);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new TownswomanEscortGoal(this));
        this.goalSelector.addGoal(2, new TownswomanSleepGoal(this));
        this.goalSelector.addGoal(3, new TownswomanOffDutyGoal(this));
        this.goalSelector.addGoal(4, new WorkerJobGoal(this));
        this.goalSelector.addGoal(5, new PanicGoal(this, 1.4));
        this.goalSelector.addGoal(6, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(7, new AvoidEntityGoal<>(this, Zombie.class, 8.0F, 1.2, 1.4));
        this.goalSelector.addGoal(7, new AvoidEntityGoal<>(this, Raider.class, 10.0F, 1.2, 1.4));
        this.goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.85));
        this.goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    public int getAffinity(Player player) {
        if (player == null) return 0;
        return affinityMap.getOrDefault(player.getUUID(), 0);
    }

    public void addAffinity(Player player, int amount) {
        if (player == null) return;
        int current = getAffinity(player);
        int newScore = Math.max(0, Math.min(100, current + amount));
        affinityMap.put(player.getUUID(), newScore);
    }

    public boolean canChat(Player player) {
        if (player == null) return false;
        long last = lastChatGameTime.getOrDefault(player.getUUID(), -24000L);
        return (this.level().getGameTime() - last) >= 2400L;
    }

    public void recordChat(Player player) {
        if (player != null) {
            lastChatGameTime.put(player.getUUID(), this.level().getGameTime());
        }
    }

    // --- Worker Status & Management ---

    public boolean isHiredWorker() {
        return this.hiredOwnerUuid != null && this.workerStatus != WorkerStatus.CIVILIAN;
    }

    public boolean isHired() {
        return isHiredWorker();
    }

    public UUID getHiringPlayerUUID() {
        return this.hiredOwnerUuid;
    }

    public boolean isHiredBy(Player player) {
        return isHiredWorker() && player != null && player.getUUID().equals(this.hiredOwnerUuid);
    }

    @Nullable
    public Player getHiringPlayer() {
        if (this.hiredOwnerUuid == null) return null;
        return this.level().getPlayerByUUID(this.hiredOwnerUuid);
    }

    public WorkerStatus getWorkerStatus() {
        return this.workerStatus;
    }

    public void setWorkerStatus(WorkerStatus status) {
        this.workerStatus = status;
    }

    public WorkRole getWorkRole() {
        return this.workRole;
    }

    public void setWorkRole(WorkRole role) {
        this.workRole = role == null ? WorkRole.NONE : role;
    }

    @Nullable
    public BlockPos getBaseCenterPos() {
        return this.baseCenterPos;
    }

    public void setBaseCenterPos(@Nullable BlockPos pos) {
        this.baseCenterPos = pos;
    }

    public int getWorkRadius() {
        return this.workRadius;
    }

    public void setWorkRadius(int radius) {
        this.workRadius = Math.max(4, Math.min(24, radius));
    }

    @Nullable
    public BlockPos getDepositChestPos() {
        return this.depositChestPos;
    }

    public void setDepositChestPos(@Nullable BlockPos pos) {
        this.depositChestPos = pos;
    }

    @Nullable
    public BlockPos getFoodChestPos() {
        return this.foodChestPos;
    }

    public void setFoodChestPos(@Nullable BlockPos pos) {
        this.foodChestPos = pos;
    }

    /** Cofre Único del trabajador: comida, herramientas y entregas. */
    @Nullable
    public BlockPos getChestPos() {
        return this.depositChestPos != null ? this.depositChestPos : this.foodChestPos;
    }

    /** Asigna el Cofre Único (unifica depósito y comida) y centra la casa en él. */
    public void setChestPos(@Nullable BlockPos pos) {
        this.depositChestPos = pos;
        this.foodChestPos = pos;
        if (pos != null) {
            this.baseCenterPos = pos;
            this.workRadius = HOMESTEAD_RADIUS;
        }
    }

    @Nullable
    public BlockPos getBedPos() {
        return this.bedPos;
    }

    public void setBedPos(@Nullable BlockPos pos) {
        this.bedPos = pos;
        if (pos != null && this.baseCenterPos == null) {
            this.baseCenterPos = pos;
        }
    }

    @Nullable
    public BlockPos getWorkstationPos() {
        return this.workstationPos;
    }

    public void setWorkstationPos(@Nullable BlockPos pos) {
        this.workstationPos = pos;
    }

    public WorkerAlert getWorkerAlert() {
        int ord = this.entityData.get(DATA_WORKER_ALERT);
        WorkerAlert[] values = WorkerAlert.values();
        return (ord >= 0 && ord < values.length) ? values[ord] : WorkerAlert.NONE;
    }

    public void setWorkerAlert(WorkerAlert alert) {
        WorkerAlert a = alert == null ? WorkerAlert.NONE : alert;
        if (this.entityData.get(DATA_WORKER_ALERT) != a.ordinal()) {
            this.entityData.set(DATA_WORKER_ALERT, a.ordinal());
        }
    }

    /** Clave de lang del aviso actual (p. ej. "tenseicraft.worker.alert.no_energy"), o "" si no hay aviso. */
    public String getWorkerAlertLangKey() {
        WorkerAlert alert = getWorkerAlert();
        if (alert == WorkerAlert.NONE) return "";
        return "tenseicraft.worker.alert." + alert.name().toLowerCase(java.util.Locale.ROOT);
    }

    public SimpleContainer getWorkerInventory() {
        return this.workerInventory;
    }

    public static boolean isWorkstationBlock(BlockState state) {
        return state.getBlock() instanceof BasicStoneGeneratorBlock || state.getBlock() instanceof BasicWoodGeneratorBlock;
    }

    // --- Progresión de trabajador: nivel 1-90, rango, oficio, rasgo y herramienta ---

    private int profile() { return this.entityData.get(DATA_WORKER_PROFILE); }

    private void setProfile(int level, int rank, int oficio, int trait, boolean set) {
        int packed = (Math.max(1, Math.min(WorkerProgress.MAX_LEVEL, level)) & 0x7F)
                | ((WorkerProgress.clampRank(rank) & 0x7) << 8)
                | ((oficio & 0x3) << 12)
                | ((trait & 0x7) << 16)
                | (set ? 1 << 24 : 0);
        this.entityData.set(DATA_WORKER_PROFILE, packed);
    }

    public int getWorkerLevel() { return Math.max(1, profile() & 0x7F); }
    public int getWorkerRank() { return WorkerProgress.clampRank((profile() >> 8) & 0x7); }
    public WorkerOficio getOficio() { return WorkerOficio.byOrdinal((profile() >> 12) & 0x3); }
    public WorkerTrait getTrait() { return WorkerTrait.byOrdinal((profile() >> 16) & 0x7); }
    public boolean hasWorkerProfile() { return (profile() & (1 << 24)) != 0; }
    public int getWorkerXp() { return this.entityData.get(DATA_WORKER_XP); }
    /** Bono de la herramienta en % (−1 sin herramienta, −2 gastada); válido también en el cliente. */
    public int getToolBonusPercent() { return this.entityData.get(DATA_WORKER_TOOL); }
    public ItemStack getWorkerTool() { return this.workerTool; }

    public boolean isReadyToPromote() {
        return WorkerProgress.canPromote(getWorkerLevel(), getWorkerRank());
    }

    /** Oficio y rasgo al azar (al aparecer, o la primera vez que carga un trabajador de un mundo anterior). */
    private void rollWorkerProfile(RandomSource random) {
        WorkerOficio oficio = WorkerOficio.random(random);
        if (this.workRole == WorkRole.WORKSTATION && this.workstationPos != null) {
            BlockState st = this.level().getBlockState(this.workstationPos);
            if (st.getBlock() instanceof BasicStoneGeneratorBlock) oficio = WorkerOficio.MASON;
            else if (st.getBlock() instanceof BasicWoodGeneratorBlock) oficio = WorkerOficio.LUMBERJACK;
        } else if (this.workRole == WorkRole.HOMESTEAD) {
            oficio = WorkerOficio.FARMER;
        }
        setProfile(getWorkerLevel(), getWorkerRank(), oficio.ordinal(), WorkerTrait.random(random).ordinal(), true);
        applyRankAttributes();
    }

    /** ¿Trabaja en su oficio? null si aún no tiene trabajo asignado. */
    @Nullable
    public Boolean isWorkingOwnOficio() {
        if (this.workRole == WorkRole.HOMESTEAD) return getOficio() == WorkerOficio.FARMER;
        if (this.workRole == WorkRole.WORKSTATION && this.workstationPos != null) {
            BlockState st = this.level().getBlockState(this.workstationPos);
            if (st.getBlock() instanceof BasicStoneGeneratorBlock) return getOficio() == WorkerOficio.MASON;
            if (st.getBlock() instanceof BasicWoodGeneratorBlock) return getOficio() == WorkerOficio.LUMBERJACK;
        }
        return null;
    }

    public double getWorkEfficiency() {
        double eff = WorkerProgress.efficiency(getWorkerLevel(), getTrait(), isWorkingOwnOficio(), WorkerProgress.toolBonus(this.workerTool));
        return foremanNearby() ? eff * 1.15D : eff;
    }

    /** Anillo del Capataz: +15% de eficiencia si quien la contrató lo lleva puesto a 48 bloques o menos. */
    private boolean foremanNearby() {
        UUID owner = getHiringPlayerUUID();
        if (owner == null) return false;
        Player p = this.level().getPlayerByUUID(owner);
        return p != null && p.distanceToSqr(this) <= 48.0D * 48.0D
                && com.pablo.tenseicraft.items.accessory.TenseiAccessoryItem.isEquipped(p,
                com.pablo.tenseicraft.items.ModItems.FOREMAN_RING.get());
    }

    public double getWorkProductivity() {
        Boolean own = isWorkingOwnOficio();
        return WorkerProgress.productivity(getWorkerLevel(), getTrait(), own != null && own);
    }

    public boolean isWorkShift() {
        return WorkerProgress.isWorkShift(this.level().getDayTime(), getWorkerLevel(), getTrait());
    }

    public boolean isSleepTime() {
        return WorkerProgress.isSleepTime(this.level().getDayTime(), getWorkerLevel(), getTrait());
    }

    /** XP por trabajo hecho. Al llegar al tope del rango deja de subir hasta que lo asciendas. */
    public void addWorkerXp(int amount) {
        if (amount <= 0 || this.level().isClientSide()) return;
        int level = getWorkerLevel();
        int rank = getWorkerRank();
        int cap = WorkerProgress.levelCap(rank);
        if (level >= cap) return;
        int xp = getWorkerXp() + amount;
        boolean leveled = false;
        while (level < cap && xp >= WorkerProgress.xpToNext(level)) {
            xp -= WorkerProgress.xpToNext(level);
            level++;
            leveled = true;
        }
        if (level >= cap) xp = 0;
        this.entityData.set(DATA_WORKER_XP, xp);
        if (leveled) {
            setProfile(level, rank, getOficio().ordinal(), getTrait().ordinal(), true);
            applyRankAttributes();
            onWorkerLevelUp(level, level >= cap && rank < WorkerProgress.MAX_RANK);
        }
    }

    private void onWorkerLevelUp(int level, boolean reachedCap) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.2, getZ(), 12, 0.4, 0.5, 0.4, 0.05);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.5F, 1.4F);
        Player owner = getHiringPlayer();
        if (owner instanceof ServerPlayer sp && sp.distanceToSqr(this) <= 24.0 * 24.0) {
            sp.displayClientMessage(Component.translatable(reachedCap
                    ? "tenseicraft.worker.level_up_cap" : "tenseicraft.worker.level_up",
                    this.getDisplayName(), level), true);
        }
    }

    /** Asciende al siguiente rango (el pago lo cobra quien llama). */
    public boolean promoteWorkerRank() {
        if (!isReadyToPromote()) return false;
        setProfile(getWorkerLevel(), getWorkerRank() + 1, getOficio().ordinal(), getTrait().ordinal(), true);
        this.entityData.set(DATA_WORKER_XP, 0);
        applyRankAttributes();
        return true;
    }

    /** Equipa una herramienta del oficio; devuelve la anterior (o la rechazada si no vale). */
    public ItemStack equipWorkerTool(ItemStack stack) {
        if (!stack.isEmpty() && !getOficio().acceptsTool(stack)) return stack;
        ItemStack old = this.workerTool;
        this.workerTool = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        refreshToolDisplay();
        return old;
    }

    private void refreshToolDisplay() {
        int pct;
        if (this.workerTool.isEmpty()) pct = -1;
        else if (WorkerProgress.isToolWorn(this.workerTool)) pct = -2;
        else pct = (int) Math.round(WorkerProgress.toolBonus(this.workerTool) * 100.0D);
        this.entityData.set(DATA_WORKER_TOOL, pct);
        ItemStack hand = this.getMainHandItem();
        if (!hand.isEmpty() && !hand.has(DataComponents.FOOD)) {
            this.setItemSlot(EquipmentSlot.MAINHAND, this.workerTool.isEmpty() ? ItemStack.EMPTY : this.workerTool.copy());
        }
    }

    /** Desgaste de la herramienta por cada trabajo; nunca la rompe (se queda en 1 de durabilidad). */
    public void setNeedsMeal(boolean needs) {
        this.needsMeal = needs;
        if (!needs) {
            this.producedSinceMeal = 0;
            this.workTicksSinceMeal = 0;
        }
    }

    /** Desgaste acumulado (farmeo a distancia): nunca baja de 1 de durabilidad. */
    public void wearWorkerToolBy(ServerLevel sl, int uses) {
        if (uses <= 0 || this.workerTool.isEmpty() || !this.workerTool.isDamageableItem()) return;
        int dmg = 0;
        for (int i = 0; i < Math.min(uses, 4096); i++) {
            dmg += net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(sl, this.workerTool, 1);
        }
        if (uses > 4096) dmg = (int) Math.round(dmg * (uses / 4096.0D));
        this.workerTool.setDamageValue(Math.min(this.workerTool.getMaxDamage() - 1, this.workerTool.getDamageValue() + dmg));
        refreshToolDisplay();
    }

    /** Último informe de farmeo a distancia ("" si nunca hubo). */
    public String getLastAwayReport() {
        return this.lastAwayReport;
    }

    /** Actualiza la foto de energía de la estación (la usa el farmeo a distancia al volver). */
    private void snapshotStation(ServerLevel sl) {
        if (this.workRole != WorkRole.WORKSTATION || this.workstationPos == null || !sl.isLoaded(this.workstationPos)) return;
        double ev = VoidEnergyNetwork.getReceivedEvPerSec(sl, this.workstationPos);
        VoidEnergyNetwork.StationPowerStatus status = VoidEnergyNetwork.getBasicStationStatus(sl, this.workstationPos);
        this.awayEvMult = status == VoidEnergyNetwork.StationPowerStatus.ACTIVE ? VoidEnergyNetwork.getBasicSpeedMultiplier(ev) : 0.0D;
        this.awayStep = (status == VoidEnergyNetwork.StationPowerStatus.ACTIVE && ev >= 3.5) ? 2 : 1;
        this.awayAutonomy = VoidEnergyNetwork.getAutonomyTicks(sl, this.workstationPos, 16);
    }

    /** Simula la ausencia pendiente en cuanto el Cofre Único (y la estación) vuelven a estar cargados. */
    private void tryCatchUpAway(ServerLevel sl) {
        if (this.pendingAwaySince < 0L) return;
        if (!isHiredWorker() || this.workerStatus != WorkerStatus.WORKING || this.workRole == WorkRole.NONE) {
            this.pendingAwaySince = -1L;
            return;
        }
        boolean ready = getChestContainer() != null
                && (this.workRole != WorkRole.WORKSTATION || (this.workstationPos != null && sl.isLoaded(this.workstationPos)));
        if (!ready) {
            if (++this.awayRetries > 30) this.pendingAwaySince = -1L;
            return;
        }
        long now = sl.getGameTime();
        long elapsed = now - this.pendingAwaySince;
        long online = 0L;
        if (this.hiredOwnerUuid != null) {
            long nowOnline = com.pablo.tenseicraft.worker.WorkerPresence.get(sl.getServer()).onlineTicks(this.hiredOwnerUuid, now);
            online = Math.max(0L, Math.min(elapsed, nowOnline - this.pendingOwnerOnline));
        }
        this.pendingAwaySince = -1L;
        if (elapsed < com.pablo.tenseicraft.worker.WorkerAwaySimulator.MIN_AWAY_TICKS) return;
        var result = com.pablo.tenseicraft.worker.WorkerAwaySimulator.simulate(this, sl, online, elapsed - online,
                this.awayEvMult, this.awayStep, this.awayAutonomy);
        if (result != null) {
            this.lastAwayReport = com.pablo.tenseicraft.worker.WorkerAwaySimulator.summarize(result);
            com.pablo.tenseicraft.worker.WorkerAwaySimulator.queueReport(sl, this.hiredOwnerUuid, result);
        }
    }

    void wearWorkerTool(ServerLevel sl) {
        if (this.workerTool.isEmpty() || !this.workerTool.isDamageableItem() || WorkerProgress.isToolWorn(this.workerTool)) return;
        int dmg = net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(sl, this.workerTool, 1);
        if (dmg <= 0) return;
        this.workerTool.setDamageValue(Math.min(this.workerTool.getMaxDamage() - 1, this.workerTool.getDamageValue() + dmg));
        if (WorkerProgress.isToolWorn(this.workerTool)) {
            this.playSound(SoundEvents.ITEM_BREAK, 0.6F, 1.3F);
        }
        refreshToolDisplay();
    }

    void showToolInHand() {
        if (!this.workerTool.isEmpty() && this.getMainHandItem().isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, this.workerTool.copy());
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!this.workerTool.isEmpty()) {
            this.spawnAtLocation(this.workerTool.copy());
            this.workerTool = ItemStack.EMPTY;
        }
        for (int i = 0; i < this.workerInventory.getContainerSize(); i++) {
            ItemStack st = this.workerInventory.removeItemNoUpdate(i);
            if (!st.isEmpty()) this.spawnAtLocation(st);
        }
    }

    // --- Devotion & Vassal System (Tensura Style) ---

    public boolean isDevoted() {
        return this.isDevoted;
    }

    public void setDevoted(boolean devoted) {
        this.isDevoted = devoted;
        if (devoted && this.vassalRank == 0) {
            this.vassalRank = 1;
        }
        applyRankAttributes();
        updateCustomNameWithRank();
    }

    public int getVassalRank() {
        return this.vassalRank;
    }

    public void setVassalRank(int rank) {
        this.vassalRank = Math.max(0, Math.min(4, rank));
        applyRankAttributes();
        updateCustomNameWithRank();
    }

    public void promoteVassalRank() {
        if (this.vassalRank < 4) {
            this.vassalRank++;
            applyRankAttributes();
            updateCustomNameWithRank();
        }
    }

    public Component getVassalRankComponent() {
        return switch (this.vassalRank) {
            case 4 -> Component.translatable("tenseicraft.npc.townswoman.vassal_rank.4");
            case 3 -> Component.translatable("tenseicraft.npc.townswoman.vassal_rank.3");
            case 2 -> Component.translatable("tenseicraft.npc.townswoman.vassal_rank.2");
            case 1 -> Component.translatable("tenseicraft.npc.townswoman.vassal_rank.1");
            default -> Component.translatable("tenseicraft.npc.townswoman.vassal_rank.0");
        };
    }

    public String getVassalRankName() {
        return getVassalRankComponent().getString();
    }

    /**
     * Vida, armadura y velocidad: la base sale del nivel y el rasgo del trabajador, y el Pacto de Devoción
     * (rango de vasallo) suma encima. Conserva el porcentaje de vida actual.
     */
    public void applyRankAttributes() {
        int vr = isDevoted ? vassalRank : 0;
        double vassalHp = switch (vr) {
            case 4 -> 45.0;
            case 3 -> 30.0;
            case 2 -> 20.0;
            case 1 -> 10.0;
            default -> 0.0;
        };
        double vassalArmor = switch (vr) {
            case 4 -> 16.0;
            case 3 -> 12.0;
            case 2 -> 8.0;
            case 1 -> 4.0;
            default -> 0.0;
        };
        double speed = switch (vr) {
            case 4 -> 0.33;
            case 3 -> 0.31;
            case 2 -> 0.29;
            case 1 -> 0.27;
            default -> 0.25;
        };

        int level = getWorkerLevel();
        WorkerTrait trait = getTrait();
        double maxHp = WorkerProgress.maxHealth(level, trait) + vassalHp;
        double armor = WorkerProgress.armor(level, trait) + vassalArmor;

        var hpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            float oldMax = this.getMaxHealth();
            float ratio = oldMax > 0.0F ? Math.max(0.05F, Math.min(1.0F, this.getHealth() / oldMax)) : 1.0F;
            hpAttr.setBaseValue(maxHp);
            this.setHealth((float) (maxHp * ratio));
        }

        var armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.setBaseValue(armor);
        }

        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(speed);
        }
    }

    public void updateCustomNameWithRank() {
        if (this.rawName == null) {
            if (this.hasCustomName()) {
                String current = this.getCustomName().getString();
                current = current.replaceAll("§[0-9a-fk-or]", "");
                current = current.replaceAll("\\[.*?\\]", "").replace("★", "").trim();
                this.rawName = current.isEmpty() ? "Elena" : current;
            } else {
                this.rawName = "Elena";
            }
        }

        if (!isDevoted) {
            this.setCustomName(Component.literal("§e" + this.rawName));
        } else {
            String key = switch (vassalRank) {
                case 4 -> "tenseicraft.npc.townswoman.name.rank_s";
                case 3 -> "tenseicraft.npc.townswoman.name.rank_a";
                case 2 -> "tenseicraft.npc.townswoman.name.rank_b";
                default -> "tenseicraft.npc.townswoman.name.rank_c";
            };
            this.setCustomName(Component.translatable(key, this.rawName));
        }
        this.setCustomNameVisible(true);
    }

    public void hireAsWorker(Player player) {
        this.hiredOwnerUuid = player.getUUID();
        this.workerStatus = WorkerStatus.ESCORTING;
        this.workRole = WorkRole.NONE;
        this.setPersistenceRequired();
    }

    public void arrivedAtBase(Player player) {
        this.workerStatus = WorkerStatus.WAITING_SETUP;
        this.baseCenterPos = this.blockPosition();
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    public void setHeldAxeVisible(boolean visible) {
        if (visible) {
            ItemStack tool = this.workerInventory.getItem(0);
            if (!tool.isEmpty() && tool.getItem() instanceof AxeItem) {
                this.setItemSlot(EquipmentSlot.MAINHAND, tool);
            }
        } else {
            this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    public void setHeldFood(ItemStack food) {
        if (!food.isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, food.copy());
        } else {
            this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    // --- Cofre Único ---

    /** Contenedor del Cofre Único (cofres dobles incluidos), o null si ya no existe o no está cargado. */
    @Nullable
    public Container getChestContainer() {
        BlockPos pos = getChestPos();
        if (pos == null || !this.level().isLoaded(pos)) return null;
        return HopperBlockEntity.getContainerAt(this.level(), pos);
    }

    private static boolean containerHasFood(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack st = container.getItem(i);
            if (!st.isEmpty() && st.has(DataComponents.FOOD)) return true;
        }
        return false;
    }

    private ItemStack takeFoodFrom(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack st = container.getItem(i);
            if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
                ItemStack taken = st.split(1);
                if (st.isEmpty()) container.setItem(i, ItemStack.EMPTY);
                container.setChanged();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Lleno = sin ranuras vacías y sin sitio para lo que carga (o para nada, si no carga nada). */
    private boolean isContainerFull(Container container) {
        boolean anyRoom = false;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack st = container.getItem(i);
            if (st.isEmpty()) return false;
            if (st.getCount() < st.getMaxStackSize()) {
                anyRoom = true;
                for (int s = 0; s < workerInventory.getContainerSize(); s++) {
                    ItemStack carried = workerInventory.getItem(s);
                    if (!carried.isEmpty() && ItemStack.isSameItemSameComponents(carried, st)) return false;
                }
            }
        }
        return !anyRoom || carriedCount() > 0;
    }

    /** Vacía la carga en el Cofre Único. Devuelve true si quedó todo guardado. */
    private boolean depositCarried(Container container) {
        boolean all = true;
        for (int s = 0; s < workerInventory.getContainerSize(); s++) {
            ItemStack carried = workerInventory.getItem(s);
            if (carried.isEmpty()) continue;
            ItemStack rest = HopperBlockEntity.addItem(null, container, carried.copy(), null);
            workerInventory.setItem(s, rest);
            if (!rest.isEmpty()) all = false;
        }
        container.setChanged();
        return all;
    }

    private int carriedCount() {
        int total = 0;
        for (int s = 0; s < workerInventory.getContainerSize(); s++) {
            total += workerInventory.getItem(s).getCount();
        }
        return total;
    }

    private boolean carriedFull() {
        for (int s = 0; s < workerInventory.getContainerSize(); s++) {
            ItemStack st = workerInventory.getItem(s);
            if (st.isEmpty() || st.getCount() < st.getMaxStackSize()) return false;
        }
        return true;
    }

    /** Guarda en la carga lo que quepa; devuelve el sobrante. */
    private ItemStack carry(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int s = 0; s < workerInventory.getContainerSize() && !rest.isEmpty(); s++) {
            ItemStack current = workerInventory.getItem(s);
            if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, rest) && current.getCount() < current.getMaxStackSize()) {
                int move = Math.min(rest.getCount(), current.getMaxStackSize() - current.getCount());
                current.grow(move);
                rest.shrink(move);
            }
        }
        for (int s = 0; s < workerInventory.getContainerSize() && !rest.isEmpty(); s++) {
            if (workerInventory.getItem(s).isEmpty()) {
                workerInventory.setItem(s, rest.copy());
                rest = ItemStack.EMPTY;
            }
        }
        return rest;
    }

    private void eatMeal(ItemStack food) {
        this.needsMeal = false;
        this.producedSinceMeal = 0;
        this.workTicksSinceMeal = 0;
        this.heal(2.0F);
        this.playSound(SoundEvents.GENERIC_EAT, 0.8F, 1.0F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food),
                    getX(), getEyeY() - 0.15, getZ(), 8, 0.15, 0.1, 0.15, 0.05);
        }
    }

    // --- Métodos heredados del leñador (los usan las metas antiguas) ---

    @Nullable
    public BlockPos findChestWithAxe() {
        BlockPos[] chests = { depositChestPos, foodChestPos };
        for (BlockPos chestPos : chests) {
            if (chestPos == null) continue;
            if (this.level().getBlockEntity(chestPos) instanceof Container container) {
                for (int i = 0; i < container.getContainerSize(); i++) {
                    ItemStack st = container.getItem(i);
                    if (!st.isEmpty() && st.getItem() instanceof AxeItem) {
                        return chestPos;
                    }
                }
            }
        }
        return null;
    }

    public boolean takeAxeFromChest(BlockPos chestPos) {
        if (chestPos == null) return false;
        if (this.level().getBlockEntity(chestPos) instanceof Container container) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack st = container.getItem(i);
                if (!st.isEmpty() && st.getItem() instanceof AxeItem) {
                    ItemStack taken = st.split(1);
                    if (st.isEmpty()) container.setItem(i, ItemStack.EMPTY);
                    container.setChanged();
                    this.workerInventory.setItem(0, taken);
                    this.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 1.2F);
                    return true;
                }
            }
        }
        return false;
    }

    @Nullable
    public BlockPos findChestWithFood() {
        BlockPos[] chests = { foodChestPos, depositChestPos };
        for (BlockPos chestPos : chests) {
            if (chestPos == null) continue;
            if (this.level().getBlockEntity(chestPos) instanceof Container container) {
                for (int i = 0; i < container.getContainerSize(); i++) {
                    ItemStack st = container.getItem(i);
                    if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
                        return chestPos;
                    }
                }
            }
        }
        return null;
    }

    public ItemStack takeFoodFromChest(BlockPos chestPos) {
        if (chestPos == null) return ItemStack.EMPTY;
        if (this.level().getBlockEntity(chestPos) instanceof Container container) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack st = container.getItem(i);
                if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
                    ItemStack taken = st.split(1);
                    if (st.isEmpty()) container.setItem(i, ItemStack.EMPTY);
                    container.setChanged();
                    return taken;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    public void dismissWorkerContract(@Nullable Player player, String reason) {
        Component reasonComp = "despido voluntario".equals(reason) || "tenseicraft.worker.dismiss_reason.voluntary".equals(reason)
                ? Component.translatable("tenseicraft.worker.dismiss_reason.voluntary")
                : Component.literal(reason);
        dismissWorkerContract(player, reasonComp);
    }

    public void dismissWorkerContract(@Nullable Player player, Component reason) {
        this.hiredOwnerUuid = null;
        this.workerStatus = WorkerStatus.CIVILIAN;
        this.workRole = WorkRole.NONE;
        this.baseCenterPos = null;
        this.depositChestPos = null;
        this.foodChestPos = null;
        this.bedPos = null;
        this.workstationPos = null;
        this.needsMeal = false;
        this.producedSinceMeal = 0;
        this.workTicksSinceMeal = 0;
        this.setWorkerAlert(WorkerAlert.NONE);
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        if (!this.workerTool.isEmpty()) {
            ItemStack tool = this.workerTool;
            this.workerTool = ItemStack.EMPTY;
            refreshToolDisplay();
            if (player == null || !player.getInventory().add(tool)) this.spawnAtLocation(tool);
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable("tenseicraft.worker.contract_dismissed", this.getName(), reason).withStyle(ChatFormatting.RED));
        }
    }

    public boolean hasAxeInToolSlot() {
        ItemStack tool = this.workerInventory.getItem(0);
        if (!tool.isEmpty() && tool.getItem() instanceof AxeItem) {
            return true;
        }
        for (int i = 1; i < 3; i++) {
            ItemStack st = this.workerInventory.getItem(i);
            if (!st.isEmpty() && st.getItem() instanceof AxeItem) {
                ItemStack current0 = this.workerInventory.getItem(0);
                this.workerInventory.setItem(0, st);
                this.workerInventory.setItem(i, current0);
                return true;
            }
        }
        return false;
    }

    public void damageAxe(int amount) {
        ItemStack tool = this.workerInventory.getItem(0);
        if (!tool.isEmpty() && tool.isDamageableItem()) {
            tool.setDamageValue(tool.getDamageValue() + amount);
            if (tool.getDamageValue() >= tool.getMaxDamage()) {
                this.workerInventory.setItem(0, ItemStack.EMPTY);
                this.playSound(SoundEvents.ITEM_BREAK, 1.0F, 1.0F);
            }
        }
    }

    public ItemStack addToWorkerStorage(ItemStack stack) {
        return carry(stack);
    }

    public boolean isWorkerStorageFull() {
        return carriedFull();
    }

    public boolean hasLumberInStorage() {
        return carriedCount() > 0;
    }

    public ItemStack findAndConsumeSapling() {
        for (int s = 1; s <= 2; s++) {
            ItemStack st = this.workerInventory.getItem(s);
            if (!st.isEmpty() && (st.is(ItemTags.SAPLINGS) || (st.getItem() instanceof BlockItem bi && bi.getBlock() instanceof SaplingBlock))) {
                ItemStack single = st.split(1);
                if (st.isEmpty()) this.workerInventory.setItem(s, ItemStack.EMPTY);
                return single;
            }
        }
        return ItemStack.EMPTY;
    }

    public void openWorkerInventory(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((containerId, playerInventory, p) -> {
            SimpleContainer displayContainer = new SimpleContainer(9) {
                @Override
                public ItemStack getItem(int slot) {
                    if (slot < 3) return workerInventory.getItem(slot);
                    if (slot == TOOL_SLOT) return workerTool;
                    if (slot == TOOL_SLOT - 1) {
                        ItemStack label = new ItemStack(Blocks.YELLOW_STAINED_GLASS_PANE);
                        label.set(DataComponents.CUSTOM_NAME, Component.translatable("tenseicraft.worker.tool_slot",
                                getOficio().displayName()).withStyle(ChatFormatting.GOLD));
                        return label;
                    }
                    ItemStack locked = new ItemStack(Blocks.GRAY_STAINED_GLASS_PANE);
                    locked.set(DataComponents.CUSTOM_NAME, Component.translatable("tenseicraft.worker.slot_locked").withStyle(ChatFormatting.GRAY));
                    return locked;
                }

                @Override
                public void setItem(int slot, ItemStack stack) {
                    if (slot < 3) {
                        workerInventory.setItem(slot, stack);
                        setChanged();
                    } else if (slot == TOOL_SLOT) {
                        if (stack.isEmpty()) {
                            equipWorkerTool(ItemStack.EMPTY);
                        } else if (getOficio().acceptsTool(stack) && stack.getCount() == 1) {
                            equipWorkerTool(stack);
                        } else if (!p.getInventory().add(stack)) {
                            p.drop(stack, false);
                        }
                        setChanged();
                    }
                }

                @Override
                public boolean canPlaceItem(int slot, ItemStack stack) {
                    return slot < 3 || (slot == TOOL_SLOT && getOficio().acceptsTool(stack));
                }

                @Override
                public ItemStack removeItem(int slot, int amount) {
                    if (slot < 3) {
                        ItemStack res = workerInventory.removeItem(slot, amount);
                        setChanged();
                        return res;
                    }
                    if (slot == TOOL_SLOT && amount > 0) {
                        ItemStack res = equipWorkerTool(ItemStack.EMPTY);
                        setChanged();
                        return res;
                    }
                    return ItemStack.EMPTY;
                }

                @Override
                public ItemStack removeItemNoUpdate(int slot) {
                    if (slot < 3) {
                        ItemStack res = workerInventory.removeItemNoUpdate(slot);
                        setChanged();
                        return res;
                    }
                    if (slot == TOOL_SLOT) {
                        return equipWorkerTool(ItemStack.EMPTY);
                    }
                    return ItemStack.EMPTY;
                }
            };

            return new ChestMenu(
                    MenuType.GENERIC_9x1,
                    containerId,
                    playerInventory,
                    displayContainer,
                    1
            );
        }, Component.translatable("tenseicraft.worker.inventory_title", this.getName())));
    }

    // --- Avisos, comida y cuidados (servidor) ---

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.tickCount % 20 != 0 || !(this.level() instanceof ServerLevel sl)) return;

        if (!hasWorkerProfile()) rollWorkerProfile(this.getRandom());
        tryCatchUpAway(sl);
        if (this.tickCount % 100 == 0) snapshotStation(sl);
        evaluateWorkerAlert(sl);

        ServerPlayer owner = this.hiredOwnerUuid != null && sl.getPlayerByUUID(this.hiredOwnerUuid) instanceof ServerPlayer sp ? sp : null;
        if (owner == null || owner.isSpectator()) return;

        long now = sl.getGameTime();

        // Aviso por actionbar al acercarse el dueño (sin chat)
        if (getWorkerAlert() != WorkerAlert.NONE
                && this.distanceToSqr(owner) <= ALERT_DISTANCE * ALERT_DISTANCE
                && now - lastAlertShownTick >= ALERT_COOLDOWN) {
            lastAlertShownTick = now;
            owner.displayClientMessage(Component.translatable(getWorkerAlertLangKey(), this.getDisplayName()), true);
        }

        // Modo Hogar: de día cuida a su dueño herido
        if (this.workRole == WorkRole.HOMESTEAD && this.workerStatus == WorkerStatus.WORKING
                && !this.isSleeping() && isWorkShift()
                && this.distanceToSqr(owner) <= REGEN_DISTANCE * REGEN_DISTANCE
                && owner.getHealth() < owner.getMaxHealth() * 0.75F
                && now - lastRegenTick >= REGEN_COOLDOWN) {
            lastRegenTick = now;
            owner.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 0));
            this.getLookControl().setLookAt(owner, 30.0F, 30.0F);
            this.swing(InteractionHand.MAIN_HAND);
            sl.sendParticles(ParticleTypes.HEART, owner.getX(), owner.getY() + 1.2, owner.getZ(), 6, 0.4, 0.4, 0.4, 0.02);
            sl.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.9, getZ(), 2, 0.2, 0.1, 0.2, 0.0);
            sl.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.7F, 1.4F);
        }
    }


    /** Recalcula el aviso actual. Orden: cofre, cama, energía, comida, cofre lleno. */
    private void evaluateWorkerAlert(ServerLevel sl) {
        if (!isHiredWorker() || this.workerStatus != WorkerStatus.WORKING || this.workRole == WorkRole.NONE) {
            setWorkerAlert(WorkerAlert.NONE);
            return;
        }

        BlockPos chest = getChestPos();
        if (chest != null && !sl.isLoaded(chest)) return; // fuera de los chunks cargados: conservar el aviso
        Container container = getChestContainer();
        if (container == null) {
            setWorkerAlert(WorkerAlert.MISSING_CHEST);
            return;
        }
        if (this.bedPos == null || (sl.isLoaded(this.bedPos) && !(sl.getBlockState(this.bedPos).getBlock() instanceof BedBlock))) {
            setWorkerAlert(WorkerAlert.MISSING_BED);
            return;
        }

        if (this.workRole == WorkRole.WORKSTATION) {
            if (this.workstationPos == null || (sl.isLoaded(this.workstationPos) && !isWorkstationBlock(sl.getBlockState(this.workstationPos)))) {
                // La estación desapareció: vuelve al Modo Hogar
                this.workstationPos = null;
                this.workRole = WorkRole.HOMESTEAD;
                this.needsMeal = false;
            } else if (sl.isLoaded(this.workstationPos)) {
                VoidEnergyNetwork.StationPowerStatus power = VoidEnergyNetwork.getBasicStationStatus(sl, this.workstationPos);
                if (power == VoidEnergyNetwork.StationPowerStatus.UNPOWERED) {
                    setWorkerAlert(WorkerAlert.NO_ENERGY);
                    return;
                }
                if (power == VoidEnergyNetwork.StationPowerStatus.OVERLOADED) {
                    setWorkerAlert(WorkerAlert.OVERLOADED);
                    return;
                }
                if (this.needsMeal && !containerHasFood(container)) {
                    setWorkerAlert(WorkerAlert.NO_FOOD);
                    return;
                }
            }
        }

        if (isContainerFull(container)) {
            setWorkerAlert(WorkerAlert.CHEST_FULL);
        } else if (WorkerProgress.isToolWorn(this.workerTool)) {
            setWorkerAlert(WorkerAlert.TOOL_WORN);
        } else if (isReadyToPromote()) {
            setWorkerAlert(WorkerAlert.READY_TO_PROMOTE);
        } else {
            setWorkerAlert(WorkerAlert.NONE);
        }
    }

    /** Avisos que detienen el trabajo (la cama que falta solo afecta al descanso). */
    private boolean isWorkBlocked() {
        WorkerAlert alert = getWorkerAlert();
        return alert != WorkerAlert.NONE && alert != WorkerAlert.MISSING_BED
                && alert != WorkerAlert.TOOL_WORN && alert != WorkerAlert.READY_TO_PROMOTE;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        RandomSource random = level.getRandom();

        int variant = random.nextInt(TOTAL_VARIANTS);
        setSkinVariant(variant);
        if (!hasWorkerProfile()) rollWorkerProfile(random);

        if (!this.hasCustomName()) {
            String randomName = (variant < 3)
                    ? FEMALE_NAMES[random.nextInt(FEMALE_NAMES.length)]
                    : MALE_NAMES[random.nextInt(MALE_NAMES.length)];
            this.rawName = randomName;
            updateCustomNameWithRank();
        } else {
            String nameStr = this.getCustomName().getString().replaceAll("§[0-9a-fk-or]", "");
            this.rawName = nameStr.replaceAll("\\[.*?\\]", "").replace("★", "").trim();
            updateCustomNameWithRank();
        }

        return data;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        // Bastón del Patrón en mano: tocar al trabajador es el paso 3 (Modo Hogar), no abre el diálogo
        ItemStack held = player.getItemInHand(hand);
        if (held.is(ModItems.OVERSEER_CANE.get())) {
            if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
                OverseerCaneItem.handleWorkerClick(serverPlayer, held, this);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            // Sneak + Right Click opens worker inventory directly if player is the owner!
            if (serverPlayer.isShiftKeyDown() && isHiredBy(serverPlayer)) {
                openWorkerInventory(serverPlayer);
                return InteractionResult.SUCCESS;
            }

            String villagerName = this.hasCustomName() ? this.getCustomName().getString() : Component.translatable("entity.tenseicraft.townswoman_npc").getString();
            int affinity = getAffinity(player);

            String greeting;
            if (this.isDevoted) {
                greeting = Component.translatable("tenseicraft.npc.townswoman.greeting.devoted").getString();
            } else if (this.workerStatus == WorkerStatus.ESCORTING) {
                greeting = Component.translatable("tenseicraft.npc.townswoman.greeting.escorting").getString();
            } else if (this.workerStatus == WorkerStatus.WAITING_SETUP) {
                greeting = Component.translatable("tenseicraft.npc.townswoman.greeting.waiting_setup").getString();
            } else if (this.workerStatus == WorkerStatus.WORKING) {
                greeting = Component.translatable(this.workRole == WorkRole.WORKSTATION
                        ? "tenseicraft.npc.townswoman.greeting.working_station"
                        : "tenseicraft.npc.townswoman.greeting.working").getString();
            } else {
                greeting = NpcSocialManager.getGreeting(
                        "townswoman", affinity, AdventurerRank.F, villagerName, player.getName().getString(),
                        false, false
                );
            }

            // Open MCA-style dialogue screen with workerStatus
            PacketDistributor.sendToPlayer(serverPlayer, new OpenNpcDialoguePayload(
                    this.getId(),
                    villagerName,
                    "townswoman",
                    this.getSkinVariant(),
                    0,
                    affinity,
                    isHiredWorker(),
                    isHiredBy(player),
                    0,
                    false,
                    this.workerStatus.ordinal(),
                    this.isDevoted(),
                    this.getVassalRank(),
                    false,
                    0,
                    false,
                    greeting
            ));

            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.25F);
        }

        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    private static void putPos(CompoundTag tag, String prefix, @Nullable BlockPos pos) {
        if (pos == null) return;
        tag.putInt(prefix + "X", pos.getX());
        tag.putInt(prefix + "Y", pos.getY());
        tag.putInt(prefix + "Z", pos.getZ());
    }

    @Nullable
    private static BlockPos getPos(CompoundTag tag, String prefix) {
        if (!tag.contains(prefix + "X")) return null;
        return new BlockPos(tag.getInt(prefix + "X"), tag.getInt(prefix + "Y"), tag.getInt(prefix + "Z"));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putInt("SkinVariant", getSkinVariant());
        compound.putLong("LastGiftDay", lastGiftDay);

        // Affinities
        CompoundTag affTag = new CompoundTag();
        for (Map.Entry<UUID, Integer> entry : affinityMap.entrySet()) {
            affTag.putInt(entry.getKey().toString(), entry.getValue());
        }
        compound.put("Affinities", affTag);

        // Worker Data
        compound.putInt("WorkerStatus", workerStatus.ordinal());
        compound.putInt("WorkRole", workRole.ordinal());
        compound.putString("WorkRoleName", workRole.name());
        if (hiredOwnerUuid != null) {
            compound.putUUID("HiredOwner", hiredOwnerUuid);
        }
        compound.putInt("WorkRadius", workRadius);
        putPos(compound, "BaseCenter", baseCenterPos);
        putPos(compound, "DepChest", depositChestPos);
        putPos(compound, "FoodChest", foodChestPos);
        putPos(compound, "BedPos", bedPos);
        putPos(compound, "Workstation", workstationPos);
        compound.putInt("ProducedSinceMeal", producedSinceMeal);
        compound.putInt("WorkTicksSinceMeal", workTicksSinceMeal);
        compound.putBoolean("NeedsMeal", needsMeal);
        compound.putLong("LastRegenTick", lastRegenTick);

        compound.putInt("WorkerLevel", getWorkerLevel());
        compound.putInt("WorkerXp", getWorkerXp());
        compound.putInt("WorkerRankIdx", getWorkerRank());
        compound.putInt("WorkerOficio", getOficio().ordinal());
        compound.putInt("WorkerTrait", getTrait().ordinal());
        compound.putBoolean("WorkerProfileSet", hasWorkerProfile());
        if (this.level() instanceof ServerLevel sl && isHiredWorker()) {
            long now = sl.getGameTime();
            // Si aún hay una ausencia sin simular (chunk recargado y descargado al momento), se conserva su inicio
            compound.putLong("AwaySavedAt", this.pendingAwaySince >= 0L ? this.pendingAwaySince : now);
            long online = this.hiredOwnerUuid == null ? 0L
                    : com.pablo.tenseicraft.worker.WorkerPresence.get(sl.getServer()).onlineTicks(this.hiredOwnerUuid, now);
            compound.putLong("AwayOwnerOnline", this.pendingAwaySince >= 0L ? this.pendingOwnerOnline : online);
        }
        compound.putDouble("AwayEvMult", awayEvMult);
        compound.putInt("AwayStep", awayStep);
        compound.putInt("AwayAutonomy", awayAutonomy);
        compound.putString("AwayReport", lastAwayReport);
        if (!workerTool.isEmpty()) {
            compound.put("WorkerTool", workerTool.save(this.registryAccess()));
        }

        compound.putBoolean("IsDevoted", isDevoted);
        compound.putInt("VassalRank", vassalRank);
        if (rawName != null) {
            compound.putString("RawName", rawName);
        }

        // 3-slot inventory
        ListTag invList = new ListTag();
        for (int i = 0; i < workerInventory.getContainerSize(); i++) {
            ItemStack stack = workerInventory.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte) i);
                invList.add(stack.save(this.registryAccess(), itemTag));
            }
        }
        compound.put("WorkerInventory", invList);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("SkinVariant")) {
            setSkinVariant(compound.getInt("SkinVariant"));
        }
        if (compound.contains("LastGiftDay")) {
            this.lastGiftDay = compound.getLong("LastGiftDay");
        }

        if (compound.contains("Affinities", Tag.TAG_COMPOUND)) {
            CompoundTag affTag = compound.getCompound("Affinities");
            for (String key : affTag.getAllKeys()) {
                try {
                    UUID uuid = UUID.fromString(key);
                    affinityMap.put(uuid, affTag.getInt(key));
                } catch (Exception ignored) {}
            }
        }

        // Worker Data
        if (compound.contains("WorkerStatus")) {
            int ws = compound.getInt("WorkerStatus");
            WorkerStatus[] statuses = WorkerStatus.values();
            this.workerStatus = (ws >= 0 && ws < statuses.length) ? statuses[ws] : WorkerStatus.CIVILIAN;
        }
        if (compound.contains("WorkRoleName", Tag.TAG_STRING)) {
            try {
                this.workRole = WorkRole.valueOf(compound.getString("WorkRoleName"));
            } catch (IllegalArgumentException e) {
                this.workRole = WorkRole.HOMESTEAD;
            }
        } else if (compound.contains("WorkRole")) {
            // Mundos previos: 0 = NONE, 1 = LUMBERJACK (ahora Modo Hogar)
            this.workRole = compound.getInt("WorkRole") == 0 ? WorkRole.NONE : WorkRole.HOMESTEAD;
        }
        if (compound.hasUUID("HiredOwner")) {
            this.hiredOwnerUuid = compound.getUUID("HiredOwner");
        }
        if (compound.contains("WorkRadius")) {
            this.workRadius = compound.getInt("WorkRadius");
        }
        this.baseCenterPos = getPos(compound, "BaseCenter");
        this.depositChestPos = getPos(compound, "DepChest");
        this.foodChestPos = getPos(compound, "FoodChest");
        this.bedPos = getPos(compound, "BedPos");
        this.workstationPos = getPos(compound, "Workstation");
        if (this.workRole == WorkRole.WORKSTATION && this.workstationPos == null) {
            this.workRole = WorkRole.HOMESTEAD;
        }
        this.producedSinceMeal = compound.getInt("ProducedSinceMeal");
        this.workTicksSinceMeal = compound.getInt("WorkTicksSinceMeal");
        this.needsMeal = compound.getBoolean("NeedsMeal");
        if (compound.contains("LastRegenTick")) {
            this.lastRegenTick = compound.getLong("LastRegenTick");
        }

        if (compound.getBoolean("WorkerProfileSet")) {
            setProfile(compound.getInt("WorkerLevel"), compound.getInt("WorkerRankIdx"),
                    compound.getInt("WorkerOficio"), compound.getInt("WorkerTrait"), true);
            this.entityData.set(DATA_WORKER_XP, Math.max(0, compound.getInt("WorkerXp")));
        }
        if (compound.contains("AwaySavedAt")) {
            this.pendingAwaySince = compound.getLong("AwaySavedAt");
            this.pendingOwnerOnline = compound.getLong("AwayOwnerOnline");
            this.awayRetries = 0;
        }
        this.awayEvMult = compound.getDouble("AwayEvMult");
        this.awayStep = Math.max(1, compound.getInt("AwayStep"));
        this.awayAutonomy = compound.getInt("AwayAutonomy");
        this.lastAwayReport = compound.getString("AwayReport");
        if (compound.contains("WorkerTool", Tag.TAG_COMPOUND)) {
            this.workerTool = ItemStack.parse(this.registryAccess(), compound.getCompound("WorkerTool")).orElse(ItemStack.EMPTY);
        }
        refreshToolDisplay();

        if (compound.contains("IsDevoted")) {
            this.isDevoted = compound.getBoolean("IsDevoted");
        }
        if (compound.contains("VassalRank")) {
            this.vassalRank = compound.getInt("VassalRank");
        }
        if (compound.contains("RawName")) {
            this.rawName = compound.getString("RawName");
        }
        applyRankAttributes();
        updateCustomNameWithRank();

        // Inventory
        if (compound.contains("WorkerInventory", Tag.TAG_LIST)) {
            ListTag invList = compound.getList("WorkerInventory", Tag.TAG_COMPOUND);
            for (int i = 0; i < invList.size(); i++) {
                CompoundTag itemTag = invList.getCompound(i);
                int slot = itemTag.getByte("Slot") & 255;
                if (slot < workerInventory.getContainerSize()) {
                    workerInventory.setItem(slot, ItemStack.parse(this.registryAccess(), itemTag).orElse(ItemStack.EMPTY));
                }
            }
        }
    }

    // =====================================================================================
    // IA de trabajo: Modo Hogar y Modo Operario
    // =====================================================================================

    /**
     * Trabajo diurno del trabajador. La noche (cama) y los ratos libres los llevan TownswomanSleepGoal y
     * TownswomanOffDutyGoal, que tienen más prioridad. Con un aviso que bloquea el trabajo, la meta se suelta
     * y el trabajador pasea o mira alrededor hasta que el problema se resuelva.
     */
    static class WorkerJobGoal extends Goal {

        private static final int DEPOSIT_AT_WORKSTATION = 16;
        private static final int DEPOSIT_AT_HOMESTEAD = 32;
        private static final int TARGET_TIMEOUT = 200;

        private final TownswomanNpcEntity worker;

        private int workTimer = 0;
        private int scanCooldown = 0;
        private int strollCooldown = 0;
        private int targetTicks = 0;
        @Nullable private BlockPos cropTarget = null;
        @Nullable private ItemEntity itemTarget = null;

        WorkerJobGoal(TownswomanNpcEntity worker) {
            this.worker = worker;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!worker.isHiredWorker() || worker.workerStatus != WorkerStatus.WORKING) return false;
            if (worker.workRole == WorkRole.NONE || worker.getChestPos() == null) return false;
            if (worker.isSleeping() || worker.isWorkBlocked()) return false;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            workTimer = 0;
            scanCooldown = 0;
            clearTargets();
            worker.showToolInHand();
        }

        @Override
        public void stop() {
            worker.getNavigation().stop();
            clearTargets();
            if (!worker.getMainHandItem().has(DataComponents.FOOD)) {
                worker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private void clearTargets() {
            cropTarget = null;
            itemTarget = null;
            targetTicks = 0;
        }

        @Override
        public void tick() {
            if (!(worker.level() instanceof ServerLevel sl)) return;
            BlockPos chest = worker.getChestPos();
            if (chest == null) return;
            if (scanCooldown > 0) scanCooldown--;
            if (strollCooldown > 0) strollCooldown--;

            // 1. Comer (Operario): va al Cofre Único
            if (worker.workRole == WorkRole.WORKSTATION && worker.needsMeal) {
                if (moveNear(chest, 2.5)) {
                    Container container = worker.getChestContainer();
                    if (container != null) {
                        ItemStack food = worker.takeFoodFrom(container);
                        if (!food.isEmpty()) {
                            worker.eatMeal(food);
                            playChestSound(sl, chest);
                        }
                    }
                }
                return;
            }

            // 2. Entregar la carga
            int threshold = worker.workRole == WorkRole.WORKSTATION ? DEPOSIT_AT_WORKSTATION : DEPOSIT_AT_HOMESTEAD;
            int carried = worker.carriedCount();
            boolean idleHomestead = worker.workRole == WorkRole.HOMESTEAD && cropTarget == null && itemTarget == null && scanCooldown > 0;
            if (carried > 0 && (carried >= threshold || worker.carriedFull() || idleHomestead)) {
                if (moveNear(chest, 2.5)) {
                    Container container = worker.getChestContainer();
                    if (container != null) {
                        worker.depositCarried(container);
                        playChestSound(sl, chest);
                    }
                }
                return;
            }

            if (worker.workRole == WorkRole.WORKSTATION) {
                tickWorkstation(sl);
            } else {
                tickHomestead(sl, chest);
            }
        }

        // ------------------------------------------------------------------ Modo Operario

        private void tickWorkstation(ServerLevel sl) {
            BlockPos station = worker.workstationPos;
            if (station == null || !sl.isLoaded(station)) return;

            collectDropsNear(sl, station, 2.5);

            if (!moveNear(station, 2.6)) return;
            worker.getLookControl().setLookAt(station.getX() + 0.5, station.getY() + 0.8, station.getZ() + 0.5);

            double ev = VoidEnergyNetwork.getReceivedEvPerSec(sl, station);
            double mult = VoidEnergyNetwork.getBasicSpeedMultiplier(ev);
            if (mult <= 0.0) return;

            int lvl = worker.getWorkerLevel();
            WorkerTrait trait = worker.getTrait();
            worker.workTicksSinceMeal++;
            if (worker.workTicksSinceMeal >= WorkerProgress.workTicksPerMeal(lvl, trait)) worker.needsMeal = true;

            double eff = worker.getWorkEfficiency();
            int interval = Math.max(5, (int) Math.round(WORKSTATION_BASE_INTERVAL / (mult * eff)));
            if (++workTimer < interval) return;
            workTimer = 0;

            BlockState state = sl.getBlockState(station);
            if (!isWorkstationBlock(state)) return;
            // Productividad: a veces da un golpe extra en la misma tanda
            int strikes = worker.getRandom().nextDouble() < worker.getWorkProductivity() ? 2 : 1;
            int made = 0;
            for (int i = 0; i < strikes; i++) {
                boolean produced = state.getBlock() instanceof BasicStoneGeneratorBlock
                        ? BasicStoneGeneratorBlock.interactWorkstation(sl, station, worker)
                        : BasicWoodGeneratorBlock.interactWorkstation(sl, station, worker);
                if (produced) made++;
                state = sl.getBlockState(station);
                if (!isWorkstationBlock(state)) break;
            }
            worker.swing(InteractionHand.MAIN_HAND);
            worker.wearWorkerTool(sl);
            if (made > 0) {
                worker.producedSinceMeal += made;
                worker.addWorkerXp(made);
                if (worker.producedSinceMeal >= WorkerProgress.itemsPerMeal(lvl, trait)) worker.needsMeal = true;
            }
        }

        /** Recoge lo que salió de la estación (sin esperar el retardo de recogida). */
        private void collectDropsNear(ServerLevel sl, BlockPos station, double radius) {
            if (worker.distanceToSqr(Vec3.atCenterOf(station)) > 3.5 * 3.5) return;
            AABB box = new AABB(station).inflate(radius);
            for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.getAge() >= 10)) {
                ItemStack rest = worker.carry(item.getItem());
                if (rest.isEmpty()) {
                    item.discard();
                } else {
                    item.setItem(rest);
                }
                worker.playSound(SoundEvents.ITEM_PICKUP, 0.3F, 1.6F);
            }
        }

        // ------------------------------------------------------------------ Modo Hogar

        private void tickHomestead(ServerLevel sl, BlockPos home) {
            double eff = worker.getWorkEfficiency();
            if (cropTarget == null && itemTarget == null && scanCooldown <= 0) {
                scanCooldown = Math.max(8, (int) Math.round(40 / eff));
                cropTarget = findMatureCrop(sl, home);
                if (cropTarget == null) itemTarget = findLooseItem(sl, home);
                targetTicks = 0;
            }

            if (cropTarget != null || itemTarget != null) {
                if (++targetTicks > TARGET_TIMEOUT) {
                    clearTargets();
                    scanCooldown = 100;
                    return;
                }
            }

            if (cropTarget != null) {
                BlockState state = sl.getBlockState(cropTarget);
                if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) {
                    cropTarget = null;
                    return;
                }
                if (moveNear(cropTarget, 2.0)) {
                    harvest(sl, cropTarget, state, crop);
                    cropTarget = null;
                    scanCooldown = Math.max(2, (int) Math.round(10 / eff));
                }
                return;
            }

            if (itemTarget != null) {
                if (!itemTarget.isAlive() || itemTarget.distanceToSqr(Vec3.atCenterOf(home)) > (HOMESTEAD_RADIUS + 2) * (HOMESTEAD_RADIUS + 2)) {
                    itemTarget = null;
                    return;
                }
                if (worker.distanceToSqr(itemTarget) <= 1.6 * 1.6) {
                    worker.getNavigation().stop();
                    ItemStack rest = worker.carry(itemTarget.getItem());
                    if (rest.isEmpty()) itemTarget.discard();
                    else itemTarget.setItem(rest);
                    worker.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.4F);
                    itemTarget = null;
                    scanCooldown = 10;
                } else if (worker.getNavigation().isDone() || worker.tickCount % 20 == 0) {
                    worker.getNavigation().moveTo(itemTarget, 0.9);
                }
                return;
            }

            // Nada que hacer: pasea cerca de la casa
            if (strollCooldown <= 0 && worker.getNavigation().isDone()) {
                strollCooldown = 120 + worker.getRandom().nextInt(120);
                Vec3 homeVec = Vec3.atBottomCenterOf(home);
                Vec3 dest = worker.distanceToSqr(homeVec) > 12.0 * 12.0
                        ? homeVec
                        : LandRandomPos.getPosTowards(worker, 6, 3, homeVec);
                if (dest != null) worker.getNavigation().moveTo(dest.x, dest.y, dest.z, 0.6);
            }
        }

        @Nullable
        private BlockPos findMatureCrop(ServerLevel sl, BlockPos home) {
            BlockPos best = null;
            double bestDist = Double.MAX_VALUE;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            int r = HOMESTEAD_RADIUS;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = -3; dy <= 3; dy++) {
                        m.set(home.getX() + dx, home.getY() + dy, home.getZ() + dz);
                        if (!sl.isLoaded(m)) continue;
                        BlockState state = sl.getBlockState(m);
                        if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
                            double d = worker.distanceToSqr(Vec3.atCenterOf(m));
                            if (d < bestDist) {
                                bestDist = d;
                                best = m.immutable();
                            }
                        }
                    }
                }
            }
            return best;
        }

        @Nullable
        private ItemEntity findLooseItem(ServerLevel sl, BlockPos home) {
            AABB box = new AABB(home).inflate(HOMESTEAD_RADIUS, 4, HOMESTEAD_RADIUS);
            List<ItemEntity> items = sl.getEntitiesOfClass(ItemEntity.class, box,
                    e -> e.isAlive() && !e.hasPickUpDelay() && e.onGround());
            ItemEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (ItemEntity e : items) {
                double d = worker.distanceToSqr(e);
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
            return best;
        }

        private void harvest(ServerLevel sl, BlockPos pos, BlockState state, CropBlock crop) {
            worker.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5);
            worker.swing(InteractionHand.MAIN_HAND);
            List<ItemStack> drops = Block.getDrops(state, sl, pos, null, worker, ItemStack.EMPTY);
            // Productividad: un fruto extra de la cosecha
            if (!drops.isEmpty() && worker.getRandom().nextDouble() < worker.getWorkProductivity()) {
                ItemStack main = drops.get(0);
                for (ItemStack d : drops) {
                    if (!d.is(crop.asItem())) { main = d; break; }
                }
                main.grow(1);
            }
            worker.wearWorkerTool(sl);
            worker.addWorkerXp(2);

            // Replanta gastando una semilla de la cosecha (si la hay)
            ItemStack seed = new ItemStack(crop.asItem());
            if (!seed.isEmpty()) {
                for (ItemStack d : drops) {
                    if (d.is(seed.getItem())) {
                        d.shrink(1);
                        break;
                    }
                }
            }
            sl.setBlock(pos, crop.getStateForAge(0), Block.UPDATE_ALL);
            sl.playSound(null, pos, SoundEvents.CROP_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    4, 0.3, 0.2, 0.3, 0.0);

            for (ItemStack d : drops) {
                if (d.isEmpty()) continue;
                ItemStack rest = worker.carry(d);
                if (!rest.isEmpty()) {
                    Block.popResource(sl, pos, rest);
                }
            }
        }

        // ------------------------------------------------------------------ utilidades

        /** Camina hasta quedar a {@code reach} bloques del centro de {@code pos}. Devuelve true al llegar. */
        private boolean moveNear(BlockPos pos, double reach) {
            Vec3 center = Vec3.atCenterOf(pos);
            if (worker.distanceToSqr(center) <= reach * reach) {
                worker.getNavigation().stop();
                return true;
            }
            if (worker.getNavigation().isDone() || worker.tickCount % 20 == 0) {
                worker.getNavigation().moveTo(center.x, pos.getY(), center.z, walkSpeed());
            }
            return false;
        }

        /** Los trabajadores más eficientes también caminan algo más rápido entre tareas. */
        private double walkSpeed() {
            return 0.9D * Math.min(1.3D, 0.85D + 0.15D * worker.getWorkEfficiency());
        }

        private static void playChestSound(ServerLevel sl, BlockPos chest) {
            sl.playSound(null, chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.4F, 1.1F);
        }
    }
}
