package shenji.realms.worldgen.terrain;

public interface TerrainProfile {
    default VolumeClassification classifyVolume(TerrainVolume terrainVolume) {
        return VolumeClassification.UNKNOWN;
    }

    double sampleDensity(double x, double y, double z);

    default TerrainDensitySampler prepareSampler(double minX, double maxX, double minZ, double maxZ) {
        return this::sampleDensity;
    }
}