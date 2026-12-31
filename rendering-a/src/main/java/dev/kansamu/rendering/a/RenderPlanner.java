package dev.kansamu.rendering.a;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class RenderPlanner {
    private static final Comparator<DrawItem> BACK_TO_FRONT =
            Comparator.comparingDouble(DrawItem::cameraDepth).reversed()
                    .thenComparingLong(DrawItem::stableOrder);

    private RenderPlanner() {
    }

    public static RenderPlan build(SharedFrame frame, RenderCapabilities capabilities,
                                   boolean compileFailure, boolean runtimeFailure,
                                   List<DrawItem> submitted) {
        if (frame == null || capabilities == null || submitted == null) {
            throw new IllegalArgumentException("frame, capabilities and submitted items are required");
        }
        BackendMode backend = FallbackPolicy.choose(capabilities, compileFailure, runtimeFailure);
        List<DrawItem> main = new ArrayList<>();
        List<DrawItem> shadow = new ArrayList<>();
        for (DrawItem item : submitted) {
            boolean instanceAllowed = item.source() != RenderSource.INSTANCE
                    || (backend == BackendMode.PYRION_IRIS && item.instanceDataReady());
            if (instanceAllowed) {
                main.add(item);
            } else if (item.source() == RenderSource.INSTANCE) {
                continue;
            }
            if (item.castsShadow() && item.transparency() != TransparencyMode.OIT) {
                shadow.add(item);
            }
        }

        boolean useOit = backend == BackendMode.PYRION_IRIS && capabilities.oitSupported();
        boolean sorted = !useOit;
        if (sorted) {
            main.sort(BACK_TO_FRONT);
            shadow.sort(BACK_TO_FRONT);
        } else {
            main.sort(Comparator.comparing(DrawItem::material)
                    .thenComparingLong(DrawItem::stableOrder));
            shadow.sort(Comparator.comparing(DrawItem::material)
                    .thenComparingLong(DrawItem::stableOrder));
        }

        var lifecycle = FrameLifecycle.open(frame);
        var mainBinding = new PassBinding(frame, PassKind.MAIN, 101, 201,
                identity(), identity(), lifecycle);
        var shadowBinding = new PassBinding(frame, PassKind.SHADOW, 102, 202,
                shadowMatrix(), identity(), lifecycle);
        return new RenderPlan(frame, mainBinding, shadowBinding,
                new PassPlan(PassKind.MAIN, backend, useOit, sorted, main),
                new PassPlan(PassKind.SHADOW, backend, false, sorted, shadow), lifecycle);
    }

    private static float[] identity() {
        return new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    private static float[] shadowMatrix() {
        return new float[]{0, 0, -1, 0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 1};
    }
}
