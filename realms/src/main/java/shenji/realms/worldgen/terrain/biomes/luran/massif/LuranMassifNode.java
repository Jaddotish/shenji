package shenji.realms.worldgen.terrain.biomes.luran.massif;

public record LuranMassifNode (
        double x,
        double z,
        double halfWidth,
        double height,
        ConvexPolygon footprint
) {}
