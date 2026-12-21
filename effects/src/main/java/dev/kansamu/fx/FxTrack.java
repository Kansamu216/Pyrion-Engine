package dev.kansamu.fx;

/** Signed, non-uniform animation keys. Monotone cubic tangents preserve authored reversals. */
public final class FxTrack {
    private final double[] k, tangent;

    public FxTrack(double... keys) {
        if (keys.length < 4 || keys.length % 2 != 0) throw new IllegalArgumentException("Expected time/value pairs");
        k = keys.clone();
        tangent = new double[k.length / 2];
        for (int i = 0; i < k.length; i += 2) {
            if (!Double.isFinite(k[i]) || !Double.isFinite(k[i+1]) || (i > 0 && k[i] <= k[i-2]))
                throw new IllegalArgumentException("Non-finite or unordered track");
            if (i < 4) continue;
            double a = (k[i-1]-k[i-3])/(k[i-2]-k[i-4]);
            double b = (k[i+1]-k[i-1])/(k[i]-k[i-2]);
            if (a*b > 0) tangent[i/2-1] = 2*a*b/(a+b);
        }
    }

    public float at(double time) {
        if (!Double.isFinite(time)) throw new IllegalArgumentException("Invalid animation clock");
        if (time <= k[0]) return (float)k[1];
        for (int i = 2; i < k.length; i += 2) {
            if (time > k[i]) continue;
            double dt = k[i]-k[i-2], u = (time-k[i-2])/dt;
            double s = u*u*(3-2*u);
            return (float)(k[i-1]*(1-s) + k[i+1]*s
                    + dt*u*(1-u)*((1-u)*tangent[i/2-1]-u*tangent[i/2]));
        }
        return (float)k[k.length-1];
    }
}
