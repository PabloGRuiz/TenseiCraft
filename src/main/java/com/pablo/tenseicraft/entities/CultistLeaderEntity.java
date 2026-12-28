package com.pablo.tenseicraft.entities;

import com.pablo.tenseicraft.data.ThreatLevel;
import com.pablo.tenseicraft.data.ThreatRanked;
import com.pablo.tenseicraft.entities.ai.RpgCombatDuelist;
import com.pablo.tenseicraft.entities.ai.RpgDuelCombatGoal;
import com.pablo.tenseicraft.entities.ai.TelegraphedAttack;
import com.pablo.tenseicraft.guild.GuildScaling;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.network.SpawnVfx3dPayload;
import com.pablo.tenseicraft.story.MainStoryEvents;
import com.pablo.tenseicraft.world.cultist.CultistCastleManager;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Líder Cultista de Grimorio (Rango B): jefe del Salón del Trono del Castillo de los Cultistas, tras el Gate Rojo
 * del Osario (Cap. 1 · Acto 2).
 * <ul>
 *   <li>Al aparecer sortea el elemento de su Grimorio (sincronizado con el cliente) e invoca el Grimorio flotante.</li>
 *   <li>Lanza hechizos de Iron's Spellbooks de ese elemento con aviso previo, se aleja a media distancia con un
 *       paso arcano cuando lo acorralan, suelta una nova elemental si lo rodean y pelea cuerpo a cuerpo.</li>
 *   <li>Al caer entrega una Nota Cifrada del Culto a cada jugador del Salón del Trono y abre el portal de retorno.</li>
 * </ul>
 */
public class CultistLeaderEntity extends Monster implements RpgCombatDuelist, GrimoireBearer, ThreatRanked {

    public static final double LEADER_HP = 900.0D;
    public static final double LEADER_DMG = 13.0D;
    /** Distancia a la que se ve la barra de jefe. */
    private static final double BAR_RANGE = 40.0D;
    private static final double NOVA_RADIUS = 4.5D;

    /** Elementos posibles del Grimorio del líder. */
    private static final SpiritualSwordItem.BladeElement[] ELEMENT_POOL = {
            SpiritualSwordItem.BladeElement.IGNIS,
            SpiritualSwordItem.BladeElement.FULGUR,
            SpiritualSwordItem.BladeElement.GLACIES,
            SpiritualSwordItem.BladeElement.UMBRA,
            SpiritualSwordItem.BladeElement.NATURA,
            SpiritualSwordItem.BladeElement.SANGUIS,
            SpiritualSwordItem.BladeElement.ARCANA
    };

    private static final EntityDataAccessor<Integer> DATA_ELEMENT =
            SynchedEntityData.defineId(CultistLeaderEntity.class, EntityDataSerializers.INT);

    private ServerBossEvent bossEvent;
    private RpgDuelCombatGoal<CultistLeaderEntity> meleeGoal;
    private final TelegraphedAttack telegraph = new TelegraphedAttack(this);
    private List<AbstractSpell> spellPool = List.of();
    private boolean configured;

    private int combo;
    private boolean parrying;
    private long lastAttackGameTime;
    private int spellCooldown = 50;
    private int blinkCooldown = 100;
    private int novaCooldown = 160;
    private boolean enraged;

    public CultistLeaderEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 250;
        this.setPersistenceRequired();
        this.addTag("TenseiBoss");
        if (this.meleeGoal == null) this.meleeGoal = new RpgDuelCombatGoal<>(this, 1.2D);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.ARMOR, 12.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.75D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ELEMENT, SpiritualSwordItem.BladeElement.NONE.ordinal());
    }

    // --- Elemento ---

    @Override
    public SpiritualSwordItem.BladeElement getGrimoireElement() {
        int ord = this.entityData.get(DATA_ELEMENT);
        SpiritualSwordItem.BladeElement[] values = SpiritualSwordItem.BladeElement.values();
        return (ord >= 0 && ord < values.length) ? values[ord] : SpiritualSwordItem.BladeElement.NONE;
    }

    /** Sortea el elemento del Grimorio si aún no tiene uno (se llama solo al aparecer). */
    public void rollElementIfNeeded() {
        if (getGrimoireElement() != SpiritualSwordItem.BladeElement.NONE) return;
        SpiritualSwordItem.BladeElement el = ELEMENT_POOL[this.getRandom().nextInt(ELEMENT_POOL.length)];
        this.entityData.set(DATA_ELEMENT, el.ordinal());
        this.spellPool = List.of();
    }

    /**
     * Equipa al líder y fija sus estadísticas reales de jefe Rango B. Llamar justo después de añadirlo al mundo.
     */
    public void configure() {
        rollElementIfNeeded();
        this.setItemSlot(EquipmentSlot.MAINHAND, NpcSpellCasterHelper.createSpiritualSwordStack(
                getGrimoireElement(), this.getRandom(), false, "Cultista"));
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.COURT_GRIMOIRE.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        GuildScaling.setTrueMaxHealth(this, LEADER_HP);
        GuildScaling.setTrueAttackDamage(this, LEADER_DMG);
        ThreatLevel.fixThreat(this, ThreatLevel.B);
        this.setHealth(this.getMaxHealth());
        this.setCustomName(bossName().copy().withStyle(ChatFormatting.DARK_RED));
        this.setCustomNameVisible(true);
        this.configured = true;
    }

    private Component bossName() {
        return Component.translatable("entity.tenseicraft.cultist_leader")
                .append(" ").append(ThreatLevel.B.getBadge());
    }

    private ServerBossEvent bar() {
        if (bossEvent == null) {
            bossEvent = (ServerBossEvent) new ServerBossEvent(bossName(),
                    BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10).setDarkenScreen(false);
        }
        return bossEvent;
    }

    // --- RpgCombatDuelist / GrimoireBearer / ThreatRanked ---

    @Override public int getCombatCombo() { return combo; }
    @Override public void setCombatCombo(int combo) { this.combo = combo; }
    @Override public boolean isBlockingOrParrying() { return parrying; }
    @Override public void setBlockingOrParrying(boolean parrying) { this.parrying = parrying; }
    @Override public long getLastAttackGameTime() { return lastAttackGameTime; }
    @Override public void setLastAttackGameTime(long time) { this.lastAttackGameTime = time; }
    @Override public PathfinderMob getDuelistMob() { return this; }
    @Override public boolean isCombatSuspended() { return this.telegraph.isRooted(); }

    @Override public boolean isGrimoireFloatingActive() { return this.isAlive(); }
    @Override public int getSkinVariant() { return 0; }
    @Override public ThreatLevel getThreatRank() { return ThreatLevel.B; }

    @Override
    protected void registerGoals() {
        if (this.meleeGoal == null) this.meleeGoal = new RpgDuelCombatGoal<>(this, 1.2D);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, this.meleeGoal);
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, EclipseCultistEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // --- Ciclo ---

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!configured) configure();
        bar().setProgress(this.getHealth() / this.getMaxHealth());
        if (this.tickCount % 20 == 0) updateBarViewers(sl);

        SpiritualSwordItem.BladeElement el = getGrimoireElement();
        if (this.tickCount % 12 == 0) {
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE, getX(), getY() + 1.1, getZ(), 3, 0.35, 0.6, 0.35, 0.01);
        }
        if (this.tickCount % 40 == 0) {
            AABB search = this.getBoundingBox().inflate(5.0D);
            if (sl.getEntitiesOfClass(GrimoireEntity.class, search, g -> this.getUUID().equals(g.getOwnerUUID())).isEmpty()) {
                sl.addFreshEntity(new GrimoireEntity(sl, this, el));
            }
        }
        if (!enraged && this.getHealth() <= this.getMaxHealth() * 0.4F) {
            enrage(sl);
        }

        if (this.telegraph.tick()) return;
        if (com.pablo.tenseicraft.magic.AntiMagic.isSilenced(this)) return;

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) return;
        double dist = Math.sqrt(this.distanceToSqr(target));
        int speedUp = enraged ? 2 : 1;

        // Nova elemental si lo rodean
        if ((novaCooldown -= speedUp) <= 0 && dist <= NOVA_RADIUS) {
            int near = sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(NOVA_RADIUS),
                    p -> p.isAlive() && !p.isSpectator() && !p.isCreative()).size();
            if (near >= 2 || enraged || this.getRandom().nextInt(3) == 0) {
                novaCooldown = 200 + this.getRandom().nextInt(60);
                Vec3 center = this.position();
                TelegraphedAttack.circle(sl, center, TelegraphedAttack.DANGER, NOVA_RADIUS, 30);
                SpawnVfx3dPayload.sendMagicCircle(sl, getX(), getY() + 0.05, getZ(), 0.0F, 90.0F,
                        elementColor(el), (float) NOVA_RADIUS, 30);
                say(sl, "tenseicraft.cultist_leader.nova");
                this.telegraph.start(30, true, () -> nova(sl, center));
                return;
            }
        }
        // Paso arcano: se aleja a media distancia cuando lo acorralan
        if ((blinkCooldown -= speedUp) <= 0 && dist < 3.5D && this.getHealth() < this.getMaxHealth() * 0.9F) {
            blinkCooldown = 120 + this.getRandom().nextInt(60);
            Vec3 away = TelegraphedAttack.flatDirection(target.position(), this.position());
            TelegraphedAttack.line(sl, this.position(), away, TelegraphedAttack.ABYSS, 7.0D, 10);
            this.telegraph.start(10, true, () -> blinkAway(sl, away));
            return;
        }
        // Hechizo de su elemento a media/larga distancia
        if ((spellCooldown -= speedUp) <= 0 && dist > 4.5D && dist <= 26.0D && this.hasLineOfSight(target)) {
            spellCooldown = 55 + this.getRandom().nextInt(35);
            AbstractSpell chosen = pickSpell();
            Vec3 spot = target.position();
            TelegraphedAttack.target(sl, spot, TelegraphedAttack.DANGER, 2.0D, 18);
            float dmg = (float) (LEADER_DMG * 0.75D);
            int level = enraged ? 5 : 4;
            this.telegraph.start(18, false, () -> NpcSpellCasterHelper.castSpellAtTarget(
                    sl, this, target, chosen, level, el, dmg, spot));
        }
    }

    private AbstractSpell pickSpell() {
        if (spellPool == null || spellPool.isEmpty()) {
            spellPool = NpcSpellCasterHelper.buildSpellPoolForElement(getGrimoireElement(), this.getRandom(), 4);
        }
        return spellPool.isEmpty() ? null : spellPool.get(this.getRandom().nextInt(spellPool.size()));
    }

    private void updateBarViewers(ServerLevel sl) {
        ServerBossEvent b = bar();
        for (ServerPlayer p : new ArrayList<>(b.getPlayers())) {
            if (p.level() != sl || !p.isAlive() || p.distanceToSqr(this) > BAR_RANGE * BAR_RANGE) b.removePlayer(p);
        }
        for (ServerPlayer p : sl.players()) {
            if (p.isAlive() && p.distanceToSqr(this) <= BAR_RANGE * BAR_RANGE && !b.getPlayers().contains(p)) {
                b.addPlayer(p);
            }
        }
    }

    // --- Técnicas ---

    private void blinkAway(ServerLevel sl, Vec3 dir) {
        Vec3 from = this.position();
        Vec3 to = from.add(dir.scale(6.5D));
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1.0, from.z, 25, 0.4, 0.6, 0.4, 0.1);
        if (!this.randomTeleport(to.x, to.y, to.z, false)) {
            this.setDeltaMovement(dir.x * 1.3D, 0.35D, dir.z * 1.3D);
            this.hasImpulse = true;
        }
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.1F, 0.9F);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.0, getZ(), 25, 0.4, 0.6, 0.4, 0.1);
        spellCooldown = Math.min(spellCooldown, 12);
    }

    private void nova(ServerLevel sl, Vec3 center) {
        SpiritualSwordItem.BladeElement el = getGrimoireElement();
        SpawnVfx3dPayload.sendShockwave(sl, center.x, center.y + 0.1D, center.z, elementColor(el), (float) NOVA_RADIUS, 18);
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.3F, 0.7F);
        float dmg = (float) (LEADER_DMG * 1.1D);
        for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(NOVA_RADIUS, 3.0D, NOVA_RADIUS),
                e -> e != this && e.isAlive() && !(e instanceof EclipseCultistEntity) && !(e instanceof CultistLeaderEntity))) {
            if (TelegraphedAttack.isInside(hit, center, NOVA_RADIUS)) {
                hit.hurt(this.damageSources().indirectMagic(this, this), dmg);
                NpcSpellCasterHelper.applyElementalHitEffect(sl, this, hit, el, enraged ? 2 : 1);
                Vec3 push = hit.position().subtract(center).normalize().scale(1.0D);
                hit.push(push.x, 0.35D, push.z);
                hit.hurtMarked = true;
            }
        }
    }

    private void enrage(ServerLevel sl) {
        enraged = true;
        this.telegraph.cancel();
        say(sl, "tenseicraft.cultist_leader.enrage");
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.3F, 0.8F);
        SpawnVfx3dPayload.sendPillar(sl, getX(), getY(), getZ(), elementColor(getGrimoireElement()), 2.4F, 40);
    }

    private static int elementColor(SpiritualSwordItem.BladeElement el) {
        return switch (el) {
            case IGNIS -> 0xFF6622;
            case FULGUR -> 0xFFEE44;
            case GLACIES -> 0x88DDFF;
            case UMBRA -> 0x6611AA;
            case NATURA -> 0x44DD55;
            case SANGUIS -> 0xAA0022;
            case ARCANA -> 0xDD66FF;
            default -> 0xCC2233;
        };
    }

    private void say(ServerLevel sl, String key) {
        Component line = Component.translatable(key).withStyle(ChatFormatting.DARK_RED);
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(48.0D))) {
            p.sendSystemMessage(line);
        }
    }

    // --- Muerte, botín, guardado ---

    @Override
    public void die(DamageSource source) {
        bar().removeAllPlayers();
        super.die(source);
        if (!this.dead || !(this.level() instanceof ServerLevel sl)) return;

        // Nota Cifrada para cada jugador presente en el Salón del Trono
        List<ServerPlayer> present = CultistCastleManager.playersInThroneRoom(sl);
        for (ServerPlayer p : present) {
            ItemStack note = new ItemStack(ModItems.CULT_CIPHER_NOTE.get());
            if (!p.getInventory().add(note)) {
                p.drop(note, false);
            }
            p.sendSystemMessage(Component.translatable("tenseicraft.cultist_castle.note_received")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.8F);
        }
        CultistCastleManager.onBossDefeated(sl);
        for (ServerPlayer p : present) {
            MainStoryEvents.onCultistCastleBossDefeated(p);
        }
    }

    @Override
    public boolean isAlwaysExperienceDropper() {
        return true;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.TENC.get(), 25 + this.getRandom().nextInt(16)));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.EVOKER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.EVOKER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.EVOKER_DEATH;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GrimoireElement", this.entityData.get(DATA_ELEMENT));
        tag.putBoolean("Configured", configured);
        tag.putBoolean("Enraged", enraged);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("GrimoireElement")) this.entityData.set(DATA_ELEMENT, tag.getInt("GrimoireElement"));
        configured = tag.getBoolean("Configured");
        enraged = tag.getBoolean("Enraged");
    }
}
