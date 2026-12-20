package shenji.realms.worldgen.terrain;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.terrain.util.Interpolation;

public class LuranTerrainProfile implements TerrainProfile{

    // ----- fields ----- //

    // config
    private final LuranParameters params;

    // fractures
    private final NoiseSampler2D fractures;

    // erosion
    private final NoiseSampler2D regionalErosion;
    private final NoiseSampler2D summitErosion;
    private final NoiseSampler2D formationErosion;

    public LuranTerrainProfile(NoiseFactory noiseFactory, LuranParameters params) {

        this.params = params;

        this.fractures = noiseFactory.create2D("luran/fractures", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance2Sub);
            noise.SetFrequency((float) (1.0 / params.fracture().cellScale()));
        });

        this.regionalErosion = noiseFactory.create2D("luran/erosion_regional", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.erosion().regionalFrequency());
        });
        this.summitErosion = noiseFactory.create2D("luran/erosion_summit", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.erosion().summitFrequency());
        });
        this.formationErosion = noiseFactory.create2D("luran/fractures", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.CellValue);
            noise.SetFrequency((float) (1.0 / params.fracture().cellScale()));
        });
    }

    @Override
    public VolumeClassification classifyVolume(TerrainVolume terrainVolume) {
        if (terrainVolume.minY() > params.envelope().upperHeight()) {
            return VolumeClassification.EMPTY;
        }

        else if (terrainVolume.maxY() < params.envelope().lowerHeight()) {
            return VolumeClassification.SOLID;
        }

        else return VolumeClassification.UNKNOWN;
    }

    @Override
    public double sampleDensity(double x, double y, double z) {
        // params
        double upperHeight = params.envelope().upperHeight();
        double lowerHeight = params.envelope().lowerHeight();

        double regionalAmp = params.erosion().regionalAmplitude();
        double summitAmp = params.erosion().summitAmplitude();
        double formationAmp = params.erosion().formationAmplitude();
        double verticalAmp = params.erosion().verticalAmplitude();

        double fractureWidth = params.fracture().width();
        double floorThreshold = params.fracture().floorThreshold();
        double intactThreshold = params.fracture().intactThreshold();
        double cellScale = params.fracture().cellScale();

        // erosion
        double relativeHeight = Math.clamp((y - lowerHeight) / (upperHeight - lowerHeight), 0.0, 1.0);

        double regionalErosionBias = regionalAmp * regionalErosion.sample(x, z);
        double verticalErosionBias = verticalAmp * relativeHeight;

        // fracture erosion
        double primaryFractureDistance = fractures.sample(x, z) + 1.0;
        double adjustedPrimaryDistance = (primaryFractureDistance / fractureWidth) - regionalErosionBias - verticalErosionBias;

        double summitErosionDepth = summitAmp * Math.clamp((summitErosion.sample(x, z) + 1.0) / 2.0, 0.0, 1.0);

        double formationErosionFactor = Math.clamp((formationErosion.sample(x, z) + 1.0) / 2.0, 0.0, 1.0);
        double formationErosionWeight = Math.clamp((regionalErosionBias + floorThreshold) / 0.5, 0.0, 1.0);

        double effectiveUpperHeight = upperHeight - summitErosionDepth - formationAmp * formationErosionFactor * formationErosionWeight;

        // fracture density
        double relativeEnvelopeHeight = (y - lowerHeight) / (effectiveUpperHeight - lowerHeight);
        double requiredFractureDistance = Interpolation.lerp(floorThreshold, intactThreshold, relativeEnvelopeHeight);

        double densityScale = cellScale * fractureWidth * 0.5;
        double fractureDensity = (adjustedPrimaryDistance - requiredFractureDistance) * densityScale;

        // density compos
        double upperDensity = effectiveUpperHeight - y;
        double foundationDensity = lowerHeight - y;

        return Math.max(
                foundationDensity,
                Math.min(upperDensity, fractureDensity)
        );
    }
}
