package shenji.realms.worldgen.debug.visualization;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

public class TerrainVisualizer {
    private double minX;
    private double maxX;
    private double minZ;
    private double maxZ;
    private double blocksPerPixel;
    private BufferedImage image;

    public TerrainVisualizer(double minX, double maxX, double minZ, double maxZ, double blocksPerPixel) {
        this.minX = minX;
        this.maxX = maxX;
        this.minZ = minZ;
        this.maxZ = maxZ;
        this.blocksPerPixel = blocksPerPixel;

        int width = (int) Math.ceil((maxX - minX) / blocksPerPixel);
        int height = (int) Math.ceil((maxZ - minZ) / blocksPerPixel);

        this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    }


    private int worldToPixelX(double x) {
        return (int) Math.floor((x - minX) / blocksPerPixel);
    }
    private int worldToPixelZ(double z) {
        return (int) Math.floor((z - minZ) / blocksPerPixel);
    }

    private double pixelToWorldX(int x) {
        return minX + (x + 0.5) * blocksPerPixel;
    }
    private double pixelToWorldZ(int z) {
        return minZ + (z + 0.5) * blocksPerPixel;
    }


    public void save(Path path) throws IOException {
        ImageIO.write(image, "png", path.toFile());
    }


    public void fillSuperellipse(
            double centerX, double centerZ,
            double halfWidthX, double halfWidthZ,
            double exponent,
            int color
    ) {
        double minWorldX = centerX - halfWidthX;
        double maxWorldX = centerX + halfWidthX;
        double minWorldZ = centerZ - halfWidthZ;
        double maxWorldZ = centerZ + halfWidthZ;

        int minPixelX = Math.max(0, worldToPixelX(minWorldX));
        int maxPixelX = Math.min(image.getWidth() - 1, worldToPixelX(maxWorldX));
        int minPixelZ = Math.max(0, worldToPixelZ(minWorldZ));
        int maxPixelZ = Math.min(image.getHeight() - 1, worldToPixelZ(maxWorldZ));

        if (minPixelX > maxPixelX || minPixelZ > maxPixelZ) {
            return;
        }

        for (int pixelZ = minPixelZ; pixelZ <= maxPixelZ; pixelZ++) {
            double worldZ = pixelToWorldZ(pixelZ);

            for (int pixelX = minPixelX; pixelX <= maxPixelX; pixelX++) {
                double worldX = pixelToWorldX(pixelX);

                double nx = Math.abs((worldX - centerX) / halfWidthX);
                double nz = Math.abs((worldZ - centerZ) / halfWidthZ);

                double value = Math.pow(nx, exponent) + Math.pow(nz, exponent);
                if (value <= 1.0) {
                    image.setRGB(pixelX, pixelZ, color);
                }
            }
        }
    }

    public void saveCoverageHeatmap(double windowSize, Path outputPath) throws IOException {
        int width = image.getWidth();
        int height = image.getHeight();

        int radius = Math.max(0, (int) Math.round(windowSize / (2.0 * blocksPerPixel)));

        int[][] prefix = new int[height + 1][width + 1];

        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int occupied = (image.getRGB(x, z) & 0xFFFFFF) != 0 ? 1 : 0;

                prefix[z + 1][x + 1] = occupied
                        + prefix[z][x + 1]
                        + prefix[z + 1][x]
                        - prefix[z][x];
            }
        }

        BufferedImage heatmap = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

        double maxCoverage = 0.25;

        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int minX = Math.max(0, x - radius);
                int maxX = Math.min(width, x + radius + 1);
                int minZ = Math.max(0, z - radius);
                int maxZ = Math.min(height, z + radius + 1);

                int occupied = prefix[maxZ][maxX]
                        - prefix[minZ][maxX]
                        - prefix[maxZ][minX]
                        + prefix[minZ][minX];

                int area = (maxX - minX) * (maxZ - minZ);
                double coverage = (double) occupied / area;

                double normalized = Math.clamp(coverage / maxCoverage, 0.0, 1.0);

                int gray = (int) Math.round(normalized * 255.0);
                int color = (gray << 16) | (gray << 8) | gray;

                heatmap.setRGB(x, z, color);
            }
        }

        ImageIO.write(heatmap, "png", outputPath.toFile());
    }
}
