package dev.kansamu.fx;

import java.util.Objects;

/** Authoring controls shared by animated sweeps, surface highlights and their particle passes. */
public record FxMotion(FxCurve trail, FxCurve flash, FxEmitter emitter, float duration, float gain) {
    public static final FxMotion DEFAULT = new FxMotion(new FxCurve(0, 0, 1, 1),
            new FxCurve(0, 0, .2f, 1, 1, 0), new FxEmitter(24, 6, 6,
                    new FxCurve(0, 0, .2f, 1, 1, 0), new FxCurve(0, 1, 1, 0)), 6, .8f);

    public FxMotion {
        Objects.requireNonNull(trail);
        Objects.requireNonNull(flash);
        Objects.requireNonNull(emitter);
        if (!(duration > 0 && duration <= 120 && gain >= 0 && gain <= 2))
            throw new IllegalArgumentException("Invalid trail length or intensity");
    }
}
