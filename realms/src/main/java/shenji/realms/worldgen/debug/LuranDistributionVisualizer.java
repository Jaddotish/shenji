package shenji.realms.worldgen.debug;

import shenji.realms.worldgen.debug.visualization.TerrainVisualizer;
import shenji.realms.worldgen.noise.util.Hashing;
import shenji.realms.worldgen.terrain.biomes.luran.LuranColumn;
import shenji.realms.worldgen.terrain.biomes.luran.LuranFormation;
import shenji.realms.worldgen.terrain.biomes.luran.LuranTerrainProfile;

import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class LuranDistributionVisualizer {

    public static void renderFootprints(
            LuranTerrainProfile profile,
            double minX, double maxX,
            double minZ, double maxZ,
            double blocksPerPixel,
            Path outputPath
    ) throws IOException {
        TerrainVisualizer visualizer = new TerrainVisualizer(minX, maxX, minZ, maxZ, blocksPerPixel);

        List<LuranFormation> formations = profile.getFormationsInRegion(minX, maxX, minZ, maxZ);

        for (LuranFormation formation : formations) {
            LuranColumn root = formation.columns().getFirst();

            long hash = Hashing.mix(Double.doubleToLongBits(root.centerX()) ^ Hashing.mix(Double.doubleToLongBits(root.centerZ())));

            float hue = (float) Hashing.hashToUnitDouble(hash);
            int color = Color.HSBtoRGB(hue, 0.65f, 0.9f);

            for (LuranColumn column : formation.columns()) {
                visualizer.fillSuperellipse(
                        column.centerX(),
                        column.centerZ(),
                        column.halfWidthX(),
                        column.halfWidthZ(),
                        column.exponent(),
                        color
                );
            }
        }

        visualizer.save(outputPath);

        visualizer.saveCoverageHeatmap(256.0, outputPath.resolveSibling("luran-coverage.png"));
    }
}
