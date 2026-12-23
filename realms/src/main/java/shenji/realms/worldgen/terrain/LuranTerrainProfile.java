package shenji.realms.worldgen.terrain;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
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
            double blendDecayRate,
            List<LuranColumn> columns
    ) {}

    // ----- fields ----- //
    private final LuranParameters params;

    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitNoise;

    // temp
    private final List<LuranFormation> testFormations;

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

        // ------------------ TEMP

        // one
        CliffSetback oneSetback = new CliffSetback(0.55, 7.0, 8.0, Math.PI / 2.0);

        LuranColumn oneColumnA = new LuranColumn(
                0.0, 0.0,
                180.0,
                18.0, 12.0,
                3.5,
                0.35, 0.65,
                0.20, 0.15,
                List.of()
        );

        LuranColumn oneColumnB = new LuranColumn(
                34.0, 4.0,
                145.0,
                12.0, 10.0,
                3.5,
                0.35, 0.65,
                0.20, 0.15,
                List.of(oneSetback)
        );

        // two
        LuranColumn twoColumn = new LuranColumn(
                -120.0, 0.0,
                165.0,
                8.0, 7.0,
                2.8,
                0.15,
                0.45,
                0.30,
                0.15,
                List.of()
        );

        // three
        CliffSetback threeSetbackA = new CliffSetback(0.35, 7.0, 8.0, Math.PI / 3.0);
        CliffSetback threeSetbackB = new CliffSetback(0.70, 5.0, 6.0, Math.PI);

        LuranColumn threeColumn = new LuranColumn(
                0.0, -140.0,
                160.0,
                34.0, 25.0,
                3.2,
                0.15,
                0.50,
                0.15, 0.20,
                List.of(threeSetbackA, threeSetbackB)
        );

        // four
        LuranColumn fourColumnA = new LuranColumn(
                140.0, 0.0,
                185.0,
                23.0, 17.0,
                3.2,
                0.20,
                0.50,
                0.20,
                0.15,
                List.of()
        );

        LuranColumn fourColumnB = new LuranColumn(
                170.0, 8.0,
                75.0,
                13.0, 11.0,
                3.5,
                0.25,
                0.45,
                0.10,
                0.20,
                List.of()
        );

        // five
        CliffSetback fiveSetbackA = new CliffSetback(0.45, 6.0, 8.0, Math.PI / 3.0);
        CliffSetback fiveSetbackC = new CliffSetback(0.60, 5.0, 6.0, Math.PI);

        LuranColumn fiveColumnA = new LuranColumn(
                0.0, 160.0,
                195.0,
                24.0, 20.0,
                3.2,
                0.30, 0.65,
                0.20, 0.15,
                List.of(fiveSetbackA)
        );

        LuranColumn fiveColumnB = new LuranColumn(
                -42.0, 170.0,
                145.0,
                17.0, 14.0,
                3.5,
                0.25, 0.55,
                0.15, 0.20,
                List.of()
        );

        LuranColumn fiveColumnC = new LuranColumn(
                36.0, 180.0,
                170.0,
                19.0, 15.0,
                2.8,
                0.35, 0.60,
                0.25, 0.15,
                List.of(fiveSetbackC)
        );

        LuranColumn fiveColumnD = new LuranColumn(
                16.0, 125.0,
                120.0,
                12.0, 14.0,
                3.0,
                0.20, 0.50,
                0.20, 0.15,
                List.of()
        );

        LuranColumn fiveColumnE = new LuranColumn(
                -29.0, 130.0,
                65.0,
                13.0, 10.0,
                3.5,
                0.20, 0.45,
                0.10, 0.20,
                List.of()
        );

        // formations adding
        LuranFormation one = new LuranFormation(
                64.0,
                60.0,
                10.0,
                List.of(oneColumnA, oneColumnB)
        );

        LuranFormation two = new LuranFormation(
                64.0,
                60.0,
                10.0,
                List.of(twoColumn)
        );

        LuranFormation three = new LuranFormation(
                64.0,
                60.0,
                10.0,
                List.of(threeColumn)
        );

        LuranFormation four = new LuranFormation(
                64.0,
                60.0,
                10.0,
                List.of(fourColumnA, fourColumnB)
        );

        LuranFormation five = new LuranFormation(
                64.0,
                60.0,
                10.0,
                List.of(
                        fiveColumnA,
                        fiveColumnB,
                        fiveColumnC,
                        fiveColumnD,
                        fiveColumnE
                )
        );

        this.testFormations = List.of(one, two, three, four, five);
    }


    // ----- terrain sampling ----- //
    @Override
    public double sampleDensity(double x, double y, double z) {
        double baseElevation = params.groundParameters().baseElevation();
        double density = baseElevation - y;

        for (LuranFormation formation : testFormations) {
            double formationDensity = sampleFormationDensity(x, y, z, formation);
            density = Math.max(density, formationDensity);
        }

        return density;
    }

    private double sampleFormationDensity(
            double x, double y, double z,
            LuranFormation formation
    ) {
        double baseElevation = formation.baseElevation();
        double blendDecayRate = formation.blendDecayRate;
        double blendStrength = formation.blendStrength();

        double maxHeight = 0.0;
        for (LuranColumn column : formation.columns()) {
            maxHeight = Math.max(maxHeight, column.height());
        }

        double t = Math.clamp((y - baseElevation) / maxHeight, 0.0, 1.0);
        double k = blendStrength * Math.exp(-blendDecayRate * t);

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

        double morphologyReferenceHalfWidth = params.morphologyParameters().referenceHalfWidth();
        double strataReferenceHalfWidth = params.strataParameters().referenceHalfWidth();
        double summitReferenceHalfWidth = params.summitParameters().referenceHalfWidth();

        double summitEnvelopeStrength = 12.0;
        double summitEnvelopeExponent = 3.0;
        double summitOffsetX = 0.2;
        double summitOffsetZ = 0.0;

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
        double morphologySizeMultiplier = Math.clamp(
                Math.min(halfWidthX, halfWidthZ) / morphologyReferenceHalfWidth,
                0.0, 1.0
        );

        double strataSizeMultiplier = Math.clamp(
                Math.min(halfWidthX, halfWidthZ) / strataReferenceHalfWidth,
                0.0, 1.0
        );

        double s = Math.sqrt(halfWidthX * halfWidthZ);
        double summitFrequencyMultiplier = Math.min(1.0, summitReferenceHalfWidth / s);

        double ux = (x - centerX) / halfWidthX - summitOffsetX;
        double uz = (z - centerZ) / halfWidthZ - summitOffsetZ;
        double ellipticalDistance = Math.hypot(ux, uz);
        double summitPenalty = summitEnvelopeStrength * Math.pow(ellipticalDistance, summitEnvelopeExponent);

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
        horizontalDensity += morphology * morphologyAmplitude * morphologySizeMultiplier;
        horizontalDensity -= erosion * erosionAmplitude * strataSizeMultiplier;
        horizontalDensity += setbackDensity;

        double sx = centerX + (x - centerX) * summitFrequencyMultiplier;
        double sz = centerZ + (z - centerZ) * summitFrequencyMultiplier;

        double summitHeight = baseElevation + height + summitAmplitude * summitNoise.sample(sx, sz) - summitPenalty;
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
