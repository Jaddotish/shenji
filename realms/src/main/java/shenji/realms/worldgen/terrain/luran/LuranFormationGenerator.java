package shenji.realms.worldgen.terrain.luran;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class LuranFormationGenerator {

    private final LuranParameters params;

    public LuranFormationGenerator(LuranParameters params) {
        this.params = params;
    }

    public LuranFormation generateFormation(
            double centerX, double centerZ,
            double baseElevation,
            long seed
    ) {
        SplittableRandom random = new SplittableRandom(seed);

        int columnCount = random.nextInt(
                params.formationGenerationParameters().minColumnCount(),
                params.formationGenerationParameters().maxColumnCount() + 1
        );

        List<LuranColumn> columns = new ArrayList<>();

        columns.add(generateRootColumn(centerX, centerZ, random)); // primary
        for (int i = 1; i < columnCount; i++) {
            LuranColumn parent = columns.get(random.nextInt(columns.size()));

            columns.add(generateChildColumn(parent, random));
        }

        double maxRSquared = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < columnCount; i++) {
            LuranColumn column = columns.get(i);
            double rSquared = column.halfWidthX() * column.halfWidthZ();

            maxRSquared = Math.max(maxRSquared, rSquared);
        }

        double maxCharacteristicRadius = Math.sqrt(maxRSquared);

        double blendDecayRate = params.formationGenerationParameters().blendDecayRate();
        double blendStrength = params.formationGenerationParameters().blendFactor() * maxCharacteristicRadius;

        FormationBounds bounds = calculateBounds(columns);

        return new LuranFormation(baseElevation, blendStrength, blendDecayRate, columns, maxCharacteristicRadius, bounds);
    }

    private LuranColumn generateRootColumn(double centerX, double centerZ, SplittableRandom random) {
        double height = random.nextDouble(
                params.columnGenerationParameters().minHeight(),
                params.columnGenerationParameters().maxHeight()
        );
        double slenderness = random.nextDouble(
                params.columnGenerationParameters().minSlenderness(),
                params.columnGenerationParameters().maxSlenderness()
        );
        double aspectRatio = random.nextDouble(
                params.columnGenerationParameters().minAspectRatio(),
                params.columnGenerationParameters().maxAspectRatio()
        );
        double summitSlope = random.nextDouble(
                params.summitParameters().minSlope(),
                params.summitParameters().maxSlope()
        );
        double summitAngle = random.nextDouble(0.0, 2.0 * Math.PI);

        double halfWidthX = height / (2.0 * slenderness);
        double halfWidthZ = halfWidthX / aspectRatio;

        if (random.nextBoolean()) {
            double tmp = halfWidthX;
            halfWidthX = halfWidthZ;
            halfWidthZ = tmp;
        }

        double exponent = random.nextDouble(
                params.columnGenerationParameters().minExponent(),
                params.columnGenerationParameters().maxExponent()
        );
        double baseWidening = random.nextDouble(
                params.columnGenerationParameters().minBaseWidening(),
                params.columnGenerationParameters().maxBaseWidening()
        );
        double baseWideningRange = random.nextDouble(
                params.columnGenerationParameters().minBaseWideningRange(),
                params.columnGenerationParameters().maxBaseWideningRange()
        );

        return new LuranColumn(
                centerX, centerZ,
                height,
                halfWidthX,
                halfWidthZ,
                exponent,
                baseWidening,
                baseWideningRange,
                generateSetbacks(halfWidthX, halfWidthZ, random),
                summitAngle,
                summitSlope
        );
    }

    private LuranColumn generateChildColumn(LuranColumn parent, SplittableRandom random) {
        double relativeHeight = random.nextDouble(
                params.childColumnGenerationParameters().minHeightMultiplier(),
                params.childColumnGenerationParameters().maxHeightMultiplier()
        );
        double horizontalSize = random.nextDouble(
                params.childColumnGenerationParameters().minWidthMultiplier(),
                params.childColumnGenerationParameters().maxWidthMultiplier()
        );
        double separationFactor = random.nextDouble(
                params.childColumnGenerationParameters().minSeparationFactor(),
                params.childColumnGenerationParameters().maxSeparationFactor()
        );
        double angle = random.nextDouble(0.0, 2.0 * Math.PI);

        double childAspectRatio = random.nextDouble(
                params.columnGenerationParameters().minAspectRatio(),
                params.columnGenerationParameters().maxAspectRatio()
        );
        double childExponent = random.nextDouble(
                params.columnGenerationParameters().minExponent(),
                params.columnGenerationParameters().maxExponent()
        );
        double childBaseWidening = random.nextDouble(
                params.columnGenerationParameters().minBaseWidening(),
                params.columnGenerationParameters().maxBaseWidening()
        );
        double childBaseWideningRange= random.nextDouble(
                params.columnGenerationParameters().minBaseWideningRange(),
                params.columnGenerationParameters().maxBaseWideningRange()
        );

        double childSummitSlope = random.nextDouble(
                params.summitParameters().minSlope(),
                params.summitParameters().maxSlope()
        );
        double childSummitAngle = random.nextDouble(0.0, 2.0 * Math.PI);

        double childHeight = parent.height() * relativeHeight;

        double parentRadius = Math.sqrt(parent.halfWidthX() * parent.halfWidthZ());
        double childRadius = parentRadius * horizontalSize;

        double childHalfWidthX = childRadius * Math.sqrt(childAspectRatio);
        double childHalfWidthZ = childRadius / Math.sqrt(childAspectRatio);

        if (random.nextBoolean()) {
            double tmp = childHalfWidthX;
            childHalfWidthX = childHalfWidthZ;
            childHalfWidthZ = tmp;
        }

        double parentRadialExtent = directionalRadius(parent.halfWidthX(), parent.halfWidthZ(), parent.exponent(), angle);
        double childRadialExtent = directionalRadius(childHalfWidthX, childHalfWidthZ, childExponent, angle);

        double distance = separationFactor * (parentRadialExtent + childRadialExtent);

        double childCenterX = parent.centerX() + distance * Math.cos(angle);
        double childCenterZ = parent.centerZ() + distance * Math.sin(angle);

        return new LuranColumn(
                childCenterX,
                childCenterZ,
                childHeight,
                childHalfWidthX,
                childHalfWidthZ,
                childExponent,
                childBaseWidening,
                childBaseWideningRange,
                generateSetbacks(childHalfWidthX, childHalfWidthZ, random),
                childSummitAngle,
                childSummitSlope
        );
    }

    private List<CliffSetback> generateSetbacks(double halfWidthX, double halfWidthZ, SplittableRandom random) {
        double characteristicRadius = Math.sqrt(halfWidthX * halfWidthZ);

        int setbackCount = random.nextInt(
                params.setbackGenerationParameters().minSetbackCount(),
                params.setbackGenerationParameters().maxSetbackCount() + 1
        );

        List<CliffSetback> setbacks = new ArrayList<>();
        for (int i = 0; i < setbackCount; i++) {

            double elevation = random.nextDouble(
                    params.setbackGenerationParameters().minElevation(),
                    params.setbackGenerationParameters().maxElevation()
            );
            double depth = random.nextDouble(
                    params.setbackGenerationParameters().minRelativeDepth(),
                    params.setbackGenerationParameters().maxRelativeDepth()
            ) * characteristicRadius;
            double transitionHeight = random.nextDouble(
                    params.setbackGenerationParameters().minTransitionHeight(),
                    params.setbackGenerationParameters().maxTransitionHeight()
            );
            double angle = random.nextDouble(0.0, 2.0 * Math.PI);

            setbacks.add(new CliffSetback(elevation, depth, transitionHeight, angle));
        }

        return List.copyOf(setbacks);
    }

    private FormationBounds calculateBounds(List<LuranColumn> columns) {
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;

        double minDensitySlope = 1.0;
        double maxColumnDensityOffset = 0.0;

        double morphologyAmplitude = params.morphologyParameters().amplitude();

        for (LuranColumn column : columns) {
            double aMax = column.halfWidthX() * (1.0 + column.baseWidening());
            double bMax = column.halfWidthZ() * (1.0 + column.baseWidening());

            minX = Math.min(minX, column.centerX() - aMax);
            maxX = Math.max(maxX, column.centerX() + aMax);
            minZ = Math.min(minZ, column.centerZ() - bMax);
            maxZ = Math.max(maxZ, column.centerZ() + bMax);

            double densitySlope = Math.min(column.halfWidthX(), column.halfWidthZ()) / Math.max(column.halfWidthX(), column.halfWidthZ());
            minDensitySlope = Math.min(minDensitySlope, densitySlope);

            double columnDensityOffset = morphologyAmplitude;
            for (CliffSetback setback : column.setbacks()) {
                columnDensityOffset += Math.max(0.0, setback.depth());
            }
            maxColumnDensityOffset = Math.max(maxColumnDensityOffset, columnDensityOffset);
        }

        return new FormationBounds(minX, maxX, minZ, maxZ, minDensitySlope, maxColumnDensityOffset);
    }

    private double directionalRadius(double halfWidthX, double halfWidthZ, double exponent, double angle) {
        double firstTerm = Math.cos(angle) / halfWidthX;
        firstTerm = Math.abs(firstTerm);
        firstTerm = Math.pow(firstTerm, exponent);

        double secondTerm = Math.sin(angle) / halfWidthZ;
        secondTerm = Math.abs(secondTerm);
        secondTerm = Math.pow(secondTerm,exponent);

        return Math.pow(firstTerm + secondTerm, -1.0 / exponent);
    }
}
