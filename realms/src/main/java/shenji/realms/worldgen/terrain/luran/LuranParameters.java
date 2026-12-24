package shenji.realms.worldgen.terrain.luran;

public record LuranParameters(
        ColumnGenerationParameters columnGenerationParameters,
        MorphologyParameters morphologyParameters,
        StrataParameters strataParameters,
        SummitParameters summitParameters,
        GroundParameters groundParameters
) {

    public record ColumnGenerationParameters(
            double minHeight,
            double maxHeight,
            double minSlenderness,
            double maxSlenderness,
            double minAspectRatio,
            double maxAspectRatio,
            double minExponent,
            double maxExponent,
            double minBaseWidening,
            double maxBaseWidening,
            double minBaseWideningRange,
            double maxBaseWideningRange
    ) {}

    public record MorphologyParameters(
            float horizontalFrequency,
            float verticalFrequency,
            double amplitude,
            double referenceHalfWidth
    ) {}

    public record StrataParameters(
            float horizontalFrequency,
            float verticalFrequency,
            double erosionSharpness,
            double erosionExponent,
            double erosionAmplitude,
            double referenceHalfWidth
    ) {}

    public record SummitParameters(
            float frequency,
            double amplitude,
            double referenceHalfWidth
    ) {}

    public record GroundParameters(
            double baseElevation,
            double blendFactor
    ) {}

    // ----- DEFAULTS ----- //

    public static LuranParameters defaults() {
        return new LuranParameters(
                new ColumnGenerationParameters(
                        70.0, 210.0,
                        3.0, 12.0,
                        1.0, 1.8,
                        2.5, 4.0,
                        0.10, 0.35,
                        0.35, 0.65
                ),
                new MorphologyParameters(
                        0.045f,
                        0.012f,
                        3.0,
                        12.0
                ),
                new StrataParameters(
                        0.004f,
                        0.085f,
                        3.0,
                        2.0,
                        1.85,
                        17.0
                ),
                new SummitParameters(
                        0.022f,
                        10.0,
                        15.0
                ),
                new GroundParameters(
                        64.0,
                        0.5
                )
        );
    }
}


