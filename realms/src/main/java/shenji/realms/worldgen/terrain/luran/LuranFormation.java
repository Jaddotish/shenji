package shenji.realms.worldgen.terrain.luran;

import java.util.List;

public record LuranFormation(
        double baseElevation,
        double blendStrength,
        double blendDecayRate,
        List<LuranColumn> columns,
        double characteristicRadius,
        FormationBounds bounds,
        double maxHeight,
        double maxSummitElevation
) {}