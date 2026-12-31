package shenji.realms.worldgen.terrain.biomes.luran.massif;

import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

public record LuranMassif(
        List<LuranMassifSegment> segments,
        double baseElevation,
        List<LuranMassifNode> nodes,
        double nominalSummitHeight
) {
    public LuranMassif(List<LuranMassifSegment> segments, double baseElevation) {
        this(
                segments,
                baseElevation,
                segments.stream()
                        .flatMap(segment -> Stream.of(segment.start(), segment.end()))
                        .distinct()
                        .toList()
        );
    }

    public LuranMassif(
            List<LuranMassifSegment> segments,
            double baseElevation,
            List<LuranMassifNode> nodes
    ) {
        this(
                List.copyOf(segments),
                baseElevation,
                List.copyOf(nodes),
                nodes.stream()
                        .mapToDouble(LuranMassifNode::height)
                        .average()
                        .orElseThrow()
        );
    }

    public double sampleHorizontalDensity(double x, double z) {
        double maxDensity = Double.NEGATIVE_INFINITY;

        for (LuranMassifSegment segment : segments) {
            maxDensity = Math.max(maxDensity, segment.sampleHorizontalDensity(x, z));
        }

        return maxDensity;
    }

    public double sampleSummitHeight(double x, double z) {
        double weightedHeight = 0.0;
        double totalWeight = 0.0;

        double epsilon = 24.0;
        double epsilonSquared = epsilon * epsilon;

        for (LuranMassifNode node : nodes) {
            double dx = x - node.x();
            double dz = z - node.z();

            double weight = 1.0 / (dx * dx + dz * dz + epsilonSquared);

            weightedHeight += weight * node.height();
            totalWeight += weight;
        }

        return weightedHeight / totalWeight;
    }

    public double sampleDensity(double x, double y, double z) {
        double horizontalDensity = sampleHorizontalDensity(x, z);
        double verticalDensity = baseElevation + sampleSummitHeight(x, z) - y;

        return Math.min(horizontalDensity, verticalDensity);
    }

    public double maxHeight() {
        double maxHeight = Double.NEGATIVE_INFINITY;

        for (LuranMassifNode node : nodes) {
            maxHeight = Math.max(maxHeight, node.height());
        }

        return maxHeight;
    }

    private LuranMassifSegment selectSegment(RandomGenerator random) {
        double totalLength = segments.stream()
                .mapToDouble(LuranMassifSegment::perimeterLength)
                .sum();

        double remaining = random.nextDouble(totalLength);

        for (LuranMassifSegment segment : segments) {
            remaining -= segment.perimeterLength();

            if (remaining < 0.0) {
                return segment;
            }
        }

        return segments.getLast();
    }

    public Optional<ConvexPolygon.PerimeterSample> samplePerimeter(RandomGenerator random) {
        for (int attempt = 0; attempt < 16; attempt++) {
            LuranMassifSegment segment = selectSegment(random);

            ConvexPolygon.PerimeterSample sample = segment.samplePerimeter(random);

            double density = sampleHorizontalDensity(sample.x(), sample.z());

            if (Math.abs(density) <= 1e-6) {
                return Optional.of(sample);
            }
        }

        return Optional.empty();
    }
}