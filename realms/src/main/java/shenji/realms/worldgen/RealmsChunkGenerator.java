package shenji.realms.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;
import shenji.realms.worldgen.benchmark.TerrainBenchmark;
import shenji.realms.worldgen.debug.LuranDistributionVisualizer;
import shenji.realms.worldgen.debug.MassifTestTerrainProfile;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.SeedContext;
import shenji.realms.worldgen.terrain.*;
import shenji.realms.worldgen.terrain.luran.LuranParameters;
import shenji.realms.worldgen.terrain.luran.LuranTerrainProfile;
import shenji.realms.worldgen.terrain.sampling.ChunkDensityCache;
import shenji.realms.worldgen.terrain.sampling.ChunkDensityGrid;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class RealmsChunkGenerator extends ChunkGenerator {

    private static final int MIN_Y = -512;
    private static final int MAX_Y = 512;
    private static final int GEN_DEPTH = MAX_Y - MIN_Y;
    private static final int SEA_LEVEL = 0;

    public static final MapCodec<RealmsChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(
            i -> i.group(BiomeSource.CODEC
                    .fieldOf("biome_source")
                    .forGetter(RealmsChunkGenerator::getBiomeSource))
            .apply(i, i.stable(RealmsChunkGenerator::new))
    );

    private final ConcurrentHashMap<RandomState, TerrainProfile> terrainProfiles = new ConcurrentHashMap<>();
    private final ChunkDensityCache densityCache = new ChunkDensityCache();

    public RealmsChunkGenerator(final BiomeSource biomesource) {
        super(biomesource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion worldGenRegion) {}

    @Override
    public int getGenDepth() {
        return GEN_DEPTH;
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState randomState, StructureManager structureManager, BiomeManager biomeManager, @Nullable WorldGenRegion carverBiomeRegion, Set<Holder<Biome>> possibleBiomes) {
        TerrainProfile terrainProfile = getTerrainProfile(randomState);

        ChunkPos pos = chunk.getPos();
        int worldX = pos.getMinBlockX();
        int worldZ = pos.getMinBlockZ();

        int minY = chunk.getMinY();
        int maxY = minY + chunk.getHeight();

        ChunkDensityGrid densityGrid = densityCache.getDensityGrid(terrainProfile, randomState, pos.x(), pos.z(), minY, chunk.getHeight());

        for (int sectionMinY = minY; sectionMinY < maxY; sectionMinY += 16) {
            int sectionMaxY = sectionMinY + 16;
            VolumeClassification classification = densityGrid.getSectionClassification(sectionMinY);

            // classify
            if (classification == VolumeClassification.EMPTY) {
                continue;
            }

            for (int x = worldX; x < worldX + 16; x++) {
                for (int z = worldZ; z < worldZ + 16; z++) {
                    for (int y = sectionMinY; y < sectionMaxY; y++) {

                        if (classification == VolumeClassification.SOLID) {
                            chunk.setBlockState(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                        }

                        else {
                            double density = densityGrid.sampleDensity(x, y, z);
                            if (density > 0) {
                                chunk.setBlockState(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                            }
                        }

                    }
                }
            }
        }

        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return SEA_LEVEL;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor, RandomState randomState) {
        TerrainProfile terrainProfile = getTerrainProfile(randomState);

        int minY = heightAccessor.getMinY();
        int maxY = minY + heightAccessor.getHeight();

        int chunkX = Math.floorDiv(x, 16);
        int chunkZ = Math.floorDiv(z, 16);

        ChunkDensityGrid densityGrid = densityCache.getDensityGrid(terrainProfile, randomState, chunkX, chunkZ, minY, heightAccessor.getHeight());

        for (int sectionMaxY = maxY; sectionMaxY > minY; sectionMaxY -= 16) {
            int sectionMinY = sectionMaxY - 16;

            VolumeClassification classification = densityGrid.getSectionClassification(sectionMinY);

            if (classification == VolumeClassification.EMPTY) {
                continue;
            }

            else if (classification == VolumeClassification.SOLID) {
                return sectionMaxY;
            }

            else {
                for (int y = sectionMaxY - 1; y >= sectionMinY; y--) {
                    double density = densityGrid.sampleDensity(x, y, z);
                    if (density > 0) {
                        return y + 1;
                    }
                }
            }
        }

        return minY;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
        TerrainProfile terrainProfile = getTerrainProfile(randomState);

        int height = heightAccessor.getHeight();
        int minY = heightAccessor.getMinY();
        BlockState[] column = new BlockState[height];

        int chunkX = Math.floorDiv(x, 16);
        int chunkZ = Math.floorDiv(z, 16);

        ChunkDensityGrid densityGrid = densityCache.getDensityGrid(terrainProfile, randomState, chunkX, chunkZ, minY, heightAccessor.getHeight());

        for (int i = 0; i < height; i++) {
            VolumeClassification classification = densityGrid.getSectionClassification(minY + i);
            if (classification == VolumeClassification.EMPTY) {
                column[i] = Blocks.AIR.defaultBlockState();
            }

            else if (classification == VolumeClassification.SOLID) {
                column[i] = Blocks.STONE.defaultBlockState();
            }

            else {
                double density = densityGrid.sampleDensity(x, minY + i, z);

                if (density > 0) {
                    column[i] = Blocks.STONE.defaultBlockState();
                } else {
                    column[i] = Blocks.AIR.defaultBlockState();
                }
            }
        }

        return new NoiseColumn(minY, column);
    }

    @Override
    public void addDebugScreenInfo(List<String> result, RandomState randomState, BlockPos feetPos, SamplerContext samplerContext) {}

    @Override
    public void applyBiomeDecoration(final WorldGenLevel level, final ChunkAccess chunk, final StructureManager structureManager) {}

    @Override
    public void createStructures(
            final RegistryAccess registryAccess,
            final ChunkGeneratorStructureState state,
            final StructureManager structureManager,
            final ChunkAccess centerChunk,
            final StructureTemplateManager structureTemplateManager,
            final ResourceKey<Level> level
    ) {}


//==== non visualizer luran profile ====//
//    private TerrainProfile getTerrainProfile(RandomState randomState) {
//        return terrainProfiles.computeIfAbsent(
//                randomState,
//                key -> {
//                    SeedContext seedContext = new SeedContext(key);
//                    NoiseFactory noiseFactory = new NoiseFactory(seedContext);
//                    TerrainProfile profile = new LuranTerrainProfile(noiseFactory, LuranParameters.defaults());
//                    //TerrainBenchmark.run(profile, MIN_Y, GEN_DEPTH, 2, 20, 30);
//                    return profile;
//                }
//            );
//    }

//==== visualizer luran profile ====//
//    private TerrainProfile getTerrainProfile(RandomState randomState) {
//        return terrainProfiles.computeIfAbsent(
//                randomState,
//                key -> {
//                    SeedContext seedContext = new SeedContext(key);
//                    NoiseFactory noiseFactory = new NoiseFactory(seedContext);
//                    LuranTerrainProfile profile = new LuranTerrainProfile(noiseFactory, LuranParameters.defaults());
//
//                    try {
//                        LuranDistributionVisualizer.renderFootprints(
//                                profile,
//                                -4096, 4096,
//                                -4096, 4096,
//                                4.0,
//                                Path.of("luran-footprints.png")
//                        );
//                    } catch (IOException e) {
//                        e.printStackTrace();
//                    }
//
//                    return profile;
//                }
//        );
//    }

//==== massif test profile ====//
    private TerrainProfile getTerrainProfile(RandomState randomState) {
        return terrainProfiles.computeIfAbsent(
                randomState,
                key -> {
                    SeedContext seedContext = new SeedContext(key);
                    NoiseFactory noiseFactory = new NoiseFactory(seedContext);
                    MassifTestTerrainProfile profile = new MassifTestTerrainProfile(noiseFactory);
                    return profile;
                }
        );
    }
}
