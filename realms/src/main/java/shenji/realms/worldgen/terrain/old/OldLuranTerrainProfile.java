package shenji.realms.worldgen.terrain.old;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import shenji.realms.internal.fastnoiselite.FastNoiseLite;
import shenji.realms.worldgen.noise.*;
import shenji.realms.worldgen.noise.util.DomainWarp;
import shenji.realms.worldgen.noise.util.Hashing;
import shenji.realms.worldgen.terrain.TerrainProfile;
import shenji.realms.worldgen.terrain.TerrainVolume;
import shenji.realms.worldgen.terrain.VolumeClassification;
import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;

public class OldLuranTerrainProfile implements TerrainProfile {

    // ----- fields ----- //

    // config
    private final OldLuranParameters params;

    // caching
    private final LoadingCache<CellKey, List<RemnantData>> remnantCache;
    private final int remnantSearchRadius;

    // bounds
    private final double maxTerrainHeight;
    private final double minTerrainHeight;

    // macro
    private final NoiseSampler2D macroElevation;
    private final CellularPointSampler remnants;

    // fractures
    private final NoiseSampler2D fractures;
    private final NoiseSampler3D fractureWarpX;
    private final NoiseSampler3D fractureWarpZ;

    private final NonuniformCellularSampler secondaryFractures;
    private final NoiseSampler2D secondaryFractureDepth;

    // erosion
    private final NoiseSampler2D regionalErosion;
    private final NoiseSampler2D summitErosion;
    private final NoiseSampler2D formationErosion;

    // ----- data models ----- //
    private record CellKey(int x, int z) {}
    private record Envelope(double upperHeight, double lowerHeight) {}
    private record RemnantCenter(double x, double z, long seed) {}
    private record RemnantData(
            double x,
            double z,
            double radius,
            double summitHeight,
            double foundationHeight,
            double aspectRatio,
            double sinOrientation,
            double cosOrientation
    ) {}

    public OldLuranTerrainProfile(NoiseFactory noiseFactory, OldLuranParameters params) {

        this.params = params;

        this.remnantCache = Caffeine.newBuilder().maximumSize(4096).build(this::generateCellRemnants);
        this.remnantSearchRadius = (int) Math.ceil(params.remnant().maxRadius() / params.remnant().cellSize());

        this.maxTerrainHeight = calculateMaxTerrainHeight();
        this.minTerrainHeight = calculateMinTerrainHeight();

        this.macroElevation = noiseFactory.create2D("luran/elevation_macro", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.envelope().macroFrequency());
        });
        this.remnants = noiseFactory.createCellular("luran/remnants", params.remnant().cellSize());

        this.fractures = noiseFactory.create2D("luran/fractures", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance2Sub);
            noise.SetFrequency((float) (1.0 / params.fracture().cellScale()));
        });
        this.fractureWarpX = noiseFactory.create3D("luran/fracture_warp_x", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.fracture().fractureWarpFrequency());
        });
        this.fractureWarpZ = noiseFactory.create3D("luran/fracture_warp_z", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.fracture().fractureWarpFrequency());
        });
        this.secondaryFractures = noiseFactory.createNonuniformCellular("luran/fractures_secondary", params.secondaryFracture().cellScale());
        this.secondaryFractureDepth = noiseFactory.create2D("luran/fractures_secondary_depth", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.secondaryFracture().depthFrequency());
        });

        this.regionalErosion = noiseFactory.create2D("luran/erosion_regional", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.erosion().regionalFrequency());
        });
        this.summitErosion = noiseFactory.create2D("luran/erosion_summit", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            noise.SetFrequency(params.erosion().summitFrequency());
        });
        this.formationErosion = noiseFactory.create2D("luran/fractures", noise -> {
            noise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
            noise.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.Euclidean);
            noise.SetCellularReturnType(FastNoiseLite.CellularReturnType.CellValue);
            noise.SetFrequency((float) (1.0 / params.fracture().cellScale()));
        });
    }

    @Override
    public VolumeClassification classifyVolume(TerrainVolume terrainVolume) {
        if (terrainVolume.minY() > maxTerrainHeight) {
            return VolumeClassification.EMPTY;
        }

        else if (terrainVolume.maxY() < minTerrainHeight) {
            return VolumeClassification.SOLID;
        }

        else return VolumeClassification.UNKNOWN;
    }

    @Override
    public double sampleDensity(double x, double y, double z) {
        double massifDensity = sampleMassifDensity(x, y, z);
        // double remnantDensity = sampleRemnantField(x, y, z);

        // return Math.max(massifDensity, remnantDensity);
        return massifDensity;
    }

    // ----- envelope ----- //
    private Envelope sampleEnvelope(double x, double  z) {
        double baseUpperHeight = params.envelope().upperHeight();
        double baseLowerHeight = params.envelope().lowerHeight();
        double upperAmp = params.envelope().upperAmplitude();
        double lowerAmp = params.envelope().lowerAmplitude();


        double macroElevationValue = Math.clamp(macroElevation.sample(x, z), -1.0, 1.0);

        double upperHeight = baseUpperHeight + upperAmp * macroElevationValue;
        double lowerHeight = baseLowerHeight + lowerAmp * macroElevationValue;

        return new Envelope(upperHeight, lowerHeight);
    }

    // ----- warp ----- //
    private DomainWarp.Point2D warpFractureCoordinates(double x, double z, double heightAboveFoundation) {
        double fractureWarpAmp = params.fracture().fractureWarpAmplitude();
        double warpVerticalScale = params.fracture().warpVerticalScale();

        double scaledY = Math.max(0.0, heightAboveFoundation) * warpVerticalScale;

        return DomainWarp.warp(
                new DomainWarp.Point2D(x, z),
                (sx, sz) -> fractureWarpAmp * sampleFacetedNoise(fractureWarpX, sx, scaledY, sz),
                (sx, sz) -> fractureWarpAmp * sampleFacetedNoise(fractureWarpZ, sx, scaledY, sz)
        );
    }

    private double sampleFacetedNoise(NoiseSampler3D sampler, double x, double y, double z) {
        double warpGridSize = params.fracture().warpGridSize();

        double originX = Math.floor(x / warpGridSize) * warpGridSize;
        double originZ = Math.floor(z / warpGridSize) * warpGridSize;

        double localX = (x - originX) / warpGridSize;
        double localZ = (z - originZ) / warpGridSize;

        double n00 = sampler.sample(originX, y, originZ);
        double n10 = sampler.sample(originX + warpGridSize, y, originZ);
        double n01 = sampler.sample(originX, y, originZ + warpGridSize);
        double n11 = sampler.sample(originX + warpGridSize, y, originZ + warpGridSize);

        if (localX + localZ <= 1.0) {
            return n00 + localX * (n10 - n00) + localZ * (n01 - n00);
        } else {
            return n11 + (1.0 - localX) * (n01 - n11) + (1.0 - localZ) * (n10 - n11);
        }
    }

    // ----- massif ----- //
    private double sampleMassifDensity(double x, double y, double z) {
        // params
        double regionalAmp = params.erosion().regionalAmplitude();
        double summitAmp = params.erosion().summitAmplitude();
        double formationAmp = params.erosion().formationAmplitude();
        double verticalAmp = params.erosion().verticalAmplitude();

        double fractureWidth = params.fracture().width();
        double floorThreshold = params.fracture().floorThreshold();
        double intactThreshold = params.fracture().intactThreshold();
        double cellScale = params.fracture().cellScale();

        var envelope = sampleEnvelope(x, z);
        double upperHeight = envelope.upperHeight();
        double lowerHeight = envelope.lowerHeight();

        // var warped = warpFractureCoordinates(x, z, y - lowerHeight);
        // var foundationWarped = warpFractureCoordinates(x, z, 0.0);

        // erosion
        double relativeHeight = Math.clamp((y - lowerHeight) / (upperHeight - lowerHeight), 0.0, 1.0);

        double regionalErosionBias = regionalAmp * regionalErosion.sample(x, z);
        double verticalErosionBias = verticalAmp * shapeVerticalErosion(relativeHeight);

        // fracture erosion
        double fractureDistance = fractures.sample(x, z) + 1.0;
        double adjustedDistance = (fractureDistance / fractureWidth) - regionalErosionBias - verticalErosionBias;

        double summitErosionDepth = summitAmp * Math.clamp((summitErosion.sample(x, z) + 1.0) / 2.0, 0.0, 1.0);

        double formationErosionFactor = Math.clamp((formationErosion.sample(x, z) + 1.0) / 2.0, 0.0, 1.0);
        double formationErosionWeight = Math.clamp((regionalErosionBias + floorThreshold) / 0.5, 0.0, 1.0);

        double effectiveUpperHeight = upperHeight - summitErosionDepth - formationAmp * formationErosionFactor * formationErosionWeight;

        // fracture density
        double relativeEnvelopeHeight = (y - lowerHeight) / (effectiveUpperHeight - lowerHeight);
        double requiredFractureDistance = DensityOperations.lerp(floorThreshold, intactThreshold, shapeVerticalErosion(relativeEnvelopeHeight));

        double densityScale = cellScale * fractureWidth * 0.5;
        double fractureDensity = (adjustedDistance - requiredFractureDistance) * densityScale;

        var sample = secondaryFractures.sample(x, z);

        double secondaryFractureDensity = sampleSecondaryFractureDensity(sample, x, y, z, effectiveUpperHeight, lowerHeight);
        double rockDensity = Math.min(fractureDensity, secondaryFractureDensity);

        // density compos
        double upperDensity = sampleSecondarySummitHeight(sample, effectiveUpperHeight, lowerHeight) - y;
        double foundationDensity = lowerHeight - y;

        return Math.max(
                foundationDensity,
                Math.min(upperDensity, rockDensity)
        );
    }

    private double sampleMassifMargin(double x, double z) {
        // params
        double regionalAmp = params.erosion().regionalAmplitude();

        double cellScale = params.fracture().cellScale();
        double fractureWidth = params.fracture().width();
        double floorThreshold = params.fracture().floorThreshold();

        //var warped = warpFractureCoordinates(x, z, 0.0);


        double fractureDistance = fractures.sample(x, z) + 1.0;
        double regionalErosionBias = regionalAmp * regionalErosion.sample(x, z);

        double adjustedFractureDistance = fractureDistance / fractureWidth - regionalErosionBias;

        double densityScale = cellScale * fractureWidth * 0.5;

        return (adjustedFractureDistance - floorThreshold) * densityScale;
    }

    private double shapeVerticalErosion(double relativeHeight) {
        double profileStrength = params.erosion().verticalProfileStrength();

        if (relativeHeight < 0.0 || 1.0 < relativeHeight) {
            return relativeHeight;
        }

        return relativeHeight + profileStrength * relativeHeight * (1.0 - relativeHeight) * (1.0 - 2.0 * relativeHeight);
    }

    // ----- fractures ----- //
    private double sampleSecondaryFractureDensity(
            NonuniformCellularSampler.CellularSample sample,
            double x,
            double y,
            double z,
            double effectiveUpperHeight,
            double lowerHeight
    ) {
        double minDepthFraction = params.secondaryFracture().minDepthFraction();
        double maxDepthFraction = params.secondaryFracture().maxDepthFraction();
        double terminationFraction = params.secondaryFracture().terminationFraction();
        double width = params.secondaryFracture().width();

        double secondaryFractureDepthValue = Math.clamp((secondaryFractureDepth.sample(x, z) + 1.0) / 2.0, 0.0, 1.0);
        double depthFraction = DensityOperations.lerp(minDepthFraction, maxDepthFraction, secondaryFractureDepthValue);

        double fractureDepth = depthFraction * (effectiveUpperHeight - lowerHeight);
        double terminationHeight = effectiveUpperHeight - fractureDepth;

        double fractureDistance = (sample.f2() - sample.f1()) / 2.0;

        double terminationLength = fractureDepth * terminationFraction;
        double openingFactor = Math.clamp((y - terminationHeight) / terminationLength, 0.0, 1.0);

        double effectiveWidth = width * openingFactor;

        double horizontalDensity = fractureDistance - effectiveWidth;
        double verticalDensity = terminationHeight - y;

        return Math.max(horizontalDensity, verticalDensity);
    }

    private double sampleSecondarySummitHeight(NonuniformCellularSampler.CellularSample sample, double effectiveUpperHeight, double lowerHeight) {
        double summitErosionFraction = params.secondaryFracture().summitErosionFraction();
        double summitErosionExponent = params.secondaryFracture().summitErosionExponent();

        long hash = Hashing.mix(sample.nearest().seed() ^ 0x7a3c91e5b82f604dL);
        double u = Hashing.hashToUnitDouble(hash);

        double erosionFactor = summitErosionFraction * Math.pow(u, summitErosionExponent);

        return DensityOperations.lerp(effectiveUpperHeight, lowerHeight, erosionFactor);
    }

    // ----- remnant sampling ----- //
    private double sampleRemnantField(double x, double y, double z) {
        double cellSize = params.remnant().cellSize();

        int cellX = (int) Math.floor(x / cellSize);
        int cellZ = (int) Math.floor(z / cellSize);

        double maxDensity = Double.NEGATIVE_INFINITY;
        for (int dx = -remnantSearchRadius; dx <= remnantSearchRadius; dx++) {
            for (int dz = -remnantSearchRadius; dz <= remnantSearchRadius; dz++) {
                CellKey key = new CellKey(cellX + dx, cellZ + dz);

                List<RemnantData> remnants = remnantCache.get(key);

                for (RemnantData remnant : remnants) {
                    double density = sampleRemnantDensity(remnant, x, y, z);
                    if (density > maxDensity) maxDensity = density;
                }
            }
        }

        return maxDensity;
    }

    private double sampleRemnantDensity(RemnantData remnant, double x, double y, double z) {
        double upwardTaper = params.remnant().upwardTaper();

        double centerX = remnant.x();
        double centerZ = remnant.z();
        double radius = remnant.radius();
        double summitHeight = remnant.summitHeight();
        double foundationHeight = remnant.foundationHeight();
        double aspectRatio = remnant.aspectRatio();
        double sinOri = remnant.sinOrientation();
        double cosOri = remnant.cosOrientation();

        double dx = x - centerX;
        double dz = z - centerZ;

        double localX = dx * cosOri + dz * sinOri;
        double localZ = -dx * sinOri + dz * cosOri;

        double relativeHeight = Math.clamp((y - foundationHeight) / (summitHeight - foundationHeight), 0.0, 1.0);
        double effectiveRadius = radius * (1 - upwardTaper * relativeHeight);

        double horizontalDensity = effectiveRadius - Math.hypot(localX, aspectRatio * localZ);
        double verticalDensity = summitHeight - y;

        return Math.min(horizontalDensity, verticalDensity);
    }

    // ----- remnant gen ----- //

    private List<RemnantData> generateCellRemnants(CellKey cellKey) {

        List<RemnantData> result = new ArrayList<>();
        List<RemnantCenter> centers = generateRemnantCenters(cellKey);

        for (var center : centers) {
            result.add(generateRemnant(center));
        }

        return List.copyOf(result);
    }

    private List<RemnantCenter> generateRemnantCenters(CellKey cellKey) {
        int cellPoints = params.remnant().pointsPerCell();

        List<RemnantCenter> result = new ArrayList<>();

        for (int i = 0; i < cellPoints; i++) {
            var point = remnants.getFeaturePoint(cellKey.x(), cellKey.z(), i);

            // regional retention
            double probability = sampleRemnantRetentionProbability(point.x(), point.z());
            long retentionHash = Hashing.mix(point.seed() ^ 0x8cb92ba72f3d8dd7L);

            if (Hashing.hashToUnitDouble(retentionHash) >= probability) {
                continue;
            }

            var remnant = new RemnantCenter(point.x(), point.z(), point.seed());
            result.add(remnant);
        }

        return List.copyOf(result);
    }

    private double sampleRemnantRetentionProbability(double x, double z) {
        double preferredMargin = params.remnant().preferredMargin();
        double marginRange = params.remnant().marginRange();
        double generationChance = params.remnant().generationChance();

        double margin = sampleMassifMargin(x, z);
        double deviation = Math.abs(margin - preferredMargin);

        double retentionFactor = Math.clamp(1.0 - deviation / marginRange, 0.0, 1.0);

        return generationChance * retentionFactor;
    }

    private RemnantData generateRemnant(RemnantCenter center) {
        double minRadius = params.remnant().minRadius();
        double maxRadius = params.remnant().maxRadius();
        double minHeightFraction = params.remnant().minHeightFraction();
        double maxHeightFraction = params.remnant().maxHeightFraction();
        double marginRange = params.remnant().marginRange();
        double detachedMaxRadius = params.remnant().detachedMaxRadius();
        double minAspectRatio = params.remnant().minAspectRatio();
        double maxAspectRatio = params.remnant().maxAspectRatio();

        double centerX = center.x();
        double centerZ = center.z();

        Envelope envelope = sampleEnvelope(centerX, centerZ);

        double massifMargin = sampleMassifMargin(centerX, centerZ);
        double attachmentFactor = Math.clamp(1.0 + massifMargin / marginRange, 0.0, 1.0);

        double localMaxRadius = DensityOperations.lerp(detachedMaxRadius, maxRadius, attachmentFactor);

        long radiusHash = Hashing.mix(center.seed() ^ 0x2d5a264f61a7293eL);
        long heightFractionHash = Hashing.mix(center.seed() ^ 0xbdef4d72a7b0419bL);
        long aspectHash = Hashing.mix(center.seed() ^ 0xbb09bab1a8148cadL);
        long orientationHash = Hashing.mix(center.seed() ^ 0xc0a6e1edac8078baL);

        double radius = DensityOperations.lerp(minRadius, localMaxRadius, Hashing.hashToUnitDouble(radiusHash));
        double heightFraction = DensityOperations.lerp(minHeightFraction, maxHeightFraction, Hashing.hashToUnitDouble(heightFractionHash));
        double aspectRatio = DensityOperations.lerp(minAspectRatio, maxAspectRatio, Hashing.hashToUnitDouble(aspectHash));
        double orientation = DensityOperations.lerp(0.0, 2 * Math.PI, Hashing.hashToUnitDouble(orientationHash));

        double summitElevation = DensityOperations.lerp(envelope.lowerHeight(), envelope.upperHeight(), heightFraction);

        return new RemnantData(
                centerX,
                centerZ,
                radius,
                summitElevation,
                envelope.lowerHeight(),
                aspectRatio,
                Math.sin(orientation),
                Math.cos(orientation)
        );
    }

    // ----- bounds ----- //
    private double calculateMaxTerrainHeight() {
        double baseUpperHeight = params.envelope().upperHeight();
        double upperAmp = params.envelope().upperAmplitude();

        return baseUpperHeight + upperAmp;
    }
    private double calculateMinTerrainHeight() {
        double baseLowerHeight = params.envelope().lowerHeight();
        double lowerAmp = params.envelope().lowerAmplitude();

        return baseLowerHeight - lowerAmp;
    }
}
