package shenji.realms.worldgen.debug;

import shenji.realms.worldgen.terrain.luran.massif.LuranMassif;
import shenji.realms.worldgen.terrain.luran.massif.LuranMassifNode;
import shenji.realms.worldgen.terrain.luran.massif.LuranMassifSegment;

import java.util.List;

public class LuranMassifTest {

    public static LuranMassif createTestMassif() {
        LuranMassifNode a = new LuranMassifNode(-140.0, 40.0, 35.0, 140.0);
        LuranMassifNode b = new LuranMassifNode(-60.0, 0.0, 55.0, 210.0);
        LuranMassifNode c = new LuranMassifNode(40.0, 15.0, 65.0, 180.0);
        LuranMassifNode d = new LuranMassifNode(130.0, -30.0, 40.0, 110.0);

        List<LuranMassifSegment> segments = List.of(
                new LuranMassifSegment(a, b),
                new LuranMassifSegment(b, c),
                new LuranMassifSegment(c, d)
        );

        return new LuranMassif(segments, 64.0);
    }
}
