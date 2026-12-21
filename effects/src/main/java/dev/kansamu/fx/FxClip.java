package dev.kansamu.fx;

import java.util.List;
import java.util.Objects;

/** Pure animation sampler. The owner supplies its clock, local units and sprite handles. */
public record FxClip<S>(List<Layer<S>> layers) {
    public FxClip {
        layers = List.copyOf(layers);
        if (layers.isEmpty() || layers.size() > 32) throw new IllegalArgumentException("Expected 1..32 layers");
    }

    public enum Kind { LIGHT, STAMP, SPIRAL, BURST }

    @FunctionalInterface
    public interface Sink<S> {
        void draw(S sprite, boolean horizontal, double x, double y, double z, float diameter,
                  float angle, int rgb, float opacity);
    }

    public static float ease(float t) {
        float x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }

    public static float envelope(float t) {
        return ease(t * 6) * ease((1 - t) * 4);
    }

    public record Layer<S>(Kind kind, S sprite, int rgb, float start, float end, float alpha,
                           float size, float endSize, float y, float rise, float radius, float turns, int count,
                           FxCurve opacityCurve, FxCurve sizeCurve) {
        public Layer(Kind kind, S sprite, int rgb, float start, float end, float alpha,
                     float size, float endSize, float y, float rise, float radius, float turns, int count) {
            this(kind, sprite, rgb, start, end, alpha, size, endSize, y, rise, radius, turns, count, null, null);
        }

        public Layer {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(sprite);
            if (!(start >= 0 && start < end && end <= 1 && alpha > 0 && alpha <= 1
                    && size >= 0 && size <= 128 && endSize >= 0 && endSize <= 128
                    && Math.abs(y) <= 128 && Math.abs(rise) <= 128 && radius >= 0 && radius <= 128
                    && Math.abs(turns) <= 12 && count >= 1 && count <= 32)) {
                throw new IllegalArgumentException("Invalid effect timing, size or emission count");
            }
            if (count > 1 && (kind == Kind.LIGHT || kind == Kind.STAMP)) {
                throw new IllegalArgumentException("Only spiral and burst can repeat");
            }
        }

        void sample(float time, float opacity, int stride, Sink<S> sink) {
            float t = (time - start) / (end - start);
            if (!(t > 0 && t < 1)) return;
            for (int i = 0; i < count; i += stride) {
                // Keep survivor trajectories identical when distance or quality changes.
                float seed = (i * 17 % 31) / 31f;
                float u = t;
                double distance = 0;
                double height = y + rise * t;
                if (kind == Kind.SPIRAL) {
                    u = (t - seed * .29f) / .71f;
                    if (u <= 0 || u >= 1) continue;
                    distance = radius * (.58 + .42 * Math.sin(Math.PI * u));
                    height = y + rise * u;
                } else if (kind == Kind.BURST) {
                    distance = radius * (1 - Math.pow(1 - u, 2)) * (.64 + seed * .36);
                    height = y + rise * 4 * u * (1 - u) * (1 - .57 * seed);
                }
                float angle = (float) (i * 2.39996323 + 2 * Math.PI * turns * u);
                float diameter = size + (endSize - size) * (sizeCurve == null ? ease(u) : sizeCurve.at(u));
                float intensity = opacityCurve == null ? envelope(u) : opacityCurve.at(u);
                sink.draw(sprite, kind == Kind.STAMP, Math.cos(angle) * distance, height,
                        Math.sin(angle) * distance, diameter, angle, rgb, opacity * alpha * intensity);
            }
        }
    }

    public void play(float time, float opacity, int stride, Sink<S> sink) {
        if (!(time > 0 && time < 1 && opacity > 0)) return;
        for (var layer : layers) layer.sample(time, opacity, Math.max(1, stride), sink);
    }
}
