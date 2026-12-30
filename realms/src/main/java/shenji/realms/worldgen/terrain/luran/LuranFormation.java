package shenji.realms.worldgen.terrain.luran;

import java.util.ArrayList;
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
) {
    public LuranFormation translated(double dx, double dz) {
        List<LuranColumn> translatedColumns = columns.stream()
                .map(column -> column.translated(dx, dz))
                .toList();

        return new LuranFormation(
                baseElevation,
                blendStrength,
                blendDecayRate,
                translatedColumns,
                characteristicRadius,
                bounds.translated(dx, dz),
                maxHeight,
                maxSummitElevation
        );
    }
}