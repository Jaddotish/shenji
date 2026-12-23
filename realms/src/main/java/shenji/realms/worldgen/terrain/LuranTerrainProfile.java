package shenji.realms.worldgen.terrain;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.List;

public class LuranTerrainProfile implements TerrainProfile {

    // ----- data models ----- //
    private record CliffSetback(
            double elevation,
            double depth,
            double transitionHeight,
            double angle
    ) {}

    private record LuranColumn(
            double centerX,
            double centerZ,
            double height,
            double halfWidthX,
            double halfWidthZ,
            double exponent,
            double baseWidening,
            double baseWideningRange,
            double summitTaper,
            double summitTaperRange,
            List<CliffSetback> setbacks
    ) {}

    private record LuranFormation(
            double baseElevation,
            double blendStrength,
            double blendHeightRange,
            List<LuranColumn> columns
    ) {}

    // ----- fields ----- //
    private final LuranParameters params;

    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitNoise;

    // temp
    private final LuranFormation testFormation;

    // ----- constructor ----- //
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
            noise.SetFrequency(params.summitParameters().frequency());
        });

        // temp
        CliffSetback setback = new CliffSetback(
                0.55, 7.0, 8.0, Math.PI / 2.0
        );

        LuranColumn columnA = new LuranColumn(
                0.0, 0.0,
                180.0,
                18.0, 12.0,
                3.5,
                0.35, 0.65,
                0.20, 0.15,
                List.of(setback)
        );

        LuranColumn columnB = new LuranColumn(
                34.0, 4.0,
                145.0,
                12.0, 10.0,
                3.5,
                0.35, 0.65,
                0.20, 0.15,
                List.of(setback)
        );

        this.testFormation = new LuranFormation(
                64.0,
                16.0,
                0.65,
                List.of(columnA, columnB)
        );
    }


    // ----- terrain sampling ----- //
    @Override
    public double sampleDensity(double x, double y, double z) {
        double baseElevation = params.groundParameters().baseElevation();

        double formationDensity = sampleFormationDensity(x, y, z, testFormation);
        double groundDensity = baseElevation - y;

        return Math.max(formationDensity, groundDensity);
    }

    private double sampleFormationDensity(
            double x, double y, double z,
            LuranFormation formation
    ) {
        double baseElevation = formation.baseElevation();
        double blendHeightRange = formation.blendHeightRange();
        double blendStrength = formation.blendStrength();

        double maxHeight = 0.0;
        for (LuranColumn column : formation.columns()) {
            maxHeight = Math.max(maxHeight, column.height());
        }

        double t = Math.clamp((y - baseElevation) / maxHeight, 0.0, 1.0);
        double v = Math.clamp(1.0 - t / blendHeightRange, 0.0, 1.0);
        double k = blendStrength * DensityOperations.smoothStep(v);

        List<LuranColumn> columns = formation.columns();
        double density = sampleColumnDensity(x, y, z, columns.getFirst(), baseElevation);
        for (int i = 1; i < columns.size(); i++) {
            double columnDensity = sampleColumnDensity(x, y, z, columns.get(i), baseElevation);
            density = DensityOperations.smoothMax(density, columnDensity, k);
        }

        return density;
    }

    private double sampleColumnDensity(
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
        double summitTaperRange = column.summitTaperRange();
        double summitTaper = column.summitTaper();

        float morphologyHorizontalFrequency = params.morphologyParameters().horizontalFrequency();
        float morphologyVerticalFrequency = params.morphologyParameters().verticalFrequency();
        float strataHorizontalFrequency = params.strataParameters().horizontalFrequency();
        float strataVerticalFrequency = params.strataParameters().verticalFrequency();

        double erosionSharpness = params.strataParameters().erosionSharpness();
        double erosionAmplitude = params.strataParameters().erosionAmplitude();
        double morphologyAmplitude = params.morphologyParameters().amplitude();
        double summitAmplitude = params.summitParameters().amplitude();

        // sampling
        double morphology = morphologyNoise.sample(
                x * morphologyHorizontalFrequency,
                (y - baseElevation) * morphologyVerticalFrequency,
                z * morphologyHorizontalFrequency
        );

        double strata = strataNoise.sample(
                x * strataHorizontalFrequency,
                (y - baseElevation) * strataVerticalFrequency,
                z * strataHorizontalFrequency
        );

        // math
        double t = Math.clamp((y - baseElevation) / height, 0.0, 1.0);
        double v = Math.clamp(1.0 - (t / baseWideningRange), 0.0, 1.0);
        double b = 1 + baseWidening * DensityOperations.smoothStep(v);
        double u = Math.clamp((t - (1.0 - summitTaperRange)) / summitTaperRange, 0.0, 1.0);
        double m = 1 - summitTaper * DensityOperations.smoothStep(u);

        halfWidthX *= m * b;
        halfWidthZ *= m * b;

        double erosion = Math.max(0.0, 1.0 - erosionSharpness * Math.abs(strata));
        erosion = erosion * erosion;

        double firstTerm = Math.abs((x - centerX) / halfWidthX);
        firstTerm = Math.pow(firstTerm, exponent);
        double secondTerm = Math.abs((z - centerZ) / halfWidthZ);
        secondTerm = Math.pow(secondTerm, exponent);

        double setbackDensity = 0.0;

        for (CliffSetback setback : column.setbacks()) {
            setbackDensity += sampleSetbackDensity(x, y, z, column, baseElevation, setback);
        }

        double horizontalDensity = 1.0 - Math.pow((firstTerm + secondTerm), 1.0 / exponent);
        horizontalDensity = horizontalDensity * Math.min(halfWidthX, halfWidthZ);
        horizontalDensity += morphology * morphologyAmplitude;
        horizontalDensity -= erosion * erosionAmplitude;
        horizontalDensity += setbackDensity;

        double summitHeight = baseElevation + height + summitAmplitude * summitNoise.sample(x, z);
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
}
