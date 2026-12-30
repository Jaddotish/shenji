package shenji.realms.worldgen.debug;

import shenji.realms.worldgen.terrain.luran.massif.ConvexPolygon;
import shenji.realms.worldgen.terrain.luran.massif.ConvexPolygon.Point;

import java.util.List;
import java.util.SplittableRandom;

public class ConvexPolygonTest {

    public static void main(String[] args) {
        ConvexPolygon polygon = ConvexPolygon.fromPoints(List.of(
                new Point(10, 10),
                new Point(0, 0),
                new Point(5, 5),   // Interior point
                new Point(10, 0),
                new Point(0, 10),
                new Point(5, 0),   // Collinear point
                new Point(0, 0)    // Duplicate point
        ));

        System.out.println("Hull vertices:");
        polygon.vertices().forEach(System.out::println);

        System.out.println("\nGeometry samples:");

        testGeometry(polygon, 2, 5);
        testGeometry(polygon, 13, 5);
        testGeometry(polygon, 5, 10);
        testGeometry(polygon, 13, 14);
        testGeometry(polygon, 5, 5);
        testGeometry(polygon, 0, 0);
        testGeometry(polygon, -3, -4);

        System.out.println("\nPerimeter length: " + polygon.perimeterLength());

        System.out.println("\nPerimeter samples:");

        SplittableRandom random = new SplittableRandom(42L);

        for (int i = 0; i < 10; i++) {
            testPerimeter(polygon, random);
        }
    }

    private static void testGeometry(
            ConvexPolygon polygon, double x, double z
    ) {
        ConvexPolygon.GeometrySample sample =
                polygon.sampleGeometry(x, z);

        System.out.printf(
                "(%.2f, %.2f) -> density: %.4f, surface: (%.4f, %.4f)%n",
                x, z,
                sample.horizontalDensity(),
                sample.surfaceX(),
                sample.surfaceZ()
        );
    }

    private static void testPerimeter(
            ConvexPolygon polygon, SplittableRandom random
    ) {
        ConvexPolygon.PerimeterSample sample =
                polygon.samplePerimeter(random);

        double density = polygon.sampleGeometry(
                sample.x(), sample.z()
        ).horizontalDensity();

        double normalLength = Math.hypot(
                sample.normalX(), sample.normalZ()
        );

        double exteriorDensity = polygon.sampleGeometry(
                sample.x() + sample.normalX(),
                sample.z() + sample.normalZ()
        ).horizontalDensity();

        System.out.printf(
                "Position: (%.4f, %.4f), normal: (%.4f, %.4f), "
                        + "density: %.4f, normal length: %.4f, "
                        + "exterior density: %.4f%n",
                sample.x(), sample.z(),
                sample.normalX(), sample.normalZ(),
                density, normalLength, exteriorDensity
        );
    }
}