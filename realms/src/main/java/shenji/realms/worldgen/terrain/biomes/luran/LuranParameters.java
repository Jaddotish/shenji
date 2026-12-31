package shenji.realms.worldgen.terrain.biomes.luran;

public record LuranParameters(
        DistributionParameters distributionParameters,
        RegionalMorphologyParameters regionalMorphologyParameters,
        MassifGenerationParameters massifGenerationParameters,
        ClusterGenerationParameters clusterGenerationParameters,
        FormationGenerationParameters formationGenerationParameters,
        ColumnGenerationParameters columnGenerationParameters,
        ChildColumnGenerationParameters childColumnGenerationParameters,
        SetbackGenerationParameters setbackGenerationParameters,
        MorphologyParameters morphologyParameters,
        StrataParameters strataParameters,
        SummitParameters summitParameters,
        GroundParameters groundParameters
) {

    public record DistributionParameters(
            double cellSize,
            float macroFrequency,
            double macroExponent,
            double minFormationProbability,
            double maxFormationProbability,
            float structuralFrequency,
            double minStructuralExponent,
            double maxStructuralExponent,
            double minStructuralMultiplier,
            double minClusterProbability
    ) {}

    public record RegionalMorphologyParameters(
            float slendernessFrequency,
            double slendernessRegionalWeight,
            float slendernessPatchFrequency,
            double slendernessPatchThreshold,
            double slendernessPatchTransitionWidth,
            double slendernessPatchStrength
    ) {}

    public record MassifGenerationParameters(
            int minNodeCount,
            int maxNodeCount,
            int maxAttemptsPerNode,
            double minNodeSeparation,
            double maxNodeSeparation,
            double maxDistanceFromCenter,
            double minSeparationFactor,
            double minHalfWidth,
            double maxHalfWidth,
            double maxWidthChange,
            double minHeight,
            double maxHeight,
            double maxHeightChange
    ) {}

    public record ClusterGenerationParameters(
            double cellSize,
            double minHalfLength,
            double maxHalfLength,
            double minAspectRatio,
            double maxAspectRatio,
            double minStrength,
            double maxStrength,
            double falloffExponent
    ) {}

    public record FormationGenerationParameters(
            double blendFactor,
            double blendDecayRate,
            int minColumnCount, // at least 1
            int maxColumnCount,
            double minAngularSpread,
            double maxAngularSpeed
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

    public record SetbackGenerationParameters(
            int minSetbackCount,
            int maxSetbackCount,
            double minElevation,
            double maxElevation,
            double minRelativeDepth,
            double maxRelativeDepth,
            double minTransitionHeight,
            double maxTransitionHeight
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
            double referenceHalfWidth,
            double minSlope,
            double maxSlope
    ) {}

    public record GroundParameters(
            double baseElevation,
            double blendFactor,
            double maxBlendStrength
    ) {}

    // ----- DEFAULTS ----- //

    public static LuranParameters defaults() {
        return new LuranParameters(
                new DistributionParameters(
                        60.0,
                        0.001f,
                        1.0,
                        0.10,
                        1.0,
                        0.0005f,
                        1.0,
                        6.0,
                        0.03,
                        0.05
                ),
                new RegionalMorphologyParameters(
                        0.001f,
                        0.75,
                        0.025f,
                        0.50,
                        0.20,
                        1.0
                ),
                new MassifGenerationParameters(
                        5,
                        9,
                        32,
                        90.0,
                        180.0,
                        250.0,
                        0.5,
                        85.0,
                        170.0,
                        60.0,
                        110.0,
                        210.0,
                        50.0
                ),
                new ClusterGenerationParameters(
                        1000.0,
                        200.0,
                        1400.0,
                        1.0,
                        5.0,
                        0.5,
                        1.0,
                        2.0
                ),
                new FormationGenerationParameters(
                        3.0,
                        5.0,
                        1,
                        6,
                        Math.PI / 6.0,
                        2.0 * Math.PI
                ),
                new ColumnGenerationParameters(
                        70.0,
                        210.0,
                        3.0,
                        12.0,
                        1.0,
                        1.8,
                        2.5,
                        4.0,
                        0.10,
                        0.35,
                        0.35,
                        0.65
                ),
                new ChildColumnGenerationParameters(
                        0.45,
                        1.10,
                        0.45,
                        0.95,
                        0.85,
                        1.25
                ),
                new SetbackGenerationParameters(
                        0,
                        2,
                        0.25,
                        0.80,
                        0.10,
                        0.30,
                        2.0,
                        6.0
                ),
                new MorphologyParameters(
                        0.065f,
                        0.012f,
                        3.0,
                        8.0
                ),
                new StrataParameters(
                        0.004f,
                        0.085f,
                        3.0,
                        2.0,
                        1.85,
                        12.0
                ),
                new SummitParameters(
                        0.022f,
                        5.0,
                        15.0,
                        0.0,
                        0.6
                ),
                new GroundParameters(
                        64.0,
                        0.5,
                        1.0
                )
        );
    }
}


