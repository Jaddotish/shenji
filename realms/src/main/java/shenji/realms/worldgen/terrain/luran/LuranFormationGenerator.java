package shenji.realms.worldgen.terrain.luran;

import java.util.List;
import java.util.SplittableRandom;

public class LuranFormationGenerator {

    private final LuranParameters params;

    public LuranFormationGenerator(LuranParameters params) {
        this.params = params;
    }


    private LuranColumn generateColumn(double centerX, double centerZ, SplittableRandom random) {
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
            List.of()
        );
    }

    public LuranFormation generateFormation(
            double centerX, double centerZ,
            double baseElevation,
            long seed
    ) {
        SplittableRandom random = new SplittableRandom(seed);

        LuranColumn column = generateColumn(centerX, centerZ, random);
        double a = column.halfWidthX();
        double b = column.halfWidthZ();
        double radius = Math.sqrt(a * b);
        return new LuranFormation(baseElevation, 60.0, 5.0, List.of(column), radius);
    }
}
