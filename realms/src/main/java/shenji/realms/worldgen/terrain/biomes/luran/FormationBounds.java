package shenji.realms.worldgen.terrain.biomes.luran;

public record FormationBounds (
        double minX,
        double maxX,
        double minZ,
        double maxZ,
        double minDensitySlope,
        double maxColumnDensityOffset
) {
    public double distanceOutside (double x, double z) {
        double distanceX = Math.max(0.0, Math.max(minX - x, x - maxX));
        double distanceZ = Math.max(0.0, Math.max(minZ - z, z - maxZ));

        return Math.max(distanceX, distanceZ);
    }

    public double distanceOutside(double minX, double maxX, double minZ, double maxZ) {
        double distanceX = Math.max(
                0.0,
                Math.max(
                        this.minX - maxX,
                        minX - this.maxX
                )
        );

        double distanceZ = Math.max(
                0.0,
                Math.max(
                        this.minZ - maxZ,
                        minZ - this.maxZ
                )
        );

        return Math.max(distanceX, distanceZ);
    }

    public FormationBounds translated(double dx, double dz) {
        return new FormationBounds(
                minX + dx,
                maxX + dx,
                minZ + dz,
                maxZ + dz,
                minDensitySlope,
                maxColumnDensityOffset
        );
    }
}
