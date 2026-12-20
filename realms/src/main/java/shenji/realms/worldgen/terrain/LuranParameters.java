package shenji.realms.worldgen.terrain;

public record LuranParameters (
        EnvelopeParameters envelope,
        ErosionParameters erosion,
        FractureParameters fracture
) {
    public record EnvelopeParameters(
            double upperHeight,
            double lowerHeight
    ) {}

    public record ErosionParameters(
            double regionalAmplitude,
            float regionalFrequency,
            double summitAmplitude,
            float summitFrequency,
            double formationAmplitude,
            double verticalAmplitude,
            double coreProtectionWidth
    ) {}

    public record FractureParameters(
            double cellScale,
            double width,
            double floorThreshold,
            double intactThreshold
    ) {}


    // ----- DEFAULTS ----- //

    public static LuranParameters defaults() {
        return new LuranParameters(
                new EnvelopeParameters(
                        180.0,
                        -60.0
                ),
                new ErosionParameters(
                        0.9,
                        0.0015f,
                        10.0,
                        0.006f,
                        100.0,
                        0.25,
                        0.5
                ),
                new FractureParameters(
                        100.0,
                        0.6,
                        0.5,
                        0.6
                )
        );
    }
}