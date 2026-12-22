package shenji.realms.worldgen.noise;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import shenji.realms.worldgen.noise.util.Hashing;

import java.util.ArrayList;
import java.util.List;

public class NonuniformCellularSampler {

    private static final double[] PROBABILITIES = {
            0.18, 0.36, 0.23, 0.07, 0.04,
            0.03, 0.06, 0.02, 0.01
    };

    private final long seed;
    private final double cellSize;
    private final CellularPointSampler pointSampler;
    private final LoadingCache<CellKey, List<CellularPointSampler.FeaturePoint>> pointCache;

    public record CellularSample(
            CellularPointSampler.FeaturePoint nearest,
            CellularPointSampler.FeaturePoint secondNearest,
            double f1,
            double f2
    ) {}

    private record CellKey(int x, int z) {}

    public NonuniformCellularSampler(long seed, double cellSize) {
        this.seed = seed;
        this.cellSize = cellSize;
        this.pointSampler = new CellularPointSampler(seed, cellSize);
        this.pointCache = Caffeine.newBuilder().maximumSize(4096).build(key -> generateCellPoints(key.x(), key.z()));
    }

    private int samplePointCount(int cellX, int cellZ) {
        long hash = seed;
        hash ^= (long) cellX * 0x9e3779b97f4a7c15L;
        hash ^= (long) cellZ * 0xc2b2ae3d27d4eb4fL;
        hash ^= 0xd6e8feb86659fd93L;

        double value = Hashing.hashToUnitDouble(Hashing.mix(hash));

        double cumulative = 0.0;
        for (int i = 0; i < PROBABILITIES.length; i++) {
            cumulative += PROBABILITIES[i];
            if (value < cumulative) {
                return i;
            }
        }

        return PROBABILITIES.length - 1;
    }

    private List<CellularPointSampler.FeaturePoint> generateCellPoints(int cellX, int cellZ) {
        int pointCount = samplePointCount(cellX, cellZ);

        List<CellularPointSampler.FeaturePoint> result = new ArrayList<>(pointCount);

        for (int i = 0; i < pointCount; i++) {
            result.add(pointSampler.getFeaturePoint(cellX, cellZ, i));
        }

        return List.copyOf(result);
    }

    public CellularSample sample(double x, double z) {
        int originCellX = (int) Math.floor(x / cellSize);
        int originCellZ = (int) Math.floor(z / cellSize);

        CellularPointSampler.FeaturePoint nearest = null;
        CellularPointSampler.FeaturePoint secondNearest = null;
        double f1Squared = Double.POSITIVE_INFINITY;
        double f2Squared = Double.POSITIVE_INFINITY;
        int radius = 0;

        while (true) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }

                    int cellX = originCellX + dx;
                    int cellZ = originCellZ + dz;

                    List<CellularPointSampler.FeaturePoint> points = pointCache.get(new CellKey(cellX, cellZ));
                    for (CellularPointSampler.FeaturePoint point : points) {
                        double distanceSquared = (point.x() - x) * (point.x() - x) + (point.z() - z) * (point.z() - z);

                        if (distanceSquared < f1Squared) {
                            secondNearest = nearest;
                            f2Squared = f1Squared;

                            nearest = point;
                            f1Squared = distanceSquared;
                        } else if (distanceSquared < f2Squared) {
                            secondNearest = point;
                            f2Squared = distanceSquared;
                        }
                    }
                }
            }

            double xMin = (originCellX - radius) * cellSize;
            double xMax = (originCellX + radius + 1) * cellSize;
            double zMin = (originCellZ - radius) * cellSize;
            double zMax = (originCellZ + radius + 1) * cellSize;

            double dMin = Math.min(x - xMin, Math.min(xMax - x, Math.min(z - zMin, zMax - z)));

            if (f2Squared <= dMin * dMin) {
                break;
            }

            radius++;
        }

        return new CellularSample(
                nearest,
                secondNearest,
                Math.sqrt(f1Squared),
                Math.sqrt(f2Squared)
        );

    }
}
