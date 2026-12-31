# Rendering专项 A probe

This module is an independent, loader-free probe for the current
Iris/Flywheel bridge. It does not touch Minecraft classes or the mainline
repository. It models the boundaries that can be tested without a live GL
context.

## Probe conclusions

- Main and shadow passes share one immutable frame snapshot containing camera,
  partial tick, light revision and instance-mirror revision.
- Each pass owns a separate program, framebuffer and matrix binding. Sharing
  the instance mirror is safe when its revision matches the frame snapshot.
- Entities and instances enter the same planning surface. Instances require
  ready instance data and the custom Iris path. Entities remain eligible in
  the direct fallback path.
- OIT items are grouped for order-independent composition and are excluded
  from the minimal shadow list. Alpha-sorted items use stable back-to-front
  ordering.
- Low quality, unknown shader packs, compile failures and runtime failures
  retire the custom path to direct entity rendering. The host can hand
  instance visuals back to Flywheel.
- Detection requires Iris, Sodium and Flywheel, with the current bridge
  compatibility family represented by Iris 1.8.12, Sodium 0.6.13 and
  Flywheel 1.0.7. `irisflw` is treated as an external owner and should be
  detected before installing a second backend.

## What this does not prove

This probe does not measure GPU time, actual shader-pack GLSL acceptance,
Iris shadow framebuffer state, Flywheel instance buffer residency, or
Minecraft entity render events. Those require the existing `bridge` client
run and fixed scenes.

## Measurement method

`renderingProbe` runs the assertions and a CPU planner microbenchmark for
100,000 plans. Record GPU results separately with fixed resolution, camera,
scene, pack, quality, warm-up frames, average FPS, P99 frame time, upload
bytes, draw calls, and pass-specific failure counts. The Java microbenchmark
is a regression signal for planning overhead and must not be presented as a
GPU speedup.
