# Shenji Realms

Realms is the procedural world generation module of Shenji, which is an in-development Minecraft mod suite inspired by Chinese mythology.

The project focuses on generating unique extremely largescale terrain through parameterized implicit geometry and spatial distribution algorithms alongside noise-based terrain deformation.

This is built in Java 25 using the Fabric API.

## Terrain Showcase

### Mountain Formations

Inspired by the sandstone pillar landscapes of Zhangjiajie, China, the terrain generator produces rock formations with varying morphology, elevation, curvature, and spatial composition.

<p align="center">
  <img src="image1.png" alt="Terrain overview" width="90%">
  <br>
  <em>Generated terrain before surface decoration</em>
</p>

The terrain shown represents the underlying density field before surface materials, vegetation, and environmental features are applied.

## Technical Overview

### Implicit Terrain Geometry

Rock formations are represented using continuous density functions.

Each individual formation incorporates:

- Rotated elliptical crosssections
- Parameterized height, aspect ratio, and taper
- Height dependent curvature and domain deformation (warping)
- Procedural summit geometry

<p align="center">
  <img src="image2.png" alt="Formation" width="90%">
  <br>
  <em>Individual formation geometry</em>
</p>

### Spatial Distribution

Formations are distributed through a deterministic multiscale spatial generation algorithm that combines:

- Cellular candidate point sampling
- Domain-warped regional distribution fields
- Spatially varying retention probabilities
- Localized companion pillar generation

These techniques allow the generator to produce transitions between dense pillar clusters, isolated formations, and open terrain.

<p align="center">
  <img src="image3.png" alt="Formation" width="90%">
  <br>
  <em>Formation distribution</em>
</p>

## Performance Optimization

Density evaluation is optimized through hierarchical geometric rejection and precomputation to minimize unnecessary expensive density evaluations.

Optimizations were implemented and benchmarked incrementally:

| Optimization | Sampling time per chunk |
|---|---:|
| Original baseline | 9.40 ms |
| Hierarchical culling | 7.90 ms |
| Geometric precomputation | 7.39 ms |
| Elliptical culling | 4.40 ms |
| Height-aware culling | 4.41 ms |
| Summit rejection | 4.08 ms |

All optimization stages were benchmarked using the same world seed, terrain generation parameters, and hardware to maintain consistent testing conditions.

The final implementation achieved:

- ~2.30× density sampling speedup
- ~56.60% reduction in density sampling time
- ~65.98% of expensive evaluations avoided
- 594,732 density samples per second

Elliptical culling provided the largest individual performance improvement by rejecting sample positions outside conservative geometric bounds before performing more expensive density evaluations.

## Development Status

Realms is currently under active development, currently focusing on terrain morphology and procedural generation infrastructure.

Future development includes surface material composition, vegetation placement, environmental features, and additional terrain profiles.