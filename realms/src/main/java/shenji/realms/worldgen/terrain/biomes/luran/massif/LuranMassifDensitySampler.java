package shenji.realms.worldgen.terrain.biomes.luran.massif;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.DensityOperations;

public class LuranMassifDensitySampler {

    private final NoiseSampler3D cliffMorphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitDetailNoise;

    public LuranMassifDensitySampler(NoiseFactory noiseFactory) {
        this.cliffMorphologyNoise = noiseFactory.create3D("luran/massif/morphology", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency(1.0f);
        });
        this.strataNoise = noiseFactory.create3D("luran/massif/strata", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency(1.0f);
        });
        this.summitDetailNoise = noiseFactory.create2D("luran/massif/summit_detail", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency(0.008f);
        });

    }

    public double sampleDensity(double x, double y, double z, LuranMassif massif) {
        double baseElevation = massif.baseElevation();
        double summitHeight = massif.sampleSummitHeight(x, z);
        double plateauHeight = DensityOperations.lerp(massif.nominalSummitHeight(), summitHeight, 0.15);

        double warpFrequency = 0.035;
        double warpStrength = 16.0;

        double warpX = cliffMorphologyNoise.sample(x * warpFrequency, 0.0, z * warpFrequency) * warpStrength;
        double warpZ = cliffMorphologyNoise.sample(x * warpFrequency, 100.0, z * warpFrequency) * warpStrength;

        double t = Math.clamp((y - baseElevation) / summitHeight, 0.0, 1.0);
        double v = Math.clamp(1.0 - t / 0.30, 0.0, 1.0);

        double horizontalDensity = Double.NEGATIVE_INFINITY;
        for (LuranMassifSegment segment : massif.segments()) {
            LuranMassifSegment.SegmentSample sample = segment.sampleGeometry(x, z);

            double morphology = cliffMorphologyNoise.sample(
                    sample.surfaceX() * 0.065,
                    (y - baseElevation) * 0.012,
                    sample.surfaceZ() * 0.065
            );

            double widening = Math.min(0.20 * sample.halfWidth(), 12.0) * DensityOperations.smoothStep(v);

            double segmentDensity = sample.horizontalDensity()
                    + morphology * 3.0
                    + widening;

            horizontalDensity = Math.max(horizontalDensity, segmentDensity);
        }

        double strata = strataNoise.sample(
                x * 0.004,
                (y - baseElevation) * 0.085,
                z * 0.004
        );

        double erosion = Math.max(0.0, 1.0 - 3.0 * Math.abs(strata));
        erosion *= erosion;

        horizontalDensity -= erosion * 1.85;

        double finalSummitHeight = plateauHeight + summitDetailNoise.sample(x + warpX, z + warpZ) * 1.5;

        double verticalDensity = baseElevation + finalSummitHeight - y;

        return Math.min(horizontalDensity, verticalDensity);
    }
}
