package shenji.realms.worldgen.terrain.biomes.luran;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.CellularPointSampler;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.noise.util.Hashing;
import shenji.realms.worldgen.terrain.TerrainDensitySampler;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class LuranTerrainProfile implements TerrainProfile {

    // ----- data models ----- //
    private record FormationCell(int x, int z) {}
    private record ClusterCell(int x, int z) {}
    private record BoundedFormation(LuranFormation formation, double upperBound) {}

    // ----- fields ----- //
    private final LuranParameters params;

    private final Cache<FormationCell, Optional<LuranFormation>> formationCache;
    private final Cache<ClusterCell, LuranCluster> clusterCache;

    private final LuranFormationGenerator formationGenerator;
    private final LuranClusterGenerator clusterGenerator;

    private final CellularPointSampler formationPointSampler;
    private final CellularPointSampler clusterPointSampler;

    private final NoiseSampler2D macroNoise;
    private final NoiseSampler2D structuralNoise;

    private final NoiseSampler2D regionalSlendernessNoise;
    private final NoiseSampler2D slendernessPatchNoise;



    private final LuranFormationDensitySampler formationDensitySampler;


    private final double maxFormationReach;
    private final double maxClusterReach;

    private final double maxTerrainElevation;


    // ----- constructor ----- //
    public LuranTerrainProfile(NoiseFactory noiseFactory, LuranParameters params) {
        this.params = params;

        this.formationCache = Caffeine.newBuilder().maximumSize(8192).build();
        this.clusterCache = Caffeine.newBuilder().maximumSize(1024).build();

        this.formationGenerator = new LuranFormationGenerator(params);
        this.clusterGenerator = new LuranClusterGenerator(params);


        LuranColumnDensitySampler columnDensitySampler = new LuranColumnDensitySampler(noiseFactory, params);
        this.formationDensitySampler = new LuranFormationDensitySampler(columnDensitySampler);


        this.macroNoise = noiseFactory.create2D("luran/distribution/macro", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.distributionParameters().macroFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.None);
        });
        this.structuralNoise = noiseFactory.create2D("luran/distribution/structural", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.distributionParameters().structuralFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.None);
        });

        this.regionalSlendernessNoise = noiseFactory.create2D("luran/regional/regional_slenderness", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.regionalMorphologyParameters().slendernessFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.None);
        });
        this.slendernessPatchNoise = noiseFactory.create2D("luran/regional/slenderness_patch", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.regionalMorphologyParameters().slendernessPatchFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.None);
        });

        this.formationPointSampler = noiseFactory.createCellular("luran/formations", params.distributionParameters().cellSize());
        this.clusterPointSampler = noiseFactory.createCellular("luran/clusters", params.clusterGenerationParameters().cellSize());

        this.maxTerrainElevation = formationGenerator.calculateMaxTerrainElevation();

        this.maxFormationReach = formationGenerator.calculateMaxFormationReach(maxTerrainElevation + 16.0);
        this.maxClusterReach = params.clusterGenerationParameters().maxHalfLength();
    }

    // ----- regions ----- //
    private double sampleRegionalSlenderness(double x, double z) {
        double patchThreshold = params.regionalMorphologyParameters().slendernessPatchThreshold();
        double patchTransitionWidth = params.regionalMorphologyParameters().slendernessPatchTransitionWidth();
        double patchStrength = params.regionalMorphologyParameters().slendernessPatchStrength();

        double regionalSlenderness = (regionalSlendernessNoise.sample(x, z) + 1.0) / 2.0;
        double slendernessPatch = slendernessPatchNoise.sample(x, z);
        double patchTarget = slendernessPatch > 0 ? 1.0 : 0.0;

        double t = Math.clamp((Math.abs(slendernessPatch) - patchThreshold) / patchTransitionWidth, 0.0, 1.0);
        double patchInfluence = DensityOperations.smoothStep(t) * patchStrength;

        return DensityOperations.lerp(regionalSlenderness, patchTarget, patchInfluence);
    }

    // ----- clusters ----- //
    private LuranCluster getCluster(int cellX, int cellZ) {
        ClusterCell cellKey = new ClusterCell(cellX, cellZ);

        return clusterCache.get(cellKey, cell -> {
            CellularPointSampler.FeaturePoint point = clusterPointSampler.getFeaturePoint(cell.x(), cell.z(), 0);

            return clusterGenerator.generateCluster(point.x(), point.z(), point.seed());
        });
    }

    private List<LuranCluster> getCandidateClusters(double x, double z) {
        double cellSize = params.clusterGenerationParameters().cellSize();

        int minCellX = (int) Math.floor((x - maxClusterReach) / cellSize);
        int maxCellX = (int) Math.floor((x + maxClusterReach) / cellSize);
        int minCellZ = (int) Math.floor((z - maxClusterReach) / cellSize);
        int maxCellZ = (int) Math.floor((z + maxClusterReach) / cellSize);

        List<LuranCluster> clusters = new ArrayList<>();

        for (int i = minCellX; i <= maxCellX; i++) {
            for (int j = minCellZ; j <= maxCellZ; j++) {
                clusters.add(getCluster(i, j));
            }
        }

        return clusters;
    }

    private double sampleClusterInfluence(double x, double z) {
        double remaining = 1.0;

        for (LuranCluster cluster : getCandidateClusters(x, z)) {
            remaining *= 1.0 - cluster.sampleInfluence(x, z);
        }

        return 1.0 - remaining;
    }

    @Override
    public TerrainDensitySampler prepareSampler(double minX, double maxX, double minZ, double maxZ) {
        List<BoundedFormation> candidates = getCandidateFormations(minX, maxX, minZ, maxZ);

        return (x, y, z) -> sampleDensity(x, y, z, candidates);
    }

    // ----- formations ----- //
    private Optional<LuranFormation> getFormation(int cellX, int cellZ) {
        FormationCell cellKey = new FormationCell(cellX, cellZ);
        double baseHeight = params.groundParameters().baseElevation();

        return formationCache.get(cellKey, cell -> {
            CellularPointSampler.FeaturePoint point = formationPointSampler.getFeaturePoint(cell.x(), cell.z(), 0);

            double value = Hashing.hashToUnitDouble(Hashing.mix(point.seed() ^ 0x4e931186b7b70e09L));
            if (value >= sampleFormationProbability(point.x(), point.z())) {
                return Optional.empty();
            }

            double regionalSlendernessFactor = sampleRegionalSlenderness(point.x(), point.z());

            return Optional.of(formationGenerator.generateFormation(point.x(), point.z(), baseHeight, point.seed(), regionalSlendernessFactor));
        });
    }

    private List<BoundedFormation> getCandidateFormations(double minX, double maxX, double minZ, double maxZ) {
        double extMinX = minX - maxFormationReach;
        double extMaxX = maxX + maxFormationReach;
        double extMinZ = minZ - maxFormationReach;
        double extMaxZ = maxZ + maxFormationReach;

        double cellSize = params.distributionParameters().cellSize();

        int minCellX = (int) Math.floor(extMinX / cellSize);
        int maxCellX = (int) Math.floor(extMaxX / cellSize);
        int minCellZ = (int) Math.floor(extMinZ / cellSize);
        int maxCellZ = (int) Math.floor(extMaxZ / cellSize);

        List<BoundedFormation> formations = new ArrayList<>();

        for (int i = minCellX; i <= maxCellX; i++) {
            for (int j = minCellZ; j <= maxCellZ; j++) {
                Optional<LuranFormation> optionalFormation = getFormation(i, j);
                if (optionalFormation.isEmpty()) continue;

                LuranFormation formation = optionalFormation.get();

                if (canContribute(formation, minX, maxX, minZ, maxZ, maxTerrainElevation + 16.0)) {
                    double regionalUpperBound = formationDensitySampler.calculateRegionalUpperBound(formation, minX, maxX, minZ, maxZ);

                    formations.add(new BoundedFormation(formation, regionalUpperBound));
                }
            }
        }

        formations.sort(Comparator.comparingDouble(BoundedFormation::upperBound).reversed());
        return List.copyOf(formations);
    }

    private boolean canContribute(
            LuranFormation formation,
            double minX, double maxX,
            double minZ, double maxZ,
            double maxY
    ) {
        FormationBounds bounds = formation.bounds();
        double distance = bounds.distanceOutside(minX, maxX, minZ, maxZ);

        if (distance == 0) return true;

        double upperBound = -distance * bounds.minDensitySlope() +
                bounds.maxColumnDensityOffset() +
                ((formation.columns().size() - 1) * formation.blendStrength() / 4.0);

        double groundBlendStrength = Math.min(
                params.groundParameters().blendFactor() * formation.characteristicRadius(),
                params.groundParameters().maxBlendStrength()
        );

        double minGroundDensity = params.groundParameters().baseElevation() - maxY;

        return upperBound > minGroundDensity - groundBlendStrength;
    }

    // ----- classification ----- //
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

    // ----- terrain ----- //
    @Override
    public double sampleDensity(double x, double y, double z) {
        List<BoundedFormation> candidates = getCandidateFormations(x, x, z, z);
        return sampleDensity(x, y, z, candidates);
    }

    private double sampleDensity(double x, double y, double z, List<BoundedFormation> formations) {
        double groundBlendFactor = params.groundParameters().blendFactor();
        double baseElevation = params.groundParameters().baseElevation();
        double maxBlendStrength = params.groundParameters().maxBlendStrength();
        double groundDensity = baseElevation - y;
        double density = groundDensity;

        for (BoundedFormation bounded : formations) {

            double regionalBlendedUpperBound = DensityOperations.smoothMax(groundDensity, bounded.upperBound(), maxBlendStrength);
            if (regionalBlendedUpperBound <= density) break;

            LuranFormation formation = bounded.formation();
            FormationBounds bounds = formation.bounds();
            double distance = bounds.distanceOutside(x, z);

            double blendingStrength = Math.min(groundBlendFactor * formation.characteristicRadius(), maxBlendStrength);

            if (distance > 0.0) {
                double s = bounds.minDensitySlope();
                double M = bounds.maxColumnDensityOffset();
                double N = formation.columns().size();
                double k = formationDensitySampler.calculateFormationBlendStrength(formation, y);

                double horizontalUpperBound = -distance * s + M;
                double verticalUpperBound = formation.maxSummitElevation() - y;
                double blendContribution = (N - 1.0) * k / 4.0;

                double formationDensityUpperBound = Math.min(horizontalUpperBound, verticalUpperBound) + blendContribution;

                double blendedUpperBound = DensityOperations.smoothMax(groundDensity, formationDensityUpperBound, blendingStrength);

                if (blendedUpperBound <= density) continue;
            }

            double formationDensity = formationDensitySampler.sampleFormationDensity(x, y, z, formation);

            density = Math.max(
                    DensityOperations.smoothMax(groundDensity, formationDensity, blendingStrength),
                    density
            );
        }

        return density;
    }



    // ----- distribution ----- //
    private double sampleMacroProbability(double x, double z) {
        double macro = (macroNoise.sample(x, z) + 1.0) / 2.0;
        double macroValue = Math.pow(macro, params.distributionParameters().macroExponent());

        return DensityOperations.lerp(
                params.distributionParameters().minFormationProbability(),
                params.distributionParameters().maxFormationProbability(),
                macroValue
        );
    }

    private double sampleFormationProbability(double x, double z) {
        return DensityOperations.lerp(
                params.distributionParameters().minClusterProbability(),
                1.0,
                sampleClusterInfluence(x, z)
        );
    }

    private double sampleStructuralMultiplier(double x, double z) {
        double macro = (macroNoise.sample(x, z) + 1.0) / 2.0;

        double exponent = DensityOperations.lerp(
                params.distributionParameters().minStructuralExponent(),
                params.distributionParameters().maxStructuralExponent(),
                macro
        );

        return Math.pow(
                1.0 - Math.abs(structuralNoise.sample(x, z)),
                exponent
        );
    }

    // ----- calculation ----- //




    // temp
    public List<LuranFormation> getFormationsInRegion(double minX, double maxX, double minZ, double maxZ) {
        return getCandidateFormations(minX, maxX, minZ, maxZ)
                .stream()
                .map(BoundedFormation::formation)
                .toList();
    }

}
