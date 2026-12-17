package com.pablo.tenseicraft.world.shrine;

import com.pablo.tenseicraft.blocks.DivineAltarBlock;
import com.pablo.tenseicraft.data.GreekGod;
import com.pablo.tenseicraft.divine.DivinePantheon;
import com.pablo.tenseicraft.init.ModBlocks;
import com.pablo.tenseicraft.world.city.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Pieza única del Santuario: plataforma circular (radio 7), anillo de borde, cuatro columnas con luces,
 * decoración propia del dios en el suelo y el Altar Divino en el centro sobre un estrado.
 */
public class DivineShrinePiece extends StructurePiece {

    public static final int RADIUS = 7;

    private final int centerX;
    private final int baseY;
    private final int centerZ;
    private final int godIdx;

    public DivineShrinePiece(BoundingBox box, int centerX, int baseY, int centerZ, int godIdx) {
        super(ModStructures.DIVINE_SHRINE_PIECE.get(), 0, box);
        this.centerX = centerX;
        this.baseY = baseY;
        this.centerZ = centerZ;
        this.godIdx = godIdx;
    }

    public DivineShrinePiece(CompoundTag tag) {
        super(ModStructures.DIVINE_SHRINE_PIECE.get(), tag);
        this.centerX = tag.getInt("CX");
        this.baseY = tag.getInt("BY");
        this.centerZ = tag.getInt("CZ");
        this.godIdx = tag.getInt("God");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("CX", centerX);
        tag.putInt("BY", baseY);
        tag.putInt("CZ", centerZ);
        tag.putInt("God", godIdx);
    }

    private static void put(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (chunkBox.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        GreekGod[] gods = GreekGod.values();
        GreekGod god = gods[Math.max(0, Math.min(gods.length - 1, godIdx))];
        DivinePantheon.Palette pal = DivinePantheon.palette(god);
        int y0 = baseY;
        BlockState air = Blocks.AIR.defaultBlockState();

        for (int dx = -RADIUS - 1; dx <= RADIUS + 1; dx++) {
            for (int dz = -RADIUS - 1; dz <= RADIUS + 1; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r > RADIUS + 0.5) continue;
                int x = centerX + dx;
                int z = centerZ + dz;
                if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) continue;

                // Cimientos hasta el suelo (máx. 7 bloques)
                for (int y = y0 - 1; y >= y0 - 7; y--) {
                    BlockState cur = level.getBlockState(new BlockPos(x, y, z));
                    if (!cur.isAir() && cur.getFluidState().isEmpty() && !cur.canBeReplaced()) break;
                    put(level, chunkBox, x, y, z, pal.foundation());
                }

                BlockState floor;
                if (r <= 1.5) {
                    floor = pal.rim();
                } else if (r > RADIUS - 0.5) {
                    floor = pal.rim();
                } else {
                    floor = ((int) Math.floor(r) % 2 == 0) ? pal.floor() : pal.floorAlt();
                }
                put(level, chunkBox, x, y0, z, floor);
                for (int y = y0 + 1; y <= y0 + 10; y++) {
                    put(level, chunkBox, x, y, z, air);
                }
            }
        }

        // Columnas diagonales con remate y luz
        int[][] pillars = {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}};
        for (int[] p : pillars) {
            int x = centerX + p[0];
            int z = centerZ + p[1];
            for (int y = y0 + 1; y <= y0 + 4; y++) {
                put(level, chunkBox, x, y, z, pal.pillar());
            }
            put(level, chunkBox, x, y0 + 5, z, pal.cap());
            put(level, chunkBox, x, y0 + 6, z, pal.light());
        }

        // Decoración propia del dios
        int[][] deco = {{2, -4}, {-2, -4}, {2, 4}, {-2, 4}};
        for (int[] d : deco) {
            put(level, chunkBox, centerX + d[0], y0 + 1, centerZ + d[1], pal.deco());
        }

        // Estrado y altar
        put(level, chunkBox, centerX, y0 + 1, centerZ, DivineAltarBlock.forGod(ModBlocks.DIVINE_ALTAR.get(), god));
        put(level, chunkBox, centerX + 1, y0 + 1, centerZ, pal.cap());
        put(level, chunkBox, centerX - 1, y0 + 1, centerZ, pal.cap());
        put(level, chunkBox, centerX + 1, y0 + 2, centerZ, pal.light());
        put(level, chunkBox, centerX - 1, y0 + 2, centerZ, pal.light());
    }
}
