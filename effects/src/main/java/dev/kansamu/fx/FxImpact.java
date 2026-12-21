package dev.kansamu.fx;

/** Readable silhouette, contact flash and residual light have independent lifetimes. */
public record FxImpact(float warning, float edge, float flash, float residue) {
    public static FxImpact sample(float charge, float offset, int liveTicks) {
        if (liveTicks < 1) throw new IllegalArgumentException("Empty hit");
        if (offset < 0) return new FxImpact(FxClip.ease(Math.clamp(charge,0f,1f)),0,0,0);
        float flash=1-FxClip.ease(Math.min(1,offset/Math.min(2.5f,liveTicks)));
        float residue=1-FxClip.ease(Math.min(1,offset/8));
        return new FxImpact(0,offset < liveTicks ? .76f+.24f*flash : 0,flash,residue);
    }

    /** Attenuate decorations near the eye. Critical geometry has a separate pass. */
    public static double nearGain(double distanceSquared) {
        return .18+.82*FxClip.ease((float)Math.clamp((distanceSquared-.36)/11.89,0,1));
    }
}
