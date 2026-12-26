package shenji.realms.worldgen.terrain.luran;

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
) {}