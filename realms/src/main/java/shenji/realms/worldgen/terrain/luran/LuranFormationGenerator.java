package shenji.realms.worldgen.terrain.luran;

import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

public class LuranFormationGenerator {

    private final LuranParameters params;

    public LuranFormationGenerator(LuranParameters params) {
        this.params = params;
    }

    // math
    public double calculateMaxFormationReach(double maxY) {
        double h = params.columnGenerationParameters().maxHeight();
        double s = params.columnGenerationParameters().minSlenderness();
        double q = params.columnGenerationParameters().minAspectRatio();

        double a = h / (2.0 * s);
        double b = a / q;

        double R = Math.hypot(a, b);

        double maxWidthMultiplier = params.childColumnGenerationParameters().maxWidthMultiplier();
        double maxSeparationFactor = params.childColumnGenerationParameters().maxSeparationFactor();
        double maxAspectRatio = params.columnGenerationParameters().maxAspectRatio();
        int maxColumnCount = params.formationGenerationParameters().maxColumnCount();

        double parentRadius = Math.sqrt(a * b);
        double parentRadialExtent = R;

        double displacement = 0.0;

        double maxWideningFactor = 1.0 + params.columnGenerationParameters().maxBaseWidening();
        double maxReach = parentRadialExtent * maxWideningFactor;

        for (int i = 1; i < maxColumnCount; i++) {
            double childRadius = parentRadius * maxWidthMultiplier;
            double childRadialExtent = childRadius * Math.sqrt(maxAspectRatio + 1.0 / maxAspectRatio);

            displacement += maxSeparationFactor * (parentRadialExtent + childRadialExtent);

            maxReach = Math.max(maxReach, displacement + childRadialExtent * maxWideningFactor);

            parentRadius = childRadius;
            parentRadialExtent = childRadialExtent;

        }

        double morphAmp = params.morphologyParameters().amplitude();
        int maxSetbackCount = params.setbackGenerationParameters().maxSetbackCount();
        double maxRelativeDepth = params.setbackGenerationParameters().maxRelativeDepth();

        double maxCharacteristicRadius = calculateMaxCharacteristicRadius();

        double minSlope = 1.0 / maxAspectRatio;
        double maxMorph = Math.abs(morphAmp);
        double maxSetback = maxSetbackCount * maxRelativeDepth * maxCharacteristicRadius;

        double blendFactor = params.formationGenerationParameters().blendFactor();

        double maxFormationBlendingStrength = blendFactor * maxCharacteristicRadius;

        double Bf = (maxColumnCount - 1) * maxFormationBlendingStrength / 4.0;
        double kg = params.groundParameters().maxBlendStrength();
        double M = maxMorph + maxSetback + Bf;

        double minGroundDensity = params.groundParameters().baseElevation() - maxY;
        double extraReach = Math.max(0.0, (M + kg - minGroundDensity) / minSlope);

        return maxReach + extraReach;
    }

    public double calculateMaxTerrainElevation() {
        double maxRootHeight = params.columnGenerationParameters().maxHeight();
        double maxHeightMultiplier = params.childColumnGenerationParameters().maxHeightMultiplier();
        int maxColumnCount = params.formationGenerationParameters().maxColumnCount();

        double maxNominalHeight = maxRootHeight * Math.pow(Math.max(1, maxHeightMultiplier), maxColumnCount - 1);

        double maxCharacteristicRadius = calculateMaxCharacteristicRadius();

        double maxSummitSlope = Math.max(
                Math.abs(params.summitParameters().minSlope()),
                Math.abs(params.summitParameters().maxSlope())
        );

        double maxSlopeContribution = maxSummitSlope * maxCharacteristicRadius;
        double maxNoiseContribution = Math.abs(params.summitParameters().amplitude());

        double baseElevation = params.groundParameters().baseElevation();

        double maxUnblendedElevation = baseElevation + maxNominalHeight + maxSlopeContribution + maxNoiseContribution;

        double blendFactor = params.formationGenerationParameters().blendFactor();
        double blendDecayRate = params.formationGenerationParameters().blendDecayRate();

        double maxBlendStrength = blendFactor * maxCharacteristicRadius;
        double upperBlendStrength = maxBlendStrength * Math.exp(-blendDecayRate);

        double maxFormationBlendContribution = (maxColumnCount - 1) * upperBlendStrength / 4.0;

        double maxGroundBlendContribution = params.groundParameters().maxBlendStrength() / 4.0;

        return maxUnblendedElevation + maxFormationBlendContribution + maxGroundBlendContribution;
    }

    private double calculateMaxCharacteristicRadius() {
        double h = params.columnGenerationParameters().maxHeight();
        double s = params.columnGenerationParameters().minSlenderness();
        double q = params.columnGenerationParameters().minAspectRatio();

        double a = h / (2.0 * s);
        double b = a / q;

        double maxWidthMultiplier = params.childColumnGenerationParameters().maxWidthMultiplier();
        int maxColumnCount = params.formationGenerationParameters().maxColumnCount();

        return Math.sqrt(a * b) * Math.pow(Math.max(1.0, maxWidthMultiplier), maxColumnCount - 1);
    }

    // generation
    public LuranFormation generateFormation(
            double centerX, double centerZ,
            double baseElevation,
            long seed,
            double regionalSlenderness
    ) {
        return generateFormation(centerX, centerZ, baseElevation, seed, regionalSlenderness, Double.POSITIVE_INFINITY, 1.0);
    }

    public LuranFormation generateFormation(
            double centerX, double centerZ,
            double baseElevation,
            long seed,
            double regionalSlenderness,
            double maxHeight
    ) {
        return generateFormation(centerX, centerZ, baseElevation, seed, regionalSlenderness, maxHeight, 1.0);
    }

    public LuranFormation generateFormation(
            double centerX, double centerZ,
            double baseElevation,
            long seed,
            double regionalSlenderness,
            double maxHeight,
            double widthMultiplier
    ) {
        SplittableRandom random = new SplittableRandom(seed);

        int columnCount = random.nextInt(
                params.formationGenerationParameters().minColumnCount(),
                params.formationGenerationParameters().maxColumnCount() + 1
        );
        double angularSpread = random.nextDouble(
                params.formationGenerationParameters().minAngularSpread(),
                params.formationGenerationParameters().maxAngularSpeed()
        );
        double orientation = random.nextDouble(0.0, 2.0 * Math.PI);

        List<LuranColumn> columns = new ArrayList<>();

        columns.add(generateRootColumn(centerX, centerZ, random, regionalSlenderness, maxHeight, widthMultiplier)); // primary
        for (int i = 1; i < columnCount; i++) {
            LuranColumn parent = selectParentColumn(columns, random, orientation, angularSpread);
            LuranColumn child = generateChildColumn(parent, random, orientation, angularSpread, maxHeight);

            columns.add(child);
        }

        double maxSummitElevation = Double.NEGATIVE_INFINITY;
        double height = 0.0;
        for (LuranColumn column : columns) {
            height = Math.max(height, column.height());

            double maxColumnSummit = baseElevation
                    + column.height()
                    + Math.abs(column.summitSlope()) * Math.sqrt(column.halfWidthX() * column.halfWidthZ())
                    + Math.abs(params.summitParameters().amplitude());

            maxSummitElevation = Math.max(maxSummitElevation, maxColumnSummit);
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

        return new LuranFormation(baseElevation, blendStrength, blendDecayRate, columns, maxCharacteristicRadius, bounds, height, maxSummitElevation);
    }

    private LuranColumn generateRootColumn(
            double centerX,
            double centerZ,
            SplittableRandom random,
            double regionalSlendernessFactor,
            double maxHeight,
            double widthMultiplier
    ) {
        double configMinHeight = params.columnGenerationParameters().minHeight();
        double configMaxHeight = params.columnGenerationParameters().maxHeight();

        double effectiveMaxHeight = Math.min(configMaxHeight, maxHeight);
        double effectiveMinHeight = effectiveMaxHeight < configMinHeight ? effectiveMaxHeight / 2.0 : configMinHeight;

        double height = effectiveMaxHeight == effectiveMinHeight ? effectiveMinHeight : random.nextDouble(effectiveMinHeight, effectiveMaxHeight);

        double localSlenderness = random.nextDouble(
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

        double targetSlenderness = DensityOperations.lerp(
                params.columnGenerationParameters().minSlenderness(),
                params.columnGenerationParameters().maxSlenderness(),
                regionalSlendernessFactor
        );

        double slendernessRegionalWeight = params.regionalMorphologyParameters().slendernessRegionalWeight();
        double slenderness = DensityOperations.lerp(localSlenderness, targetSlenderness, slendernessRegionalWeight);

        double halfWidthX = height / (2.0 * slenderness) * widthMultiplier;
        double halfWidthZ = halfWidthX / aspectRatio * widthMultiplier;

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

        List<CliffSetback> setbacks = generateSetbacks(halfWidthX, halfWidthZ, random);

        double maxSummitElevation = height
                + Math.abs(summitSlope) * Math.sqrt(halfWidthX * halfWidthZ) +
                Math.abs(params.summitParameters().amplitude());

        double maxDensityOffset = Math.abs(params.morphologyParameters().amplitude());

        for (CliffSetback setback : setbacks) {
            maxDensityOffset += Math.max(0.0, setback.depth());
        }

        return new LuranColumn(
                centerX, centerZ,
                height,
                halfWidthX,
                halfWidthZ,
                exponent,
                baseWidening,
                baseWideningRange,
                setbacks,
                summitAngle,
                summitSlope,
                maxSummitElevation,
                maxDensityOffset
        );
    }

    private LuranColumn generateChildColumn(LuranColumn parent, SplittableRandom random, double orientation, double angularSpread, double maxHeight) {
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
        double angle = random.nextDouble(
                orientation - angularSpread / 2.0,
                orientation + angularSpread / 2.0
        );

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
        childHeight = Math.min(childHeight, maxHeight);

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

        List<CliffSetback> setbacks = generateSetbacks(childHalfWidthX, childHalfWidthZ, random);

        double maxSummitHeight = childHeight
                + Math.abs(childSummitSlope) * Math.sqrt(childHalfWidthX * childHalfWidthZ)
                + Math.abs(params.summitParameters().amplitude());

        double maxDensityOffset = Math.abs(params.morphologyParameters().amplitude());

        for (CliffSetback setback : setbacks) {
            maxDensityOffset += Math.max(0.0, setback.depth());
        }

        return new LuranColumn(
                childCenterX,
                childCenterZ,
                childHeight,
                childHalfWidthX,
                childHalfWidthZ,
                childExponent,
                childBaseWidening,
                childBaseWideningRange,
                setbacks,
                childSummitAngle,
                childSummitSlope,
                maxSummitHeight,
                maxDensityOffset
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

    private LuranColumn selectParentColumn(List<LuranColumn> columns, SplittableRandom random, double orientation, double angularSpread) {
        double leadColumnProb = 1.0 - (angularSpread / (2.0 * Math.PI));

        if (random.nextDouble() >= leadColumnProb) {
            return columns.get(random.nextInt(columns.size()));
        }

        double maxQ = Double.NEGATIVE_INFINITY;
        LuranColumn leadingColumn = columns.getFirst();
        double sinOrientation = Math.sin(orientation);
        double cosOrientation = Math.cos(orientation);

        for (LuranColumn column : columns) {
            double q = column.centerX() * cosOrientation + column.centerZ() * sinOrientation;
            if (q > maxQ) {
                maxQ = q;
                leadingColumn = column;
            }
        }

        return leadingColumn;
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
