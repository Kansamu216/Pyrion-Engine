package dev.kansamu.fx;

import java.util.Objects;

/**
 * A deterministic emitter sampled in the owner's clock units. Dropping frames or changing
 * LOD cannot move surviving particles. Motion is evaluated relative to the birth pose.
 */
public record FxEmitter(int count, double lifetime, double spread, FxCurve opacity, FxCurve size) {
    @FunctionalInterface
    public interface Sink {
        void particle(int id, double birth, double age, double seed, float alpha, float scale);
    }

    public FxEmitter {
        if (count < 1 || count > 1024 || !(lifetime > 0 && Double.isFinite(lifetime))
                || !(spread >= 0 && Double.isFinite(spread)))
            throw new IllegalArgumentException("Invalid particle count or timing");
        Objects.requireNonNull(opacity);
        Objects.requireNonNull(size);
    }

    /** Use spread=0 for a simultaneous burst, or spread=lifetime for a continuous stream. */
    public void sample(double time, boolean loop, int stride, Sink out) {
        if (!Double.isFinite(time) || time < 0) return;
        for (int i = 0; i < count; i += Math.clamp(stride, 1, 4)) {
            double phase = i * .61803398875;
            double birth = spread * (phase - Math.floor(phase));
            if (time < birth) continue;
            double turn = loop ? Math.floor((time - birth) / lifetime) : 0;
            birth += lifetime * turn;
            double age = (time - birth) / lifetime;
            if (!(age >= 0 && age < 1)) continue;
            double seed = (i + .5) * .75487766625 + turn * .41421356237;
            out.particle(i, birth, age, seed - Math.floor(seed), opacity.at((float)age), size.at((float)age));
        }
    }
}
