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

public class KarstTerrainProfile implements TerrainProfile {

    private final KarstParameters params;

    private final CellularPointSampler pillars;

    private final NoiseSampler2D ground;
    private final NoiseSampler2D warpX;
    private final NoiseSampler2D warpZ;
    private final NoiseSampler2D summitSecondary;
    private final NoiseSampler2D region;
    private final NoiseSampler2D foundationRidges;

    private final NoiseSampler3D cliffVariation;
    private final NoiseSampler3D cliffDetail;
    private final NoiseSampler3D bendX;
    private final NoiseSampler3D bendZ;

    private final double maxRadius;

    private record CellKey(int x, int z) {}
    private record PillarData(
            double x,
            double z,
            double nominalSummitHeight,
            double radius,
            double aspectRatio,
            double sinOrientation,
            double cosOrientation
    ) {}
    private final Cache<CellKey, List<PillarData>> pillarCache;

    public KarstTerrainProfile(NoiseFactory noiseFactory, KarstParameters params) {
        this.params = params;
        this.maxRadius = calculateMaxRadius();
        this.pillarCache = Caffeine.newBuilder().maximumSize(4096).build();

        this.pillars = noiseFactory.createCellular("karst/pillars", params.pillar().cellSize());

        // 2d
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

        // 3d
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

        benchmark(); // temporary
    }

    // ---------- ACTUAL SAMPLING ---------- //

    @Override
    public double sampleDensity(double x, double y, double z) {

        // ----- constants ----- //
        // pillar presence
        double densityThreshold = params.region().densityThreshold();
        int pointsPerCell = params.region().pointsPerCell();

        // pillar geometry
        double minimumRadius = params.pillar().minimumRadius();
        double radiusHeightScale = params.pillar().radiusHeightScale();
        double radiusRange = params.pillar().radiusRange();
        double aspectMin = params.pillar().minAspectRatio();
        double aspectMax = params.pillar().maxAspectRatio();

        // domain warping
        double warpAmplitude = params.warp().warpAmplitude();

        // summit elevation
        double pillarHeight = params.pillar().height();
        double pillarRange = params.pillar().heightRange();
        double summitDetailAmplitude = params.summit().detailAmplitude();

        // base tapering
        double baseWidening = params.pillar().baseWidening();
        double baseTaperHeight = params.pillar().baseTaperHeight();

        // cliff variation
        double cliffHorizontalScale = params.cliff().variationHorizontalScale();
        double cliffVerticalScale = params.cliff().variationVerticalScale();
        double cliffAmplitude = params.cliff().variationAmplitude();

        // cliff detail
        double cliffDetailHorizontalScale = params.cliff().detailHorizontalScale();
        double cliffDetailVerticalScale = params.cliff().detailVerticalScale();
        double cliffDetailAmplitude = params.cliff().detailAmplitude();

        // pillar bending
        double bendAmplitude = params.warp().bendAmplitude();

        // ----- equations ----- //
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

        var nearbyPillars = getNearbyPillars(warpedX, warpedZ);

        // ground
        double groundHeight = sampleGroundHeight(x, z);
        double groundDensity = groundHeight - y;

        // cliff variation
        double radiusVariation = cliffAmplitude * cliffVariation.sample(
                x * cliffHorizontalScale,
                y * cliffVerticalScale,
                z * cliffHorizontalScale);
        double radiusDetail = cliffDetailAmplitude * cliffDetail.sample(
                x * cliffDetailHorizontalScale,
                y * cliffDetailVerticalScale,
                z * cliffDetailHorizontalScale);

        double radiusCliffVariation = radiusVariation + radiusDetail;

        // summit elevation
        double summitDetail = summitDetailAmplitude * summitSecondary.sample(warpedX, warpedZ);

        // base widening
        double heightAboveGround = y - groundHeight;
        double normalizedHeight = heightAboveGround / baseTaperHeight;
        double wideningFactor = Math.clamp(1.0 - normalizedHeight, 0.0, 1.0);

        // density intersection
        double baseRadiusAddition = baseWidening * wideningFactor * wideningFactor;

        double finalDensity = groundDensity;


        // loop through each pillar
        for (var pillar : nearbyPillars) {
            double summitHeight = pillar.nominalSummitHeight() + summitDetail;

            double pillarDensity = samplePillarDensity(
                    pillar,
                    warped,
                    groundHeight,
                    summitHeight,
                    radiusCliffVariation,
                    baseRadiusAddition
            );

            finalDensity = Math.max(finalDensity, pillarDensity);
        }

        return finalDensity;
    }

    // ---------- --------------- ---------- //

    // helpers
    private double samplePillarDensity(
            PillarData pillar,
            DomainWarp.Point3D warped,
            double groundHeight,
            double summitHeight,
            double radiusCliffVariation,
            double baseRadiusAddition
    ) {
        double upwardTaper = params.pillar().upwardTaper();
        double edgeLoss = params.summit().edgeLoss();
        double roundingExponent = params.summit().roundingExponent();

        double pillarRadius = pillar.radius();
        double aspectRatio = pillar.aspectRatio();
        double cosOrientation = pillar.cosOrientation();
        double sinOrientation = pillar.sinOrientation();
        double centerX = pillar.x();
        double centerZ = pillar.z();

        double d_x = warped.x() - centerX;
        double d_z = warped.z() - centerZ;

        double u = d_x * cosOrientation + d_z * sinOrientation;
        double v = -d_x * sinOrientation + d_z * cosOrientation;

        double distance = Math.hypot(u / aspectRatio, v);

        // upward tapering
        double pillarLength = Math.max(1.0, summitHeight - groundHeight);
        double relativeHeight = (warped.y() - groundHeight) / pillarLength;
        double taperFactor = Math.clamp(relativeHeight, 0.0, 1.0);

        double taperedRadius = pillarRadius * (1.0 - upwardTaper * taperFactor);

        // horizontal density
        double effectiveRadius = taperedRadius
                + radiusCliffVariation * pillarRadius
                + baseRadiusAddition;

        double horizontalDensity = effectiveRadius - distance;

        // summit rounding
        double normalizedDistance = Math.min(1.0, distance / pillarRadius);

        double roundedSummit = summitHeight
                - edgeLoss * Math.pow(normalizedDistance, roundingExponent);

        // vertical density
        double verticalDensity = roundedSummit - warped.y();

        return Math.min(horizontalDensity, verticalDensity);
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
        double groundRidge = ridgeAmplitude * smoothstep * (ridgeNoise + 1) / 2;

        return groundBaseHeight + groundRidge + groundAmplitude * ground.sample(x, z) + foundationAmplitude * smoothstep;
    }

    // optimization helpers
    private List<PillarData> generateCellPillars(CellKey key) {
        var pillarParams = params.pillar();
        var regionParams = params.region();

        List<PillarData> result = new ArrayList<>();

        double threshold = regionParams.densityThreshold();

        for (int i = 0; i < regionParams.pointsPerCell(); i++) {
            var point = pillars.getFeaturePoint(key.x(), key.z(), i);

            // retention probability
            double probability = Math.clamp(
                    (region.sample(point.x(), point.z()) - threshold) / (1.0 - threshold),
                    0.0, 1.0
            );

            long retentionHash = Hashing.mix(
                    point.seed() ^ 0x8cb92ba72f3d8dd7L
            );

            if (Hashing.hashToUnitDouble(retentionHash) >= probability) {
                continue;
            }

            // deterministic pillar attributes
            long radiusHash = Hashing.mix(point.seed() ^ 0xd6e8feb86659fd93L);
            long aspectHash = Hashing.mix(point.seed() ^ 0x94d049bb133111ebL);
            long orientationHash = Hashing.mix(point.seed() ^ 0xdb4f0b9175ae2165L);

            double radiusPrimary = Hashing.hashToUnitDouble(radiusHash);
            double summitPrimary = Hashing.hashToSignedDouble(point.seed());
            double aspectScale = Hashing.hashToUnitDouble(aspectHash);
            double orientationScale = Hashing.hashToUnitDouble(orientationHash);

            // pillar height and radius
            double nominalSummitHeight = pillarParams.height() + pillarParams.heightRange() * summitPrimary;

            double foundationHeight = sampleGroundHeight(point.x(), point.z());

            double nominalPillarHeight = Math.max(0.0, nominalSummitHeight - foundationHeight);

            double radius = pillarParams.minimumRadius()
                    + nominalPillarHeight * pillarParams.radiusHeightScale()
                    + radiusPrimary * pillarParams.radiusRange();

            // pillar shape and orientation
            double aspectRatio = pillarParams.minAspectRatio()
                    + aspectScale * (pillarParams.maxAspectRatio()
                    - pillarParams.minAspectRatio());

            double orientation = orientationScale * Math.PI;

            result.add(new PillarData(
                    point.x(),
                    point.z(),
                    nominalSummitHeight,
                    radius,
                    aspectRatio,
                    Math.sin(orientation),
                    Math.cos(orientation)
            ));
        }

        return List.copyOf(result);
    }

    private List<PillarData> getNearbyPillars(double x, double z) {
        double cellSize = params.pillar().cellSize();

        int cellX = (int) Math.floor(x / cellSize);
        int cellZ = (int) Math.floor(z / cellSize);

        int searchRadius = (int) Math.ceil(maxRadius / cellSize);

        List<PillarData> list = new ArrayList<>();

        for (int i = cellX - searchRadius; i <= cellX + searchRadius; i++) {
            for (int j = cellZ - searchRadius; j <= cellZ + searchRadius; j++) {
                List<PillarData> cellPillars = pillarCache.get(
                        new CellKey(i, j),
                        this::generateCellPillars
                );
                list.addAll(cellPillars);
            }
        }

        return list;
    }

    private double calculateMaxRadius() {
        double maxSummitHeight = params.pillar().height() + params.pillar().heightRange();
        double minFoundationHeight = params.ground().baseHeight() - params.ground().amplitude();
        double maxPillarHeight = Math.max(0, maxSummitHeight - minFoundationHeight);
        double maxPillarRadius = params.pillar().minimumRadius()
                + maxPillarHeight * params.pillar().radiusHeightScale()
                + params.pillar().radiusRange();

        return (maxPillarRadius
                * (1.0 + params.cliff().variationAmplitude() + params.cliff().detailAmplitude())
                + params.pillar().baseWidening()) * params.pillar().maxAspectRatio();
    }

    // benchmarking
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
