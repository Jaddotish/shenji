package shenji.realms.worldgen.terrain.sampling;

import shenji.realms.worldgen.terrain.TerrainDensitySampler;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.util.DensityOperations;

public class ChunkDensityGrid {

    private static final int HORIZONTAL_INTERVAL = 4;
    private static final int VERTICAL_INTERVAL = 4; // world height must be divisible by VERTICAL_INTERVAL
    private static final int HORIZONTAL_SAMPLES = 16 / HORIZONTAL_INTERVAL + 1;

    private final double[] samples;
    private final int originX;
    private final int originZ;
    private final int minY;

    private static final int SECTION_HEIGHT = 16; // SECTION_HEIGHT must be divisible by VERTICAL_INTERVAL
    private final VolumeClassification[] sectionClassifications;

    // temp
    private final long preparationTime;
    private final long samplingTime;

    public ChunkDensityGrid(TerrainProfile terrainProfile, int originX, int originZ, int minY, int height) {
        this.originX = originX;
        this.originZ = originZ;
        this.minY = minY;
        this.sectionClassifications = new VolumeClassification[height / SECTION_HEIGHT];

        long preparationStart = System.nanoTime();
        TerrainDensitySampler terrainDensitySampler = terrainProfile.prepareSampler(originX, originX + 16, originZ, originZ + 16);
        this.preparationTime = System.nanoTime() - preparationStart;

        int samplesY = (height / VERTICAL_INTERVAL) + 1;
        samples = new double[HORIZONTAL_SAMPLES * HORIZONTAL_SAMPLES * samplesY];

        for (int i = 0; i < sectionClassifications.length; i++) {
            int sectionMinY = minY + 16 * i;
            int sectionMaxY = sectionMinY + 16;

            TerrainVolume terrainVolume = new TerrainVolume(originX, sectionMinY, originZ, originX + 16, sectionMaxY, originZ + 16);
            sectionClassifications[i] = terrainProfile.classifyVolume(terrainVolume);
        }

        boolean[] requiredLayers = new boolean[samplesY];

        for (int i = 0; i < sectionClassifications.length; i++) {
            if (sectionClassifications[i] == VolumeClassification.UNKNOWN) {
                int firstLayer = i * (SECTION_HEIGHT / VERTICAL_INTERVAL);
                int lastLayer = firstLayer + (SECTION_HEIGHT / VERTICAL_INTERVAL);

                for (int j = firstLayer; j <= lastLayer; j++) {
                    requiredLayers[j] = true;
                }
            }
        }

        long samplingStart = System.nanoTime();
        for (int iy = 0; iy < samplesY; iy++) {
            if (!requiredLayers[iy]) {
                continue;
            }

            for (int iz = 0; iz < HORIZONTAL_SAMPLES; iz++) {
                for (int ix = 0; ix < HORIZONTAL_SAMPLES; ix++) {
                    int worldX = originX + ix * HORIZONTAL_INTERVAL;
                    int worldZ = originZ + iz * HORIZONTAL_INTERVAL;
                    int worldY = minY + iy * VERTICAL_INTERVAL;

                    double density = terrainDensitySampler.sampleDensity(worldX, worldY, worldZ);
                    int idx = index(ix, iy, iz);
                    samples[idx] = density;
                }
            }
        }
        this.samplingTime = System.nanoTime() - samplingStart;
    }

    public double sampleDensity(int worldX, int worldY, int worldZ) {
        int localX = worldX - originX;
        int localZ = worldZ - originZ;
        int localY = worldY - minY;

        int ix = localX / HORIZONTAL_INTERVAL;
        int iz = localZ / HORIZONTAL_INTERVAL;
        int iy = localY / VERTICAL_INTERVAL;

        double tx = (localX % HORIZONTAL_INTERVAL) * 1.0 / HORIZONTAL_INTERVAL;
        double tz = (localZ % HORIZONTAL_INTERVAL) * 1.0 / HORIZONTAL_INTERVAL;
        double ty = (localY % VERTICAL_INTERVAL) * 1.0 / VERTICAL_INTERVAL;

        double v000 = samples[index(ix, iy, iz)];
        double v001 = samples[index(ix, iy, iz + 1)];
        double v010 = samples[index(ix, iy + 1, iz)];
        double v011 = samples[index(ix, iy + 1, iz + 1)];
        double v100 = samples[index(ix + 1, iy, iz)];
        double v101 = samples[index(ix + 1, iy, iz + 1)];
        double v110 = samples[index(ix + 1, iy + 1, iz)];
        double v111 = samples[index(ix + 1, iy + 1, iz + 1)];

        return DensityOperations.trilerp(v000, v001, v100, v101, v010, v011, v110, v111, tx, ty, tz);
    }

    public VolumeClassification getSectionClassification(int worldY) {
        int sectionIndex = (worldY - minY) / SECTION_HEIGHT;
        return sectionClassifications[sectionIndex];
    }

    public double checksum() {
        double result = 0.0;
        for (double sample : samples) {
            result += sample;
        }
        return result;
    }

    private static int index(int ix, int iy, int iz) {
        // flattened array, x: 0-4, z: 0-4, y: 0-256 (inclusive, assuming height 1024)
        return ((ix) + (HORIZONTAL_SAMPLES * iz) + (HORIZONTAL_SAMPLES * HORIZONTAL_SAMPLES * iy));
    }

    // temp
    public long getPreparationTime() {
        return preparationTime;
    }

    public long getSamplingTime() {
        return samplingTime;
    }

}
