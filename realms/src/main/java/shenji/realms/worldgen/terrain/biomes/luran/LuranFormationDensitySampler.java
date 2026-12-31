package shenji.realms.worldgen.terrain.biomes.luran;

import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.List;

public class LuranFormationDensitySampler {
    private final LuranColumnDensitySampler columnDensitySampler;

    public LuranFormationDensitySampler(LuranColumnDensitySampler columnDensitySampler) {
        this.columnDensitySampler = columnDensitySampler;
    }

    public double sampleFormationDensity(
            double x, double y, double z,
            LuranFormation formation
    ) {

        double baseElevation = formation.baseElevation();
        double formationBlendStrength = calculateFormationBlendStrength(formation, y);

        List<LuranColumn> columns = formation.columns();

        double highestDensity = Double.NEGATIVE_INFINITY;
        double secondHighestDensity = Double.NEGATIVE_INFINITY;

        for (LuranColumn column : columns) {
            double upperBound = columnDensitySampler.calculateColumnUpperBound(x, y, z, column, baseElevation);
            if (upperBound <= Math.max(secondHighestDensity, highestDensity - formationBlendStrength)) continue;

            double density = columnDensitySampler.sampleColumnDensity(x, y, z, column, baseElevation);

            if (density > highestDensity) {
                secondHighestDensity = highestDensity;
                highestDensity = density;
            } else if (density > secondHighestDensity) {
                secondHighestDensity = density;
            }
        }

        return DensityOperations.smoothMax(highestDensity, secondHighestDensity, formationBlendStrength);
    }

    public double calculateRegionalUpperBound(
            LuranFormation formation,
            double minX, double maxX,
            double minZ, double maxZ
    ) {
        FormationBounds bounds = formation.bounds();
        double distance = bounds.distanceOutside(minX, maxX, minZ, maxZ);

        if (distance == 0.0) return Double.POSITIVE_INFINITY;

        double upperBound = -distance * bounds.minDensitySlope() +
                bounds.maxColumnDensityOffset() +
                ((formation.columns().size() - 1) * formation.blendStrength() / 4.0);

        return upperBound;

    }

    public double calculateFormationBlendStrength(LuranFormation formation, double y) {
        double t = Math.clamp((y - formation.baseElevation()) / formation.maxHeight(), 0.0, 1.0);
        double k = formation.blendStrength() * Math.exp(-formation.blendDecayRate() * t);

        return k;
    }
}
