package shenji.realms.worldgen.terrain.luran;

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



    private final NoiseSampler3D morphologyNoise;
    private final NoiseSampler3D strataNoise;
    private final NoiseSampler2D summitNoise;

    private final NoiseSampler2D macroNoise;
    private final NoiseSampler2D structuralNoise;

    private final NoiseSampler2D regionalSlendernessNoise;
    private final NoiseSampler2D slendernessPatchNoise;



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
                    double regionalUpperBound = calculateRegionalUpperBound(formation, minX, maxX, minZ, maxZ);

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
                double k = calculateFormationBlendStrength(formation, y);

                double horizontalUpperBound = -distance * s + M;
                double verticalUpperBound = formation.maxSummitElevation() - y;
                double blendContribution = (N - 1.0) * k / 4.0;

                double formationDensityUpperBound = Math.min(horizontalUpperBound, verticalUpperBound) + blendContribution;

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

    public double sampleFormationDensity(
            double x, double y, double z,
            LuranFormation formation
    ) {

        double baseElevation = formation.baseElevation();
        double formationBlendStrength = calculateFormationBlendStrength(formation, y);

        List<LuranColumn> columns = formation.columns();

        double[] densities = new double[columns.size()];
        double[] radii = new double[columns.size()];

        double density = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < columns.size(); i++) {
            LuranColumn column = columns.get(i);
            densities[i] = sampleColumnDensity(x, y, z, column, baseElevation);
            radii[i] = Math.sqrt(column.halfWidthX() * column.halfWidthZ());

            density = Math.max(density, densities[i]);
        }

        for (int i = 0; i < columns.size(); i++) {
            for (int j = i + 1; j < columns.size(); j++) {
                //double pairBlendStrength = formationBlendStrength * (Math.min(radii[i], radii[j]) / formation.characteristicRadius());
                double pairBlendStrength = formationBlendStrength;
                double pairDensity = DensityOperations.smoothMax(densities[i], densities[j], pairBlendStrength);

                density = Math.max(density, pairDensity);
            }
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
    private double calculateFormationBlendStrength(LuranFormation formation, double y) {
        double t = Math.clamp((y - formation.baseElevation()) / formation.maxHeight(), 0.0, 1.0);
        double k = formation.blendStrength() * Math.exp(-formation.blendDecayRate() * t);

        return k;
    }

    private double calculateRegionalUpperBound(
            LuranFormation formation,
            double minX, double maxX,
            double minZ, double maxZ
    ) {
        FormationBounds bounds = formation.bounds();
        double distance = bounds.distanceOutside(minX, maxX, minZ, maxZ);

        if (distance == 0.0) return Double.POSITIVE_INFINITY;

        double upperBound = -distance * bounds.minDensitySlope() +
                bounds.maxColumnDensityOffset() +
                ((formation.columns().size() - 1) * formation.blendStrength() / 4.0);

        return upperBound;

    }

    private double calculateColumnUpperBound(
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

    // temp
    public List<LuranFormation> getFormationsInRegion(double minX, double maxX, double minZ, double maxZ) {
        return getCandidateFormations(minX, maxX, minZ, maxZ)
                .stream()
                .map(BoundedFormation::formation)
                .toList();
    }

}
