package shenji.realms.worldgen.terrain.biomes.luran;

import java.util.SplittableRandom;

public class LuranClusterGenerator {

    private LuranParameters params;

    public LuranClusterGenerator(LuranParameters params) {
        this.params = params;
    }

    public LuranCluster generateCluster(double centerX, double centerZ, long seed) {
        SplittableRandom random = new SplittableRandom(seed);

        double halfLength = random.nextDouble(
                params.clusterGenerationParameters().minHalfLength(),
                params.clusterGenerationParameters().maxHalfLength()
        );
        double aspectRatio = random.nextDouble(
                params.clusterGenerationParameters().minAspectRatio(),
                params.clusterGenerationParameters().maxAspectRatio()
        );
        double strength = random.nextDouble(
                params.clusterGenerationParameters().minStrength(),
                params.clusterGenerationParameters().maxStrength()
        );
        double orientation = random.nextDouble(0.0, Math.PI);
        double halfWidth = halfLength / aspectRatio;

        double falloffExponent = params.clusterGenerationParameters().falloffExponent();

        return new LuranCluster(
                centerX,
                centerZ,
                halfLength,
                halfWidth,
                orientation,
                strength,
                falloffExponent
        );

    }
}
