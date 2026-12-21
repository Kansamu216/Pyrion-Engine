package dev.kansamu.fx;

import java.util.ArrayList;
import java.util.function.DoubleFunction;

/** Procedural surfaces in the caller's local space. All per-draw values travel with the vertices.
 * U runs along the arc, V across its width. Angular sectors and full circles share the same mesh.
 */
public final class FxFields {
    public enum Material { SECTOR, DISC, SWEEP, FOAM, COLUMN, RIBBON, STAR, STAMP }
    public enum Stamp { ROSETTE, DIE, POD, LEAF }
    public enum Style { FLOW, PIXEL }
    public record Paint(Material material, int argb, int phase, int clock, int erosion, int shaderId) {
        public Paint(Material material, int argb, int phase, int clock, int erosion) {
            this(material, argb, phase, clock, erosion, material.ordinal());
        }
    }

    @FunctionalInterface
    public interface Sink {
        void vertex(FxPoint position, float u, float v, Paint paint);
    }

    private interface Primitive { void draw(Sink sink); }

    private record Band(FxPoint center, FxPoint right, FxPoint front, FxPoint lift, double inner, double outer,
                        double start, double span, int segments, Paint paint) implements Primitive {
        @Override public void draw(Sink sink) {
            FxPoint a = null, b = null;
            for (int i = 0; i <= segments; i++) {
                float u = (float)i / segments;
                double angle = start + span * u;
                var ray = right.scale(Math.sin(angle)).add(front.scale(Math.cos(angle)));
                var nextA = center.add(ray.scale(inner));
                var nextB = center.add(ray.scale(outer)).add(lift);
                if (i > 0) {
                    float prev = (float)(i - 1) / segments;
                    sink.vertex(a, prev, 0, paint);
                    sink.vertex(nextA, u, 0, paint);
                    sink.vertex(nextB, u, 1, paint);
                    sink.vertex(b, prev, 1, paint);
                }
                a = nextA;
                b = nextB;
            }
        }
    }

    private final ArrayList<Primitive> bands = new ArrayList<>(6);
    private final FxBudget budget;
    private final float gain;
    private final Style style;

    public FxFields(FxBudget budget, float gain) {
        this(budget, gain, Style.FLOW);
    }

    public FxFields(FxBudget budget, float gain, Style style) {
        this.style = java.util.Objects.requireNonNull(style);
        this.budget = budget;
        this.gain = gain;
    }

    public boolean pixel() { return style == Style.PIXEL; }
    public boolean empty() { return bands.isEmpty(); }

    public void flush(Sink sink) {
        try {
            for (var band : bands) band.draw(sink);
        } finally {
            bands.clear();
        }
    }

    private static int pack(double t) {
        return (int)Math.round(32767 * Math.clamp(t, 0, 1));
    }

    public record Slice(FxPoint center, FxPoint side) {}

    /** Author a spatial path and its moving local side. The profile is shared by both backends. */
    public void ribbon(DoubleFunction<Slice> path, int detail, int rgb, double power, double time, double erosion) {
        int n = Math.clamp(detail / budget.stride(), 4, 128);
        if (power * gain <= .004 || !budget.reserve(n)) return;
        var paint = paint(Material.RIBBON, rgb, power, 0, time, erosion);
        bands.add(out -> {
            var p = path.apply(0);
            var a = p.center.add(p.side.scale(-1));
            var b = p.center.add(p.side);
            for (int i = 1; i <= n; ++i) {
                float u = (float)i/n, prev = (float)(i-1)/n;
                var next = path.apply(u);
                var c = next.center.add(next.side.scale(-1));
                var d = next.center.add(next.side);
                out.vertex(a,prev,0,paint);
                out.vertex(c,u,0,paint);
                out.vertex(d,u,1,paint);
                out.vertex(b,prev,1,paint);
                a = c;
                b = d;
            }
        });
    }

    public void star(FxPoint at, FxPoint right, FxPoint up, int rgb, double power) {
        if (power * gain <= .004 || !budget.reserve(1)) return;
        var paint = paint(Material.STAR, rgb, power, 0, 0, 0);
        bands.add(out -> {
            var left = at.add(right.scale(-1));
            var bottom = up.scale(-1);
            out.vertex(left.add(bottom),0,0,paint);
            out.vertex(at.add(right).add(bottom),1,0,paint);
            out.vertex(at.add(right).add(up),1,1,paint);
            out.vertex(left.add(up),0,1,paint);
        });
    }

    private Paint paint(Material material, int rgb, double power, double phase, double ticks, double erosion) {
        int argb = (int)Math.round(255 * Math.clamp(power * gain, 0, 1)) << 24 | (rgb & 0xffffff);
        return new Paint(material, argb, pack(phase), (int)Math.round(128 * (ticks % 256)), pack(erosion),
                material.ordinal() + (pixel() ? 8 : 0));
    }

    // Planar pixel art uses a Cartesian lattice, independent of the camera and of mesh subdivision.
    // UV is in blocks. Low four ID bits select the material. High bits store radius in 1/64 blocks.
    // A 7-bit dissolve and an 8-bit angular extent share the last short. No extra vertex stream.
    private void plane(Material material, FxPoint center, FxPoint right, FxPoint front, double inner,
                       double outer, double start, double span, int rgb, double opacity,
                       double phase, double ticks, double erosion) {
        boolean trail = material == Material.SWEEP;
        double axis = start + span * (trail ? 1 : .5);
        var x = right.scale(Math.cos(axis)).add(front.scale(-Math.sin(axis))).scale(Math.signum(span));
        var z = right.scale(Math.sin(axis)).add(front.scale(Math.cos(axis)));
        double size = outer + .125;
        double v = trail || material == Material.FOAM ? inner / outer : phase;
        var p = paint(material, rgb, opacity, v, ticks, erosion);
        int extent = Math.clamp(Math.round(255 * Math.abs(span) / Math.TAU), 1, 255);
        int radius = Math.clamp(Math.round(outer * 64), 1, 2047);
        var ink = new Paint(material, p.argb, p.phase, p.clock, (extent << 7) | (p.erosion >> 8),
                (radius << 4) | p.shaderId);
        // Bound very large thin rings to the annulus. Small planes cost just one quad.
        if (inner > 3 && Math.abs(span) >= Math.TAU - .001 && budget.reserve(32)) {
            var border = new Band(center,x,z,FxPoint.ZERO,inner-.15,size*1.006,0,Math.TAU,32,ink);
            bands.add(sink -> border.draw((point,u,w,paint) -> {
                double a = u*Math.TAU, r = w==0 ? border.inner : border.outer;
                sink.vertex(point,(float)(r*Math.sin(a)),(float)(r*Math.cos(a)),paint);
            }));
        } else if (budget.reserve(1)) {
            var dx = x.scale(size);
            var dz = z.scale(size);
            float r = (float)size;
            bands.add(sink -> face(sink,center,dx,dz,r,ink));
        }
    }

    private static void face(Sink sink, FxPoint at, FxPoint x, FxPoint y, float r, Paint p) {
        var a = at.add(x.scale(-1));
        var b = at.add(x);
        var down = y.scale(-1);
        sink.vertex(a.add(down), -r, -r, p);
        sink.vertex(b.add(down),  r, -r, p);
        sink.vertex(b.add(y),     r,  r, p);
        sink.vertex(a.add(y),    -r,  r, p);
    }

    /** An oriented, local-space pixel print. Axes are half extents. The hole is a fraction
     * of the radius, so neither the outer boundary nor the hole depends on LOD. */
    public void stamp(Stamp design, FxPoint at, FxPoint right, FxPoint up, double hole,
                      int rgb, double power, double growth, double ticks) {
        if (!pixel() || power*gain <= .004 || hole<0 || hole>=1) return;
        double size=Math.max(right.length(),up.length());
        if (size<.001 || !budget.reserve(1)) return;
        var p=paint(Material.STAMP,rgb,power,hole,ticks,growth);
        int density=Math.clamp(Math.round(size*12),7,511);
        var ink=new Paint(p.material,p.argb,p.phase,p.clock,p.erosion,
                (density<<6) | (design.ordinal()<<4) | p.shaderId);
        bands.add(sink -> face(sink,at,right,up,1,ink));
    }

    /** A little three-dimensional spray fragment. The whole prism is admitted or skipped. */
    public void shard(FxPoint at, double halfWidth, double halfHeight, double yaw, int rgb, double power) {
        if (!pixel() || halfWidth < .002 || halfHeight < .002 || power*gain <= .004 || !budget.reserve(6)) return;
        var x = new FxPoint(Math.cos(yaw)*halfWidth, 0, -Math.sin(yaw)*halfWidth);
        var y = FxPoint.Y.scale(halfHeight);
        var z = new FxPoint(-x.z(),0,x.x());
        var p = paint(Material.STAR, rgb, power, 0, 0, 0);
        bands.add(sink -> {
            pair(sink,at,x,z,y,p,1);
            pair(sink,at,z,y,x,p,2);
            pair(sink,at,y,x,z,p,3);
        });
    }

    private static void pair(Sink sink, FxPoint at, FxPoint axis, FxPoint a, FxPoint b, Paint p, int side) {
        var ink = new Paint(p.material, p.argb, 0, 0, 0, p.shaderId | (side << 4));
        face(sink,at.add(axis),a,b,1,ink);
        face(sink,at.add(axis.scale(-1)),b,a,1,ink);
    }

    /** With a non-zero lift the two rims form a cone or cylindrical sheet. Use orthonormal axes. */
    public void band(Material material, FxPoint center, FxPoint right, FxPoint front, FxPoint lift,
                     double inner, double outer, double start, double span, int rgb, double opacity,
                     double progress, double ticks, double erosion) {
        if (opacity * gain < .004 || outer < .001 || inner < 0 || Math.abs(span) < .001) return;
        if (pixel() && lift.length() == 0 && outer < 32 && (material == Material.SWEEP ||
                material == Material.FOAM || (inner == 0 && (material == Material.SECTOR || material == Material.DISC)))) {
            plane(material,center,right,front,inner,outer,start,span,rgb,opacity,progress,ticks,erosion);
            return;
        }
        int n = Math.clamp((int)Math.ceil(Math.abs(span) * (7 + outer * 1.9) / budget.stride()), 12, 128);
        if (!budget.reserve(n)) return;
        var paint = paint(material,rgb,opacity,progress,ticks,erosion);
        // Non-planar uses of flat materials keep their original UV profile.
        if (pixel() && (material == Material.SECTOR || material == Material.DISC ||
                material == Material.SWEEP || material == Material.FOAM))
            paint = new Paint(material,paint.argb,paint.phase,paint.clock,paint.erosion);
        bands.add(new Band(center, right, front, lift, inner, outer, start, span, n, paint));
    }
}
