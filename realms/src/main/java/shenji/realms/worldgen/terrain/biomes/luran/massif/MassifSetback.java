package shenji.realms.worldgen.terrain.biomes.luran.massif;

import shenji.realms.worldgen.terrain.util.DensityOperations;

public record MassifSetback(
        double centerX,
        double centerZ,
        double radius,
        double elevation,
        double depth,
        double transitionHeight
) {
    public double sampleDensity(double x, double y, double z) {
        double distance = Math.hypot(x - centerX, z - centerZ);

        double horizontalWeight = DensityOperations.smoothStep(
                Math.clamp(1.0 - distance / radius, 0.0, 1.0)
        );

        double verticalWeight = DensityOperations.smoothStep(
                Math.clamp((elevation + transitionHeight / 2.0 - y) / transitionHeight, 0.0, 1.0)
        );

        return depth * horizontalWeight * verticalWeight;
    }
}