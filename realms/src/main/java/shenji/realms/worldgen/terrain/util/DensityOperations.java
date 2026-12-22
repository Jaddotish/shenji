package shenji.realms.worldgen.terrain.util;

public class DensityOperations {

    // ----- INTERPOLATION ----- //
    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static double bilerp(double v00, double v10, double v01, double v11, double tx, double tz) {
        double v1 = lerp(v00, v10, tx);
        double v2 = lerp(v01, v11, tx);

        return lerp(v1, v2, tz);
    }

    public static double trilerp(double v000, double v001, double v100, double v101, double v010, double v011, double v110, double v111, double tx, double ty, double tz) {
        double v1 = bilerp(v000, v100, v001, v101, tx, tz);
        double v2 = bilerp(v010, v110, v011, v111, tx, tz);

        return lerp(v1, v2, ty);
    }

    // ----- TERRACING ----- //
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

    // ----- SMOOTHING ----- //
    public static double smoothStep(double v) {
        return v * v * (3 - 2 * v);
    }

    public static double smoothMax(double a, double b, double k) {
        if (k <= 0.0) return Math.max(a, b);

        double h = Math.max(k - Math.abs(a - b), 0.0);
        return Math.max(a, b) + ((h * h) / (4.0 * k));
    }

}
