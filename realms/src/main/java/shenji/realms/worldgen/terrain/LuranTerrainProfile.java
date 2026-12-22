package shenji.realms.worldgen.terrain;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.Interpolation;
import shenji.realms.worldgen.terrain.util.SmoothStep;

public class LuranTerrainProfile implements TerrainProfile {

    // ----- fields ----- //

    // config
    private final LuranParameters params;

    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;

    private final NoiseSampler2D summitNoise;

    public LuranTerrainProfile(NoiseFactory noiseFactory, LuranParameters params) {
        this.params = params;

        this.morphologyNoise = noiseFactory.create3D("luran/morphology", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency(1.0f);
        });

        this.strataNoise = noiseFactory.create3D("luran/strata", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency(1.0f);
        });

        this.summitNoise = noiseFactory.create2D("luran/summit", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFractalOctaves(1);
            noise.SetFractalLacunarity(2.0f);
            noise.SetFractalGain(0.4f);
            noise.SetFrequency(0.022f);
        });
    }


    @Override
    public double sampleDensity(double x, double y, double z) {
        double centerX = 0.0;
        double centerZ = 0.0;
        double baseElevation = 64.0;
        double height = 180.0;
        double halfWidthX = 18.0;
        double halfWidthZ = 12.0;
        double exponent = 3.5;

        double morphology = morphologyNoise.sample(
                x * 0.045,
                (y - baseElevation) * 0.012,
                z * 0.045
        );

        double strata = strataNoise.sample(
                x * 0.004,
                (y - baseElevation) * 0.085,
                z * 0.004
        );

        double t = Math.clamp((y - baseElevation) / height, 0.0, 1.0);
        double u = Math.clamp((t - 0.85) / 0.15, 0.0, 1.0);
        double s = SmoothStep.smoothstep(u);
        double m = 1 - 0.2 * s;

        halfWidthX *= m;
        halfWidthZ *= m;

        double erosion = Math.max(0.0, 1.0 - 3.0 * Math.abs(strata));
        erosion = erosion * erosion;

        double firstTerm = Math.abs((x - centerX) / halfWidthX);
        firstTerm = Math.pow(firstTerm, exponent);
        double secondTerm = Math.abs((z - centerZ) / halfWidthZ);
        secondTerm = Math.pow(secondTerm, exponent);

        double horizontalDensity = 1.0 - Math.pow((firstTerm + secondTerm), 1.0 / exponent);
        horizontalDensity = horizontalDensity * Math.min(halfWidthX, halfWidthZ);
        horizontalDensity += morphology * 3.5;
        horizontalDensity -= 2.0 * erosion;

        double summitHeight = baseElevation + height + 10.0 * summitNoise.sample(x, z);

        double verticalDensity = summitHeight - y;

        double groundDensity = baseElevation - y;

        double columnDensity = Math.min(horizontalDensity, verticalDensity);
        return Math.max(columnDensity, groundDensity);
    }
}
