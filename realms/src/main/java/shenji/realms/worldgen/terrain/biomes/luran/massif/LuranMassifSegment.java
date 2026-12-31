package shenji.realms.worldgen.terrain.biomes.luran.massif;

import shenji.realms.worldgen.terrain.util.DensityOperations;

import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

public record LuranMassifSegment (
    LuranMassifNode start,
    LuranMassifNode end,
    ConvexPolygon footprint
) {

    public LuranMassifSegment(LuranMassifNode start, LuranMassifNode end) {
        this(start, end, createFootprint(start, end));
    }

    public record SegmentSample(
            double horizontalDensity,
            double surfaceX,
            double surfaceZ,
            double halfWidth
    ) {}

    public double sampleHorizontalDensity(double x, double z) {
        return sampleGeometry(x, z).horizontalDensity;
    }

    public SegmentSample sampleGeometry(double x, double z) {
        ConvexPolygon.GeometrySample geometry = footprint.sampleGeometry(x, z);

        double dx = end.x() - start.x();
        double dz = end.z() - start.z();

        double px = x - start.x();
        double pz = z - start.z();

        double L2 = dx * dx + dz * dz;
        double t = L2 == 0.0 ? 0.0 : Math.clamp((px * dx + pz * dz) / L2, 0.0, 1.0);

        double w = DensityOperations.lerp(start.halfWidth(), end.halfWidth(), t);

        return new SegmentSample(geometry.horizontalDensity(), geometry.surfaceX(), geometry.surfaceZ(), w);
    }

    public ConvexPolygon.PerimeterSample samplePerimeter(RandomGenerator random) {
        return footprint.samplePerimeter(random);
    }

    public double length() {
        return Math.hypot(
                end.x() - start.x(),
                end.z() - start.z()
        );
    }

    private static ConvexPolygon createFootprint(LuranMassifNode start, LuranMassifNode end) {
        List<ConvexPolygon.Point> concat = Stream.concat(
                start.footprint().vertices().stream(),
                end.footprint().vertices().stream()
        ).toList();

        return ConvexPolygon.fromPoints(concat);
    }

    public double perimeterLength() {
        return footprint().perimeterLength();
    }
}
