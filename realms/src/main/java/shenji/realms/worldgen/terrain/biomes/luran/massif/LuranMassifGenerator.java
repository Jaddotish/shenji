package shenji.realms.worldgen.terrain.biomes.luran.massif;

import shenji.realms.worldgen.terrain.biomes.luran.LuranParameters;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

public class LuranMassifGenerator {

    private final LuranParameters.MassifGenerationParameters params;

    // ----- constructor ----- //
    public LuranMassifGenerator(LuranParameters.MassifGenerationParameters params) {
        this.params = params;
    }

    // ----- generation ----- //
    public Optional<LuranMassif> generateMassif(
            double startX, double startZ,
            double baseElevation,
            long seed
    ) {
        // params
        int minNodeCount = params.minNodeCount();
        int maxNodeCount = params.maxNodeCount();
        int maxAttemptsPerNode = params.maxAttemptsPerNode();

        double minNodeSeparation = params.minNodeSeparation();
        double maxNodeSeparation = params.maxNodeSeparation();
        double maxDistanceFromCenter = params.maxDistanceFromCenter();
        double minSeparationFactor = params.minSeparationFactor();

        double minHalfWidth = params.minHalfWidth();
        double maxHalfWidth = params.maxHalfWidth();
        double maxWidthChange = params.maxWidthChange();

        double minHeight = params.minHeight();
        double maxHeight = params.maxHeight();
        double maxHeightChange = params.maxHeightChange();

        // math
        SplittableRandom random = new SplittableRandom(seed);

        List<LuranMassifSegment> segments = new ArrayList<>();
        List<LuranMassifNode> nodes = new ArrayList<>();

        LuranMassifNode initial = createNode(
                startX, startZ,
                random.nextDouble(minHalfWidth, maxHalfWidth),
                random.nextDouble(minHeight, maxHeight),
                random
        );

        nodes.add(initial);

        int nodeCount = random.nextInt(minNodeCount, maxNodeCount + 1);

        while (nodes.size() < nodeCount) {
            boolean placed = false;

            for (int i = 0; i < maxAttemptsPerNode; i++) {
                LuranMassifNode parent = nodes.get(random.nextInt(nodes.size()));
                double angle = random.nextDouble(0.0, 2.0 * Math.PI);
                double length = random.nextDouble(minNodeSeparation, maxNodeSeparation);

                double xc = parent.x() + length * Math.cos(angle);
                double zc = parent.z() + length * Math.sin(angle);

                if (Math.hypot(xc - startX, zc - startZ) > maxDistanceFromCenter) continue;

                double effectiveMinWidth = Math.max(minHalfWidth, parent.halfWidth() - maxWidthChange);
                double effectiveMaxWidth = Math.min(maxHalfWidth, parent.halfWidth() + maxWidthChange);
                double effectiveMinHeight = Math.max(minHeight, parent.height() - maxHeightChange);
                double effectiveMaxHeight = Math.min(maxHeight, parent.height() + maxHeightChange);

                double candidateHalfWidth = random.nextDouble(effectiveMinWidth, effectiveMaxWidth);
                double candidateHeight = random.nextDouble(effectiveMinHeight, effectiveMaxHeight);

                boolean valid = true;

                for (LuranMassifNode existing : nodes) {
                    double d = Math.hypot(xc - existing.x(), zc - existing.z());
                    double dMin = minSeparationFactor * (existing.halfWidth() + candidateHalfWidth);

                    if (d < dMin) {
                        valid = false;
                        break;
                    }
                }

                if (!valid) continue;

                LuranMassifNode candidate = createNode(xc, zc, candidateHalfWidth, candidateHeight, random);
                segments.add(new LuranMassifSegment(parent, candidate));
                nodes.add(candidate);
                placed = true;
                break;
            }

            if (!placed) break;
        }

        if (segments.isEmpty()) return Optional.empty();

        return Optional.of(new LuranMassif(segments, baseElevation));
    }

    // ----- helpers ----- //
    private ConvexPolygon generateFootprint(double x, double z, double halfWidth, SplittableRandom random) {
        int vertexCount = random.nextInt(5, 9);

        double orientation = random.nextDouble(0.0, 2.0 * Math.PI);
        double angularSpacing = 2.0 * Math.PI / vertexCount;
        double maxAngularJitter = angularSpacing * 0.25;

        List<ConvexPolygon.Point> points = new ArrayList<>();

        for (int i = 0; i < vertexCount; i++) {
            double angle = orientation + i * angularSpacing + random.nextDouble(-maxAngularJitter, maxAngularJitter);

            double radius = halfWidth * random.nextDouble(0.75, 1.25);

            double px = x + radius * Math.cos(angle);
            double pz = z + radius * Math.sin(angle);

            points.add(new ConvexPolygon.Point(px, pz));
        }

        return ConvexPolygon.fromPoints(points);
    }

    private LuranMassifNode createNode(double x, double z, double halfWidth, double height, SplittableRandom random) {
        ConvexPolygon footprint = generateFootprint(x, z, halfWidth, random);

        return new LuranMassifNode(x, z, halfWidth, height, footprint);
    }
}