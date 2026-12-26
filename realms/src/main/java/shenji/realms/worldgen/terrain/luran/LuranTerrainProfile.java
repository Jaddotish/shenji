package shenji.realms.worldgen.terrain.luran;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class LuranTerrainProfile implements TerrainProfile {

    // ----- fields ----- //
    private final LuranParameters params;

    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitNoise;

    private final double maxTerrainElevation;

    // temp
    private final List<LuranFormation> testFormations;

    // ----- constructor ----- //
    public LuranTerrainProfile(NoiseFactory noiseFactory, LuranParameters params) {
        this.params = params;
        this.testFormations = generateTestFormations();
        this.maxTerrainElevation = calculateMaxTerrainElevation();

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

    // temp
    private List<LuranFormation> generateTestFormations() {
        LuranFormationGenerator generator = new LuranFormationGenerator(params);

        SplittableRandom random = new SplittableRandom(42L);

        List<LuranFormation> formations = new ArrayList<>();
        for (double i = 0.0; i < 1400.0; i += 200.0) {
            for (double j = 0.0; j < 1400.0; j += 200.0) {
                formations.add(
                        generator.generateFormation(
                                i, j,
                                params.groundParameters().baseElevation(),
                                random.nextLong()
                        )
                );
            }
        }

        return formations;
    }

    // ----- volume classification ----- //
    @Override
    public VolumeClassification classifyVolume(TerrainVolume volume) {
        double groundBaseElevation = params.groundParameters().baseElevation();

        if (volume.maxY() < groundBaseElevation) {
            return VolumeClassification.SOLID;
        } else if (volume.minY() > maxTerrainElevation) {
            return VolumeClassification.EMPTY;
        } else {
            return VolumeClassification.UNKNOWN;
        }
    }

    private double calculateMaxTerrainElevation() {
        // temp because of test formations
        double baseElevation = params.groundParameters().baseElevation();
        double summitAmp = params.summitParameters().amplitude();
        double kg = params.groundParameters().maxBlendStrength();

        double upperBound = baseElevation;

        for (LuranFormation formation : testFormations) {
            double maxHeight = Double.NEGATIVE_INFINITY;

            double kf = formation.blendStrength();
            double N = formation.columns().size();

            for (LuranColumn column : formation.columns()) {
                double r = Math.sqrt(column.halfWidthX() * column.halfWidthZ());
                double maxInc = Math.abs(column.summitSlope()) * r;

                maxHeight = Math.max(maxHeight, column.height() + maxInc);
            }

            double H = formation.baseElevation() + maxHeight + Math.abs(summitAmp);

            double Bf = (N - 1.0) * kf / 4.0;
            double Bg = kg / 4.0;

            double formationUpperbound = Math.max(H, baseElevation) + Bf + Bg;

            upperBound = Math.max(upperBound, formationUpperbound);
        }

        return upperBound;
    }

    // ----- terrain sampling ----- //
    @Override
    public double sampleDensity(double x, double y, double z) {
        double groundBlendFactor = params.groundParameters().blendFactor();
        double baseElevation = params.groundParameters().baseElevation();
        double maxBlendStrength = params.groundParameters().maxBlendStrength();
        double groundDensity = baseElevation - y;
        double density = groundDensity;

        for (LuranFormation formation : testFormations) {
            FormationBounds bounds = formation.bounds();
            double distance = bounds.distanceOutside(x, z);

            double blendingStrength = Math.min(groundBlendFactor * formation.characteristicRadius(), maxBlendStrength);

            if (distance > 0.0) {
                double s = bounds.minDensitySlope();
                double M = bounds.maxColumnDensityOffset();
                double N = formation.columns().size();
                double k = formation.blendStrength();

                double formationDensityUpperBound = -distance * s + M + ((N - 1.0) * k) / 4.0;
                double blendedUpperBound = DensityOperations.smoothMax(groundDensity, formationDensityUpperBound, blendingStrength);

                if (blendedUpperBound <= density) continue;
            }

            double formationDensity = sampleFormationDensity(x, y, z, formation);

            density = Math.max(
                    DensityOperations.smoothMax(groundDensity, formationDensity, blendingStrength),
                    density
            );
        }

        return density;
    }

    private double sampleFormationDensity(
            double x, double y, double z,
            LuranFormation formation
    ) {
        double baseElevation = formation.baseElevation();
        double blendDecayRate = formation.blendDecayRate();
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

        double firstTerm = Math.abs(dx / halfWidthX);
        firstTerm = Math.pow(firstTerm, exponent);
        double secondTerm = Math.abs(dz / halfWidthZ);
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
}
