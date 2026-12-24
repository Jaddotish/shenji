package shenji.realms.worldgen.benchmark;

import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.sampling.ChunkDensityGrid;

public class TerrainBenchmark {

    public static void run(TerrainProfile profile, int minY, int height, int radius, int warmupRounds, int measuredRounds) {
        double warmupChecksum = 0.0;
        for (int i = 0; i < warmupRounds; i++) {
            warmupChecksum += runRound(profile, minY, height, radius);
        }

        double checksum = 0.0;
        long start = System.nanoTime();
        for (int i = 0; i < measuredRounds; i++) {
            checksum += runRound(profile, minY, height, radius);
        }
        long end = System.nanoTime();

        int chunksPerRound = (2 * radius + 1) * (2 * radius + 1);
        int totalChunks = chunksPerRound * measuredRounds;
        double elapsedMs = (end - start) / 1_000_000.0;
        double msPerChunk = elapsedMs / totalChunks;
        double chunksPerSecond = 1000.0 / msPerChunk;

        System.out.printf("""
                ===== TERRAIN BENCHMARK AHHHHHHHHH =====
                Profile:               %s
                Warmup rounds:         %d
                Measured rounds:       %d
                Chunks processed:      %d
                Elapsed time:          %.2f ms
                Average ms/chunk:      %.4f
                Chunks/sec:            %.2f
                Warmup checksum:       %.10f
                Measured checksum:     %.10f
                ========================================
                """,
                profile.getClass().getSimpleName(),
                warmupRounds,
                measuredRounds,
                totalChunks,
                elapsedMs,
                msPerChunk,
                chunksPerSecond,
                warmupChecksum,
                checksum
        );
    }

    private static double runRound(TerrainProfile profile, int minY, int height, int radius) {
        double checksum = 0.0;

        for (int i = -radius; i <= radius; i++) {
            for (int j = -radius; j <= radius; j++) {
                ChunkDensityGrid grid = new ChunkDensityGrid(profile, i * 16, j * 16, minY, height);
                checksum += grid.checksum();
            }
        }

        return checksum;
    }
}
