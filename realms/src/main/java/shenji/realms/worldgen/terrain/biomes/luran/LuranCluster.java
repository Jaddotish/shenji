package shenji.realms.worldgen.terrain.biomes.luran;

import shenji.realms.worldgen.terrain.util.DensityOperations;

public record LuranCluster (
        double centerX,
        double centerZ,
        double halfLength,
        double halfWidth,
        double orientation,
        double strength,
        double falloffExponent
) {
    public double sampleInfluence(double x, double z) {
        double dx = x - centerX;
        double dz = z - centerZ;

        double u = dx * Math.cos(orientation) + dz * Math.sin(orientation);
        double v = -dx * Math.sin(orientation) + dz * Math.cos(orientation);

        double q = Math.hypot(u / halfLength, v / halfWidth);

        double t = Math.max(0.0, 1.0 - Math.pow(q, falloffExponent));
        return strength * DensityOperations.smoothStep(t);
    }
}
