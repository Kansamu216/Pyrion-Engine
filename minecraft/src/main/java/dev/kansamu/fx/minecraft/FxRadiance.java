package dev.kansamu.fx.minecraft;

import dev.kansamu.fx.FxBudget;
import dev.kansamu.fx.FxBatch;
import dev.kansamu.fx.FxCurve;
import java.util.function.DoubleFunction;
import net.minecraft.world.phys.Vec3;

/**
 * Local-space additive pass, recorded while the caller draws translucent geometry.
 * The top half of the profile is a falloff across a stroke. Lower tiles hold a
 * soft spot and a diffraction glint. All three store intensity in RGB (ONE, ONE).
 */
public final class FxRadiance {
    private final FxBatch batch;
    private final FxBudget budget;
    private final int stride;
    private final Vec3 eye;
    private final Vec3 normal;
    private float gain = 1;

    public FxRadiance gain(float gain) {
        if (!(gain >= 0 && gain <= 2)) throw new IllegalArgumentException("Invalid light gain");
        this.gain = gain;
        return this;
    }

    private FxRadiance(FxBatch batch, FxBudget budget, int stride, Vec3 eye, Vec3 normal) {
        this.batch = batch;
        this.budget = budget;
        this.stride = Math.max(1, stride);
        this.eye = eye;
        this.normal = normal;
    }

    public static FxRadiance perspective(FxBatch batch, FxBudget budget, int stride, Vec3 eye) {
        return new FxRadiance(batch, budget, stride, eye, null);
    }

    public static FxRadiance orthographic(FxBatch batch, FxBudget budget, int stride, Vec3 towardViewer) {
        return new FxRadiance(batch, budget, stride, null, towardViewer.normalize());
    }

    private double attenuation(Vec3 point) {
        return eye==null ? 1 : dev.kansamu.fx.FxImpact.nearGain(eye.distanceToSqr(point));
    }

    private Vec3 toward(Vec3 p) { return eye == null ? normal : eye.subtract(p).normalize(); }

    private void vertex(Vec3 point, int rgb, float u, float v) {
        batch.light((float)point.x, (float)point.y, (float)point.z, u, v, rgb);
    }

    public static int intensity(int rgb, double strength) {
        double f = Math.clamp(strength, 0, 1);
        return ((int)(((rgb >>> 16) & 255) * f + .5) << 16)
                | ((int)(((rgb >>> 8) & 255) * f + .5) << 8) | (int)((rgb & 255) * f + .5);
    }

    public void spot(Vec3 center, double radius, int rgb, double power) {
        sprite(center, radius, radius, 0, rgb, power, false);
    }

    public void sprite(Vec3 center, double rx, double ry, double angle, int rgb, double power, boolean star) {
        if (power * gain < .006 || rx <= .001 || ry <= .001 || !budget.reserve(1)) return;
        var normal = toward(center);
        var x = normal.horizontalDistanceSqr() > 1e-6
                ? new Vec3(normal.z, 0, -normal.x).normalize() : new Vec3(1, 0, 0);
        var y = normal.cross(x);
        double c = Math.cos(angle), s = Math.sin(angle);
        var a = x.scale(c * rx).add(y.scale(s * rx));
        var b = y.scale(c * ry).subtract(x.scale(s * ry));
        float u = star ? .5f : 0;
        int color = intensity(rgb, gain * power * attenuation(center));
        vertex(center.subtract(a).subtract(b), color, u + .002f, .502f);
        vertex(center.add(a).subtract(b), color, u + .498f, .502f);
        vertex(center.add(a).add(b), color, u + .498f, .998f);
        vertex(center.subtract(a).add(b), color, u + .002f, .998f);
    }

    /** A one-quad moving droplet. Project its velocity so the highlight follows the trajectory. */
    public void streak(Vec3 center, Vec3 velocity, double radius, int rgb, double power) {
        if (power * gain < .006 || radius <= .001 || !budget.reserve(1)) return;
        var normal = toward(center);
        var ray = velocity.subtract(normal.scale(velocity.dot(normal)));
        var side = normal.cross(ray).normalize().scale(radius);
        if (side.lengthSqr() < 1e-12) {
            var across = Math.abs(normal.y) < .99 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            side = normal.cross(across).normalize().scale(radius);
            ray = side.cross(normal);
        } else {
            ray = ray.add(ray.normalize().scale(radius));
        }
        int color = intensity(rgb, gain * power * attenuation(center));
        vertex(center.subtract(ray).subtract(side), color, .002f, .502f);
        vertex(center.add(ray).subtract(side), color, .498f, .502f);
        vertex(center.add(ray).add(side), color, .498f, .998f);
        vertex(center.subtract(ray).add(side), color, .002f, .998f);
    }

    /** Expose only the part already travelled. A hot leading edge peels away from a tinted wake. */
    public void trail(DoubleFunction<Vec3> position, double head, double duration, int detail,
                      double radius, int tint, double power, FxCurve profile) {
        if (!(head > 0 && duration > 0) || power <= .006) return;
        double length = Math.min(head, duration);
        DoubleFunction<Vec3> swept = u -> position.apply(head - length * (1 - u));
        stroke(swept, detail, radius * .35, 0xeaffff, power * .84, profile);
        if (stride <= 2) stroke(swept, detail, radius * 1.9, tint, power * .44, profile);
    }

    /** A feathered camera-facing stroke with shared cross-sections and tapered ends. */
    public void stroke(DoubleFunction<Vec3> curve, int detail, double radius, int rgb, double power) {
        stroke(curve, detail, radius, rgb, power, null);
    }

    /** An optional longitudinal intensity profile can shift the hot part toward the head. */
    public void stroke(DoubleFunction<Vec3> curve, int detail, double radius, int rgb, double power,
                       FxCurve profile) {
        int count = Math.max(5, detail / stride);
        if (power * gain < .006 || radius <= .001 || !budget.reserve(count)) return;
        var last = curve.apply(0);
        var next = curve.apply(1. / count);
        var left = last;
        var right = last;
        int previous = 0;
        for (int i = 1; i <= count; i++) {
            double t = (double) i / count;
            var future = i == count ? next : curve.apply((double)(i + 1) / count);
            var normal = toward(next);
            // A strip wider than its projected turn radius folds inside-out on tight bends.
            // Limit the offset on both edges using the two adjacent projected chords.
            var before = normal.cross(next.subtract(last));
            var after = normal.cross(future.subtract(next));
            var side = before.add(after).normalize();
            double envelope = Math.sqrt(4 * t * (1 - t));
            double width = radius * envelope;
            double chordSq = Math.min(before.lengthSqr(), after.lengthSqr());
            if (chordSq < 4 * width * width) {
                double bendSq = before.normalize().distanceToSqr(after.normalize());
                if (bendSq > 1e-8) width = Math.min(width, .82 * Math.sqrt(chordSq / bendSq));
            }
            var delta = side.scale(width);
            var a = next.subtract(delta);
            var b = next.add(delta);
            double brightness = profile == null ? 1 : profile.at((float)t);
            int color = intensity(rgb, gain * power * attenuation(next) * brightness * Math.min(1, envelope * 1.5));
            vertex(left, previous, .25f, .002f);
            vertex(a, color, .25f, .002f);
            vertex(b, color, .25f, .498f);
            vertex(right, previous, .25f, .498f);
            left = a;
            right = b;
            last = next;
            next = future;
            previous = color;
        }
    }
}
