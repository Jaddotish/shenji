package shenji.realms.worldgen.debug;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.luran.*;
import shenji.realms.worldgen.terrain.luran.massif.*;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class MassifTestTerrainProfile implements TerrainProfile {

    private final LuranMassif massif;

    private final NoiseSampler3D cliffMorphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitDetailNoise;

    private final LuranTerrainProfile columnProfile;
    private final List<LuranFormation> peripheralFormations;

    private final double nominalSummitHeight;

    private final List<MassifSetback> setbacks = List.of(
            new MassifSetback(-60.0, 55.0, 50.0, 170.0, 8.0, 4.0),
            new MassifSetback(40.0, -50.0, 40.0, 210.0, 6.0, 5.0)
    );

    public MassifTestTerrainProfile(NoiseFactory noiseFactory) {
        LuranMassifGenerator massifGenerator = new LuranMassifGenerator();

        this.massif = massifGenerator.generateMassif(0.0, 0.0, 64.0, 256L);

        this.nominalSummitHeight = massif.nodes().stream()
                .mapToDouble(LuranMassifNode::height)
                .average()
                .orElseThrow();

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

        LuranParameters params = LuranParameters.defaults();

        this.columnProfile = new LuranTerrainProfile(noiseFactory, params);

        LuranFormationGenerator formationGenerator = new LuranFormationGenerator(params);

        SplittableRandom random = new SplittableRandom(42L);

        List<LuranFormation> formations = new ArrayList<>();

        for (int i = 0; i < 24; i++) {
            var perimeterSample = massif.samplePerimeter(random);

            if (perimeterSample.isEmpty()) continue;

            var sample = perimeterSample.get();

            double erosionProgress = random.nextDouble();
            double widthMultiplier = DensityOperations.lerp(1.8, 1.0, erosionProgress);
            double attachmentOffset = DensityOperations.lerp(15.0, 120.0, erosionProgress);
            double heightMultiplier = DensityOperations.lerp(0.95, 0.85, erosionProgress);

            double localHeight = massif.sampleSummitHeight(sample.x(), sample.z());

            LuranFormation formation = formationGenerator.generateFormation(
                    sample.x(),
                    sample.z(),
                    massif.baseElevation(),
                    random.nextLong(),
                    0.2,
                    heightMultiplier * localHeight,
                    widthMultiplier
            );

            double dx = attachmentOffset * sample.normalX();
            double dz = attachmentOffset * sample.normalZ();

            formations.add(formation.translated(dx, dz));
        }

        this.peripheralFormations = List.copyOf(formations);
    }

    @Override
    public double sampleDensity(double x, double y, double z) {
        double baseElevation = massif.baseElevation();
        double summitHeight = massif.sampleSummitHeight(x, z);
        double plateauHeight = DensityOperations.lerp(nominalSummitHeight, summitHeight, 0.15);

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

            double setbackDensity = 0.0;

            for (MassifSetback setback : setbacks) {
                setbackDensity += setback.sampleDensity(
                        sample.surfaceX(),
                        y,
                        sample.surfaceZ()
                );
            }

            double widening = Math.min(0.20 * sample.halfWidth(), 12.0) * DensityOperations.smoothStep(v);

            double segmentDensity = sample.horizontalDensity()
                    + morphology * 3.0
                    + widening
                    + setbackDensity;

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
        double massifDensity = Math.min(horizontalDensity, verticalDensity);

        double formationDensity = Double.NEGATIVE_INFINITY;

        for (LuranFormation formation : peripheralFormations) {
            formationDensity = Math.max(
                    formationDensity,
                    columnProfile.sampleFormationDensity(x, y, z, formation)
            );
        }

        double groundDensity = baseElevation - y;

        return Math.max(groundDensity, DensityOperations.smoothMax(massifDensity, formationDensity, 6.0));
    }

    @Override
    public VolumeClassification classifyVolume(TerrainVolume volume) {
        double baseElevation = massif.baseElevation();
        double maxElevation = baseElevation + massif.maxHeight() + 1.5;

        for (LuranFormation formation : peripheralFormations) {
            double formationMaxElevation = formation.maxSummitElevation()
                            + (formation.columns().size() - 1)
                            * formation.blendStrength() / 4.0;

            maxElevation = Math.max(maxElevation, formationMaxElevation);
        }

        maxElevation += 1.5;

        if (volume.maxY() < baseElevation) {
            return VolumeClassification.SOLID;
        } else if (volume.minY() > maxElevation) {
            return VolumeClassification.EMPTY;
        } else {
            return VolumeClassification.UNKNOWN;
        }
    }
}