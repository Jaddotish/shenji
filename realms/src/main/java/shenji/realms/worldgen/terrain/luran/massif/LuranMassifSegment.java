package shenji.realms.worldgen.terrain.luran.massif;

import shenji.realms.worldgen.terrain.util.DensityOperations;

public record LuranMassifSegment (
    LuranMassifNode start,
    LuranMassifNode end

) {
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
        double dx = end.x() - start.x();
        double dz = end.z() - start.z();

        double px = x - start.x();
        double pz = z - start.z();

        double d2 = dx * dx + dz * dz;
        double t = d2 == 0.0 ? 0.0 : Math.clamp((px * dx + pz * dz) / d2, 0.0, 1.0);

        double qx = start.x() + t * dx;
        double qz = start.z() + t * dz;

        double w = DensityOperations.lerp(start.halfWidth(), end.halfWidth(), t);

        double d = Math.hypot(x - qx, z - qz);

        double xs = d == 0.0 ? 0.0 : qx + (x - qx) * (w / d);
        double zs = d == 0.0 ? 0.0 : qz + (z - qz) * (w / d);

        return new SegmentSample(w - d, xs, zs, w);
    }
}
