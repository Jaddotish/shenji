package shenji.realms.worldgen.terrain.biomes.luran;

import java.util.List;

public record LuranColumn(
        double centerX,
        double centerZ,
        double height,
        double halfWidthX,
        double halfWidthZ,
        double exponent,
        double baseWidening,
        double baseWideningRange,
        List<CliffSetback> setbacks,
        double summitAngle,
        double summitSlope,
        double maxSummitHeight,
        double maxDensityOffset
) {
    public LuranColumn translated(double dx, double dz) {
        return new LuranColumn(
                centerX + dx,
                centerZ + dz,
                 height,
                 halfWidthX,
                 halfWidthZ,
                 exponent,
                 baseWidening,
                 baseWideningRange,
                 setbacks,
                 summitAngle,
                 summitSlope,
                 maxSummitHeight,
                 maxDensityOffset
        );
    }
}