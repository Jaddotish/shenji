package shenji.realms.worldgen.debug;

import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.biomes.luran.LuranFormation;
import shenji.realms.worldgen.terrain.biomes.luran.LuranFormationGenerator;
import shenji.realms.worldgen.terrain.biomes.luran.LuranParameters;
import shenji.realms.worldgen.terrain.biomes.luran.LuranTerrainProfile;
import shenji.realms.worldgen.terrain.biomes.luran.massif.*;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class MassifTestTerrainProfile implements TerrainProfile {

    private final LuranMassif massif;

    private final LuranTerrainProfile columnProfile;
    private final List<LuranFormation> peripheralFormations;

    private final LuranMassifDensitySampler massifDensitySampler;

    public MassifTestTerrainProfile(NoiseFactory noiseFactory) {
        LuranMassifGenerator massifGenerator = new LuranMassifGenerator();
        this.massifDensitySampler = new LuranMassifDensitySampler(noiseFactory);

        this.massif = massifGenerator.generateMassif(0.0, 0.0, 64.0, 256L);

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
        double massifDensity = massifDensitySampler.sampleDensity(x, y, z, massif);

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