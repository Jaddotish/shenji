package shenji.realms.worldgen.terrain;

public record LuranParameters(
    MorphologyParameters morphologyParameters,
    StrataParameters strataParameters,
    SummitParameters summitParameters,
    GroundParameters groundParameters
) {

    public record MorphologyParameters(
            float horizontalFrequency,
            float verticalFrequency,
            double amplitude
    ) {}

    public record StrataParameters(
            float horizontalFrequency,
            float verticalFrequency,
            double erosionSharpness,
            double erosionExponent,
            double erosionAmplitude
    ) {}

    public record SummitParameters(
            float frequency,
            double amplitude
    ) {}

    public record GroundParameters(
            double baseElevation
    ) {}

    // ----- DEFAULTS ----- //

    public static LuranParameters defaults() {
        return new LuranParameters(
                new MorphologyParameters(
                        0.045f,
                        0.012f,
                        3.5
                ),
                new StrataParameters(
                        0.004f,
                        0.085f,
                        3.0,
                        2.0,
                        2.0
                ),
                new SummitParameters(
                        0.022f,
                        10.0
                ),
                new GroundParameters(
                        64.0
                )
        );
    }
}


