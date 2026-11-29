package com.gugucraft.guguaddons.dungeon.gen;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.gugucraft.guguaddons.dungeon.DungeonDimension;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Generator of the expedition dimension: void, except where a run's layout is. Each chunk stamps the parts of the
 * room and tunnel templates that overlap it (clipped to the chunk), with the theme palette applied, fills their
 * decor slots, and seals unused doorways, so maps appear as chunks generate instead of all at once.
 */
public class ExpeditionChunkGenerator extends ChunkGenerator {
    public static final MapCodec<ExpeditionChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.biomeSource))
            .apply(instance, ExpeditionChunkGenerator::new));

    public ExpeditionChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        ChunkPos chunkPos = chunk.getPos();
        int slot = DungeonDimension.slotAt(chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ());
        RunLayout layout = ActiveLayouts.get(slot);
        if (layout == null) {
            // e.g. a player logging in where their run used to be: this chunk stays empty, keep runs out of the slot
            ActiveLayouts.markGeneratedWithoutLayout(slot);
            return;
        }
        BoundingBox chunkBox = new BoundingBox(chunkPos.getMinBlockX(), level.getMinBuildHeight(),
                chunkPos.getMinBlockZ(), chunkPos.getMaxBlockX(), level.getMaxBuildHeight() - 1,
                chunkPos.getMaxBlockZ());
        for (RunLayout.Piece piece : layout.pieces()) {
            if (!piece.box().intersects(chunkBox)) {
                continue;
            }
            StructureTemplate template = layout.templates().get(piece.template());
            if (template == null) {
                continue;
            }
            RandomSource random = RandomSource.create(layout.seed() ^ piece.zero().asLong());
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setRotation(piece.rotation())
                    .setMirror(Mirror.NONE)
                    .setBoundingBox(chunkBox)
                    .setRandom(random)
                    .setKnownShape(true)
                    .setFinalizeEntities(true)
                    .addProcessor(new PaletteProcessor(layout, piece.ring()))
                    .addProcessor(new MarkerProcessor(layout, piece, piece.rotation()))
                    .addProcessor(RotationFixProcessor.INSTANCE);
            template.placeInWorld(level, piece.zero(), piece.zero(), settings, random, Block.UPDATE_CLIENTS);
            DecorPlacement.place(level, layout, piece, template, chunkBox);
        }
        BlockState seal = layout.theme().seal();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BoundingBox box : layout.seals()) {
            if (!box.intersects(chunkBox)) {
                continue;
            }
            int minX = Math.max(box.minX(), chunkBox.minX());
            int maxX = Math.min(box.maxX(), chunkBox.maxX());
            int minZ = Math.max(box.minZ(), chunkBox.minZ());
            int maxZ = Math.min(box.maxZ(), chunkBox.maxZ());
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = box.minY(); y <= box.maxY(); y++) {
                        level.setBlock(pos.set(x, y, z), seal, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager,
            StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random,
            ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return 256;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
            StructureManager structureManager, ChunkAccess chunk) {
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return 0;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] column = new BlockState[level.getHeight()];
        Arrays.fill(column, Blocks.AIR.defaultBlockState());
        return new NoiseColumn(level.getMinBuildHeight(), column);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(pos));
        info.add("Expedition slot: " + DungeonDimension.slotAt(pos) + (layout != null ? " run " + layout.runId() : ""));
    }
}
