package dev.kansamu.fx;

/** Shared score. Channels have independent peaks but share contact (1) and release (2).
 * Units are supplied by the host. The same track can run on ticks, seconds or frame numbers.
 */
public record FxGesture(FxPulse timing, FxTrack turn, FxTrack effort, FxTrack light) {
    public record Pose(float turn, float effort, float light) {}

    public Pose at(float time) {
        var sample = timing.at(time);
        double local = sample == null ? (time < timing.warn() ? 0 : 3)
                : sample.phase().ordinal() + sample.progress();
        return new Pose(turn.at(local), effort.at(local), light.at(local));
    }

    public static FxGesture sweep(FxPulse time) {
        return new FxGesture(time,
                new FxTrack(0,0, .61,-.065, .84,-.055, 1,.07, 1.27,.26, 1.7,.76, 2,.94, 2.55,1.018, 3,1),
                new FxTrack(0,0, .64,-.65, .87,-.96, 1,-.54, 1.24,.19, 1.53,1, 1.85,.57, 2.45,-.07, 3,0),
                new FxTrack(0,0, .74,.15, .96,.32, 1.11,1, 1.37,.73, 1.7,.65, 2,.44, 3,0));
    }

    public static FxGesture impact(FxPulse time) {
        return new FxGesture(time,
                new FxTrack(0,0, .54,-.044, .79,0, 1,.24, 1.33,.65, 1.91,.98, 2.4,1.012, 3,1),
                new FxTrack(0,0, .57,-.61, .82,-.94, 1,.4, 1.13,1, 1.45,.27, 1.88,-.08, 2.3,0, 3,0),
                new FxTrack(0,0, .84,.14, 1,.26, 1.14,1, 1.28,.4, 1.52,.09, 2,0, 3,0));
    }
}
