package dev.kansamu.rendering.a;

import java.util.List;
import java.util.Set;

public final class RenderProbeMain {
    public static void main(String[] args) {
        selfCheck();
        benchmark(100_000);
        System.out.println("rendering-a probe: PASS");
    }

    private static void selfCheck() {
        var capabilities = ShaderPackProbe.detect(
                Set.of("iris", "sodium", "flywheel"),
                true, "1.8.12+mc1.21.1", "0.6.13+mc1.21.1", "1.0.7",
                "Complementary", false);
        var frame = new SharedFrame(42, 10, 64, -4, .5f, 77, 11, 19);
        var items = List.of(
                new DrawItem("machine", RenderSource.INSTANCE, "metal", TransparencyMode.OPAQUE,
                        4, 0, true, true),
                new DrawItem("entity", RenderSource.ENTITY, "skin", TransparencyMode.ALPHA_SORTED,
                        12, 1, true, true),
                new DrawItem("glow", RenderSource.INSTANCE, "glow", TransparencyMode.OIT,
                        8, 2, false, true));

        var plan = RenderPlanner.build(frame, capabilities, false, false, items);
        plan.verifySharedFrame();
        var shadowRead = plan.read(PassKind.SHADOW);
        var mainRead = plan.read(PassKind.MAIN);
        require(shadowRead.frame() == mainRead.frame() && shadowRead.frame() == frame,
                "main and shadow must read one shared frame object");
        require(shadowRead.instanceMirrorRevision() == mainRead.instanceMirrorRevision()
                        && shadowRead.poseRevision() == mainRead.poseRevision(),
                "main and shadow must read one instance and pose snapshot");
        plan.endFrame();
        require(plan.lifecycle().ended(), "frame must be closed after both pass reads");
        requireFails(() -> plan.read(PassKind.MAIN), "ended frame must reject stale pass reads");
        requireFails(() -> plan.mainBinding().verifyFor(frame),
                "ended frame must reject stale binding use");

        var outOfOrder = RenderPlanner.build(frame, capabilities, false, false, items);
        requireFails(() -> outOfOrder.read(PassKind.MAIN),
                "shadow must be read before main");
        requireFails(outOfOrder::endFrame, "frame must not end before both passes read");
        outOfOrder.read(PassKind.SHADOW);
        outOfOrder.read(PassKind.MAIN);
        outOfOrder.endFrame();

        var changedPose = new SharedFrame(42, 10, 64, -4, .5f, 77, 11, 20);
        var changedPlan = RenderPlanner.build(frame, capabilities, false, false, items);
        requireFails(() -> changedPlan.mainBinding().verifyFor(changedPose),
                "changed pose revision must reject the old frame");
        var changedInstances = new SharedFrame(42, 10, 64, -4, .5f, 77, 12, 19);
        requireFails(() -> changedPlan.mainBinding().verifyFor(changedInstances),
                "changed instance revision must reject the old frame");
        changedPlan.read(PassKind.SHADOW);
        changedPlan.read(PassKind.MAIN);
        changedPlan.endFrame();
        require(plan.main().backend() == BackendMode.PYRION_IRIS, "compatible shader path");
        require(plan.main().usesOit(), "OIT should be enabled");
        require(plan.main().items().size() == 3, "entity and instances reach main pass");
        require(plan.shadow().items().size() == 2, "OIT item does not cast a shadow");
        require(plan.mainBinding().hasIndependentGlStateFrom(plan.shadowBinding()),
                "main and shadow use independent bindings");

        var lowQuality = ShaderPackProbe.detect(
                Set.of("iris", "sodium", "flywheel"),
                true, "1.8.12+mc1.21.1", "0.6.13+mc1.21.1", "1.0.7",
                "Complementary", true);
        var lowPlan = RenderPlanner.build(frame, lowQuality, false, false, items);
        require(lowPlan.main().backend() == BackendMode.DIRECT_ENTITIES,
                "low quality must fall back");
        require(!lowPlan.main().usesOit(), "low quality must disable OIT");

        var brokenPack = ShaderPackProbe.detect(
                Set.of("iris", "sodium", "flywheel"),
                true, "1.8.12+mc1.21.1", "0.6.13+mc1.21.1", "1.0.7",
                "Legacy Pack", false);
        var brokenPlan = RenderPlanner.build(frame, brokenPack, false, false, items);
        require(brokenPlan.main().backend() == BackendMode.DIRECT_ENTITIES,
                "unknown shader pack must fall back");
        require(FallbackPolicy.choose(capabilities, false, true) == BackendMode.DIRECT_ENTITIES,
                "runtime failure must retire the custom path");
    }

    private static void benchmark(int rounds) {
        var capabilities = ShaderPackProbe.detect(
                Set.of("iris", "sodium", "flywheel"),
                true, "1.8.12+mc1.21.1", "0.6.13+mc1.21.1", "1.0.7",
                "Complementary", false);
        var frame = new SharedFrame(7, 0, 0, 0, 0, 1, 1, 1);
        var items = List.of(
                new DrawItem("a", RenderSource.INSTANCE, "metal", TransparencyMode.OPAQUE, 2, 0, true, true),
                new DrawItem("b", RenderSource.ENTITY, "skin", TransparencyMode.ALPHA_SORTED, 9, 1, true, true),
                new DrawItem("c", RenderSource.INSTANCE, "glass", TransparencyMode.OIT, 6, 2, false, true));
        long start = System.nanoTime();
        RenderPlan last = null;
        for (int i = 0; i < rounds; i++) {
            last = RenderPlanner.build(frame, capabilities, false, false, items);
        }
        long elapsed = System.nanoTime() - start;
        if (last == null || last.main().items().size() != 3) {
            throw new AssertionError("benchmark did not produce a plan");
        }
        System.out.printf("planner benchmark: rounds=%d nsPerPlan=%.1f%n",
                rounds, (double) elapsed / rounds);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void requireFails(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError(message);
    }
}
