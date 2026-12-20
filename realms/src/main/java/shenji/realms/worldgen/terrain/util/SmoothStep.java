package shenji.realms.worldgen.terrain.util;

public class SmoothStep {

    public static double smoothstep(double value) {
        return value * value * (3 - 2 * value);
    }
}
