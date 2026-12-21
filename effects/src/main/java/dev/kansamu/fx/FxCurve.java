package dev.kansamu.fx;

/** Normalized artist keys. A smooth segment has zero velocity at both keys and never overshoots. */
public final class FxCurve {
    private final float[] keys;

    public FxCurve(float... pairs) {
        if (pairs.length < 4 || pairs.length > 64 || pairs.length % 2 != 0)
            throw new IllegalArgumentException("Expected 2..32 pairs of time and value");
        keys = pairs.clone();
        float before = -1;
        for (int i = 0; i < keys.length; i += 2) {
            float t = keys[i], v = keys[i + 1];
            if (!(t >= 0 && t <= 1 && t > before && v >= 0 && v <= 1))
                throw new IllegalArgumentException("Expected increasing times and normalized values");
            before = t;
        }
    }

    public float at(float t) {
        if (!Float.isFinite(t)) return 0;
        if (t <= keys[0]) return keys[1];
        for (int i = 2; i < keys.length; i += 2) {
            if (t <= keys[i]) {
                float u = FxClip.ease((t - keys[i - 2]) / (keys[i] - keys[i - 2]));
                return keys[i - 1] * (1 - u) + keys[i + 1] * u;
            }
        }
        return keys[keys.length - 1];
    }
}
