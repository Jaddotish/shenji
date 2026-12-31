package shenji.realms.worldgen.terrain.biomes.luran.massif;

import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

public class ConvexPolygon {
    public record Point(double x, double z) {}
    public record GeometrySample(
            double horizontalDensity,
            double surfaceX,
            double surfaceZ
    ) {}
    public record PerimeterSample(
            double x,
            double z,
            double normalX,
            double normalZ
    ) {}

    private final List<Point> vertices;

    private ConvexPolygon(List<Point> vertices) {
        this.vertices = List.copyOf(vertices);
    }

    public static ConvexPolygon fromPoints(List<Point> points) {
        List<Point> sorted = points.stream()
                .distinct()
                .sorted(Comparator.comparingDouble(Point::x)
                        .thenComparingDouble(Point::z))
                .toList();

        if (sorted.size() < 3) throw new IllegalArgumentException("not enough points ig");

        // lower hull
        List<Point> lower = new ArrayList<>();

        for (Point point : sorted) {
            while (lower.size() >= 2 && cross(lower.get(lower.size() - 2), lower.getLast(), point) <= 0) {
                lower.removeLast();
            }
            lower.add(point);
        }

        // upper hull
        List<Point> upper = new ArrayList<>();

        for (Point point : sorted.reversed()) {
            while (upper.size() >= 2 && cross(upper.get(upper.size() - 2), upper.getLast(), point) <= 0) {
                upper.removeLast();
            }
            upper.add(point);
        }

        // combine
        lower.removeLast();
        upper.removeLast();

        List<Point> hull = Stream.concat(lower.stream(), upper.stream())
                .toList();

        if (hull.size() < 3) throw new IllegalArgumentException("shitty polygon");

        return new ConvexPolygon(hull);
    }

    private static double cross(Point a, Point b, Point c) {
        return (b.x() - a.x()) * (c.z() - a.z())
                - (b.z() - a.z()) * (c.x() - a.x());
    }

    public List<Point> vertices() {
        return this.vertices;
    }

    public GeometrySample sampleGeometry(double x, double z) {
        boolean inside = true;
        double d2Min = Double.POSITIVE_INFINITY;
        double qxMin = 0.0;
        double qzMin = 0.0;

        for (int i = 0; i < vertices.size(); i++) {
            Point a = vertices.get(i);
            Point b = vertices.get((i + 1) % vertices.size());

            // inside
            if (cross(a, b, new Point(x, z)) < 0) inside = false;

            // closest point
            double dx = b.x() - a.x();
            double dz = b.z() - a.z();

            double px = x - a.x();
            double pz = z - a.z();

            double t = Math.clamp((px * dx + pz * dz) / (dx * dx + dz * dz), 0.0, 1.0);

            double qx = DensityOperations.lerp(a.x(), b.x(), t);
            double qz = DensityOperations.lerp(a.z(), b.z(), t);

            double d2 = (x - qx) * (x - qx) + (z - qz) * (z - qz);

            if (d2 < d2Min) {
                d2Min = d2;
                qxMin = qx;
                qzMin = qz;
            }
        }

        double horizontalDensity = inside ? Math.sqrt(d2Min) : -Math.sqrt(d2Min);

        return new GeometrySample(horizontalDensity, qxMin, qzMin);
    }

    public double perimeterLength() {
        double totalLength = 0.0;

        for (int i = 0; i < vertices.size(); i++) {
            Point a = vertices.get(i);
            Point b = vertices.get((i + 1) % vertices.size());

            double length = Math.hypot(b.x() - a.x(), b.z() - a.z());
            totalLength += length;
        }

        return totalLength;
    }

    public PerimeterSample samplePerimeter(RandomGenerator random) {
        double remaining = random.nextDouble(perimeterLength());

        for (int i = 0; i < vertices.size(); i++) {
            Point a = vertices.get(i);
            Point b = vertices.get((i + 1) % vertices.size());

            double dx = b.x() - a.x();
            double dz = b.z() - a.z();

            double length = Math.hypot(dx, dz);
            if (remaining < length) {
                double t = remaining / length;

                double xp = DensityOperations.lerp(a.x(), b.x(), t);
                double zp = DensityOperations.lerp(a.z(), b.z(), t);

                double nx = dz / length;
                double nz = -dx / length;

                return new PerimeterSample(xp, zp, nx, nz);
            }

            remaining -= length;
        }

        throw new IllegalStateException("something fucked up while sampling polygon peri");
    }
}
