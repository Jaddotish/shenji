package shenji.realms.worldgen.terrain;

@FunctionalInterface
public interface TerrainDensitySampler {
    double sampleDensity(double x, double y, double z);
}
