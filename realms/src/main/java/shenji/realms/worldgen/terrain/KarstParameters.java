package shenji.realms.worldgen.terrain;

public record KarstParameters(
        PillarParameters pillar,
        SummitParameters summit,
        GroundParameters ground,
        WarpParameters warp,
        CliffParameters cliff,
        RegionParameters region,
        DistributionParameters distribution
) {
    public record PillarParameters(
            double minimumRadius,
            double minSlenderness,
            double maxSlenderness,
            double cellSize,
            double height,
            double heightRange,
            double upwardTaper,
            double baseWidening,
            double baseTaperHeight,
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
            double amplitude,
            float frequency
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
            float frequency,
            double densityThreshold,
            double foundationAmplitude,
            int pointsPerCell,
            float ridgeFrequency,
            double ridgeAmplitude
    ) {}

    public record DistributionParameters(
            double cellSize,
            double ridgeWidth,
            double primaryWarpAmplitude,
            float primaryWarpFrequency,
            double secondaryWarpAmplitude,
            float secondaryWarpFrequency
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
                        0,
                        50,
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
                        64,
                        12,
                        0.008f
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
                        0.0015f,
                        -0.15,
                        20,
                        3,
                        0.004f,
                        15
                ),

                new DistributionParameters(
                        320.0,
                        176.0,
                        256.0,
                        0.0025f,
                        64.0,
                        0.009375f
                )
        );
    }
}
