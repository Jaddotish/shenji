package shenji.realms.worldgen.terrain.old;

public record OldLuranParameters(
        EnvelopeParameters envelope,
        ErosionParameters erosion,
        FractureParameters fracture,
        SecondaryFractureParameters secondaryFracture,
        RemnantParameters remnant
) {
    public record EnvelopeParameters(
            double upperHeight,
            double lowerHeight,
            double upperAmplitude,
            double lowerAmplitude,
            float macroFrequency
    ) {}

    public record ErosionParameters(
            double regionalAmplitude,
            float regionalFrequency,
            double summitAmplitude,
            float summitFrequency,
            double formationAmplitude,
            double verticalAmplitude,
            double verticalProfileStrength
    ) {}

    public record FractureParameters(
            double cellScale,
            double width,
            double floorThreshold,
            double intactThreshold,
            double fractureWarpAmplitude,
            float fractureWarpFrequency,
            double warpGridSize,
            double warpVerticalScale
    ) {}

    public record SecondaryFractureParameters(
            double cellScale,
            double width,
            double minDepthFraction,
            double maxDepthFraction,
            float depthFrequency,
            double terminationFraction,
            double summitErosionFraction,
            double summitErosionExponent
    ) {}

    public record RemnantParameters(
            double cellSize,
            int pointsPerCell,
            double preferredMargin,
            double marginRange,
            double generationChance,
            double minRadius,
            double maxRadius,
            double minHeightFraction,
            double maxHeightFraction,
            double detachedMaxRadius,
            double upwardTaper,
            double minAspectRatio,
            double maxAspectRatio
    ) {}


    // ----- DEFAULTS ----- //

    public static OldLuranParameters defaults() {
        return new OldLuranParameters(
                new EnvelopeParameters(
                        260.0,
                        0.0,
                        100.0,
                        60.0,
                        0.0008f
                ),
                new ErosionParameters(
                        0.9,
                        0.0015f,
                        10.0,
                        0.006f,
                        100.0,
                        0.25,
                        1.5
                ),
                new FractureParameters(
                        250.0,
                        0.6,
                        0.5,
                        0.6,
                        12.0,
                        0.018f,
                        16.0,
                        0.25
                ),
                new SecondaryFractureParameters(
                        75.0,
                        7.0,
                        0.25,
                        0.95,
                        0.012f,
                        0.2,
                        0.5,
                        2.0
                ),
                new RemnantParameters(
                        45.0,
                        2,
                        -15.0,
                        20.0,
                        0.65,
                        9.0,
                        35.0,
                        0.35,
                        0.85,
                        12.0,
                        0.2,
                        1.0,
                        1.5
                )
        );
    }
}