package com.pablo.tenseicraft.items.accessory;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.entities.ColossalVoidbornEntity;
import com.pablo.tenseicraft.entities.EclipseBossEntity;
import com.pablo.tenseicraft.events.ModAttributesHandler;
import com.pablo.tenseicraft.items.ModItems;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.items.spirit.ISpiritWeapon;
import com.pablo.tenseicraft.ui.ServerUi;
import com.pablo.tenseicraft.world.altair.AltairCity;
import com.pablo.tenseicraft.world.altair.CityZones;
import com.pablo.tenseicraft.world.altair.PolarisCity;
import com.pablo.tenseicraft.world.altair.RemoteVillages;
import com.pablo.tenseicraft.world.catacombs.CatacombsManager;
import com.pablo.tenseicraft.world.island.VegaIsland;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

import java.util.List;

/**
 * Efectos de los accesorios de Curios de TenseiCraft ({@link TenseiAccessoryItem}).
 * <p>
 * Rangos y valores (ver tooltips {@code item.tenseicraft.<id>.effect}):
 * <ul>
 *     <li>F Brújula del Viajero: agachado, indica la ciudad o aldea más cercana.</li>
 *     <li>E Insignia de Expedición: Piedras Mágicas 12% → 18% dentro de los Gates (en {@code GateManager}).</li>
 *     <li>D Carrete de Hilo: 15% por golpe cuerpo a cuerpo de Lentitud II 3 s.</li>
 *     <li>D Amuleto de la Charca: Respiración acuática y Gracia de delfín en el agua; +8% velocidad con lluvia.</li>
 *     <li>C Pulsera del Viento: −15% enfriamiento del esquive (en {@code PlayerRpgData}).</li>
 *     <li>C Anillo del Capataz: +15% eficiencia de tus trabajadores a 48 bloques (en {@code TownswomanNpcEntity}).</li>
 *     <li>C Sello del Segador: matar con un arma espiritual cura el 5% de la vida máxima.</li>
 *     <li>C Broche de la Corte: +15% regeneración de maná, +30% quieto.</li>
 *     <li>C Relicario de Almas: al morir guarda el botín donde caíste (como en los Gates) y se consume.</li>
 *     <li>B Engarce de Vacío: +15% daño a Nacidos del Vacío y −10% daño recibido de ellos; niebla del Abismo más lejana.</li>
 *     <li>B Corona del Osario: bajo 30% de vida, Absorción II + Resistencia I 8 s (enfriamiento 2 min).</li>
 *     <li>B Colgante del Eclipse: +20% poder de hechizo; consume 1 de vida cada 5 s si estás sobre el 30%.</li>
 *     <li>A Cinturón de Voidsteel: +5 armadura, +2 dureza, +25% resistencia al empuje (atributos fijos).</li>
 *     <li>Hazard Núcleo del Coloso: al caer desde más de 4 bloques, mitad de daño de caída y onda de choque.</li>
 * </ul>
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID)
public final class AccessoryEvents {

    private AccessoryEvents() {}

    private static final ResourceLocation MOD_POND_RAIN = id("accessory_pond_rain_speed");
    private static final ResourceLocation MOD_COURT_REGEN = id("accessory_court_mana_regen");
    private static final ResourceLocation MOD_ECLIPSE_POWER = id("accessory_eclipse_spell_power");

    private static final String TAG_CROWN_CD = "TenseiOssuaryCrownCd";
    private static final String TAG_CORE_CD = "TenseiColossusCoreCd";
    private static final String TAG_CORE_GRANTED = "TenseiColossusCoreGranted";
    private static final String TAG_STASH = "TenseiSoulStash";

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TenseiCraftMod.MOD_ID, path);
    }

    private static boolean worn(LivingEntity entity, net.neoforged.neoforge.registries.DeferredItem<Item> item) {
        return TenseiAccessoryItem.isEquipped(entity, item.get());
    }

    // =====================================================================
    // Atributos al cambiar accesorios
    // =====================================================================

    /** Los accesorios reforjados (incluidos los arcanos) aplican sus estadísticas al ponerse o quitarse. */
    @SubscribeEvent
    public static void onCurioChange(CurioChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ModAttributesHandler.updatePlayerAttributes(player);
        }
    }

    // =====================================================================
    // Efectos por tick
    // =====================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        if (player.tickCount % 10 != 0) return;
        ServerLevel level = player.serverLevel();

        // Amuleto de la Charca
        boolean pond = worn(player, ModItems.POND_AMULET);
        if (pond && player.isInWater()) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 60, 0, true, false, true));
        }
        boolean inRain = pond && level.isRainingAt(player.blockPosition().above());
        setModifier(player, Attributes.MOVEMENT_SPEED, MOD_POND_RAIN, inRain ? 0.08 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // Broche de la Corte: el doble estando quieto
        double brooch = 0.0;
        if (worn(player, ModItems.COURT_BROOCH)) {
            Vec3 v = player.getDeltaMovement();
            boolean still = v.x * v.x + v.z * v.z < 1.0E-4;
            brooch = still ? 0.30 : 0.15;
        }
        setModifier(player, AttributeRegistry.MANA_REGEN, MOD_COURT_REGEN, brooch, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // Colgante del Eclipse: poder a cambio de vida
        boolean eclipse = worn(player, ModItems.ECLIPSE_PENDANT);
        setModifier(player, AttributeRegistry.SPELL_POWER, MOD_ECLIPSE_POWER, eclipse ? 0.20 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (eclipse && player.tickCount % 100 == 0 && !player.isCreative()
                && player.getHealth() > player.getMaxHealth() * 0.30F) {
            player.setHealth(player.getHealth() - 1.0F);
            level.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.0, player.getZ(), 4, 0.25, 0.3, 0.25, 0.01);
        }

        // Corona del Osario: guardia del Soberano al borde de la muerte
        if (player.getHealth() < player.getMaxHealth() * 0.30F && worn(player, ModItems.OSSUARY_CROWN)) {
            long now = level.getGameTime();
            long ready = player.getPersistentData().getLong(TAG_CROWN_CD);
            if (now >= ready) {
                player.getPersistentData().putLong(TAG_CROWN_CD, now + 2400L);
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 1, false, true, true));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 0, false, true, true));
                level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.5, 0.7, 0.5, 0.03);
                level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SKELETON_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.6F);
                ServerUi.actionbar(player, Component.translatable("tenseicraft.accessory.ossuary_crown.proc")
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        }

        // Brújula del Viajero: agachado, muestra el destino más cercano
        if (player.tickCount % 20 == 0 && player.isShiftKeyDown() && worn(player, ModItems.TRAVEL_COMPASS)) {
            showCompass(player);
        }

        // Relicario de Almas: recuperar el botín guardado
        tickSoulStash(player);
    }

    // =====================================================================
    // Combate
    // =====================================================================

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        Entity source = event.getSource().getEntity();

        // Engarce de Vacío (defensa)
        if (target instanceof Player victim && source != null && isVoidborn(source)
                && worn(victim, ModItems.VOID_SETTING_RING)) {
            event.setNewDamage(event.getNewDamage() * 0.90F);
        }

        if (!(source instanceof ServerPlayer attacker)) return;

        // Engarce de Vacío (ataque)
        if (isVoidborn(target) && worn(attacker, ModItems.VOID_SETTING_RING)) {
            event.setNewDamage(event.getNewDamage() * 1.15F);
        }

        // Carrete de Hilo: solo golpes directos
        if (event.getSource().getDirectEntity() == attacker && worn(attacker, ModItems.THREAD_SPOOL_CHARM)
                && attacker.getRandom().nextFloat() < 0.15F) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            attacker.serverLevel().sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                    target.getZ(), 8, 0.3, 0.3, 0.3, 0.01);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) return;

        // Sello del Segador
        if (event.getSource().getEntity() instanceof ServerPlayer killer && worn(killer, ModItems.REAPER_SEAL)) {
            ItemStack weapon = killer.getMainHandItem();
            if (weapon.getItem() instanceof SpiritualSwordItem || weapon.getItem() instanceof ISpiritWeapon) {
                killer.heal(killer.getMaxHealth() * 0.05F);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, killer.getX(), killer.getY() + 1.0, killer.getZ(), 6, 0.3, 0.4, 0.3, 0.02);
            }
        }

        // Núcleo del Coloso: el Coloso de la historia lo entrega una vez a cada jugador que combatió cerca
        if (dead instanceof ColossalVoidbornEntity colossus && colossus.isStoryBoss()) {
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, dead.getBoundingBox().inflate(64.0))) {
                if (p.getPersistentData().getBoolean(TAG_CORE_GRANTED)) continue;
                p.getPersistentData().putBoolean(TAG_CORE_GRANTED, true);
                ItemStack core = new ItemStack(ModItems.COLOSSUS_CORE.get());
                if (!p.getInventory().add(core)) p.drop(core, false);
                p.sendSystemMessage(Component.translatable("tenseicraft.accessory.colossus_core.granted").withStyle(ChatFormatting.GOLD));
            }
        }
    }

    /** Botín de jefes: Corona del Osario, Colgante del Eclipse y Núcleo de Colosos que no son de la historia. */
    @SubscribeEvent
    public static void onBossDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || dead instanceof Player) return;
        if (!(event.getSource().getEntity() instanceof Player)) return;
        float roll = level.random.nextFloat();
        Item drop = null;
        if (dead.getTags().contains(CatacombsManager.TAG_BOSS) && roll < 0.35F) {
            drop = ModItems.OSSUARY_CROWN.get();
        } else if (dead instanceof EclipseBossEntity && roll < 0.35F) {
            drop = ModItems.ECLIPSE_PENDANT.get();
        } else if (dead instanceof ColossalVoidbornEntity c && !c.isStoryBoss() && roll < 0.08F) {
            drop = ModItems.COLOSSUS_CORE.get();
        }
        if (drop != null) {
            event.getDrops().add(new ItemEntity(level, dead.getX(), dead.getY() + 0.5, dead.getZ(), new ItemStack(drop)));
        }
    }

    // =====================================================================
    // Núcleo del Coloso
    // =====================================================================

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getDistance() <= 4.0F || !worn(player, ModItems.COLOSSUS_CORE)) return;
        event.setDamageMultiplier(event.getDamageMultiplier() * 0.5F);

        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now < player.getPersistentData().getLong(TAG_CORE_CD)) return;
        player.getPersistentData().putLong(TAG_CORE_CD, now + 100L);

        float damage = Math.min(30.0F, event.getDistance() * 2.0F);
        List<LivingEntity> hit = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.0, 2.0, 5.0),
                e -> e != player && e.isAlive() && !(e instanceof Player) && !e.isAlliedTo(player));
        for (LivingEntity e : hit) {
            e.hurt(level.damageSources().playerAttack(player), damage);
            Vec3 push = e.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(0.9);
            e.push(push.x, 0.35, push.z);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), 3, 1.5, 0.1, 1.5, 0.0);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 0.7F);
    }

    // =====================================================================
    // Relicario de Almas
    // =====================================================================

    /**
     * Muerte fuera de un Gate con el Relicario puesto: el relicario se quiebra y el resto del botín queda guardado
     * en el lugar de la caída, como en los Gates. Se recupera volviendo a ese punto.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled()) return;
        ServerLevel level = player.serverLevel();
        if (com.pablo.tenseicraft.gate.GateManager.isGateLevel(level) || event.getDrops().isEmpty()) return;

        ItemEntity relic = null;
        for (ItemEntity ie : event.getDrops()) {
            if (ie.getItem().is(ModItems.SOUL_RELIQUARY.get())) {
                relic = ie;
                break;
            }
        }
        if (relic == null) return;
        relic.getItem().shrink(1);

        net.minecraft.nbt.CompoundTag stash = player.getPersistentData().getCompound(TAG_STASH);
        net.minecraft.nbt.ListTag items = stash.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (ItemEntity ie : event.getDrops()) {
            ItemStack s = ie.getItem();
            if (!s.isEmpty()) items.add(s.save(level.registryAccess()));
        }
        event.getDrops().clear();
        if (items.isEmpty()) return;

        stash.putString("Dim", level.dimension().location().toString());
        stash.putInt("X", player.blockPosition().getX());
        stash.putInt("Y", player.blockPosition().getY());
        stash.putInt("Z", player.blockPosition().getZ());
        stash.put("Items", items);
        player.getPersistentData().put(TAG_STASH, stash);
        player.sendSystemMessage(Component.translatable("tenseicraft.accessory.soul_reliquary.saved",
                stash.getInt("X"), stash.getInt("Y"), stash.getInt("Z")).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** El botín guardado sobrevive a la reaparición. */
    @SubscribeEvent
    public static void onClone(net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone event) {
        net.minecraft.nbt.CompoundTag old = event.getOriginal().getPersistentData();
        for (String key : new String[]{TAG_STASH, TAG_CORE_GRANTED}) {
            if (old.contains(key)) event.getEntity().getPersistentData().put(key, old.get(key).copy());
        }
    }

    private static void tickSoulStash(ServerPlayer player) {
        net.minecraft.nbt.CompoundTag pd = player.getPersistentData();
        if (!pd.contains(TAG_STASH, net.minecraft.nbt.Tag.TAG_COMPOUND)) return;
        net.minecraft.nbt.CompoundTag stash = pd.getCompound(TAG_STASH);
        if (!player.level().dimension().location().toString().equals(stash.getString("Dim"))) return;
        double x = stash.getInt("X") + 0.5, y = stash.getInt("Y"), z = stash.getInt("Z") + 0.5;
        double distSq = player.distanceToSqr(x, y, z);
        if (distSq > 48.0 * 48.0) return;
        if (player.tickCount % 20 == 0) {
            player.serverLevel().sendParticles(player, ParticleTypes.SOUL, true, x, y + 1.0, z, 6, 0.3, 0.6, 0.3, 0.02);
        }
        if (distSq > 3.5 * 3.5) return;

        net.minecraft.nbt.ListTag items = stash.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack.parse(player.registryAccess(), items.getCompound(i)).ifPresent(s -> {
                if (!player.getInventory().add(s)) player.drop(s, false);
            });
        }
        pd.remove(TAG_STASH);
        player.sendSystemMessage(Component.translatable("tenseicraft.accessory.soul_reliquary.recovered").withStyle(ChatFormatting.GREEN));
        player.playNotifySound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // =====================================================================
    // Brújula del Viajero
    // =====================================================================

    private static void showCompass(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) {
            ServerUi.actionbar(player, Component.translatable("tenseicraft.accessory.travel_compass.none").withStyle(ChatFormatting.GRAY));
            return;
        }
        int px = player.getBlockX(), pz = player.getBlockZ();
        String bestKey = null;
        int bestX = 0, bestZ = 0;
        long bestDist = Long.MAX_VALUE;

        int[] vega = VegaIsland.center(level);
        long d = distSq(px, pz, vega[0], vega[1]);
        if (d < bestDist) { bestDist = d; bestKey = "tenseicraft.city.vega_name"; bestX = vega[0]; bestZ = vega[1]; }
        for (CityZones.CityZone zone : CityZones.getZones(level.getSeed())) {
            String key = AltairCity.ZONE_ID.equals(zone.id()) ? "tenseicraft.city.altair_name"
                    : PolarisCity.ZONE_ID.equals(zone.id()) ? "tenseicraft.city.polaris_name" : null;
            if (key == null) continue;
            d = distSq(px, pz, zone.centerX(), zone.centerZ());
            if (d < bestDist) { bestDist = d; bestKey = key; bestX = zone.centerX(); bestZ = zone.centerZ(); }
        }
        for (CityZones.CityZone zone : RemoteVillages.villagesAround(level, px, pz)) {
            d = distSq(px, pz, zone.centerX(), zone.centerZ());
            if (d < bestDist) { bestDist = d; bestKey = "tenseicraft.accessory.travel_compass.village"; bestX = zone.centerX(); bestZ = zone.centerZ(); }
        }
        if (bestKey == null) return;

        // Flecha relativa a hacia dónde mira el jugador
        double angleTo = Math.toDegrees(Math.atan2(-(bestX - px), bestZ - pz));
        float rel = Mth.wrapDegrees((float) (angleTo - player.getYRot()));
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        String arrow = arrows[Math.floorMod(Math.round(rel / 45.0F), 8)];
        long blocks = Math.round(Math.sqrt(bestDist));
        ServerUi.actionbar(player, Component.translatable("tenseicraft.accessory.travel_compass.line",
                Component.translatable(bestKey), arrow, blocks).withStyle(ChatFormatting.YELLOW));
    }

    private static long distSq(int ax, int az, int bx, int bz) {
        long dx = ax - bx, dz = az - bz;
        return dx * dx + dz * dz;
    }

    // =====================================================================
    // Utilidades
    // =====================================================================

    public static boolean isVoidborn(Entity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && TenseiCraftMod.MOD_ID.equals(key.getNamespace()) && key.getPath().contains("voidborn");
    }

    private static void setModifier(LivingEntity entity, Holder<Attribute> attribute, ResourceLocation id, double value,
                                    AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attribute);
        if (inst == null) return;
        AttributeModifier existing = inst.getModifier(id);
        if (existing != null) {
            if (Math.abs(existing.amount() - value) < 1.0E-4 && existing.operation() == op) return;
            inst.removeModifier(id);
        }
        if (Math.abs(value) > 1.0E-4) {
            inst.addTransientModifier(new AttributeModifier(id, value, op));
        }
    }
}
