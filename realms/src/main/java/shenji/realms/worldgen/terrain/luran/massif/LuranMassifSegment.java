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

    public record PerimeterSample(
            double x,
            double z,
            double normalX,
            double normalZ
    ) {}

    public double sampleHorizontalDensity(double x, double z) {
        return sampleGeometry(x, z).horizontalDensity;
    }

    public SegmentSample sampleGeometry(double x, double z) {
        double dx = end.x() - start.x();
        double dz = end.z() - start.z();

        double px = x - start.x();
        double pz = z - start.z();

        double L2 = dx * dx + dz * dz;
        double t = L2 == 0.0 ? 0.0 : Math.clamp((px * dx + pz * dz) / L2, 0.0, 1.0);

        double qx = DensityOperations.lerp(start.x(), end.x(), t);
        double qz = DensityOperations.lerp(start.z(), end.z(), t);

        double w = DensityOperations.lerp(start.halfWidth(), end.halfWidth(), t);

        double d = Math.hypot(x - qx, z - qz);

        double xs = d == 0.0 ? 0.0 : qx + (x - qx) * (w / d);
        double zs = d == 0.0 ? 0.0 : qz + (z - qz) * (w / d);

        return new SegmentSample(w - d, xs, zs, w);
    }

    public PerimeterSample samplePerimeter(double t, boolean left) {
        double dx = end.x() - start.x();
        double dz = end.z() - start.z();

        double qx = DensityOperations.lerp(start.x(), end.x(), t);
        double qz = DensityOperations.lerp(start.z(), end.z(), t);

        double w = DensityOperations.lerp(start.halfWidth(), end.halfWidth(), t);

        double L = Math.hypot(dx, dz);

        double nx = left ? -dz / L : dz / L;
        double nz = left ? dx / L : -dx / L;

        double xp = qx + w * nx;
        double zp = qz + w * nz;

        return new PerimeterSample(xp, zp, nx, nz);
    }

    public double length() {
        return Math.hypot(
                end.x() - start.x(),
                end.z() - start.z()
        );
    }
}
