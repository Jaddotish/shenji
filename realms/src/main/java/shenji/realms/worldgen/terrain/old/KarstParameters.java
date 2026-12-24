package shenji.realms.worldgen.terrain.old;

public record KarstParameters(
        PillarParameters pillar,
        SummitParameters summit,
        GroundParameters ground,
        WarpParameters warp,
        CliffParameters cliff,
        RegionParameters region,
        DistributionParameters distribution,
        CompanionParameters companion,
        SubdivisionParameters subdivision,
        ClusterParameters cluster
) {
    public record PillarParameters(
            double minimumRadius,
            double minSlenderness,
            double maxSlenderness,
            double cellSize,
            double height,
            double heightRange,
            double upwardTaper,
            double minAspectRatio,
            double maxAspectRatio
    ) {}

    public record SummitParameters(
            double edgeLoss,
            double roundingExponent,
            double detailAmplitude,
            float detailFrequency
    ) {}

    public record GroundParameters(
            double baseHeight,
            double regionalAmplitude,
            float regionalFrequency,
            double warpAmplitude,
            float warpFrequency,
            double macroAmplitude,
            float macroFrequency,
            double terraceSpacing,
            double terraceStrength,
            double terraceTransitionWidth
    ) {}

    public record WarpParameters(
            double warpAmplitude,
            float warpFrequency,
            double bendAmplitude,
            float bendFrequency
    ) {}

    public record CliffParameters(
            double variationAmplitude,
            float variationFrequency,
            double variationHorizontalScale,
            double variationVerticalScale,
            double detailAmplitude,
            float detailFrequency,
            double detailHorizontalScale,
            double detailVerticalScale,
            double radiusCap
    ) {}

    public record RegionParameters(
            int pointsPerCell
    ) {}

    public record DistributionParameters(
            double cellSize,
            double ridgeWidth,
            double primaryWarpAmplitude,
            float primaryWarpFrequency,
            double secondaryWarpAmplitude,
            float secondaryWarpFrequency
    ) {}

    public record CompanionParameters(
            double generationChance,
            int maxCandidates,
            double minRadius,
            double maxRadius,
            double minHeight,
            double maxHeight,
            double minSlendernessLimit,
            double maxSlendernessLimit,
            double maxAspectRatio,
            double minGap,
            double maxGap
    ) {}

    public record SubdivisionParameters(
            double minEligibleRadius,
            double fullEligibilityRadius,
            double maxGenerationChance,
            int minConstituents,
            int maxConstituents,
            double minRadiusScale,
            double maxRadiusScale,
            double minHeightScale,
            double minSeparation,
            double maxSeparation,
            double maxAspectRatio,
            double envelopeExpansion
    ) {}

    public record ClusterParameters(
            double generationChance,
            int minCandidates,
            int maxCandidates,
            double minRadius,
            double maxRadius,
            double minHeight,
            double maxHeight,
            double minSlendernessLimit,
            double maxSlendernessLimit,
            double maxAspectRatio,
            double spreadRadius,
            double interiorThreshold,
            double interiorTransitionWidth
    ) {}

    public static KarstParameters defaults() {
        return new KarstParameters(
                new PillarParameters(
                        5.0,
                        2.0,
                        8.0,
                        1.0 / 0.015f,
                        200,
                        80,
                        0.25,
                        1.0,
                        3.0
                ),
                new SummitParameters(
                        12,
                        2,
                        8,
                        0.03f
                ),
                new GroundParameters(
                        0.0,
                        70.0,
                        0.002f,
                        100.0,
                        0.003f,
                        150.0,
                        0.0008f,
                        30.0,
                        0.5,
                        0.35
                ),
                new WarpParameters(
                        15,
                        0.010f,
                        2,
                        0.005f
                ),
                new CliffParameters(
                        0.24,
                        0.01f,
                        1.0,
                        1.0,
                        0.16,
                        0.025f,
                        1.0,
                        1.2,
                        20.0
                ),
                new RegionParameters(
                        3
                ),

                new DistributionParameters(
                        560.0,
                        308.0,
                        448.0,
                        0.00142857f,
                        112.0,
                        0.00535714f
                ),

                new CompanionParameters(
                        0.65,
                        12,
                        3.0,
                        7.0,
                        30.0,
                        190.0,
                        12.0,
                        24.0,
                        1.6,
                        -3.0,
                        12.0
                ),

                new SubdivisionParameters(
                        12.0,
                        28.0,
                        0.65,
                        3,
                        6,
                        0.32,
                        0.48,
                        0.60,
                        0.85,
                        1.05,
                        1.6,
                        1.20
                ),

                new ClusterParameters(
                        0.40,
                        3,
                        6,
                        5.0,
                        9.0,
                        45.0,
                        150.0,
                        7.0,
                        14.0,
                        2.0,
                        30.0,
                        2.0,
                        2.0
                )
        );
    }
}
