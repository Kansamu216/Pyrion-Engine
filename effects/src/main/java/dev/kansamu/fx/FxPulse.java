package dev.kansamu.fx;

/** Tick-based clocks use the same half-open intervals as the host attack. Sampling never advances state. */
public record FxPulse(float warn, float hit, float release, float end) {
    public FxPulse {
        if (!(Float.isFinite(warn) && warn < hit && hit < release && release < end && Float.isFinite(end)))
            throw new IllegalArgumentException("Invalid pulse intervals");
    }

    public enum Phase { CHARGE, STRIKE, DECAY }
    public record Sample(Phase phase, float progress) {
        public float smooth() { return FxClip.ease(progress); }
    }

    public Sample at(float t) {
        if (!(t >= warn && t < end)) return null;
        if (t < hit) return new Sample(Phase.CHARGE, (t - warn) / (hit - warn));
        if (t < release) return new Sample(Phase.STRIKE, (t - hit) / (release - hit));
        return new Sample(Phase.DECAY, (t - release) / (end - release));
    }
}
