package shenji.realms.worldgen.terrain.old;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.CellularPointSampler;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.noise.util.DomainWarp;
import shenji.realms.worldgen.noise.util.Hashing;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class KarstTerrainProfile implements TerrainProfile {

    // ----- fields ----- //

    // config
    private final KarstParameters params;

    // spatial
    private final CellularPointSampler pillars;
    private final int cellSearchRadius;

    private final double minGroundHeight;
    private final double maxTerrainHeight;

    // caching
    private final Cache<CellKey, CellData> pillarCache;
    private final Cache<CellKey, List<CellData>> neighborhoodCache;

    // ground elev
    private final NoiseSampler2D groundRegional;
    private final NoiseSampler2D groundWarpX;
    private final NoiseSampler2D groundWarpZ;
    private final NoiseSampler2D groundMacro;

    // formation distro
    private final NoiseSampler2D distributionPrimaryWarpX;
    private final NoiseSampler2D distributionPrimaryWarpZ;
    private final NoiseSampler2D distributionSecondaryWarpX;
    private final NoiseSampler2D distributionSecondaryWarpZ;
    private final NoiseSampler2D distributionCells;

    // warp
    private final NoiseSampler2D warpX;
    private final NoiseSampler2D warpZ;
    private final NoiseSampler3D bendX;
    private final NoiseSampler3D bendZ;

    // surface
    private final NoiseSampler2D summitSecondary;
    private final NoiseSampler3D cliffVariation;
    private final NoiseSampler3D cliffDetail;

    // ----- data models ----- //
    private record CellKey(int x, int z) {}

    private record PillarData(
            double x,
            double z,
            double nominalHeight,
            double radius,
            double aspectRatio,
            double sinOrientation,
            double cosOrientation,
            double foundationHeight,
            double supportRadius,
            double cliffNoiseScale,
            double radiusBound
    ) {
        public double nominalSummitHeight() {
            return foundationHeight + nominalHeight;
        }
    }

    private record CellData(
            List<PillarData> pillars,
            double minX,
            double maxX,
            double minZ,
            double maxZ,
            double maxRadiusBound,
            double maxAspectRatio,
            double maxSummitHeight
    ) {}

    private record ConstituentData(
            double localU,
            double localV,
            double radius,
            double heightScale,
            double aspectRatio,
            double orientation
    ) {}

    public KarstTerrainProfile(NoiseFactory noiseFactory, KarstParameters params) {

        this.params = params;

        this.cellSearchRadius = (int) Math.ceil(calculateMaxFormationReach() / params.pillar().cellSize());
        this.pillars = noiseFactory.createCellular("karst/pillars", params.pillar().cellSize());

        this.minGroundHeight = calculateMinGroundHeight();
        this.maxTerrainHeight = calculateMaxTerrainHeight();

        this.pillarCache = Caffeine.newBuilder().maximumSize(4096).build();
        this.neighborhoodCache = Caffeine.newBuilder().maximumSize(512).build();

        this.groundRegional = noiseFactory.create2D("karst/ground_regional", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.ground().regionalFrequency());
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance);
            noise.SetFractalType(FastNoiseLite.FractalType.Ridged);
            noise.SetFractalOctaves(3);
            noise.SetFractalLacunarity(2.0f);
            noise.SetFractalGain(0.5f);
        });
        this.groundWarpX = noiseFactory.create2D("karst/ground_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.ground().warpFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.FBm);
            noise.SetFractalOctaves(2);
        });
        this.groundWarpZ = noiseFactory.create2D("karst/ground_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.ground().warpFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.FBm);
            noise.SetFractalOctaves(2);
        });
        this.groundMacro = noiseFactory.create2D("karst/ground_macro", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.ground().macroFrequency());
        });

        this.distributionPrimaryWarpX = noiseFactory.create2D("karst/distribution_primary_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(params.distribution().primaryWarpFrequency());
        });
        this.distributionPrimaryWarpZ = noiseFactory.create2D("karst/distribution_primary_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(params.distribution().primaryWarpFrequency());
        });
        this.distributionSecondaryWarpX = noiseFactory.create2D("karst/distribution_secondary_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(params.distribution().secondaryWarpFrequency());
        });
        this.distributionSecondaryWarpZ = noiseFactory.create2D("karst/distribution_secondary_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(params.distribution().secondaryWarpFrequency());
        });
        this.distributionCells = noiseFactory.create2D("karst/distribution_cells", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance2Sub);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency((float) (1.0 / params.distribution().cellSize()));
        });

        this.warpX = noiseFactory.create2D("karst/warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().warpFrequency());
        });
        this.warpZ = noiseFactory.create2D("karst/warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().warpFrequency());
        });
        this.bendX = noiseFactory.create3D("karst/bend_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().bendFrequency());
        });
        this.bendZ = noiseFactory.create3D("karst/bend_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().bendFrequency());
        });

        this.summitSecondary = noiseFactory.create2D("karst/summit_secondary", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.summit().detailFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.FBm);
            noise.SetFractalOctaves(2);
        });
        this.cliffVariation = noiseFactory.create3D("karst/cliff_variation", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.cliff().variationFrequency());
        });
        this.cliffDetail = noiseFactory.create3D("karst/cliff_detail", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFractalType(FastNoiseLite.FractalType.Ridged);
            noise.SetFrequency(params.cliff().detailFrequency());
            noise.SetFractalOctaves(3);
        });
    }

    // ------ ACTUAL DENSITY SAMPLING ----- //

    @Override
    public VolumeClassification classifyVolume(TerrainVolume terrainVolume) {
        if (terrainVolume.minY() > maxTerrainHeight) {
            return VolumeClassification.EMPTY;
        }

        if (terrainVolume.maxY() < minGroundHeight) {
            return VolumeClassification.SOLID;
        }

        return VolumeClassification.UNKNOWN;
    }

    @Override
    public double sampleDensity(double x, double y, double z) {
        // params
        double cellSize = params.pillar().cellSize();
        double warpAmplitude = params.warp().warpAmplitude();
        double bendAmplitude = params.warp().bendAmplitude();
        double summitDetailAmplitude = params.summit().detailAmplitude();

        // domain warping
        var warped = DomainWarp.horizontalWarp(
                new DomainWarp.Point3D(x, y, z),
                (sy, sz) -> warpAmplitude * warpX.sample(0, sz)
                        + bendAmplitude * bendX.sample(0, sy, sz),
                (sx, sy) -> warpAmplitude * warpZ.sample(sx, 0)
                        + bendAmplitude * bendZ.sample(sx, sy, 0)
        );

        double warpedX = warped.x();
        double warpedZ = warped.z();

        // ground elevation
        double groundHeight = sampleGroundHeight(x, z);
        double groundDensity = groundHeight - y;

        // summit
        double summitDetail = summitDetailAmplitude * summitSecondary.sample(warpedX, warpedZ);

        // actual pillar placement
        double finalDensity = groundDensity;

        int cellX = (int) Math.floor(warpedX / cellSize);
        int cellZ = (int) Math.floor(warpedZ / cellSize);

        CellKey cellKey = new CellKey(cellX, cellZ);
        List<CellData> nearbyPillars = neighborhoodCache.get(
                cellKey,
                this::generateNeighborhood
        );

        for (var cell : nearbyPillars) {

            // cell vertical rejection
            if (cell.maxSummitHeight() + summitDetail - y <= finalDensity) {
                continue;
            }

            // cell horizontal rejection
            double cellDx = Math.max(
                    0.0,
                    Math.max(cell.minX() - warpedX, warpedX - cell.maxX())
            );
            double cellDz = Math.max(
                    0.0,
                    Math.max(cell.minZ() - warpedZ, warpedZ - cell.maxZ())
            );
            double cellBound = cell.maxRadiusBound() + cell.maxAspectRatio() * Math.max(0.0, -finalDensity);

            if (cellDx * cellDx + cellDz * cellDz >= cellBound * cellBound) {
                continue;
            }

            for (var pillar : cell.pillars()) {
                // vertical rejection
                double summitHeight = pillar.nominalSummitHeight() + summitDetail;

                if (summitHeight - y <= finalDensity) {
                    continue;
                }

                // horizontal rejection
                double dx = warpedX - pillar.x();
                double dz = warpedZ - pillar.z();

                double bound = pillar.radiusBound() + pillar.aspectRatio() * Math.max(0.0, -finalDensity);

                if (bound <= 0.0 || dx * dx + dz * dz >= bound * bound) {
                    continue;
                }

                // pillars!
                double pillarDensity = sampleRockMassDensity(
                        pillar,
                        summitHeight,
                        warped,
                        finalDensity
                );

                finalDensity = Math.max(finalDensity, pillarDensity);
            }
        }

        return finalDensity;
        //return groundDensity;
    }

    private double sampleRockMassDensity(
            PillarData pillar,
            double summitHeight,
            DomainWarp.Point3D warped,
            double currentDensity
    ) {
        // params
        double upwardTaper = params.pillar().upwardTaper();
        double edgeLoss = params.summit().edgeLoss();
        double roundingExponent = params.summit().roundingExponent();

        double cliffVariationHorizontalScale = params.cliff().variationHorizontalScale();
        double cliffVariationVerticalScale = params.cliff().variationVerticalScale();
        double cliffVariationAmplitude = params.cliff().variationAmplitude();

        double cliffDetailHorizontalScale = params.cliff().detailHorizontalScale();
        double cliffDetailVerticalScale = params.cliff().detailVerticalScale();
        double cliffDetailAmplitude = params.cliff().detailAmplitude();

        double centerX = pillar.x();
        double centerZ = pillar.z();
        double pillarRadius = pillar.radius();
        double aspectRatio = pillar.aspectRatio();
        double sinOrientation = pillar.sinOrientation();
        double cosOrientation = pillar.cosOrientation();

        // translate into local
        double dx = warped.x() - centerX;
        double dz = warped.z() - centerZ;

        double u = dx * cosOrientation + dz * sinOrientation;
        double v = -dx * sinOrientation + dz * cosOrientation;

        double distance = Math.hypot(u / aspectRatio, v);

        // upwards taper
        double pillarLength = Math.max(1.0, summitHeight - pillar.foundationHeight());
        double relativeHeight = (warped.y() - pillar.foundationHeight()) / pillarLength;
        double taperFactor = Math.clamp(relativeHeight, 0.0, 1.0);

        double taperedRadius = pillarRadius * (1.0 - upwardTaper * taperFactor);

        // elliptical rejection
        double maxEffectiveRadius = taperedRadius + pillar.cliffNoiseScale() * (cliffVariationAmplitude + cliffDetailAmplitude);
        double maxHorizontalDensity = maxEffectiveRadius - distance;

        if (maxHorizontalDensity <= currentDensity) {
            return currentDensity;
        }

        // summit geo
        double normalizedDistance = Math.min(1.0, distance / pillarRadius);
        double roundedSummit = summitHeight - edgeLoss * Math.pow(normalizedDistance, roundingExponent);
        double verticalDensity = roundedSummit - warped.y();

        // summit rejection
        if (verticalDensity <= currentDensity) {
            return currentDensity;
        }

        // surface proj
        double projectedScale = distance != 0.0 ? pillarRadius / distance : 0.0;

        double projectedX = centerX + dx * projectedScale;
        double projectedZ = centerZ + dz * projectedScale;

        // cliff surface noise
        double radiusVariation = cliffVariationAmplitude * cliffVariation.sample(
                projectedX * cliffVariationHorizontalScale,
                warped.y() * cliffVariationVerticalScale,
                projectedZ * cliffVariationHorizontalScale
        );

        double radiusDetail = cliffDetailAmplitude * cliffDetail.sample(
                projectedX * cliffDetailHorizontalScale,
                warped.y() * cliffDetailVerticalScale,
                projectedZ * cliffDetailHorizontalScale
        );

        double radiusCliffVariation = radiusVariation + radiusDetail;

        // horizontal density
        double cliffNoiseScale = pillar.cliffNoiseScale();
        double effectiveRadius = taperedRadius + radiusCliffVariation * cliffNoiseScale;
        double horizontalDensity = effectiveRadius - distance;

        return Math.min(horizontalDensity, verticalDensity);
    }

    // ----- ground elev ----- //

    private double sampleGroundHeight(double x, double z) {
        // params
        double baseHeight = params.ground().baseHeight();
        double macroAmp = params.ground().macroAmplitude();
        double regionalAmp = params.ground().regionalAmplitude();
        double warpAmp = params.ground().warpAmplitude();
        double spacing = params.ground().terraceSpacing();
        double strength = params.ground().terraceStrength();
        double width = params.ground().terraceTransitionWidth();


        double macroElev = groundMacro.sample(x, z);

        // warp
        var warped = DomainWarp.warp(
                new DomainWarp.Point2D(x, z),

                (sx, sz) -> warpAmp * groundWarpX.sample(sx, sz),
                (sx, sz) -> warpAmp * groundWarpZ.sample(sx, sz)
        );

        double regionalElev = groundRegional.sample(warped.x(), warped.z());

        double height = baseHeight + macroAmp * macroElev + regionalAmp * regionalElev;
        return DensityOperations.terrace(height, spacing, strength, width);
    }

    // ----- formation distro ----- //

    private double sampleDistributionField(double x, double z) {
        // params
        double primaryWarpAmplitude = params.distribution().primaryWarpAmplitude();
        double secondaryWarpAmplitude = params.distribution().secondaryWarpAmplitude();

        // warp
        var warped = DomainWarp.warp(
                new DomainWarp.Point2D(x, z),

                (sx, sz) ->
                        primaryWarpAmplitude
                        * distributionPrimaryWarpX.sample(sx, sz)
                        + secondaryWarpAmplitude
                        * distributionSecondaryWarpX.sample(sx, sz),

                (sx, sz) ->
                        primaryWarpAmplitude
                        * distributionPrimaryWarpZ.sample(sx, sz)
                        + secondaryWarpAmplitude
                        * distributionSecondaryWarpZ.sample(sx, sz)
        );

        return distributionCells.sample(warped.x(), warped.z()) + 1.0;
    }

    private double sampleRetentionProbability(double x, double z) {
        // params
        double ridgeWidth = params.distribution().ridgeWidth();
        double cellSize = params.distribution().cellSize();

        // convert diff into retention prob
        double difference = sampleDistributionField(x, z);
        double normalizedRidgeWidth = ridgeWidth / cellSize;

        double prob = 1.0 - Math.clamp(
                difference / normalizedRidgeWidth,
                0.0, 1.0
        );

        return prob * prob;
    }

    private double sampleClusterRetentionProbability(double x, double z) {
        // params
        double ridgeWidth = params.distribution().ridgeWidth();
        double cellSize = params.distribution().cellSize();
        double interiorThreshold = params.cluster().interiorThreshold();
        double interiorTransitionWidth = params.cluster().interiorTransitionWidth();
        double genChance = params.cluster().generationChance();

        // convert diff into retention prob
        double difference = sampleDistributionField(x, z);
        double normalizedRidgeWidth = ridgeWidth / cellSize;
        double normalizedDifference = difference / normalizedRidgeWidth;
        double interiorFactor = Math.clamp(
                (normalizedDifference - interiorThreshold) / interiorTransitionWidth,
                0.0, 1.0
        );

        return interiorFactor * interiorFactor * genChance;
    }

    // ----- formation gen ----- //

    private CellData generateCellPillars(CellKey key) {
        // params
        int pointsPerCell = params.region().pointsPerCell();
        double pillarHeight = params.pillar().height();
        double pillarHeightRange = params.pillar().heightRange();
        double pillarMinSlenderness = params.pillar().minSlenderness();
        double pillarMaxSlenderness = params.pillar().maxSlenderness();
        double pillarMinRadius = params.pillar().minimumRadius();
        double pillarMinAspectRatio = params.pillar().minAspectRatio();
        double pillarMaxAspectRatio = params.pillar().maxAspectRatio();

        // candidate positions
        List<PillarData> result = new ArrayList<>();

        for (int i = 0; i < pointsPerCell; i++) {
            var point = pillars.getFeaturePoint(key.x(), key.z(), i);

            // regional retention
            double probability = sampleRetentionProbability(point.x(), point.z());
            long retentionHash = Hashing.mix(point.seed() ^ 0x8cb92ba72f3d8dd7L);

            if (Hashing.hashToUnitDouble(retentionHash) >= probability) {

                // try cluster
                long clusterHash = Hashing.mix(point.seed() ^ 0x8eebad9d0db2622eL);

                if (Hashing.hashToUnitDouble(clusterHash) < sampleClusterRetentionProbability(point.x(), point.z())) {
                    result.addAll(generateSpireCluster(point.x(), point.z(), point.seed()));
                }

                continue;
            }

            // deterministic pillar attr
            long radiusHash = Hashing.mix(point.seed() ^ 0xd6e8feb86659fd93L);
            long aspectHash = Hashing.mix(point.seed() ^ 0x94d049bb133111ebL);
            long orientationHash = Hashing.mix(point.seed() ^ 0xdb4f0b9175ae2165L);

            double slendernessSample = Hashing.hashToUnitDouble(radiusHash);
            double aspectScale = Hashing.hashToUnitDouble(aspectHash);
            double orientationScale = Hashing.hashToUnitDouble(orientationHash);

            // foundation/height
            double summitPrimary = Hashing.hashToSignedDouble(point.seed());
            double nominalHeight = pillarHeight + pillarHeightRange * summitPrimary;

            double foundationHeight = sampleGroundHeight(point.x(), point.z());

            // width/radius
            double slenderness = DensityOperations.lerp(pillarMinSlenderness, pillarMaxSlenderness, slendernessSample);

            double nominalRadius = Math.max(pillarMinRadius, nominalHeight / (2.0 * slenderness));

            double aspectRatio = DensityOperations.lerp(pillarMinAspectRatio, pillarMaxAspectRatio, aspectScale);
            double orientation = orientationScale * Math.PI;

            var anchor = createPillar(
                    point.x(),
                    point.z(),
                    nominalHeight,
                    nominalRadius,
                    aspectRatio,
                    orientation,
                    foundationHeight
            ); // cache calcs

            result.addAll(subdivideFormation(anchor, point.seed()));
            result.addAll(generateCompanions(anchor, point.seed()));
        }

        // cell metadata
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        double maxRadiusBound = 0.0;
        double maxAspectRatio = 0.0;
        double maxSummitHeight = Double.NEGATIVE_INFINITY;

        for (var pillar : result) {
            double pillarX = pillar.x();
            double pillarZ = pillar.z();

            if (pillarX < minX) minX = pillarX;
            if (pillarX > maxX) maxX = pillarX;
            if (pillarZ < minZ) minZ = pillarZ;
            if (pillarZ > maxZ) maxZ = pillarZ;

            if (pillar.radiusBound() > maxRadiusBound) maxRadiusBound = pillar.radiusBound();
            if (pillar.aspectRatio() > maxAspectRatio) maxAspectRatio = pillar.aspectRatio();
            if (pillar.nominalSummitHeight() > maxSummitHeight) maxSummitHeight = pillar.nominalSummitHeight();
        }

        return new CellData(
                List.copyOf(result),
                minX,
                maxX,
                minZ,
                maxZ,
                maxRadiusBound,
                maxAspectRatio,
                maxSummitHeight
        );
    }

    private PillarData createPillar(
            double x, double z,
            double nominalHeight,
            double radius,
            double aspectRatio,
            double orientationAngle,
            double foundationHeight
    ) {
        double radiusCap = params.cliff().radiusCap();
        double variationAmplitude = params.cliff().variationAmplitude();
        double detailAmplitude = params.cliff().detailAmplitude();

        double sinOrientation = Math.sin(orientationAngle);
        double cosOrientation = Math.cos(orientationAngle);
        double supportRadius = radius * aspectRatio;
        double cliffNoiseScale = Math.min(radius, radiusCap);
        double radiusBound = supportRadius + aspectRatio * cliffNoiseScale * (variationAmplitude + detailAmplitude);

        return new PillarData(
            x, z,
            nominalHeight,
            radius,
            aspectRatio,
            sinOrientation,
            cosOrientation,
            foundationHeight,
            supportRadius,
            cliffNoiseScale,
            radiusBound
        );
    }

    // ----- companion gen ----- //

    private List<PillarData> generateCompanions(PillarData anchor, long seed) {
        // params
        double genCompanionChance = params.companion().generationChance();
        int maxCandidates = params.companion().maxCandidates();
        double minRadius = params.companion().minRadius();
        double maxRadius = params.companion().maxRadius();
        double minHeight = params.companion().minHeight();
        double maxHeight = params.companion().maxHeight();
        double minSlendernessLimit = params.companion().minSlendernessLimit();
        double maxSlendernessLimit = params.companion().maxSlendernessLimit();
        double maxAspectRatio = params.companion().maxAspectRatio();
        double minGap = params.companion().minGap();
        double maxGap = params.companion().maxGap();

        // companion prob
        var random = new SplittableRandom(Hashing.mix(seed ^ 0x6a09e667f3bcc909L));

        if (random.nextDouble() >= genCompanionChance) {
            return List.of(); // don't generate companions
        }

        // gen companions
        List<PillarData> result = new ArrayList<>();

        int candidateCount = random.nextInt(1, maxCandidates + 1);

        double groupDirection = random.nextDouble() * 2.0 * Math.PI;
        double angularSpread = Math.toRadians(100.0 + 120.0 * random.nextDouble());

        for (int i = 0; i < candidateCount; i++) {
            double radius = DensityOperations.lerp(minRadius, maxRadius, random.nextDouble());
            double height = DensityOperations.lerp(minHeight, maxHeight, random.nextDouble());

            double u = random.nextDouble();
            double slendernessLimit = minSlendernessLimit
                    + u * u * (maxSlendernessLimit - minSlendernessLimit);
            radius = Math.max(radius, height / (2.0 * slendernessLimit));

            double aspectRatio = 1.0 + random.nextDouble() * (maxAspectRatio - 1.0);
            double orientation = random.nextDouble() * Math.PI;
            double supportRadius = radius * aspectRatio;

            // gen attempts
            for (int attempt = 0; attempt < 4; attempt++) {
                double direction = groupDirection + (random.nextDouble() - 0.5) * angularSpread;

                double anchorExtent = calculateFormationExtent(anchor, direction);

                double gap = DensityOperations.lerp(minGap, maxGap, random.nextDouble());
                double offset = (anchorExtent * 0.85) + supportRadius + gap;

                double x = anchor.x() + Math.cos(direction) * offset;
                double z = anchor.z() + Math.sin(direction) * offset;

                // hurdles
                if (!hasPillarClearance(x, z, supportRadius, result)) {
                    continue;
                }

                if (random.nextDouble() >= sampleRetentionProbability(x, z)) {
                    break;
                }

                // add the thing to the list
                double foundationHeight = sampleGroundHeight(x, z);

                result.add(createPillar(
                        x, z,
                        height,
                        radius,
                        aspectRatio,
                        orientation,
                        foundationHeight
                ));

                break;
            }
        }

        return List.copyOf(result);
    }

    private boolean hasPillarClearance(double x, double z, double supportRadius, List<PillarData> companions) {
        for (var other : companions) {
            double minimumDistance = supportRadius + other.supportRadius();

            double dx = x - other.x();
            double dz = z - other.z();

            if (dx * dx + dz * dz < minimumDistance * minimumDistance) {
                return false;
            }
        }

        return true;
    }

    private double calculateFormationExtent(PillarData pillar, double direction) {
        double c = Math.cos(direction);
        double s = Math.sin(direction);

        // rotate into local
        double localCos = c * pillar.cosOrientation() + s * pillar.sinOrientation();
        double localSin = -c * pillar.sinOrientation() + s * pillar.cosOrientation();

        return calculateMassExtent(pillar.radius(), pillar.aspectRatio(), localCos, localSin);
    }

    private double calculateMassExtent(double radius, double aspectRatio, double localCos, double localSin) {
        // params
        double variationAmplitude = params.cliff().variationAmplitude();
        double detailAmplitude = params.cliff().detailAmplitude();
        double radiusCap = params.cliff().radiusCap();

        double cliffRadius = Math.min(radius, radiusCap);
        double expandedRadius = radius + cliffRadius * (variationAmplitude + detailAmplitude);

        return expandedRadius * Math.hypot(aspectRatio * localCos, localSin);
    }

    // ----- cluster gen ----- //
    private List<PillarData> generateSpireCluster(double centerX, double centerZ, long seed) {
        // params
        int minCandidates = params.cluster().minCandidates();
        int maxCandidates = params.cluster().maxCandidates();
        double minRadius = params.cluster().minRadius();
        double maxRadius = params.cluster().maxRadius();
        double minHeight = params.cluster().minHeight();
        double maxHeight = params.cluster().maxHeight();
        double minSlendernessLimit = params.cluster().minSlendernessLimit();
        double maxSlendernessLimit = params.cluster().maxSlendernessLimit();
        double maxAspectRatio = params.cluster().maxAspectRatio();
        double spreadRadius = params.cluster().spreadRadius();

        var random = new SplittableRandom(Hashing.mix(seed ^ 0x91e10da5c79e7b1dL));

        // cluster gen
        List<PillarData> result = new ArrayList<>();
        int candidateCount = random.nextInt(minCandidates, maxCandidates + 1);

        for (int i = 0; i < candidateCount; i++) {
            double radius = DensityOperations.lerp(minRadius, maxRadius, random.nextDouble());
            double height = DensityOperations.lerp(minHeight, maxHeight, random.nextDouble());

            double u = random.nextDouble();
            double slendernessLimit = minSlendernessLimit
                    + u * u * (maxSlendernessLimit - minSlendernessLimit);
            radius = Math.max(radius, height / (2.0 * slendernessLimit));

            double aspectRatio = 1.0 + random.nextDouble() * (maxAspectRatio - 1.0);
            double orientation = random.nextDouble() * Math.PI;
            double supportRadius = radius * aspectRatio;

            for (int attempt = 0; attempt < 12; attempt++) {
                double angle = random.nextDouble() * 2.0 * Math.PI;
                double offset = random.nextDouble() * spreadRadius;

                double x = centerX + Math.cos(angle) * offset;
                double z = centerZ + Math.sin(angle) * offset;

                // hurdles
                if (!hasPillarClearance(x, z, supportRadius, result)) {
                    continue;
                }

                double foundationHeight = sampleGroundHeight(x, z);

                result.add(createPillar(
                        x, z,
                        height,
                        radius,
                        aspectRatio,
                        orientation,
                        foundationHeight
                ));

                break;
            }
        }

        return List.copyOf(result);
    }



    // ----- formation subdivision ----- //

    private List<PillarData> subdivideFormation(PillarData anchor, long seed) {
        // params
        int minConstituents = params.subdivision().minConstituents();

        // random init
        var random = new SplittableRandom(Hashing.mix(seed ^ 0x3c6ef372fe94f82bL));

        if (random.nextDouble() >= calculateSubdivisionProbability(anchor.radius())) {
            return List.of(anchor);
        }

        List<ConstituentData> constituents = generateConstituents(anchor, random);

        if (constituents.size() < minConstituents) {
            return List.of(anchor);
        }

        // convert constituents to pillars
        List<PillarData> result = new ArrayList<>();

        double anchorHeight = anchor.nominalSummitHeight() - anchor.foundationHeight();

        for (var constituent : constituents) {
            double u = constituent.localU();
            double v = constituent.localV();

            // local to world
            double x = anchor.x() + u * anchor.cosOrientation() - v * anchor.sinOrientation();
            double z = anchor.z() + u * anchor.sinOrientation() + v * anchor.cosOrientation();

            double foundationHeight = sampleGroundHeight(x, z);
            double summitHeight = anchor.foundationHeight() + anchorHeight * constituent.heightScale();
            double constituentHeight = summitHeight - foundationHeight;

            double radius = constituent.radius();
            double aspectRatio = constituent.aspectRatio();
            double orientation = constituent.orientation() + Math.atan2(anchor.sinOrientation(), anchor.cosOrientation());

            result.add(createPillar(
                    x, z,
                    constituentHeight,
                    radius,
                    aspectRatio,
                    orientation,
                    foundationHeight
            ));
        }

        return List.copyOf(result);
    }

    private double calculateSubdivisionProbability(double radius) {
        double minEligibleRadius = params.subdivision().minEligibleRadius();
        double fullEligibilityRadius = params.subdivision().fullEligibilityRadius();
        double maxGenChance = params.subdivision().maxGenerationChance();

        double eligibility = Math.clamp(
                (radius - minEligibleRadius) / (fullEligibilityRadius - minEligibleRadius),
                0.0, 1.0
        );

        return eligibility * maxGenChance;
    }

    private List<ConstituentData> generateConstituents(PillarData anchor, SplittableRandom random) {
        // params
        int minConstituents = params.subdivision().minConstituents();
        int maxConstituents = params.subdivision().maxConstituents();
        double minSeparation = params.subdivision().minSeparation();
        double maxSeparation = params.subdivision().maxSeparation();
        double minRadiusScale = params.subdivision().minRadiusScale();
        double maxRadiusScale = params.subdivision().maxRadiusScale();
        double maxAspectRatio = params.subdivision().maxAspectRatio();
        double minHeightScale = params.subdivision().minHeightScale();
        double envExpansion = params.subdivision().envelopeExpansion();

        // constituent gen
        List<ConstituentData> constituents = new ArrayList<>();

        double envelopeRadius = anchor.radius();

        int targetCount = random.nextInt(minConstituents, maxConstituents + 1);
        double separation = random.nextDouble(minSeparation, maxSeparation);

        // central constituent
        constituents.add(new ConstituentData(
                0.0, 0.0,
                envelopeRadius * maxRadiusScale,
                1.0,
                random.nextDouble(1.0, maxAspectRatio),
                random.nextDouble() * Math.PI
        ));

        // neighboring constituents
        for (int i = 1; i < targetCount; i++) {
            double radius = envelopeRadius * random.nextDouble(minRadiusScale, maxRadiusScale);
            double heightScale = random.nextDouble(minHeightScale, 1.0);
            double aspectRatio = random.nextDouble(1.0, maxAspectRatio);
            double orientation = random.nextDouble() * Math.PI;

            var candidate = new ConstituentData(
                    0.0, 0.0,
                    radius,
                    heightScale,
                    aspectRatio,
                    orientation
            );

            for (int attempt = 0; attempt < 48; attempt++) {
                var parent = constituents.get(random.nextInt(constituents.size()));

                double angle = random.nextDouble() * 2.0 * Math.PI;

                double parentRadius = calculateConstituentRadius(parent, angle);
                double candidateRadius = calculateConstituentRadius(candidate, angle + Math.PI);

                double distance = (parentRadius + candidateRadius) * separation;

                // convert to anchor's local
                double u = parent.localU() + Math.cos(angle) * distance;
                double v = parent.localV() + Math.sin(angle) * distance;

                double envelopeDistance = Math.hypot(u / anchor.aspectRatio(), v);
                double supportRadius = radius * aspectRatio;

                // hurdles
                if (envelopeDistance + supportRadius > envelopeRadius * envExpansion) {
                    continue;
                }

                if (!hasConstituentClearance(u, v, candidate, constituents)) {
                    continue;
                }

                constituents.add(new ConstituentData(
                        u, v,
                        radius,
                        heightScale,
                        aspectRatio,
                        orientation
                ));

                break;
            }
        }

        return List.copyOf(constituents);
    }

    private double calculateConstituentRadius(ConstituentData constituent, double direction) {
        double angle = direction - constituent.orientation();

        return constituent.radius() / Math.hypot(
                Math.cos(angle) / constituent.aspectRatio(),
                Math.sin(angle)
        );
    }

    private boolean hasConstituentClearance(double u, double v, ConstituentData candidate, List<ConstituentData> constituents) {
        for (var other : constituents) {
            double du = u - other.localU();
            double dv = v - other.localV();

            double direction = Math.atan2(dv, du);

            double otherRadius = calculateConstituentRadius(other, direction);
            double candidateRadius = calculateConstituentRadius(candidate, direction + Math.PI);

            double minimumDistance = (otherRadius + candidateRadius) * 0.70;

            if (du * du + dv * dv < minimumDistance * minimumDistance) {
                return false;
            }
        }

        return true;
    }

    // ----- lookup/bounds etc ----- //

    private List<CellData> generateNeighborhood(CellKey key) {
        List<CellData> list = new ArrayList<>();

        for (int i = key.x() - cellSearchRadius; i <= key.x() + cellSearchRadius; i++) {
            for (int j = key.z() - cellSearchRadius; j <= key.z() + cellSearchRadius; j++) {

                CellData celldata = pillarCache.get(
                        new CellKey(i, j),
                        this::generateCellPillars
                );

                if (!celldata.pillars().isEmpty()) list.add(celldata);
            }
        }

        return List.copyOf(list);
    }

    private double calculateMaxFormationReach() {
        // params
        double pillarHeight = params.pillar().height();
        double pillarHeightRange = params.pillar().heightRange();
        double minPillarRadius = params.pillar().minimumRadius();
        double minPillarSlenderness = params.pillar().minSlenderness();
        double maxPillarAspectRatio = params.pillar().maxAspectRatio();
        double cliffRadiusCap = params.cliff().radiusCap();
        double cliffVariationAmplitude = params.cliff().variationAmplitude();
        double cliffDetailAmplitude = params.cliff().detailAmplitude();
        double maxCompanionRadius = params.companion().maxRadius();
        double maxCompanionHeight = params.companion().maxHeight();
        double minCompanionSlendernessLimit = params.companion().minSlendernessLimit();
        double maxGap = params.companion().maxGap();
        double maxClusterRadius = params.cluster().maxRadius();
        double maxClusterHeight = params.cluster().maxHeight();
        double minClusterSlendernessLimit = params.cluster().minSlendernessLimit();
        double maxClusterAspectRatio = params.cluster().maxAspectRatio();
        double clusterSpreadRadius = params.cluster().spreadRadius();
        double envelopeExpansion = params.subdivision().envelopeExpansion();

        // bounds
        double maxPillarHeight = pillarHeight + pillarHeightRange;
        double maxPillarRadius = Math.max(minPillarRadius, maxPillarHeight / (2.0 * minPillarSlenderness));
        double maxCliffRadius = Math.min(maxPillarRadius, cliffRadiusCap);
        double maxSupportRadius = maxPillarRadius * maxPillarAspectRatio;
        double maxAnchorExtent = maxSupportRadius + maxPillarAspectRatio * maxCliffRadius * (cliffVariationAmplitude + cliffDetailAmplitude);
        double maxCompanionExtent = Math.max(maxCompanionRadius, maxCompanionHeight / (2.0 * minCompanionSlendernessLimit));
        double maxSubdivisionExtent = maxAnchorExtent * Math.max(1.0, envelopeExpansion);
        double maxSpireRadius = Math.max(maxClusterRadius, maxClusterHeight / (2.0 * minClusterSlendernessLimit));
        double maxSpireCliffRadius = Math.min(maxSpireRadius, cliffRadiusCap);
        double maxSpireExtent = maxClusterAspectRatio * (maxSpireRadius + maxSpireCliffRadius* (cliffVariationAmplitude + cliffDetailAmplitude));
        double maxClusterExtent = clusterSpreadRadius + maxSpireExtent;

        return Math.max(
                maxClusterExtent,
                Math.max(
                        maxSubdivisionExtent,
                        maxAnchorExtent + (2 * maxCompanionExtent) + maxGap
                )
        );
    }

    private double calculateMinGroundHeight() {
        double baseHeight = params.ground().baseHeight();
        double macroAmp = params.ground().macroAmplitude();
        double regionalAmp = params.ground().regionalAmplitude();
        double spacing = params.ground().terraceSpacing();
        double strength = params.ground().terraceStrength();
        double width = params.ground().terraceTransitionWidth();

        double height = baseHeight - regionalAmp - macroAmp;
        return DensityOperations.terrace(height, spacing, strength, width);
    }

    private double calculateMaxGroundHeight() {
        double baseHeight = params.ground().baseHeight();
        double macroAmp = params.ground().macroAmplitude();
        double regionalAmp = params.ground().regionalAmplitude();
        double spacing = params.ground().terraceSpacing();
        double strength = params.ground().terraceStrength();
        double width = params.ground().terraceTransitionWidth();

        double height = baseHeight + regionalAmp + macroAmp;
        return DensityOperations.terrace(height, spacing, strength, width);
    }

    private double calculateMaxTerrainHeight() {
        double primaryHeight = params.pillar().height();
        double primaryHeightRange = params.pillar().heightRange();
        double maxCompanionHeight = params.companion().maxHeight();
        double maxClusterHeight = params.cluster().maxHeight();
        double summitAmp = params.summit().detailAmplitude();

        double maxGroundHeight = calculateMaxGroundHeight();

        double primarySummit = primaryHeight + primaryHeightRange + maxGroundHeight;
        double companionSummit = maxGroundHeight + maxCompanionHeight;
        double clusterSummit = maxGroundHeight + maxClusterHeight;

        double maxSummit = Math.max(primarySummit, Math.max(companionSummit, clusterSummit)) + summitAmp;
        return Math.max(maxGroundHeight, maxSummit);
    }
}
