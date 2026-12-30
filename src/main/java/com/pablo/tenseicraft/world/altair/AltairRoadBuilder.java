package com.pablo.tenseicraft.world.altair;

import com.pablo.tenseicraft.world.island.VegaIsland;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Senderos entre Vega y sus ciudades (Puente Sur de Vega -> Altair, Puente Este de Vega -> Polaris), chunk a chunk
 * durante {@code raw_generation}.
 * <p>
 * No construye nada: solo convierte en camino de tierra, de forma salteada, el pasto que ya hay en la superficie
 * real. Así el sendero sube y baja con las montañas y nunca queda flotando. Sobre el agua o la roca no hay sendero.
 * Cada {@value #SIGN_SPACING} bloques, un cartel de madera indica hacia dónde queda cada ciudad.
 */
public final class AltairRoadBuilder {

    private static final int SIGN_SPACING = 240;
    /** Distancia lateral del cartel al centro del sendero. */
    private static final int SIGN_SIDE = 3;

    private AltairRoadBuilder() {}

    public static boolean buildChunkRoad(
            WorldGenLevel level,
            ServerLevel server,
            BlockPos.MutableBlockPos m,
            int minX,
            int minZ
    ) {
        int[] vega = VegaIsland.center(server);
        boolean placed = false;
        // Tramo sur: Puente Sur de Vega -> Puerta Norte de Altair (eje Z)
        CityZones.CityZone altair = CityZones.getZone(server.getSeed(), AltairCity.ZONE_ID);
        if (altair != null) {
            placed |= buildTrail(level, m, minX, minZ, false, altair.centerX(),
                    vega[1] + VegaIsland.BRIDGE_MAX - 8, altair.centerZ() - altair.wallRadius(),
                    "tenseicraft.city.altair_name");
        }
        // Tramo este: Puente Este de Vega -> Puerta Oeste de Polaris, la capital (eje X)
        CityZones.CityZone polaris = CityZones.getZone(server.getSeed(), PolarisCity.ZONE_ID);
        if (polaris != null) {
            placed |= buildTrail(level, m, minX, minZ, true, polaris.centerZ(),
                    vega[0] + VegaIsland.BRIDGE_MAX - 8, polaris.centerX() - polaris.wallRadius(),
                    "tenseicraft.city.polaris_name");
        }
        return placed;
    }

    /** Desvío lateral suave del sendero (determinista: continúa igual entre chunks). */
    private static int wobble(int along, int line) {
        double p = (line & 0xFF) / 40.0D;
        return (int) Math.round(3.0D * Math.sin(along / 41.0D + p) + 1.5D * Math.sin(along / 13.0D + p * 2.3D));
    }

    /**
     * Un tramo. {@code alongX}: el sendero corre en X (fijo en Z = {@code line}); si no, corre en Z (fijo en X).
     */
    private static boolean buildTrail(
            WorldGenLevel level,
            BlockPos.MutableBlockPos m,
            int minX,
            int minZ,
            boolean alongX,
            int line,
            int start,
            int end,
            String destKey
    ) {
        if (end <= start) return false;
        int lineMin = alongX ? minZ : minX;
        int alongMin = alongX ? minX : minZ;
        // Salida rápida si el chunk no toca la franja del sendero (desvío máx. ±5, cartel a +3)
        if (lineMin + 15 < line - 8 || lineMin > line + 10) return false;
        if (alongMin + 15 < start || alongMin > end) return false;

        boolean placed = false;
        for (int x = minX; x <= minX + 15; x++) {
            for (int z = minZ; z <= minZ + 15; z++) {
                int along = alongX ? x : z;
                if (along < start || along > end) continue;
                int across = (alongX ? z : x) - line - wobble(along, line);
                if (Math.abs(across) > 1) continue;

                // Salteado: más denso en el centro, ralo en los bordes
                long h = (x * 73428767L) ^ (z * 912931L) ^ 0x51DEL;
                int roll = (int) Math.floorMod(h, 100);
                if (roll >= (across == 0 ? 72 : 28)) continue;
                if (wearSurface(level, m, x, z)) placed = true;
            }
        }

        // Carteles: al salir de Vega, cada SIGN_SPACING bloques y antes de la puerta de la ciudad
        for (int along = start + 28; along <= end - 60; along += SIGN_SPACING) {
            placed |= trySign(level, m, minX, minZ, alongX, line, along, start, end, destKey);
        }
        placed |= trySign(level, m, minX, minZ, alongX, line, end - 12, start, end, destKey);
        return placed;
    }

    /** Pisa la superficie real: pasto/tierra -> camino; arena -> tierra gruesa. Nunca coloca bloques en el aire. */
    private static boolean wearSurface(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z) {
        int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        m.set(x, topY, z);
        BlockState top = level.getBlockState(m);
        // Nieve o plantas encima: se mira el bloque de abajo
        if (top.is(Blocks.SNOW) || (top.canBeReplaced() && top.getFluidState().isEmpty() && !top.isAir())) {
            topY--;
            m.set(x, topY, z);
            top = level.getBlockState(m);
        }
        if (!top.getFluidState().isEmpty()) return false;

        BlockState worn;
        if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.DIRT) || top.is(Blocks.PODZOL)
                || top.is(Blocks.MYCELIUM) || top.is(Blocks.COARSE_DIRT) || top.is(Blocks.ROOTED_DIRT)) {
            worn = Blocks.DIRT_PATH.defaultBlockState();
        } else if (top.is(Blocks.SAND) || top.is(Blocks.RED_SAND)) {
            worn = Blocks.COARSE_DIRT.defaultBlockState();
        } else {
            return false; // roca, hielo, etc.: el sendero se pierde y reaparece más adelante
        }

        // Lo que haya encima (nieve, pasto alto) se quita para que el camino no se vuelva tierra
        m.set(x, topY + 1, z);
        BlockState above = level.getBlockState(m);
        if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) {
            level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            m.set(x, topY + 2, z);
            if (level.getBlockState(m).canBeReplaced() && !level.getBlockState(m).isAir()
                    && level.getBlockState(m).getFluidState().isEmpty()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
        } else if (!above.isAir()) {
            return false;
        }
        m.set(x, topY, z);
        level.setBlock(m, worn, 2);
        return true;
    }

    /** Cartel de madera sobre un poste al costado del sendero, con la ciudad de destino y Vega por detrás. */
    private static boolean trySign(WorldGenLevel level, BlockPos.MutableBlockPos m, int minX, int minZ, boolean alongX,
                                   int line, int along, int start, int end, String destKey) {
        if (along < start || along > end) return false;
        int side = line + wobble(along, line) + SIGN_SIDE;
        int x = alongX ? along : side;
        int z = alongX ? side : along;
        if (x < minX || x > minX + 15 || z < minZ || z > minZ + 15) return false;

        int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        m.set(x, topY, z);
        BlockState top = level.getBlockState(m);
        if (top.canBeReplaced() && top.getFluidState().isEmpty()) {
            topY--;
            m.set(x, topY, z);
            top = level.getBlockState(m);
        }
        if (top.isAir() || !top.getFluidState().isEmpty() || top.is(BlockTags.LEAVES) || top.is(BlockTags.LOGS)) return false;

        BlockPos post = new BlockPos(x, topY + 1, z);
        BlockPos signPos = post.above();
        level.setBlock(post, Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
        // Frente mirando a quien viene desde Vega: hacia el norte (tramo en Z) o hacia el oeste (tramo en X)
        int rotation = alongX ? 4 : 8;
        level.setBlock(signPos, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation), 2);

        if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign) {
            int toDest = Math.max(0, end - along);
            int toVega = Math.max(0, along - start) + VegaIsland.BRIDGE_MAX;
            // Durante la generación el cartel aún no tiene mundo: setText() fallaría al avisar del cambio,
            // así que el texto se carga como datos guardados
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            CompoundTag tag = new CompoundTag();
            SignText.DIRECT_CODEC.encodeStart(ops, signText(destKey, toDest)).result()
                    .ifPresent(t -> tag.put("front_text", t));
            SignText.DIRECT_CODEC.encodeStart(ops, signText("tenseicraft.city.vega_name", toVega)).result()
                    .ifPresent(t -> tag.put("back_text", t));
            tag.putBoolean("is_waxed", true);
            sign.loadWithComponents(tag, level.registryAccess());
        }
        return true;
    }

    private static SignText signText(String placeKey, int distance) {
        int rounded = Math.max(50, Math.round(distance / 50.0F) * 50);
        return new SignText()
                .setMessage(0, Component.literal("-------"))
                .setMessage(1, Component.translatable(placeKey))
                .setMessage(2, Component.translatable("tenseicraft.sign.distance", rounded))
                .setMessage(3, Component.literal("-------"))
                .setColor(DyeColor.BLACK);
    }
}
