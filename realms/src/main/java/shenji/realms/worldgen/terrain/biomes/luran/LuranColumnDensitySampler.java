package shenji.realms.worldgen.terrain.biomes.luran;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.DensityOperations;

public class LuranColumnDensitySampler {

    private final LuranParameters params;

    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitNoise;

    public LuranColumnDensitySampler(NoiseFactory noiseFactory, LuranParameters params) {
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
            noise.SetFrequency(params.summitParameters().frequency());
        });
    }

    public double sampleColumnDensity(
            double x, double y, double z,
            LuranColumn column,
            double baseElevation
    ) {

        // params
        double halfWidthX = column.halfWidthX();
        double halfWidthZ = column.halfWidthZ();
        double exponent = column.exponent();
        double centerX = column.centerX();
        double centerZ = column.centerZ();
        double height = column.height();

        double baseWideningRange = column.baseWideningRange();
        double baseWidening = column.baseWidening();

        float morphologyHorizontalFrequency = params.morphologyParameters().horizontalFrequency();
        float morphologyVerticalFrequency = params.morphologyParameters().verticalFrequency();
        float strataHorizontalFrequency = params.strataParameters().horizontalFrequency();
        float strataVerticalFrequency = params.strataParameters().verticalFrequency();

        double erosionSharpness = params.strataParameters().erosionSharpness();
        double erosionAmplitude = params.strataParameters().erosionAmplitude();
        double morphologyAmplitude = params.morphologyParameters().amplitude();
        double summitAmplitude = params.summitParameters().amplitude();

        double morphologyReferenceHalfWidth = params.morphologyParameters().referenceHalfWidth();
        double strataReferenceHalfWidth = params.strataParameters().referenceHalfWidth();
        double summitReferenceHalfWidth = params.summitParameters().referenceHalfWidth();

        // math
        double s = Math.sqrt(halfWidthX * halfWidthZ);

        double t = Math.clamp((y - baseElevation) / height, 0.0, 1.0);
        double v = Math.clamp(1.0 - (t / baseWideningRange), 0.0, 1.0);
        double b = 1 + baseWidening * DensityOperations.smoothStep(v);

        double dx = x - centerX;
        double dz = z - centerZ;

        double q = Math.pow(
                Math.pow(Math.abs(dx / halfWidthX), exponent) + Math.pow(Math.abs(dz / halfWidthZ), exponent),
                1.0 / exponent
        );

        double xp = q == 0 ? centerX : centerX + dx / q;
        double zp = q == 0 ? centerZ : centerZ + dz / q;

        double summitAngle = column.summitAngle();
        double summitSlope = column.summitSlope();

        double p = Math.clamp(
                dx * Math.cos(summitAngle) + dz * Math.sin(summitAngle),
                -s, s
        );

        // sampling
        double morphology = morphologyNoise.sample(
                xp * morphologyHorizontalFrequency,
                (y - baseElevation) * morphologyVerticalFrequency,
                zp * morphologyHorizontalFrequency
        );

        double strata = strataNoise.sample(
                x * strataHorizontalFrequency,
                (y - baseElevation) * strataVerticalFrequency,
                z * strataHorizontalFrequency
        );

        // terrain calcs
        double morphologySizeMultiplier = Math.clamp(
                Math.min(halfWidthX, halfWidthZ) / morphologyReferenceHalfWidth,
                0.0, 1.0
        );

        double strataSizeMultiplier = Math.clamp(
                Math.min(halfWidthX, halfWidthZ) / strataReferenceHalfWidth,
                0.0, 1.0
        );

        double summitFrequencyMultiplier = Math.min(1.0, summitReferenceHalfWidth / s);

        halfWidthX *= b;
        halfWidthZ *= b;

        double erosion = Math.max(0.0, 1.0 - erosionSharpness * Math.abs(strata));
        erosion = erosion * erosion;

        double setbackDensity = 0.0;

        for (CliffSetback setback : column.setbacks()) {
            setbackDensity += sampleSetbackDensity(x, y, z, column, baseElevation, setback);
        }

        double horizontalDensity = 1.0 - q / b;
        horizontalDensity = horizontalDensity * Math.min(halfWidthX, halfWidthZ);
        horizontalDensity += morphology * morphologyAmplitude * morphologySizeMultiplier;
        horizontalDensity -= erosion * erosionAmplitude * strataSizeMultiplier;
        horizontalDensity += setbackDensity;

        double sx = centerX + dx * summitFrequencyMultiplier;
        double sz = centerZ + dz * summitFrequencyMultiplier;

        double summitHeight = baseElevation + height + summitSlope * p + summitAmplitude * summitNoise.sample(sx, sz);
        double verticalDensity = summitHeight - y;

        return Math.min(horizontalDensity, verticalDensity);
    }

    private double sampleSetbackDensity(
            double x, double y, double z,
            LuranColumn column,
            double baseElevation,
            CliffSetback setback
    ) {
        // params
        double setbackElevation = setback.elevation();
        double setbackDepth = setback.depth();
        double setbackTransition = setback.transitionHeight();
        double setbackAngle = setback.angle();

        double height = column.height();
        double centerX = column.centerX();
        double centerZ = column.centerZ();

        // math
        double actualSetbackElevation = baseElevation + setbackElevation * height;
        double vs = Math.clamp((actualSetbackElevation + setbackTransition / 2.0 - y) / setbackTransition, 0.0, 1.0);
        double verticalWeight = DensityOperations.smoothStep(vs);

        double angle = Math.atan2(z - centerZ, x - centerX);
        double directionalInfluence = Math.max(0, Math.cos(angle - setbackAngle));
        directionalInfluence = directionalInfluence * directionalInfluence;

        return setbackDepth * verticalWeight * directionalInfluence;
    }

    public double calculateColumnUpperBound(
            double x, double y, double z,
            LuranColumn column,
            double baseElevation
    ) {
        double verticalUpperBound = baseElevation + column.maxSummitHeight() - y;

        double maxBaseWidening = 1.0 + column.baseWidening();

        double a = column.halfWidthX() * maxBaseWidening;
        double b = column.halfWidthZ() * maxBaseWidening;

        double dx = Math.abs(x - column.centerX());
        double dz = Math.abs(z - column.centerZ());

        double qLowerBound = Math.max(dx / a, dz / b);

        double horizontalUpperBound = (1.0 - qLowerBound) * Math.min(a, b) + column.maxDensityOffset();

        return Math.min(horizontalUpperBound, verticalUpperBound);
    }
}
