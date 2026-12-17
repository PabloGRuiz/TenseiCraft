package com.pablo.tenseicraft.client.renderer;

import com.pablo.tenseicraft.TenseiCraftMod;
import com.pablo.tenseicraft.data.ModAttachments;
import com.pablo.tenseicraft.data.PlayerRpgData;
import com.pablo.tenseicraft.entities.GrimoireEntity;
import com.pablo.tenseicraft.entities.OutlawEntity;
import com.pablo.tenseicraft.entities.SwordSpiritEntity;
import com.pablo.tenseicraft.entities.TrueHeroLeoEntity;
import com.pablo.tenseicraft.init.ModParticles;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import com.pablo.tenseicraft.magic.GrimoireElementHelper;
import com.pablo.tenseicraft.magic.spiritual.spells.ManaZoneSpell;
import com.pablo.tenseicraft.network.SpawnLodestoneVfxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import team.lodestar.lodestone.handlers.ScreenshakeHandler;
import team.lodestar.lodestone.modules.core.easing.Easing;
import team.lodestar.lodestone.modules.rendering.particle.old_particle_system.builder.WorldParticleBuilder;
import team.lodestar.lodestone.modules.rendering.particle.old_particle_system.data.GenericParticleData;
import team.lodestar.lodestone.modules.rendering.particle.old_particle_system.data.color.ColorParticleData;
import team.lodestar.lodestone.modules.rendering.particle.old_particle_system.data.spin.SpinParticleData;
import team.lodestar.lodestone.modules.rendering.particle.old_particle_system.render_types.LodestoneWorldParticleRenderType;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleTypes;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Efectos visuales de Lodestone para Auras de Ki, Aura Opresiva y Zona de Maná:
 * - Espirales ascendentes de wisps aditivos con gradiente blanco-núcleo -> color del aura.
 * - Chispas radiales de onda de choque en el suelo y destellos estelares de energía.
 * - Ráfaga explosiva + leve screenshake posicional al desatar un aura o dominio.
 */
@EventBusSubscriber(modid = TenseiCraftMod.MOD_ID, value = Dist.CLIENT)
public class LodestoneAuraVfx {

    private static final double RENDER_RANGE_SQR = 48.0 * 48.0;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }

        ClientLevel level = mc.level;
        long currentTick = level.getGameTime();
        RandomSource random = level.random;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        // 1. Auras de Ki activas (sync servidor + jugadores con aura activa)
        Set<Integer> handledKiEntities = new HashSet<>();
        for (Map.Entry<Integer, KiAuraRenderer.ActiveAura> entry : KiAuraRenderer.getActiveAuras().entrySet()) {
            int entityId = entry.getKey();
            KiAuraRenderer.ActiveAura info = entry.getValue();
            if (info.expireTick() <= currentTick) {
                KiAuraRenderer.clearEntityAura(entityId);
                continue;
            }
            Entity entity = level.getEntity(entityId);
            if (entity instanceof LivingEntity living && living.isAlive()
                    && living.distanceToSqr(mc.player) <= RENDER_RANGE_SQR) {
                boolean isLocalFirstPerson = firstPerson && living == mc.player;
                spawnKiAuraParticles(level, living, currentTick, random,
                        info.auraPower(), info.r(), info.g(), info.b(), isLocalFirstPerson);
                handledKiEntities.add(entityId);
            }
        }

        for (Player player : level.players()) {
            if (!player.isAlive() || handledKiEntities.contains(player.getId())) {
                continue;
            }
            if (player.distanceToSqr(mc.player) > RENDER_RANGE_SQR) {
                continue;
            }
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data == null) continue;
            boolean isLocalFirstPerson = firstPerson && player == mc.player;

            boolean uncontrolledResonance = data.isSpiritualResonanceActive(currentTick);
            boolean uncontrolledFury = data.isPrimordialFuryActive() || HumoEffectManager.isMantleActive(player);

            if (uncontrolledResonance || uncontrolledFury || data.isAuraVisible(currentTick)) {
                float power = Math.max(uncontrolledResonance || uncontrolledFury ? 140.0f : 10.0f, data.getAuraStat(player));
                float[] rgb = uncontrolledFury
                        ? new float[]{1.0f, 0.92f, 0.58f}
                        : KiAuraRenderer.getPlayerAuraRgb(player);
                spawnKiAuraParticles(level, player, currentTick, random,
                        power, rgb[0], rgb[1], rgb[2], isLocalFirstPerson);
                handledKiEntities.add(player.getId());
            } else if (PlayerRpgData.isHoldingReleasedSpiritualSword(player)) {
                int swordRgb = resolveHeldSwordRgb(player);
                float sr = ((swordRgb >> 16) & 0xFF) / 255.0f;
                float sg = ((swordRgb >> 8) & 0xFF) / 255.0f;
                float sb = (swordRgb & 0xFF) / 255.0f;
                spawnBodyShroudAura(level, player, currentTick, random, sr, sg, sb, isLocalFirstPerson);
            }
        }

        // 2. Auras Opresivas activas
        Set<Integer> handledOppEntities = new HashSet<>();
        for (Map.Entry<Integer, KiAuraRenderer.ActiveOppressiveAura> entry : KiAuraRenderer.getActiveOppressiveAuras().entrySet()) {
            int entityId = entry.getKey();
            KiAuraRenderer.ActiveOppressiveAura info = entry.getValue();
            if (info.expireTick() <= currentTick) {
                KiAuraRenderer.clearOppressiveAura(entityId);
                continue;
            }
            Entity entity = level.getEntity(entityId);
            if (entity instanceof LivingEntity living && living.isAlive()
                    && living.distanceToSqr(mc.player) <= RENDER_RANGE_SQR) {
                spawnOppressiveParticles(level, living, random, info.maxRadius(), info.r(), info.g(), info.b());
                handledOppEntities.add(entityId);
            }
        }

        for (Player player : level.players()) {
            if (!player.isAlive() || handledOppEntities.contains(player.getId())) {
                continue;
            }
            if (player.distanceToSqr(mc.player) > RENDER_RANGE_SQR) {
                continue;
            }
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.isOppressiveAuraActive(currentTick)) {
                float auraStat = data.getAuraStat(player);
                float rad = (float) Math.min(24.0, 6.0 + (auraStat * 0.10));
                float[] rgb = KiAuraRenderer.getPlayerAuraRgb(player);
                if (rgb[0] == 1.0f && rgb[1] == 0.85f && rgb[2] == 0.20f) {
                    rgb = new float[]{0.68f, 0.15f, 1.0f};
                }
                spawnOppressiveParticles(level, player, random, rad, rgb[0], rgb[1], rgb[2]);
            }
        }

        // 3. Zonas de Maná activas
        Set<Integer> handledZoneEntities = new HashSet<>();
        for (Map.Entry<Integer, KiAuraRenderer.ActiveManaZone> entry : KiAuraRenderer.getActiveManaZones().entrySet()) {
            int entityId = entry.getKey();
            KiAuraRenderer.ActiveManaZone info = entry.getValue();
            if (info.expireTick() <= currentTick) {
                KiAuraRenderer.clearManaZone(entityId);
                continue;
            }
            Entity entity = level.getEntity(entityId);
            if (entity instanceof LivingEntity living && living.isAlive()
                    && living.distanceToSqr(mc.player) <= RENDER_RANGE_SQR) {
                spawnManaZoneParticles(level, living, currentTick, random, info.maxRadius(), info.r(), info.g(), info.b());
                handledZoneEntities.add(entityId);
            }
        }

        for (Player player : level.players()) {
            if (!player.isAlive() || handledZoneEntities.contains(player.getId())) {
                continue;
            }
            if (player.distanceToSqr(mc.player) > RENDER_RANGE_SQR) {
                continue;
            }
            PlayerRpgData data = player.getData(ModAttachments.PLAYER_RPG_DATA);
            if (data != null && data.isManaZoneActive(currentTick)) {
                float rad = ManaZoneSpell.computeManaZoneRadius(player, data);
                int rgbInt = ManaZoneSpell.getElementColorRgb(GrimoireElementHelper.resolvePlayerElement(player, data));
                float zr = ((rgbInt >> 16) & 0xFF) / 255.0f;
                float zg = ((rgbInt >> 8) & 0xFF) / 255.0f;
                float zb = (rgbInt & 0xFF) / 255.0f;
                spawnManaZoneParticles(level, player, currentTick, random, rad, zr, zg, zb);
            }
        }

        // 4. Manto Celestial / Forma Primordial (wisps y estrellas divinas blanco-doradas)
        for (Player player : level.players()) {
            if (!player.isAlive() || player.distanceToSqr(mc.player) > RENDER_RANGE_SQR) {
                continue;
            }
            if (HumoEffectManager.isMantleActive(player)) {
                boolean isLocalFirstPerson = firstPerson && player == mc.player;
                spawnPrimordialMantleParticles(level, player, currentTick, random, isLocalFirstPerson);
            }
        }

        // 5. El Verdadero Héroe Leo: Aura dorada masiva continua y Alas de Ave Fénix en resurrección / fase 2
        List<TrueHeroLeoEntity> leos = level.getEntitiesOfClass(
                TrueHeroLeoEntity.class,
                mc.player.getBoundingBox().inflate(56.0D),
                Entity::isAlive
        );
        for (TrueHeroLeoEntity leo : leos) {
            boolean phoenix = leo.isPhoenixResurrecting() || leo.isPhoenixAwakened();
            float leoPower = phoenix ? 215.0f : 165.0f;
            float lr = 1.0f;
            float lg = phoenix ? 0.48f : 0.82f;
            float lb = phoenix ? 0.08f : 0.14f;
            spawnKiAuraParticles(level, leo, currentTick, random, leoPower, lr, lg, lb, false);
            if (phoenix) {
                spawnPhoenixFlameWings(level, leo, currentTick, random);
            }
        }

        // 6. Grimorios flotantes invocados: el aura elemental envuelve al LIBRO (no al portador)
        List<GrimoireEntity> books = level.getEntitiesOfClass(
                GrimoireEntity.class,
                mc.player.getBoundingBox().inflate(48.0D),
                Entity::isAlive
        );
        for (GrimoireEntity book : books) {
            SpiritualSwordItem.BladeElement elem =
                    SpiritualSwordItem.BladeElement.byId(book.getElementId());
            int rgb = ModParticles.getElementColorRgb(elem);
            float br = ((rgb >> 16) & 0xFF) / 255.0f;
            float bg = ((rgb >> 8) & 0xFF) / 255.0f;
            float bb = (rgb & 0xFF) / 255.0f;
            spawnGrimoireBookAura(level, book, currentTick, random, br, bg, bb);
        }

        // 7. Forajidos y Espíritus de la Espada: aura ceñida al cuerpo
        List<OutlawEntity> outlaws = level.getEntitiesOfClass(
                OutlawEntity.class,
                mc.player.getBoundingBox().inflate(48.0D),
                Entity::isAlive
        );
        for (OutlawEntity outlaw : outlaws) {
            int rgb = ModParticles.getElementColorRgb(outlaw.getGrimoireElement());
            float or = ((rgb >> 16) & 0xFF) / 255.0f;
            float og = ((rgb >> 8) & 0xFF) / 255.0f;
            float ob = (rgb & 0xFF) / 255.0f;
            spawnBodyShroudAura(level, outlaw, currentTick, random, or, og, ob, false);
        }

        List<SwordSpiritEntity> spirits = level.getEntitiesOfClass(
                SwordSpiritEntity.class,
                mc.player.getBoundingBox().inflate(48.0D),
                Entity::isAlive
        );
        for (SwordSpiritEntity spirit : spirits) {
            int rgb = ModParticles.getElementColorRgb(spirit.getBladeElement());
            float sr = ((rgb >> 16) & 0xFF) / 255.0f;
            float sg = ((rgb >> 8) & 0xFF) / 255.0f;
            float sb = (rgb & 0xFF) / 255.0f;
            spawnBodyShroudAura(level, spirit, currentTick, random, sr, sg, sb, false);
        }
    }

    private static int resolveHeldSwordRgb(Player player) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        ItemStack sword = (main.getItem() instanceof SpiritualSwordItem
                && SpiritualSwordItem.isFirstRelease(main))
                ? main
                : ((off.getItem() instanceof SpiritualSwordItem
                && SpiritualSwordItem.isFirstRelease(off)) ? off : ItemStack.EMPTY);
        if (sword.isEmpty()) {
            return 0x88F2FF;
        }
        if (SpiritualSwordItem.isSenbonzakura(sword)) {
            return 0xFF94C2; // Rosa cerezo Senbonzakura
        }
        SpiritualSwordItem.BladeElement elem =
                SpiritualSwordItem.getBladeElement(sword);
        return ModParticles.getElementColorRgb(elem);
    }

    /**
     * Aura ceñida al contorno del cuerpo (estilo anime: velo etéreo luminoso que envuelve de pies a cabeza
     * y fluye suavemente hacia arriba al activar la Espada Espiritual, sin desprenderse de la hoja).
     */
    private static void spawnBodyShroudAura(ClientLevel level, LivingEntity entity, long gameTime, RandomSource random,
                                            float r, float g, float b, boolean firstPersonLocal) {
        float hotR = Mth.clamp(r * 0.45f + 0.55f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.45f + 0.55f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.45f + 0.55f, 0f, 1f);
        float deepR = Mth.clamp(r * 0.55f, 0f, 1f);
        float deepG = Mth.clamp(g * 0.50f, 0f, 1f);
        float deepB = Mth.clamp(b * 0.65f, 0f, 1f);

        float baseRadius = firstPersonLocal ? 0.62f : Math.max(0.30f, entity.getBbWidth() * 0.55f);
        float maxHeight = firstPersonLocal ? Math.min(1.28f, entity.getBbHeight() * 0.72f) : entity.getBbHeight() * 1.02f;

        // Capa A: Velo etéreo ascendente pegado a la silueta (flujo vertical suave)
        int shroudCount = firstPersonLocal ? 3 : 5;
        for (int i = 0; i < shroudCount; i++) {
            float angle = ((gameTime * 0.22f) + (i * Mth.TWO_PI / shroudCount) + random.nextFloat() * 0.7f) % Mth.TWO_PI;
            double yFrac = random.nextDouble();
            // Contorno ligeramente más angosto en piernas/cabeza y más ancho en hombros/torso
            double silhouetteFactor = 0.80 + Math.sin(yFrac * Math.PI) * 0.32;
            double dist = baseRadius * silhouetteFactor * (0.85 + random.nextDouble() * 0.28);

            double px = entity.getX() + Mth.cos(angle) * dist;
            double pz = entity.getZ() + Mth.sin(angle) * dist;
            double py = entity.getY() + 0.08 + yFrac * maxHeight;

            double vx = entity.getDeltaMovement().x * 0.35 + (random.nextDouble() - 0.5) * 0.012;
            double vz = entity.getDeltaMovement().z * 0.35 + (random.nextDouble() - 0.5) * 0.012;
            double vy = 0.055 + random.nextDouble() * 0.045;

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.16f, 0.32f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.62f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b)
                            .setEasing(Easing.SINE_OUT).build())
                    .setSpinData(SpinParticleData.create(0.06f, 0.16f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(14 + random.nextInt(6))
                    .enableNoClip()
                    .setGravity(0.0f)
                    .setFriction(0.97f)
                    .setMotion(vx, vy, vz)
                    .spawn(level, px, py, pz);
        }

        // Capa B: Bruma profunda envolvente que delinea el contorno del cuerpo
        if (!firstPersonLocal || gameTime % 2L == 0L) {
            for (int i = 0; i < 2; i++) {
                float angle = random.nextFloat() * Mth.TWO_PI;
                double yFrac = random.nextDouble();
                double dist = baseRadius * (0.72 + Math.sin(yFrac * Math.PI) * 0.36);
                double px = entity.getX() + Mth.cos(angle) * dist;
                double pz = entity.getZ() + Mth.sin(angle) * dist;
                double py = entity.getY() + 0.12 + yFrac * (maxHeight * 0.92);

                WorldParticleBuilder.create(LodestoneParticleTypes.SMOKE_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.22f, 0.42f, 0.08f)
                                .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.0f, 0.34f, 0.0f)
                                .setEasing(Easing.SINE_OUT, Easing.QUAD_OUT).build())
                        .setColorData(ColorParticleData.create(r, g, b, deepR, deepG, deepB).build())
                        .setSpinData(SpinParticleData.create(0.04f).randomSpinOffset(random).build())
                        .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                        .setLifetime(16 + random.nextInt(7))
                        .enableNoClip()
                        .setGravity(0.0f)
                        .setFriction(0.96f)
                        .setMotion(entity.getDeltaMovement().x * 0.25, 0.042 + random.nextDouble() * 0.032, entity.getDeltaMovement().z * 0.25)
                        .spawn(level, px, py, pz);
            }
        }

        // Capa C: Filamentos luminosos sutiles subiendo por los bordes de la silueta
        if (gameTime % 2L == 0L) {
            float sparkAngle = random.nextFloat() * Mth.TWO_PI;
            double dist = baseRadius * (0.90 + random.nextDouble() * 0.25);
            double sx = entity.getX() + Mth.cos(sparkAngle) * dist;
            double sz = entity.getZ() + Mth.sin(sparkAngle) * dist;
            double sy = entity.getY() + 0.15 + random.nextDouble() * (maxHeight * 0.85);

            WorldParticleBuilder.create(LodestoneParticleTypes.SPARK_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.12f, 0.22f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.85f, 0.0f).setEasing(Easing.QUAD_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(11 + random.nextInt(5))
                    .enableNoClip()
                    .setGravity(0.0f)
                    .setMotion(0.0, 0.08 + random.nextDouble() * 0.04, 0.0)
                    .spawn(level, sx, sy, sz);
        }
    }

    /**
     * Aura elemental compacta de Lodestone que rodea directamente al Grimorio flotante (no al jugador).
     */
    private static void spawnGrimoireBookAura(ClientLevel level, GrimoireEntity book,
                                              long gameTime, RandomSource random, float r, float g, float b) {
        float hotR = Mth.clamp(r * 0.45f + 0.55f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.45f + 0.55f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.45f + 0.55f, 0f, 1f);

        double cx = book.getX();
        double cy = book.getY() + 0.26;
        double cz = book.getZ();

        for (int i = 0; i < 2; i++) {
            float angle = ((gameTime * 0.26f) + (i * Mth.PI) + random.nextFloat() * 0.5f) % Mth.TWO_PI;
            double rad = 0.20 + random.nextDouble() * 0.18;
            double px = cx + Mth.cos(angle) * rad;
            double pz = cz + Mth.sin(angle) * rad;
            double py = cy + (random.nextDouble() - 0.45) * 0.34;

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.09f, 0.20f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.72f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.18f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(12 + random.nextInt(5))
                    .enableNoClip()
                    .setGravity(0.0f)
                    .setMotion(-Mth.sin(angle) * 0.015, 0.032 + random.nextDouble() * 0.022, Mth.cos(angle) * 0.015)
                    .spawn(level, px, py, pz);
        }

        if (gameTime % 3L == 0L) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            double rad = 0.24 + random.nextDouble() * 0.18;
            WorldParticleBuilder.create(LodestoneParticleTypes.SPARKLE_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.08f, 0.18f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.9f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.25f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(10 + random.nextInt(5))
                    .enableNoClip()
                    .setMotion(0.0, 0.03, 0.0)
                    .spawn(level, cx + Mth.cos(angle) * rad, cy + (random.nextDouble() - 0.3) * 0.35, cz + Mth.sin(angle) * rad);
        }
    }

    private static void spawnPhoenixFlameWings(ClientLevel level, TrueHeroLeoEntity leo,
                                               long gameTime, RandomSource random) {
        float bodyYawRad = (leo.yBodyRot + 90.0F) * Mth.DEG_TO_RAD;
        double fwdX = Math.cos(bodyYawRad);
        double fwdZ = Math.sin(bodyYawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;

        double backX = leo.getX() - fwdX * 0.35;
        double backY = leo.getY() + 1.25;
        double backZ = leo.getZ() - fwdZ * 0.35;
        float flap = Mth.sin(gameTime * 0.28F) * 0.22F;

        for (int side = -1; side <= 1; side += 2) {
            for (int seg = 1; seg <= 4; seg++) {
                double span = seg * 0.52D;
                double arcY = (seg * 0.36D) + Math.sin(seg * 0.65D + flap) * 0.25D;
                double sweepBack = seg * 0.24D;

                double wx = backX + rightX * (side * span) - fwdX * sweepBack + (random.nextDouble() - 0.5) * 0.14;
                double wy = backY + arcY + (random.nextDouble() - 0.5) * 0.14;
                double wz = backZ + rightZ * (side * span) - fwdZ * sweepBack + (random.nextDouble() - 0.5) * 0.14;

                boolean tip = (seg >= 3);
                float r1 = 1.0F, g1 = tip ? 0.92F : 0.65F, b1 = tip ? 0.35F : 0.10F;
                float r2 = tip ? 1.0F : 0.90F, g2 = tip ? 0.28F : 0.14F, b2 = 0.04F;

                WorldParticleBuilder.create(tip ? LodestoneParticleTypes.STAR_PARTICLE : LodestoneParticleTypes.WISP_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.26f, 0.52f, 0.0f)
                                .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                        .setColorData(ColorParticleData.create(r1, g1, b1, r2, g2, b2).build())
                        .setSpinData(SpinParticleData.create(0.28f).randomSpinOffset(random).build())
                        .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                        .setLifetime(14 + random.nextInt(6))
                        .enableNoClip()
                        .setMotion(rightX * (side * 0.025) - fwdX * 0.03, 0.075 + random.nextDouble() * 0.04, rightZ * (side * 0.025) - fwdZ * 0.03)
                        .spawn(level, wx, wy, wz);
            }
        }
    }

    private static void spawnKiAuraParticles(ClientLevel level, LivingEntity entity, long gameTime, RandomSource random,
                                             float auraPower, float r, float g, float b, boolean firstPersonLocal) {
        float powerRatio = (float) Math.pow(Math.max(1.0f, auraPower), 0.50);
        float minOrbit = firstPersonLocal ? 0.95f : 0.45f;
        float orbitRadius = Math.max(minOrbit, entity.getBbWidth() * (0.65f + powerRatio * 0.22f));
        float riseHeight = Math.max(1.4f, entity.getBbHeight() * (0.9f + powerRatio * 0.20f));

        // Colores: núcleo brillante hacia el blanco -> color principal del aura
        float hotR = Mth.clamp(r * 0.45f + 0.55f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.45f + 0.55f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.45f + 0.55f, 0f, 1f);
        float deepR = Mth.clamp(r * 0.65f, 0f, 1f);
        float deepG = Mth.clamp(g * 0.65f, 0f, 1f);
        float deepB = Mth.clamp(b * 0.65f, 0f, 1f);

        int wispCount = auraPower >= 110 ? 4 : (auraPower >= 40 ? 3 : 2);
        for (int i = 0; i < wispCount; i++) {
            float angle = ((gameTime * 0.34f) + (i * Mth.TWO_PI / wispCount) + random.nextFloat() * 0.45f) % Mth.TWO_PI;
            float dist = orbitRadius * (0.78f + random.nextFloat() * 0.45f);
            double px = entity.getX() + Mth.cos(angle) * dist;
            double pz = entity.getZ() + Mth.sin(angle) * dist;
            double py = entity.getY() + 0.12 + random.nextDouble() * (entity.getBbHeight() * 0.85);

            // Tangente espiral + elevación vertical energética
            double tangentX = -Mth.sin(angle) * 0.035;
            double tangentZ = Mth.cos(angle) * 0.035;
            double upVel = 0.08 + powerRatio * 0.012 + random.nextDouble() * 0.04;

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.14f, 0.34f + powerRatio * 0.02f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.72f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b)
                            .setEasing(Easing.SINE_OUT).build())
                    .setSpinData(SpinParticleData.create(0.12f, 0.35f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime((int) (14 + Math.min(12, riseHeight * 2.2f)))
                    .enableNoClip()
                    .setGravity(0.0f)
                    .setFriction(0.96f)
                    .setMotion(tangentX, upVel, tangentZ)
                    .spawn(level, px, py, pz);
        }

        // Chispas de energía rasantes alrededor de los pies (onda de choque continua)
        if (gameTime % 2L == 0L || auraPower >= 75.0f) {
            float sparkAngle = random.nextFloat() * Mth.TWO_PI;
            float sparkRad = orbitRadius * (0.70f + random.nextFloat() * 0.55f);
            double sx = entity.getX() + Mth.cos(sparkAngle) * sparkRad;
            double sz = entity.getZ() + Mth.sin(sparkAngle) * sparkRad;
            double sy = entity.getY() + 0.08 + random.nextDouble() * 0.25;

            WorldParticleBuilder.create(LodestoneParticleTypes.SPARK_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.18f, 0.32f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.85f, 0.0f).setEasing(Easing.QUAD_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, deepR, deepG, deepB).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(10 + random.nextInt(6))
                    .enableNoClip()
                    .setGravity(0.0f)
                    .setMotion(Mth.cos(sparkAngle) * 0.055, 0.06 + random.nextDouble() * 0.05, Mth.sin(sparkAngle) * 0.055)
                    .spawn(level, sx, sy, sz);
        }

        // Destellos estelares / relámpagos de ki para auras medias y altas
        int starInterval = auraPower >= 120 ? 1 : (auraPower >= 40 ? 2 : 4);
        if (gameTime % starInterval == 0L) {
            float starAngle = random.nextFloat() * Mth.TWO_PI;
            float starRad = orbitRadius * (0.95f + random.nextFloat() * 0.45f);
            double stx = entity.getX() + Mth.cos(starAngle) * starRad;
            double stz = entity.getZ() + Mth.sin(starAngle) * starRad;
            double sty = entity.getY() + 0.25 + random.nextDouble() * (entity.getBbHeight() * 1.15);

            WorldParticleBuilder.create(LodestoneParticleTypes.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.05f, 0.26f + Math.min(0.22f, powerRatio * 0.02f), 0.0f)
                            .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.CIRC_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.25f, -0.15f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(11 + random.nextInt(6))
                    .enableNoClip()
                    .setMotion(0.0, 0.025, 0.0)
                    .spawn(level, stx, sty, stz);
        }
    }

    private static void spawnOppressiveParticles(ClientLevel level, LivingEntity entity, RandomSource random,
                                                 float radius, float r, float g, float b) {
        float hotR = Mth.clamp(r * 0.4f + 0.6f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.4f + 0.6f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.4f + 0.6f, 0f, 1f);

        for (int i = 0; i < 3; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float dist = radius * (0.75f + random.nextFloat() * 0.28f);
            double px = entity.getX() + Mth.cos(angle) * dist;
            double pz = entity.getZ() + Mth.sin(angle) * dist;
            double py = entity.getY() + random.nextDouble() * 1.2;

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.22f, 0.45f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.65f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.15f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(20)
                    .enableNoClip()
                    .setMotion(-Mth.sin(angle) * 0.03, 0.14 + random.nextDouble() * 0.08, Mth.cos(angle) * 0.03)
                    .spawn(level, px, py, pz);
        }
    }

    private static void spawnManaZoneParticles(ClientLevel level, LivingEntity entity, long gameTime, RandomSource random,
                                               float radius, float r, float g, float b) {
        float hotR = Mth.clamp(r * 0.45f + 0.55f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.45f + 0.55f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.45f + 0.55f, 0f, 1f);

        // Motas arcanas orbitando la superficie de la esfera de Mana Zone
        for (int i = 0; i < 3; i++) {
            float theta = random.nextFloat() * Mth.PI;
            float phi = random.nextFloat() * Mth.TWO_PI;
            float rad = radius * (0.94f + random.nextFloat() * 0.08f);
            double px = entity.getX() + Mth.sin(theta) * Mth.cos(phi) * rad;
            double py = entity.getY() + entity.getBbHeight() * 0.55 + Mth.cos(theta) * rad;
            double pz = entity.getZ() + Mth.sin(theta) * Mth.sin(phi) * rad;

            WorldParticleBuilder.create(LodestoneParticleTypes.SPARKLE_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.12f, 0.34f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.85f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.2f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(22)
                    .enableNoClip()
                    .setMotion(-Mth.sin(phi) * 0.04, 0.02, Mth.cos(phi) * 0.04)
                    .spawn(level, px, py, pz);
        }

        // Anillo ecuatorial giratorio
        if (gameTime % 2L == 0L) {
            float eqAngle = ((gameTime * 0.16f) + random.nextFloat() * Mth.TWO_PI) % Mth.TWO_PI;
            double ex = entity.getX() + Mth.cos(eqAngle) * radius;
            double ez = entity.getZ() + Mth.sin(eqAngle) * radius;
            double ey = entity.getY() + entity.getBbHeight() * 0.55;

            WorldParticleBuilder.create(LodestoneParticleTypes.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.22f, 0.38f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.9f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.3f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(14)
                    .enableNoClip()
                    .setMotion(-Mth.sin(eqAngle) * 0.06, 0.0, Mth.cos(eqAngle) * 0.06)
                    .spawn(level, ex, ey, ez);
        }
    }

    /**
     * Dispara una ráfaga épica de activación (anillo radial en el suelo + columna de wisps + screenshake leve).
     */
    public static void triggerActivationBurst(int entityId, float r, float g, float b, float intensity, boolean isDomain) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
            return;
        }
        if (living.distanceToSqr(mc.player) > RENDER_RANGE_SQR) {
            return;
        }

        ClientLevel level = mc.level;
        RandomSource random = level.random;
        float hotR = Mth.clamp(r * 0.40f + 0.60f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.40f + 0.60f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.40f + 0.60f, 0f, 1f);

        int ringCount = isDomain ? 32 : 22;
        double speedBase = isDomain ? 0.24 : 0.16 * Mth.clamp(intensity, 0.8f, 1.8f);

        for (int i = 0; i < ringCount; i++) {
            float angle = (Mth.TWO_PI * i) / ringCount;
            double vx = Mth.cos(angle) * speedBase;
            double vz = Mth.sin(angle) * speedBase;

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.28f, 0.50f, 0.0f)
                            .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.QUAD_OUT).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.25f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(18)
                    .enableNoClip()
                    .setFriction(0.92f)
                    .setMotion(vx, 0.03 + random.nextDouble() * 0.05, vz)
                    .spawn(level, living.getX(), living.getY() + 0.15, living.getZ());
        }

        // Pilar vertical ascendente de estrellas
        int pillarCount = isDomain ? 16 : 10;
        for (int i = 0; i < pillarCount; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            double offR = 0.4 + random.nextDouble() * 0.9;
            WorldParticleBuilder.create(LodestoneParticleTypes.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.18f, 0.42f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                    .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                    .setSpinData(SpinParticleData.create(0.35f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(16 + random.nextInt(8))
                    .enableNoClip()
                    .setMotion(Mth.cos(angle) * 0.02, 0.14 + random.nextDouble() * 0.14, Mth.sin(angle) * 0.02)
                    .spawn(level,
                            living.getX() + Mth.cos(angle) * offR,
                            living.getY() + 0.2 + random.nextDouble() * living.getBbHeight(),
                            living.getZ() + Mth.sin(angle) * offR);
        }

        // Screenshake posicional breve y controlado (solo cerca del jugador)
        if (living.distanceToSqr(mc.player) <= 20.0 * 20.0) {
            float shakeStrength = Mth.clamp((isDomain ? 0.30f : 0.18f) * Mth.clamp(intensity, 0.8f, 1.4f), 0.15f, 0.35f);
            ScreenshakeHandler.addScreenshake(builder -> builder
                    .setDuration(isDomain ? 14 : 10)
                    .setStrength(shakeStrength, 0.0f)
                    .setEasing(Easing.EXPO_OUT)
                    .placedAt(living.position(), 20.0f));
        }
    }

    private static void spawnPrimordialMantleParticles(ClientLevel level, Player player, long gameTime, RandomSource random,
                                                       boolean firstPersonLocal) {
        float minOrbit = firstPersonLocal ? 1.05f : 0.65f;
        for (int i = 0; i < 2; i++) {
            float angle = ((gameTime * 0.25f) + (i * Mth.PI) + random.nextFloat() * 0.6f) % Mth.TWO_PI;
            float dist = minOrbit + random.nextFloat() * 0.55f;
            double px = player.getX() + Mth.cos(angle) * dist;
            double pz = player.getZ() + Mth.sin(angle) * dist;
            double py = player.getY() + 0.35 + random.nextDouble() * (player.getBbHeight() * 0.85);

            WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.18f, 0.42f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.0f, 0.80f, 0.0f).build())
                    .setColorData(ColorParticleData.create(1.0f, 0.98f, 0.86f, 1.0f, 0.85f, 0.40f).build())
                    .setSpinData(SpinParticleData.create(0.18f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(18)
                    .enableNoClip()
                    .setMotion(-Mth.sin(angle) * 0.04, 0.06 + random.nextDouble() * 0.04, Mth.cos(angle) * 0.04)
                    .spawn(level, px, py, pz);
        }

        if (gameTime % 2L == 0L) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float dist = minOrbit + 0.25f + random.nextFloat() * 0.45f;
            WorldParticleBuilder.create(LodestoneParticleTypes.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.10f, 0.34f, 0.0f)
                            .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                    .setColorData(ColorParticleData.create(1.0f, 1.0f, 0.95f, 1.0f, 0.86f, 0.35f).build())
                    .setSpinData(SpinParticleData.create(0.30f).randomSpinOffset(random).build())
                    .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                    .setLifetime(12)
                    .enableNoClip()
                    .setMotion(0.0, 0.03, 0.0)
                    .spawn(level,
                            player.getX() + Mth.cos(angle) * dist,
                            player.getY() + 0.3 + random.nextDouble() * player.getBbHeight(),
                            player.getZ() + Mth.sin(angle) * dist);
        }
    }

    /**
     * Despacha efectos puntuales de Lodestone enviados desde el servidor (hechizos, cortes, haces, explosiones).
     */
    public static void handleNetworkVfx(SpawnLodestoneVfxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ClientLevel level = mc.level;
        RandomSource random = level.random;

        if (mc.player.distanceToSqr(p.x(), p.y(), p.z()) > 68.0 * 68.0) {
            return;
        }

        float r = ((p.colorRgb() >> 16) & 0xFF) / 255.0f;
        float g = ((p.colorRgb() >> 8) & 0xFF) / 255.0f;
        float b = (p.colorRgb() & 0xFF) / 255.0f;
        float hotR = Mth.clamp(r * 0.40f + 0.60f, 0f, 1f);
        float hotG = Mth.clamp(g * 0.40f + 0.60f, 0f, 1f);
        float hotB = Mth.clamp(b * 0.40f + 0.60f, 0f, 1f);
        float scale = Math.max(0.25f, p.scale());
        int count = Math.max(4, Math.min(80, p.count()));

        switch (p.effectType()) {
            case SpawnLodestoneVfxPayload.TYPE_RING_BURST -> {
                double speed = 0.14 * Math.min(2.5, scale * 0.45);
                for (int i = 0; i < count; i++) {
                    float angle = (Mth.TWO_PI * i) / count;
                    WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.20f * scale, 0.45f * scale, 0.0f)
                                    .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.25f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(18)
                            .enableNoClip()
                            .setFriction(0.92f)
                            .setMotion(Mth.cos(angle) * speed, 0.03 + random.nextDouble() * 0.04, Mth.sin(angle) * speed)
                            .spawn(level, p.x(), p.y(), p.z());

                    if (i % 2 == 0) {
                        WorldParticleBuilder.create(LodestoneParticleTypes.SPARK_PARTICLE)
                                .setScaleData(GenericParticleData.create(0.22f, 0.0f).build())
                                .setTransparencyData(GenericParticleData.create(0.9f, 0.0f).build())
                                .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                                .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                                .setLifetime(14)
                                .enableNoClip()
                                .setMotion(Mth.cos(angle) * speed * 1.35, 0.08 + random.nextDouble() * 0.08, Mth.sin(angle) * speed * 1.35)
                                .spawn(level, p.x(), p.y(), p.z());
                    }
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_SLASH_ARC -> {
                Vec3 dir = new Vec3(p.dx(), p.dy(), p.dz());
                if (dir.lengthSqr() < 1.0E-5) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                Vec3 right = dir.cross(new Vec3(0, 1, 0));
                if (right.lengthSqr() < 1.0E-5) right = new Vec3(1, 0, 0);
                right = right.normalize();
                Vec3 up = right.cross(dir).normalize();

                for (int i = 0; i < count; i++) {
                    float t = (count > 1) ? ((float) i / (count - 1)) - 0.5f : 0.0f;
                    float arcAngle = t * 1.85f;
                    Vec3 radial = dir.scale(Mth.cos(arcAngle) * scale * 0.9)
                            .add(right.scale(Mth.sin(arcAngle) * scale * 1.15))
                            .add(up.scale(t * scale * 0.25));
                    Vec3 vel = radial.normalize().scale(0.08);
                    WorldParticleBuilder.create(LodestoneParticleTypes.SPARK_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.26f, 0.42f, 0.0f)
                                    .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.35f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(12 + random.nextInt(5))
                            .enableNoClip()
                            .setMotion(vel.x, vel.y, vel.z)
                            .spawn(level, p.x() + radial.x, p.y() + radial.y, p.z() + radial.z);
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_BEAM_TRAIL -> {
                Vec3 start = new Vec3(p.x(), p.y(), p.z());
                Vec3 end = new Vec3(p.dx(), p.dy(), p.dz());
                for (int i = 0; i <= count; i++) {
                    double frac = (double) i / count;
                    double px = Mth.lerp(frac, start.x, end.x) + (random.nextDouble() - 0.5) * 0.25 * scale;
                    double py = Mth.lerp(frac, start.y, end.y) + (random.nextDouble() - 0.5) * 0.25 * scale;
                    double pz = Mth.lerp(frac, start.z, end.z) + (random.nextDouble() - 0.5) * 0.25 * scale;

                    var type = (i % 3 == 0) ? LodestoneParticleTypes.STAR_PARTICLE : LodestoneParticleTypes.WISP_PARTICLE;
                    WorldParticleBuilder.create(type)
                            .setScaleData(GenericParticleData.create(0.25f * scale, 0.45f * scale, 0.0f).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.25f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(14 + random.nextInt(6))
                            .enableNoClip()
                            .setMotion((random.nextDouble() - 0.5) * 0.03, 0.015, (random.nextDouble() - 0.5) * 0.03)
                            .spawn(level, px, py, pz);
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_VORTEX_SWIRL -> {
                for (int i = 0; i < count; i++) {
                    float angle = random.nextFloat() * Mth.TWO_PI;
                    double dist = scale * (0.4 + random.nextDouble() * 0.7);
                    double px = p.x() + Mth.cos(angle) * dist;
                    double pz = p.z() + Mth.sin(angle) * dist;
                    double py = p.y() + random.nextDouble() * Math.max(0.8, scale * 0.6);

                    double vx = (-Mth.sin(angle) * 0.08) - (Mth.cos(angle) * 0.03);
                    double vz = (Mth.cos(angle) * 0.08) - (Mth.sin(angle) * 0.03);

                    var type = (i % 2 == 0) ? LodestoneParticleTypes.WISP_PARTICLE : LodestoneParticleTypes.SPARKLE_PARTICLE;
                    WorldParticleBuilder.create(type)
                            .setScaleData(GenericParticleData.create(0.16f, 0.36f, 0.0f).build())
                            .setTransparencyData(GenericParticleData.create(0.0f, 0.85f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.3f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(16 + random.nextInt(8))
                            .enableNoClip()
                            .setMotion(vx, 0.05 + random.nextDouble() * 0.06, vz)
                            .spawn(level, px, py, pz);
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_EXPLOSION_BLAST -> {
                double ringSpeed = 0.22 + (scale * 0.055);
                for (int i = 0; i < count; i++) {
                    float angle = (Mth.TWO_PI * i) / count;
                    WorldParticleBuilder.create(LodestoneParticleTypes.WISP_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.45f, 0.85f + scale * 0.08f, 0.0f)
                                    .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.98f, 0.0f).setEasing(Easing.QUAD_OUT).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.3f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(24)
                            .enableNoClip()
                            .setFriction(0.91f)
                            .setMotion(Mth.cos(angle) * ringSpeed, 0.05 + random.nextDouble() * 0.08, Mth.sin(angle) * ringSpeed)
                            .spawn(level, p.x(), p.y() + 0.15, p.z());

                    float pitch = (random.nextFloat() - 0.3f) * Mth.PI;
                    double burstSpeed = 0.18 + random.nextDouble() * (0.14 + scale * 0.04);
                    WorldParticleBuilder.create(LodestoneParticleTypes.STAR_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.28f, 0.55f, 0.0f).build())
                            .setTransparencyData(GenericParticleData.create(1.0f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.45f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(20 + random.nextInt(8))
                            .enableNoClip()
                            .setFriction(0.93f)
                            .setMotion(
                                    Mth.cos(angle) * Mth.cos(pitch) * burstSpeed,
                                    Math.abs(Mth.sin(pitch)) * burstSpeed + 0.06,
                                    Mth.sin(angle) * Mth.cos(pitch) * burstSpeed)
                            .spawn(level, p.x(), p.y() + 0.35, p.z());
                }

                double distSqr = mc.player.distanceToSqr(p.x(), p.y(), p.z());
                if (distSqr <= 42.0 * 42.0) {
                    float shake = Mth.clamp(0.25f + scale * 0.05f, 0.25f, 0.70f);
                    ScreenshakeHandler.addScreenshake(builder -> builder
                            .setDuration(18)
                            .setStrength(shake, 0.0f)
                            .setEasing(Easing.EXPO_OUT)
                            .placedAt(new Vec3(p.x(), p.y(), p.z()), 42.0f));
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_PILLAR_SURGE -> {
                for (int i = 0; i < count; i++) {
                    float angle = random.nextFloat() * Mth.TWO_PI;
                    double rad = scale * (0.25 + random.nextDouble() * 0.55);
                    WorldParticleBuilder.create(i % 2 == 0 ? LodestoneParticleTypes.WISP_PARTICLE : LodestoneParticleTypes.STAR_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.20f, 0.44f, 0.0f).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).build())
                            .setColorData(ColorParticleData.create(hotR, hotG, hotB, r, g, b).build())
                            .setSpinData(SpinParticleData.create(0.3f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(18 + random.nextInt(8))
                            .enableNoClip()
                            .setMotion(Mth.cos(angle) * 0.02, 0.16 + random.nextDouble() * 0.14, Mth.sin(angle) * 0.02)
                            .spawn(level, p.x() + Mth.cos(angle) * rad, p.y() + random.nextDouble() * 1.4, p.z() + Mth.sin(angle) * rad);
                }
            }
            case SpawnLodestoneVfxPayload.TYPE_PHOENIX_RESURRECTION -> {
                for (int i = 0; i < count; i++) {
                    float angle = (Mth.TWO_PI * i) / count;
                    double wingSpread = 0.25 + (i % 6) * 0.42 * (scale * 0.5);
                    double vx = Mth.cos(angle) * (0.14 + random.nextDouble() * 0.16);
                    double vz = Mth.sin(angle) * (0.14 + random.nextDouble() * 0.16);
                    double vy = 0.14 + Math.abs(Mth.sin(angle * 2.0F)) * 0.18 + random.nextDouble() * 0.08;

                    var pType = (i % 3 == 0) ? LodestoneParticleTypes.STAR_PARTICLE
                            : ((i % 2 == 0) ? LodestoneParticleTypes.WISP_PARTICLE : LodestoneParticleTypes.SPARK_PARTICLE);
                    WorldParticleBuilder.create(pType)
                            .setScaleData(GenericParticleData.create(0.32f, 0.72f + scale * 0.08f, 0.0f)
                                    .setEasing(Easing.EXPO_OUT, Easing.QUAD_IN).build())
                            .setTransparencyData(GenericParticleData.create(1.0f, 0.0f).build())
                            .setColorData(ColorParticleData.create(1.0f, 0.94f, 0.48f, 0.95f, 0.24f, 0.03f)
                                    .setEasing(Easing.SINE_OUT).build())
                            .setSpinData(SpinParticleData.create(0.45f).randomSpinOffset(random).build())
                            .setRenderType(LodestoneWorldParticleRenderType.ADDITIVE)
                            .setLifetime(24 + random.nextInt(10))
                            .enableNoClip()
                            .setFriction(0.93f)
                            .setMotion(vx, vy, vz)
                            .spawn(level, p.x() + Mth.cos(angle) * Math.min(1.5, wingSpread * 0.3), p.y() + 0.35, p.z() + Mth.sin(angle) * Math.min(1.5, wingSpread * 0.3));
                }

                double distSqr = mc.player.distanceToSqr(p.x(), p.y(), p.z());
                if (distSqr <= 48.0 * 48.0) {
                    float shake = Mth.clamp(0.40f + scale * 0.08f, 0.40f, 0.85f);
                    ScreenshakeHandler.addScreenshake(builder -> builder
                            .setDuration(24)
                            .setStrength(shake, 0.0f)
                            .setEasing(Easing.EXPO_OUT)
                            .placedAt(new Vec3(p.x(), p.y(), p.z()), 48.0f));
                }
            }
        }
    }
}
