package shenji.realms.worldgen.terrain.luran;

public record LuranParameters(
        FormationGenerationParameters formationGenerationParameters,
        ColumnGenerationParameters columnGenerationParameters,
        ChildColumnGenerationParameters childColumnGenerationParameters,
        MorphologyParameters morphologyParameters,
        StrataParameters strataParameters,
        SummitParameters summitParameters,
        GroundParameters groundParameters
) {

    public record FormationGenerationParameters(
            double blendFactor,
            double blendDecayRate,
            int minColumnCount, // at least 1
            int maxColumnCount
    ) {}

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

    public record ChildColumnGenerationParameters(
            double minHeightMultiplier,
            double maxHeightMultiplier,
            double minWidthMultiplier,
            double maxWidthMultiplier,
            double minSeparationFactor,
            double maxSeparationFactor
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
            double blendFactor,
            double maxBlendStrength
    ) {}

    // ----- DEFAULTS ----- //

    public static LuranParameters defaults() {
        return new LuranParameters(
                new FormationGenerationParameters(
                        3.0,
                        5.0,
                        1,
                        6
                ),
                new ColumnGenerationParameters(
                        70.0, 210.0,
                        3.0, 12.0,
                        1.0, 1.8,
                        2.5, 4.0,
                        0.10, 0.35,
                        0.35, 0.65
                ),
                new ChildColumnGenerationParameters(
                        0.45, 1.10,
                        0.45, 0.95,
                        0.85, 1.25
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
                        0.5,
                        4.0
                )
        );
    }
}


