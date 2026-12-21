package dev.kansamu.fx.minecraft;

import dev.kansamu.fx.FxBatch;
import java.util.function.DoubleFunction;
import net.minecraft.world.phys.Vec3;

/** Texture-space flow over a 3D strip. A single ordered pair of vertices is shared at each seam. */
public final class FxSurface {
    public record Section(Vec3 edge, Vec3 width, double alpha) {}

    private final FxBatch batch;

    public FxSurface(FxBatch batch) { this.batch = batch; }

    public void vertex(Vec3 p, int tint, double alpha, float u, float v) {
        int argb = (int)Math.round(255 * Math.clamp(alpha, 0, 1)) << 24 | (tint & 0xffffff);
        batch.surface((float)p.x, (float)p.y, (float)p.z, u, v, argb);
    }

    public void strip(int segments, double scroll, double repeat, float v0, float v1,
                      int edgeColor, int baseColor, double baseOpacity, DoubleFunction<Section> path) {
        if (segments < 1) throw new IllegalArgumentException("Empty strip");
        double offset = scroll - Math.floor(scroll);
        var a = path.apply(0);
        Vec3 base = a.edge.add(a.width);
        float start = (float)offset;
        for (int i = 1; i <= segments; i++) {
            double t = (double)i / segments;
            var b = path.apply(t);
            Vec3 next = b.edge.add(b.width);
            float end = (float)(offset + t * repeat);
            vertex(a.edge, edgeColor, a.alpha, start, v0);
            vertex(base, baseColor, a.alpha * baseOpacity, start, v1);
            vertex(next, baseColor, b.alpha * baseOpacity, end, v1);
            vertex(b.edge, edgeColor, b.alpha, end, v0);
            a = b;
            base = next;
            start = end;
        }
    }
}
