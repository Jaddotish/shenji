package shenji.realms.worldgen.terrain.util;

import static shenji.realms.worldgen.terrain.util.Interpolation.lerp;

public class Terracing {

    public static double terrace(double height, double spacing, double strength, double transitionWidth) {
        double q = height / spacing;
        int index = (int) Math.floor(q);
        double progress = q - index;

        double transitionStart = (1.0 - transitionWidth) / 2.0;
        double transitionProgress = Math.clamp((progress - transitionStart) / transitionWidth, 0.0, 1.0);
        double smoothed = transitionProgress * transitionProgress * (3 - 2 * transitionProgress);

        double terracedHeight = spacing * (index + smoothed);
        return lerp(height, terracedHeight, strength);
    }
}
