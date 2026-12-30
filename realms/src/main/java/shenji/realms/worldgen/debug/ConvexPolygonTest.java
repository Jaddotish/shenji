package shenji.realms.worldgen.debug;

import shenji.realms.worldgen.terrain.luran.massif.ConvexPolygon;
import shenji.realms.worldgen.terrain.luran.massif.ConvexPolygon.Point;

import java.util.List;

public class ConvexPolygonTest {

    public static void main(String[] args) {
        ConvexPolygon polygon = ConvexPolygon.fromPoints(List.of(
                new Point(10, 10),
                new Point(0, 0),
                new Point(5, 5),
                new Point(10, 0),
                new Point(0, 10),
                new Point(5, 0),
                new Point(0, 0)
        ));

        System.out.println("Hull vertices:");
        polygon.vertices().forEach(System.out::println);

        System.out.println("\nGeometry samples:");

        test(polygon, 2, 5);
        test(polygon, 13, 5);
        test(polygon, 5, 10);
        test(polygon, 13, 14);
        test(polygon, 5, 5);
        test(polygon, 0, 0);
        test(polygon, -3, -4);
    }

    private static void test(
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
}