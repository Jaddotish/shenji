package shenji.realms.worldgen.terrain;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.DensityOperations;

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
            noise.SetFrequency(0.022f);
        });
    }


    @Override
    public double sampleDensity(double x, double y, double z) {
        double columnDensityA = sampleColumnDensity(x, y, z, 0.0, 0.0, 64.0, 180.0, 18.0, 12.0);
        double columnDensityB = sampleColumnDensity(x, y, z, 34.0, 4.0, 64.0, 145.0, 12.0, 10.0);

        double t = Math.clamp((y - 64.0) / 180.0, 0.0, 1.0);
        double v = Math.clamp(1.0 - (t / 0.65), 0.0, 1.0);
        double k = 16.0 * DensityOperations.smoothStep(v);

        double formationDensity = DensityOperations.smoothMax(columnDensityA, columnDensityB, k);
        double groundDensity = 64.0 - y;

        return Math.max(formationDensity, groundDensity);
    }

    private double sampleColumnDensity(
            double x, double y, double z,
            double centerX, double centerZ,
            double baseElevation,
            double height,
            double halfWidthX,
            double halfWidthZ
    ) {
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
        double v = Math.clamp(1.0 - (t / 0.65), 0.0, 1.0);
        double b = 1 + 0.35 * DensityOperations.smoothStep(v);
        double u = Math.clamp((t - 0.85) / 0.15, 0.0, 1.0);
        double m = 1 - 0.2 * DensityOperations.smoothStep(u);

        halfWidthX *= m * b;
        halfWidthZ *= m * b;

        double erosion = Math.max(0.0, 1.0 - 3.0 * Math.abs(strata));
        erosion = erosion * erosion;

        double firstTerm = Math.abs((x - centerX) / halfWidthX);
        firstTerm = Math.pow(firstTerm, exponent);
        double secondTerm = Math.abs((z - centerZ) / halfWidthZ);
        secondTerm = Math.pow(secondTerm, exponent);

        double setbackDensity = sampleSetbackDensity(x, y, z, centerX, centerZ, baseElevation, height);

        double horizontalDensity = 1.0 - Math.pow((firstTerm + secondTerm), 1.0 / exponent);
        horizontalDensity = horizontalDensity * Math.min(halfWidthX, halfWidthZ);
        horizontalDensity += morphology * 3.5;
        horizontalDensity -= 2.0 * erosion;
        horizontalDensity += setbackDensity;

        double summitHeight = baseElevation + height + 10.0 * summitNoise.sample(x, z);
        double verticalDensity = summitHeight - y;

        return Math.min(horizontalDensity, verticalDensity);
    }

    private double sampleFoundationDensity(
            double x, double y, double z,
            double centerX, double centerZ,
            double baseElevation
    ) {
        double halfWidthX = 45.0;
        double halfWidthZ = 35.0;
        double height = 32.0;

        double rSquared = ((x - centerX) / halfWidthX) * ((x - centerX) / halfWidthX)
                + ((z - centerZ) / halfWidthZ) * ((z - centerZ) / halfWidthZ);

        double f = Math.max(0.0, 1.0 - rSquared);
        double foundationHeight = baseElevation + height * f * f;

        return foundationHeight - y;
    }

    private double sampleSetbackDensity(
            double x, double y, double z,
            double centerX, double centerZ,
            double baseElevation, double height
    ) {
        double setbackElevation = 0.55;
        double setbackDepth = 7.0;
        double setbackTransition = 8.0;
        double setbackAngle = Math.PI / 2.0;

        double actualSetbackElevation = baseElevation + setbackElevation * height;
        double vs = Math.clamp((actualSetbackElevation + setbackTransition / 2.0 - y) / setbackTransition, 0.0, 1.0);
        double verticalWeight = DensityOperations.smoothStep(vs);

        double angle = Math.atan2(z - centerZ, x - centerX);
        double directionalInfluence = Math.max(0, Math.cos(angle - setbackAngle));
        directionalInfluence = directionalInfluence * directionalInfluence;

       return setbackDepth * verticalWeight * directionalInfluence;
    }
}
