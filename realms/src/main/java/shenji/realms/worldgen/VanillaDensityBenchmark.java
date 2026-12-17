package shenji.realms.worldgen;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

public final class VanillaDensityBenchmark {

    private static final int WARMUP_ROUNDS = 15;
    private static final int MEASUREMENT_ROUNDS = 10;
    private static final int CHUNKS_PER_AXIS = 8;
    private static final int CHUNK_COUNT =
            CHUNKS_PER_AXIS * CHUNKS_PER_AXIS;

    private static volatile double blackhole;

    private VanillaDensityBenchmark() {}

    public static void benchmark(
            RegistryAccess registries,
            long seed
    ) {
        var settings = registries
                .lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(NoiseGeneratorSettings.OVERWORLD)
                .value();

        RandomState randomState = RandomState.create(
                registries.lookupOrThrow(Registries.NOISE),
                seed,
                settings
        );

        DensityFunction density =
                settings.noiseRouter().finalDensity();

        System.out.println("===== VANILLA DENSITY BENCHMARK =====");
        System.out.println("Seed: " + seed);

        runBenchmark(
                "Vanilla 384 (4x8x4)",
                randomState, density,
                -64, 384, 4, 8
        );

        runBenchmark(
                "Vanilla 384 (4x4x4)",
                randomState, density,
                -64, 384, 4, 4
        );

        runBenchmark(
                "Vanilla 1024 (4x4x4)",
                randomState, density,
                -512, 1024, 4, 4
        );

        System.out.println("=====================================");
    }

    private static void runBenchmark(
            String name,
            RandomState randomState,
            DensityFunction density,
            int minY,
            int height,
            int horizontalInterval,
            int verticalInterval
    ) {
        int horizontalSamples = 16 / horizontalInterval + 1;
        int verticalSamples = height / verticalInterval + 1;

        int samplesPerChunk =
                horizontalSamples * horizontalSamples * verticalSamples;

        double checksum = 0.0;

        System.out.println();
        System.out.println("===== " + name + " =====");
        System.out.printf("Samples per chunk: %d%n", samplesPerChunk);
        System.out.println("Warming up JVM...");

        for (int i = 0; i < WARMUP_ROUNDS; i++) {
            long start = System.nanoTime();

            blackhole = sampleChunks(
                    randomState, density,
                    minY, height,
                    horizontalInterval, verticalInterval
            );

            double elapsedMs =
                    (System.nanoTime() - start) / 1_000_000.0;

            System.out.printf(
                    "Warmup %d: %.2f ms (%.2f ms/chunk)%n",
                    i + 1, elapsedMs, elapsedMs / CHUNK_COUNT
            );
        }

        System.out.println("Measuring performance...");

        double totalMs = 0.0;
        double bestMs = Double.POSITIVE_INFINITY;
        double worstMs = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < MEASUREMENT_ROUNDS; i++) {
            long start = System.nanoTime();

            checksum += sampleChunks(
                    randomState, density,
                    minY, height,
                    horizontalInterval, verticalInterval
            );

            double elapsedMs =
                    (System.nanoTime() - start) / 1_000_000.0;

            totalMs += elapsedMs;
            bestMs = Math.min(bestMs, elapsedMs);
            worstMs = Math.max(worstMs, elapsedMs);

            System.out.printf(
                    "Round %d: %.2f ms (%.2f ms/chunk)%n",
                    i + 1, elapsedMs, elapsedMs / CHUNK_COUNT
            );
        }

        double averageMs = totalMs / MEASUREMENT_ROUNDS;

        System.out.println("===== RESULTS =====");
        System.out.printf("Average: %.2f ms%n", averageMs);
        System.out.printf("Best: %.2f ms%n", bestMs);
        System.out.printf("Worst: %.2f ms%n", worstMs);

        System.out.printf(
                "Average per chunk: %.2f ms%n",
                averageMs / CHUNK_COUNT
        );

        System.out.printf(
                "Density samples/sec: %.0f%n",
                CHUNK_COUNT * samplesPerChunk * 1000.0 / averageMs
        );

        System.out.printf("Checksum: %.6f%n", checksum);

        System.out.printf(
                "Checksum per round: %.6f%n",
                checksum / MEASUREMENT_ROUNDS
        );

        System.out.println("===================");
    }

    private static double sampleChunks(
            RandomState randomState,
            DensityFunction density,
            int minY,
            int height,
            int horizontalInterval,
            int verticalInterval
    ) {
        double checksum = 0.0;
        int maxY = minY + height;

        for (int chunkX = 0; chunkX < CHUNKS_PER_AXIS; chunkX++) {
            for (int chunkZ = 0; chunkZ < CHUNKS_PER_AXIS; chunkZ++) {

                int originX = chunkX * 16;
                int originZ = chunkZ * 16;

                for (int x = 0; x <= 16; x += horizontalInterval) {
                    for (int z = 0; z <= 16; z += horizontalInterval) {
                        for (int y = minY; y <= maxY; y += verticalInterval) {

                            checksum += randomState.sampleBlockValueUncached(
                                    density,
                                    originX + x,
                                    y,
                                    originZ + z
                            );
                        }
                    }
                }
            }
        }

        return checksum;
    }
}