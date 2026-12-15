package shenji.realms.worldgen.terrain;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.CellularPointSampler;
import shenji.realms.worldgen.noise.NoiseFactory;
import shenji.realms.worldgen.noise.NoiseSampler2D;
import shenji.realms.worldgen.noise.NoiseSampler3D;
import shenji.realms.worldgen.noise.util.DomainWarp;
import shenji.realms.worldgen.noise.util.Hashing;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class KarstTerrainProfile implements TerrainProfile {

    private final KarstParameters params;

    private final CellularPointSampler pillars;

    private final NoiseSampler2D ground;
    private final NoiseSampler2D warpX;
    private final NoiseSampler2D warpZ;
    private final NoiseSampler2D summitSecondary;
    private final NoiseSampler2D region;
    private final NoiseSampler2D foundationRidges;
    private final NoiseSampler2D distributionPrimaryWarpX;
    private final NoiseSampler2D distributionPrimaryWarpZ;
    private final NoiseSampler2D distributionSecondaryWarpX;
    private final NoiseSampler2D distributionSecondaryWarpZ;
    private final NoiseSampler2D distributionCells;

    private final NoiseSampler3D cliffVariation;
    private final NoiseSampler3D cliffDetail;
    private final NoiseSampler3D bendX;
    private final NoiseSampler3D bendZ;


    private final int cellSearchRadius;

    private record CellKey(int x, int z) {}
    private record PillarData(
            double x,
            double z,
            double nominalSummitHeight,
            double radius,
            double aspectRatio,
            double sinOrientation,
            double cosOrientation,
            List<LobeData> lobes,
            List<FractureData> fractures,
            double foundationHeight,
            double supportRadius
    ) {}
    private final Cache<CellKey, List<PillarData>> pillarCache;
    private final Cache<CellKey, List<PillarData>> neighborhoodCache;

    private record FractureData(
            double sinOrientation,
            double cosOrientation,
            double startHeight,
            double directionalRadius,
            double depth,
            double recoveryLength,
            double shoulderSlope
    ) {}

    private record LobeData(
            double localU,
            double localV,
            double radiusScale,
            double heightScale,
            double aspectScale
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
        this.cellSearchRadius = (int) Math.ceil(calculateMaxRadius() / params.pillar().cellSize());
        this.pillarCache = Caffeine.newBuilder().maximumSize(4096).build();
        this.neighborhoodCache = Caffeine.newBuilder().maximumSize(512).build();

        var distribution = params.distribution();

        // custom
        this.pillars = noiseFactory.createCellular("karst/pillars", params.pillar().cellSize());

        // 2D
        this.summitSecondary = noiseFactory.create2D("karst/summit_secondary", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.summit().detailFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.FBm);
            noise.SetFractalOctaves(2);
        });

        this.ground = noiseFactory.create2D("karst/ground", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.ground().frequency());
            noise.SetFractalType(FastNoiseLite.FractalType.FBm);
            noise.SetFractalOctaves(3);
        });

        this.warpX = noiseFactory.create2D("karst/warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().warpFrequency());
        });

        this.warpZ = noiseFactory.create2D("karst/warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().warpFrequency());
        });

        this.region = noiseFactory.create2D("karst/region", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.region().frequency());
        });

        this.foundationRidges = noiseFactory.create2D("karst/foundation_ridges", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.region().ridgeFrequency());
            noise.SetFractalType(FastNoiseLite.FractalType.Ridged);
            noise.SetFractalOctaves(3);
        });

        this.distributionPrimaryWarpX = noiseFactory.create2D("karst/distribution_primary_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(distribution.primaryWarpFrequency());
        });

        this.distributionPrimaryWarpZ = noiseFactory.create2D("karst/distribution_primary_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(distribution.primaryWarpFrequency());
        });

        this.distributionSecondaryWarpX = noiseFactory.create2D("karst/distribution_secondary_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(distribution.secondaryWarpFrequency());
        });

        this.distributionSecondaryWarpZ = noiseFactory.create2D("karst/distribution_secondary_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
            noise.SetFrequency(distribution.secondaryWarpFrequency());
        });

        this.distributionCells = noiseFactory.create2D("karst/distribution_cells", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance2Sub);
            noise.SetFractalType(FastNoiseLite.FractalType.None);
            noise.SetFrequency((float) (1.0 / distribution.cellSize()));
        });

        // 3D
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

        this.bendX = noiseFactory.create3D("karst/bend_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().bendFrequency());
        });

        this.bendZ = noiseFactory.create3D("karst/bend_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.warp().bendFrequency());
        });
    }

    // ------ ACTUAL DENSITY SAMPLING ----- //

    @Override
    public double sampleDensity(double x, double y, double z) {

        // params
        double cellSize = params.pillar().cellSize();

        double warpAmplitude = params.warp().warpAmplitude();

        double summitDetailAmplitude = params.summit().detailAmplitude();

        double baseWidening = params.pillar().baseWidening();
        double baseTaperHeight = params.pillar().baseTaperHeight();

        double cliffAmplitude = params.cliff().variationAmplitude();
        double cliffDetailAmplitude = params.cliff().detailAmplitude();

        double radiusCap = params.cliff().radiusCap();

        double bendAmplitude = params.warp().bendAmplitude();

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

        // summit detail
        double summitDetail = summitDetailAmplitude * summitSecondary.sample(warpedX, warpedZ);

        // base widening
        double heightAboveGround = y - groundHeight;
        double normalizedHeight = heightAboveGround / baseTaperHeight;
        double wideningFactor = Math.clamp(1.0 - normalizedHeight, 0.0, 1.0);

        double baseRadiusAddition = baseWidening * wideningFactor * wideningFactor;

        // union of ground and nearby pillars
        double finalDensity = groundDensity;

        int cellX = (int) Math.floor(warpedX / cellSize);
        int cellZ = (int) Math.floor(warpedZ / cellSize);

        CellKey cellKey = new CellKey(cellX, cellZ);
        List<PillarData> nearbyPillars = neighborhoodCache.get(
                cellKey,
                this::generateNeighborhood
        );

        for (var pillar : nearbyPillars) {
            double summitHeight = pillar.nominalSummitHeight() + summitDetail;

            // reject redundant pillars
            if (summitHeight - y <= finalDensity) {
                continue;
            }

            double dx = warpedX - pillar.x();
            double dz = warpedZ - pillar.z();

            double cliffRadius = Math.min(pillar.radius(), radiusCap);

            double radiusBound = pillar.supportRadius()
                    + pillar.aspectRatio() * (
                    cliffRadius * (cliffAmplitude + cliffDetailAmplitude)
                    + baseRadiusAddition
            );

            double bound = radiusBound + pillar.aspectRatio() * Math.max(0.0, -finalDensity);

            if (bound <= 0.0 || dx * dx + dz * dz >= bound * bound) {
                continue;
            }

            double pillarDensity = samplePillarDensity(
                    pillar,
                    warped,
                    groundHeight,
                    summitHeight,
                    baseRadiusAddition
            );

            finalDensity = Math.max(finalDensity, pillarDensity);
        }

        return finalDensity;
    }



    // terrain geo
    private double samplePillarDensity(
            PillarData pillar,
            DomainWarp.Point3D warped,
            double groundHeight,
            double summitHeight,
            double baseRadiusAddition
    ) {
        // main rock mass
        double density = sampleRockMassDensity(
                pillar.x(),
                pillar.z(),
                pillar.radius(),
                pillar.aspectRatio(),
                pillar.sinOrientation(),
                pillar.cosOrientation(),
                pillar.foundationHeight(),
                pillar.nominalSummitHeight(),
                groundHeight,
                summitHeight,
                baseRadiusAddition,
                warped,
                pillar.fractures()
        );

        // secondary rock masses
        for (var lobe : pillar.lobes()) {
            double lobeCenterX = pillar.x()
                    + lobe.localU() * pillar.cosOrientation()
                    - lobe.localV() * pillar.sinOrientation();

            double lobeCenterZ = pillar.z()
                    + lobe.localU() * pillar.sinOrientation()
                    + lobe.localV() * pillar.cosOrientation();

            double lobeRadius = pillar.radius() * lobe.radiusScale();

            double lobeAspect = Math.clamp(
                    pillar.aspectRatio() * lobe.aspectScale(),
                    1.0, params.pillar().maxAspectRatio()
            );

            double lobeNominalSummit = pillar.foundationHeight()
                    + (pillar.nominalSummitHeight() - pillar.foundationHeight())
                    * lobe.heightScale();

            double lobeSummit = pillar.foundationHeight()
                    + (summitHeight - pillar.foundationHeight())
                    * lobe.heightScale();

            double lobeDensity = sampleRockMassDensity(
                    lobeCenterX,
                    lobeCenterZ,
                    lobeRadius,
                    lobeAspect,
                    pillar.sinOrientation(),
                    pillar.cosOrientation(),
                    pillar.foundationHeight(),
                    lobeNominalSummit,
                    groundHeight,
                    lobeSummit,
                    baseRadiusAddition,
                    warped,
                    List.of()
            );

            density = Math.max(density, lobeDensity);
        }

        return density;
    }

    private double sampleRockMassDensity(
            double centerX,
            double centerZ,
            double pillarRadius,
            double aspectRatio,
            double sinOrientation,
            double cosOrientation,
            double foundationHeight,
            double nominalSummitHeight,
            double groundHeight,
            double summitHeight,
            double baseRadiusAddition,
            DomainWarp.Point3D warped,
            List<FractureData> fractures
    ) {
        double upwardTaper = params.pillar().upwardTaper();
        double edgeLoss = params.summit().edgeLoss();
        double roundingExponent = params.summit().roundingExponent();
        double radiusCap = params.cliff().radiusCap();

        double dx = warped.x() - centerX;
        double dz = warped.z() - centerZ;

        double u = dx * cosOrientation + dz * sinOrientation;
        double v = -dx * sinOrientation + dz * cosOrientation;

        double distance = Math.hypot(u / aspectRatio, v);

        double projectedScale = distance != 0.0
                ? pillarRadius / distance
                : 0.0;

        double projectedX = centerX + dx * projectedScale;
        double projectedZ = centerZ + dz * projectedScale;

        double cliffHorizontalScale = params.cliff().variationHorizontalScale();
        double cliffVerticalScale = params.cliff().variationVerticalScale();
        double cliffAmplitude = params.cliff().variationAmplitude();

        double cliffDetailHorizontalScale = params.cliff().detailHorizontalScale();
        double cliffDetailVerticalScale = params.cliff().detailVerticalScale();
        double cliffDetailAmplitude = params.cliff().detailAmplitude();

        double radiusVariation = cliffAmplitude * cliffVariation.sample(
                projectedX * cliffHorizontalScale,
                warped.y() * cliffVerticalScale,
                projectedZ * cliffHorizontalScale
        );

        double radiusDetail = cliffDetailAmplitude * cliffDetail.sample(
                projectedX * cliffDetailHorizontalScale,
                warped.y() * cliffDetailVerticalScale,
                projectedZ * cliffDetailHorizontalScale
        );

        double radiusCliffVariation = radiusVariation + radiusDetail;

        // tapered footprint
        double pillarLength = Math.max(1.0, summitHeight - groundHeight);
        double relativeHeight = (warped.y() - groundHeight) / pillarLength;
        double taperFactor = Math.clamp(relativeHeight, 0.0, 1.0);

        double taperedRadius = pillarRadius * (1.0 - upwardTaper * taperFactor);

        double cliffRadius = Math.min(pillarRadius, radiusCap);

        double effectiveRadius = taperedRadius
                + radiusCliffVariation * cliffRadius
                + baseRadiusAddition;

        double horizontalDensity = effectiveRadius - distance;

        // summit geo
        double normalizedDistance = Math.min(1.0, distance / pillarRadius);

        double roundedSummit = summitHeight - edgeLoss * Math.pow(normalizedDistance, roundingExponent);

        double verticalDensity = roundedSummit - warped.y();

        double density = Math.min(horizontalDensity, verticalDensity);

        // fractures
        double formationHeight = Math.max(1.0, nominalSummitHeight - foundationHeight);

        double nominalRelativeHeight = Math.clamp(
                (warped.y() - foundationHeight) / formationHeight,
                0.0, 1.0
        );

        double nominalTaper = 1.0 - upwardTaper * nominalRelativeHeight;

        for (var fracture : fractures) {
            double projection = dx * fracture.cosOrientation() + dz * fracture.sinOrientation();

            double elapsedHeight = warped.y() - fracture.startHeight();

            double recovery = Math.clamp(
                    elapsedHeight / fracture.recoveryLength(),
                    0.0, 1.0
            );

            double remainingDepth = fracture.depth() * (1.0 - recovery);

            double directionalExtent = fracture.directionalRadius() * nominalTaper;

            double planeOffset = directionalExtent - remainingDepth;

            double startRelativeHeight = Math.clamp(
                    (fracture.startHeight() - foundationHeight) / formationHeight,
                    0.0, 1.0
            );

            double startExtent = fracture.directionalRadius() * (1.0 - upwardTaper * startRelativeHeight);

            double initialOffset = startExtent - fracture.depth();

            double shoulderHeight = fracture.startHeight()
                    + (projection - initialOffset)
                    * fracture.shoulderSlope();

            double faceDensity = planeOffset - projection;
            double shoulderDensity = shoulderHeight - warped.y();

            double endDensity = warped.y() - fracture.startHeight() - fracture.recoveryLength();

            double fractureDensity = Math.max(Math.max(faceDensity, shoulderDensity), endDensity);

            fractureDensity = Math.max(fractureDensity, horizontalDensity - remainingDepth);

            density = Math.min(density, fractureDensity);
        }

        return density;
    }

    private double sampleDistributionDensity(double x, double z) {
        var distribution = params.distribution();

        var warped = DomainWarp.warp(
                new DomainWarp.Point2D(x, z),

                (sx, sz) ->
                        distribution.primaryWarpAmplitude()
                        * distributionPrimaryWarpX.sample(sx, sz)
                        + distribution.secondaryWarpAmplitude()
                        * distributionSecondaryWarpX.sample(sx, sz),

                (sx, sz) ->
                        distribution.primaryWarpAmplitude()
                        * distributionPrimaryWarpZ.sample(sx, sz)
                        + distribution.secondaryWarpAmplitude()
                        * distributionSecondaryWarpZ.sample(sx, sz)
        );

        double difference = distributionCells.sample(warped.x(), warped.z()) + 1.0;

        double normalizedRidgeWidth = distribution.ridgeWidth() / distribution.cellSize();

        double density = 1.0 - Math.clamp(
                difference / normalizedRidgeWidth,
                0.0, 1.0
        );

        return density * density;
    }

    private double sampleGroundHeight(double x, double z) {
        double groundBaseHeight = params.ground().baseHeight();
        double groundAmplitude = params.ground().amplitude();

        double ridgeAmplitude = params.region().ridgeAmplitude();

        double threshold = params.region().densityThreshold();
        double foundationAmplitude = params.region().foundationAmplitude();

        double regionValue = Math.clamp((region.sample(x, z) - threshold) / (1 - threshold), 0, 1);
        double smoothstep = regionValue * regionValue * (3 - 2 * regionValue);

        double ridgeNoise = Math.clamp((foundationRidges.sample(x, z) + 1.0) / 2.0, 0, 1);
        double groundRidge = ridgeAmplitude * smoothstep * ridgeNoise;

        return groundBaseHeight + groundRidge + groundAmplitude * ground.sample(x, z) + foundationAmplitude * smoothstep;
    }

    private List<LobeData> generateLobes(long seed, double radius, double foundationHeight, double summitHeight) {
        List<LobeData> lobes = new ArrayList<>();

        double height = summitHeight - foundationHeight;
        if (height <= 0.0 || radius <= 0.0) {
            return List.of();
        }

        long countHash = Hashing.mix(seed ^ 0x3b57c3d1a42d8e19L);
        int lobeCount = Hashing.hashToUnitDouble(countHash) < 0.65 ? 1 : 2;

        double baseAngle = 2.0 * Math.PI * Hashing.hashToUnitDouble(
                Hashing.mix(seed ^ 0x71d4e0b5f84c29a3L)
        );

        for (int i = 0; i < lobeCount; i++) {
            long lobeSeed = Hashing.mix(seed ^ (0x9e3779b97f4a7c15L * (i + 1L)));

            double jitter = Math.toRadians(30.0) * Hashing.hashToSignedDouble(
                    Hashing.mix(lobeSeed ^ 0x1f8c57a4b6e29d73L)
            );

            double angle = baseAngle
                    + i * (2.0 * Math.PI / lobeCount)
                    + jitter;

            double offsetMagnitude = radius * (
                    0.35 + 0.30 * Hashing.hashToUnitDouble(
                            Hashing.mix(lobeSeed ^ 0x2dc8af1357e41b69L)
                    )
            );

            double radiusScale = 0.45 + 0.25 * Hashing.hashToUnitDouble(
                    Hashing.mix(lobeSeed ^ 0x64a7e9b3d12fc851L)
            );
            double heightScale = 0.45 + 0.35 * Hashing.hashToUnitDouble(
                    Hashing.mix(lobeSeed ^ 0x8a51cf20d76eb349L)
            );
            double aspectScale = 0.75 + 0.25 * Hashing.hashToUnitDouble(
                    Hashing.mix(lobeSeed ^ 0xc52b0d94e1fa6873L)
            );

            lobes.add(new LobeData(
                    Math.cos(angle) * offsetMagnitude,
                    Math.sin(angle) * offsetMagnitude,
                    radiusScale,
                    heightScale,
                    aspectScale
            ));
        }

        return List.copyOf(lobes);
    }

    private List<ConstituentData> generateConstituents(
            PillarData anchor,
            SplittableRandom random
    ) {
        var subdivision = params.subdivision();

        double envelopeRadius = anchor.radius();

        int targetCount = random.nextInt(
                subdivision.minConstituents(),
                subdivision.maxConstituents() + 1
        );

        List<ConstituentData> constituents = new ArrayList<>();

        double separation = random.nextDouble(
                subdivision.minSeparation(),
                subdivision.maxSeparation()
        );

        constituents.add(new ConstituentData(
                0.0,
                0.0,
                envelopeRadius * subdivision.maxRadiusScale(),
                1.0,
                random.nextDouble(
                        1.0, subdivision.maxAspectRatio()
                ),
                random.nextDouble() * Math.PI
        ));

        for (int i = 1; i < targetCount; i++) {
            double radius = envelopeRadius * random.nextDouble(
                    subdivision.minRadiusScale(),
                    subdivision.maxRadiusScale()
            );

            double aspectRatio = random.nextDouble(
                    1.0, subdivision.maxAspectRatio()
            );

            double orientation = random.nextDouble() * Math.PI;

            double heightScale = random.nextDouble(
                    subdivision.minHeightScale(),
                    1.0
            );

            var candidate = new ConstituentData(
                    0.0, 0.0,
                    radius,
                    heightScale,
                    aspectRatio,
                    orientation
            );

            for (int attempt = 0; attempt < 48; attempt++) {
                var parent = constituents.get(
                        random.nextInt(constituents.size())
                );

                double angle = random.nextDouble()
                        * 2.0 * Math.PI;

                double parentRadius =
                        calculateConstituentRadius(parent, angle);

                double candidateRadius =
                        calculateConstituentRadius(
                                candidate, angle + Math.PI
                        );

                double distance =
                        (parentRadius + candidateRadius)
                                * separation;

                double u = parent.localU()
                        + Math.cos(angle) * distance;

                double v = parent.localV()
                        + Math.sin(angle) * distance;

                double envelopeDistance = Math.hypot(
                        u / anchor.aspectRatio(),
                        v
                );

                double supportRadius = radius * aspectRatio;

                if (envelopeDistance + supportRadius
                        > envelopeRadius
                        * subdivision.envelopeExpansion()) {
                    continue;
                }

                if (!hasConstituentClearance(
                        u, v, candidate, constituents
                )) {
                    continue;
                }

                constituents.add(new ConstituentData(
                        u,
                        v,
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

    private boolean hasConstituentClearance(
            double u,
            double v,
            ConstituentData candidate,
            List<ConstituentData> constituents
    ) {
        for (var other : constituents) {
            double du = u - other.localU();
            double dv = v - other.localV();

            double direction = Math.atan2(dv, du);

            double otherRadius = calculateConstituentRadius(
                    other, direction
            );

            double candidateRadius = calculateConstituentRadius(
                    candidate, direction + Math.PI
            );

            double minimumDistance =
                    (otherRadius + candidateRadius) * 0.70;

            if (du * du + dv * dv
                    < minimumDistance * minimumDistance) {
                return false;
            }
        }

        return true;
    }

    private List<PillarData> generateCellPillars(CellKey key) {
        var pillarParams = params.pillar();
        var regionParams = params.region();

        List<PillarData> result = new ArrayList<>();

        for (int i = 0; i < regionParams.pointsPerCell(); i++) {
            var point = pillars.getFeaturePoint(key.x(), key.z(), i);

            // regional retention
            double probability = sampleDistributionDensity(point.x(), point.z());

            long retentionHash = Hashing.mix(
                    point.seed() ^ 0x8cb92ba72f3d8dd7L
            );

            if (Hashing.hashToUnitDouble(retentionHash) >= probability) {
                continue;
            }

            // deterministic pillar attr
            long radiusHash = Hashing.mix(point.seed() ^ 0xd6e8feb86659fd93L);
            long aspectHash = Hashing.mix(point.seed() ^ 0x94d049bb133111ebL);
            long orientationHash = Hashing.mix(point.seed() ^ 0xdb4f0b9175ae2165L);

            double radiusPrimary = Hashing.hashToUnitDouble(radiusHash);
            double summitPrimary = Hashing.hashToSignedDouble(point.seed());
            double aspectScale = Hashing.hashToUnitDouble(aspectHash);
            double orientationScale = Hashing.hashToUnitDouble(orientationHash);

            double nominalSummitHeight = pillarParams.height() + pillarParams.heightRange() * summitPrimary;

            double foundationHeight = sampleGroundHeight(point.x(), point.z());

            double nominalPillarHeight = Math.max(0.0, nominalSummitHeight - foundationHeight);

            double slenderness = pillarParams.minSlenderness()
                    + radiusPrimary * (pillarParams.maxSlenderness()
                    - pillarParams.minSlenderness());

            double nominalRadius = Math.max(pillarParams.minimumRadius(), nominalPillarHeight / (2.0 * slenderness));

            double aspectRatio = pillarParams.minAspectRatio()
                    + aspectScale * (pillarParams.maxAspectRatio()
                    - pillarParams.minAspectRatio());

            double orientation = orientationScale * Math.PI;

            List<LobeData> lobes = generateLobes(
                    point.seed(),
                    nominalRadius,
                    foundationHeight,
                    nominalSummitHeight
            );

            double supportRadius = nominalRadius * aspectRatio;

            for (var lobe : lobes) {
                double offsetDistance = Math.hypot(lobe.localU(), lobe.localV());

                double lobeRadius = nominalRadius * lobe.radiusScale();

                double lobeAspect = Math.clamp(
                        aspectRatio * lobe.aspectScale(),
                        1.0, pillarParams.maxAspectRatio()
                );

                supportRadius = Math.max(supportRadius, offsetDistance + lobeRadius * lobeAspect);
            }

            List<FractureData> fractures = generateFractures(
                    point.seed(),
                    nominalRadius,
                    foundationHeight,
                    nominalSummitHeight,
                    aspectRatio,
                    orientation
            );

            var anchor = new PillarData(
                    point.x(),
                    point.z(),
                    nominalSummitHeight,
                    nominalRadius,
                    aspectRatio,
                    Math.sin(orientation),
                    Math.cos(orientation),
                    lobes,
                    fractures,
                    foundationHeight,
                    supportRadius
            );

            result.addAll(subdivideFormation(anchor, point.seed()));

            result.addAll(generateCompanions(anchor, point.seed()));
        }

        return List.copyOf(result);
    }

    private List<PillarData> generateNeighborhood(CellKey key) {
        List<PillarData> list = new ArrayList<>();
        for (int i = key.x() - cellSearchRadius; i <= key.x() + cellSearchRadius; i++) {
            for (int j = key.z() - cellSearchRadius; j <= key.z() + cellSearchRadius; j++) {
                List<PillarData> cellPillars = pillarCache.get(
                        new CellKey(i, j),
                        this::generateCellPillars
                );
                list.addAll(cellPillars);
            }
        }

        return List.copyOf(list);
    }

    private List<FractureData> generateFractures(
            long seed,
            double radius,
            double foundationHeight,
            double summitHeight,
            double aspectRatio,
            double orientation
    ) {
        List<FractureData> fractures = new ArrayList<>();

        double height = summitHeight - foundationHeight;

        if (height <= 0.0) {
            return List.of();
        }

        int fractureCount = 3;

        for (int i = 0; i < fractureCount; i++) {
            long fractureSeed = Hashing.mix(seed ^ (i + 1L));

            double directionPrimary = Hashing.hashToUnitDouble(
                    Hashing.mix(fractureSeed ^ 0x8cb92ba72f3d8dd7L)
            );
            double heightPrimary = Hashing.hashToUnitDouble(
                    Hashing.mix(fractureSeed ^ 0xd6e8feb86659fd93L)
            );
            double depthPrimary = Hashing.hashToUnitDouble(
                    Hashing.mix(fractureSeed ^ 0x94d049bb133111ebL)
            );
            double lengthPrimary = Hashing.hashToUnitDouble(
                    Hashing.mix(fractureSeed ^ 0xdb4f0b9175ae2165L)
            );
            double slopePrimary = Hashing.hashToSignedDouble(
                    Hashing.mix(fractureSeed ^ 0xa24baed4963ee407L)
            );

            double angle = directionPrimary * 2.0 * Math.PI;

            double relativeAngle = angle - orientation;

            double c = Math.cos(relativeAngle);
            double s = Math.sin(relativeAngle);

            double directionalRadius = radius * Math.hypot(aspectRatio * c, s);

            double startHeight = foundationHeight + height * (0.15 + 0.65 * heightPrimary);

            double depthFraction = depthPrimary < 0.5
                    ? 0.03 + 0.10 * depthPrimary
                    : 0.08 + 0.08 * (depthPrimary - 0.5);

            double depth = directionalRadius * depthFraction;

            double recoveryLength = height * (1.20 + 0.80 * lengthPrimary);

            double shoulderAngle = Math.toRadians(10.0) * slopePrimary * slopePrimary * slopePrimary;

            double shoulderSlope = Math.tan(shoulderAngle);

            fractures.add(new FractureData(
                    Math.sin(angle),
                    Math.cos(angle),
                    startHeight,
                    directionalRadius,
                    depth,
                    recoveryLength,
                    shoulderSlope
            ));
        }

        return List.copyOf(fractures);
    }

    private List<PillarData> generateCompanions(PillarData anchor, long seed) {
        var companion = params.companion();

        var random = new SplittableRandom(Hashing.mix(seed ^ 0x6a09e667f3bcc909L));

        if (random.nextDouble() >= companion.generationChance()) {
            return List.of();
        }

        List<PillarData> result = new ArrayList<>();

        int candidateCount = random.nextInt(1, companion.maxCandidates() + 1);

        double groupDirection = random.nextDouble() * 2.0 * Math.PI;

        double angularSpread = Math.toRadians(100.0 + 120.0 * random.nextDouble());

        for (int i = 0; i < candidateCount; i++) {
            double radius = companion.minRadius()
                    + random.nextDouble()
                    * (companion.maxRadius() - companion.minRadius());

            double height = companion.minHeight()
                    + random.nextDouble()
                    * (companion.maxHeight() - companion.minHeight());

            double u = random.nextDouble();
            double slendernessLimit = companion.minSlendernessLimit()
                    + u * u * (companion.maxSlendernessLimit() - companion.minSlendernessLimit());

            radius = Math.max(radius, height / (2.0 * slendernessLimit));

            double aspectRatio = 1.0 + random.nextDouble()
                    * (companion.maxAspectRatio() - 1.0);

            double orientation = random.nextDouble() * Math.PI;

            double supportRadius = radius * aspectRatio;

            for (int attempt = 0; attempt < 4; attempt++) {
                double direction = groupDirection
                        + (random.nextDouble() - 0.5)
                        * angularSpread;

                double anchorExtent = calculateFormationExtent(anchor, direction);

                double gap = companion.minGap()
                        + random.nextDouble()
                        * (companion.maxGap() - companion.minGap());

                double offset = anchorExtent * 0.85 + supportRadius + gap;

                double x = anchor.x() + Math.cos(direction) * offset;
                double z = anchor.z() + Math.sin(direction) * offset;

                if (!hasCompanionClearance(x, z, supportRadius, result)) {
                    continue;
                }

                if (random.nextDouble() >= sampleDistributionDensity(x, z)) {
                    break;
                }

                double foundationHeight = sampleGroundHeight(x, z);

                result.add(new PillarData(
                        x,
                        z,
                        foundationHeight + height,
                        radius,
                        aspectRatio,
                        Math.sin(orientation),
                        Math.cos(orientation),
                        List.of(),
                        List.of(),
                        foundationHeight,
                        supportRadius
                ));

                break;
            }
        }

        return List.copyOf(result);
    }

    private boolean hasCompanionClearance(
            double x,
            double z,
            double supportRadius,
            List<PillarData> companions
    ) {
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

    private List<PillarData> subdivideFormation(PillarData anchor, long seed) {
        var random = new SplittableRandom(Hashing.mix(seed ^ 0x3c6ef372fe94f82bL));

        if (random.nextDouble() >= calculateSubdivisionProbability(anchor.radius())) {
            return List.of(anchor);
        }

        var constituents = generateConstituents(anchor, random);

        if (constituents.size() < params.subdivision().minConstituents()) {
            return List.of(anchor);
        }

        List<PillarData> result = new ArrayList<>();

        double anchorHeight = anchor.nominalSummitHeight() - anchor.foundationHeight();

        for (var constituent : constituents) {
            double u = constituent.localU();
            double v = constituent.localV();

            double x = anchor.x()
                    + u * anchor.cosOrientation()
                    - v * anchor.sinOrientation();

            double z = anchor.z()
                    + u * anchor.sinOrientation()
                    + v * anchor.cosOrientation();

            double foundationHeight = sampleGroundHeight(x, z);

            double summitHeight = anchor.foundationHeight() + anchorHeight * constituent.heightScale();

            double radius = constituent.radius();
            double aspectRatio = constituent.aspectRatio();

            double orientation = Math.atan2(
                    anchor.sinOrientation(),
                    anchor.cosOrientation()
            ) + constituent.orientation();

            result.add(new PillarData(
                    x,
                    z,
                    summitHeight,
                    radius,
                    aspectRatio,
                    Math.sin(orientation),
                    Math.cos(orientation),
                    List.of(),
                    List.of(),
                    foundationHeight,
                    radius * aspectRatio
            ));
        }

        return List.copyOf(result);
    }

    private double calculateMaxRadius() {
        double maxSummitHeight = params.pillar().height() + params.pillar().heightRange();
        double minFoundationHeight = params.ground().baseHeight() - params.ground().amplitude();
        double maxPillarHeight = Math.max(0, maxSummitHeight - minFoundationHeight);
        double maxPillarRadius = Math.max(
                params.pillar().minimumRadius(),
                maxPillarHeight / (2.0 * params.pillar().minSlenderness())
        );
        double maxCliffRadius = Math.min(maxPillarRadius, params.cliff().radiusCap());

        double maxAspect = params.pillar().maxAspectRatio();

        double maxCoreSupport = maxPillarRadius * maxAspect;

        double maxLobeSupport = maxPillarRadius * 0.65
                + maxPillarRadius * 0.70 * maxAspect;

        double maxSupportRadius = Math.max(
                maxCoreSupport,
                maxLobeSupport
        );

        double maxAnchorExtent = maxSupportRadius
                + maxAspect * (
                    maxCliffRadius * (
                            params.cliff().variationAmplitude()
                            + params.cliff().detailAmplitude()
                    )
                    + params.pillar().baseWidening()
                );

        double maxCompanionExtent = Math.max(
                params.companion().maxRadius(),
                params.companion().maxHeight() / (2.0 * params.companion().minSlendernessLimit())
        );


        double maxSubdivisionExtent = maxAnchorExtent
                * Math.max(
                1.0,
                params.subdivision().envelopeExpansion()
        );

        return Math.max(
                maxSubdivisionExtent,
                maxAnchorExtent
                        + 2 * maxCompanionExtent
                        + params.companion().maxGap()
        );
    }

    private double calculateMassExtent(
            double radius,
            double aspectRatio,
            double localCos,
            double localSin
    ) {
        double cliffRadius = Math.min(radius, params.cliff().radiusCap());

        double expandedRadius = radius + cliffRadius *
                (params.cliff().variationAmplitude() + params.cliff().detailAmplitude())
                + params.pillar().baseWidening();

        return expandedRadius * Math.hypot(aspectRatio * localCos, localSin);
    }

    private double calculateFormationExtent(PillarData pillar, double direction) {
        double c = Math.cos(direction);
        double s = Math.sin(direction);

        double localCos = c * pillar.cosOrientation()
                + s * pillar.sinOrientation();

        double localSin = -c * pillar.sinOrientation()
                + s * pillar.cosOrientation();

        double extent = calculateMassExtent(
                pillar.radius(),
                pillar.aspectRatio(),
                localCos,
                localSin
        );

        for (var lobe : pillar.lobes()) {
            double offset = lobe.localU() * localCos + lobe.localV() * localSin;

            double lobeRadius = pillar.radius() * lobe.radiusScale();

            double lobeAspect = Math.clamp(
                    pillar.aspectRatio() * lobe.aspectScale(),
                    1.0,
                    params.pillar().maxAspectRatio()
            );

            double lobeExtent = offset + calculateMassExtent(
                    lobeRadius,
                    lobeAspect,
                    localCos,
                    localSin
            );

            extent = Math.max(extent, lobeExtent);
        }

        return extent;
    }

    private double calculateConstituentRadius(ConstituentData constituent, double direction) {
        double angle = direction - constituent.orientation();

        return constituent.radius() / Math.hypot(
                Math.cos(angle) / constituent.aspectRatio(),
                Math.sin(angle)
        );
    }

    private double calculateSubdivisionProbability(double radius) {
        var subdivision = params.subdivision();

        double eligibility = Math.clamp(
                (radius - subdivision.minEligibleRadius()) / (subdivision.fullEligibilityRadius()
                        - subdivision.minEligibleRadius()),
                0.0, 1.0
        );

        return eligibility * subdivision.maxGenerationChance();
    }

    // benchmark
    public void benchmark() {
        final int warmupRounds = 3;
        final int measurementRounds = 5;
        final int chunksPerAxis = 8;
        final int chunkCount = chunksPerAxis * chunksPerAxis;
        final int samplesPerChunk = 5 * 5 * 97;
        double checksum = 0.0;

        System.out.println("===== KARST BENCHMARK =====");
        System.out.println("Warming up JVM...");
        for (int i = 0; i < warmupRounds; i++) {
            checksum += benchmarkDensityGrid(chunksPerAxis);
        }

        double totalMs = 0.0;
        double bestMs = Double.POSITIVE_INFINITY;
        for (int i = 0; i < measurementRounds; i++) {
            long start = System.nanoTime();
            checksum += benchmarkDensityGrid(chunksPerAxis);
            long end = System.nanoTime();
            double elapsedMs = (end - start) / 1_000_000.0;
            totalMs += elapsedMs;
            bestMs = Math.min(bestMs, elapsedMs);
            System.out.printf("Round %d: %.2f ms (%.2f ms/chunk)%n",
                    i + 1, elapsedMs, elapsedMs / chunkCount);
        }

        double averageMs = totalMs / measurementRounds;
        System.out.println("===== RESULTS =====");
        System.out.printf("Average: %.2f ms%n", averageMs);
        System.out.printf("Best: %.2f ms%n", bestMs);
        System.out.printf("Average per chunk: %.2f ms%n", averageMs / chunkCount);
        System.out.printf("Density samples/sec: %.0f%n",
                chunkCount * samplesPerChunk * 1000.0 / averageMs);
        System.out.printf("Checksum: %.6f%n", checksum);
        System.out.println("===================");
    }

    private double benchmarkDensityGrid(int chunksPerAxis) {
        double checksum = 0.0;
        for (int chunkX = 0; chunkX < chunksPerAxis; chunkX++) {
            for (int chunkZ = 0; chunkZ < chunksPerAxis; chunkZ++) {
                int originX = chunkX * 16;
                int originZ = chunkZ * 16;
                for (int x = 0; x <= 16; x += 4) {
                    for (int z = 0; z <= 16; z += 4) {
                        for (int y = -64; y <= 320; y += 4) {
                            checksum += sampleDensity(originX + x, y, originZ + z);
                        }
                    }
                }
            }
        }
        return checksum;
    }
}
